package br.dev.deolho.fundo;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.relatorio.ExtratorRelatorioGerencial;
import br.dev.deolho.fundo.carteira.relatorio.PalavraPdf.Retangulo;
import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial;
import br.dev.deolho.fundo.fundosnet.ArquivosFundosNet;
import br.dev.deolho.fundo.fundosnet.TipoColetado;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Extrai a tabela de devedores dos Relatórios Gerenciais já guardados em {@code documento_fundosnet} e grava as linhas
 * (com página e retângulo) e as verificações, como o {@code ProcessadorCda} faz com a CDA: numa transação, ou o
 * relatório entra inteiro com as verificações que o aprovaram, ou entram só as verificações que explicam a recusa.
 *
 * <p>Não é um {@code ProcessadorDocumento} da coleta de propósito: a coleta termina com erro quando um documento é
 * recusado, e um relatório antigo com outro layout não deve impedir a importação das CDAs. Extrair é um passo da
 * conciliação ({@link ImportarConciliacao}), que relê todos os relatórios guardados a cada execução: o mesmo
 * resultado não grava nada; um resultado diferente (extrator corrigido) substitui as linhas.
 */
@Service
class RelatoriosGerenciaisImportados {
    /** Perfil do Relatório Gerencial do RURA11 (Itaú Asset). */
    static final PerfilTabela PERFIL = PerfilTabela.ITAU_ASSET_RURAL;

    private final JdbcTemplate banco;
    private final ArquivosFundosNet arquivos;
    private final ExtratorRelatorioGerencial extrator;

    RelatoriosGerenciaisImportados(
            JdbcTemplate banco, ArquivosFundosNet arquivos, ExtratorRelatorioGerencial extrator) {
        this.banco = banco;
        this.arquivos = arquivos;
        this.extrator = extrator;
    }

    enum Situacao {
        /** Primeira extração aceita. */
        NOVO,
        /** Mesma extração e mesmas verificações já gravadas: nada foi escrito. */
        IGUAL,
        /** Extração ou verificações diferentes das gravadas: substituídas. */
        ATUALIZADO,
        /** Uma verificação bloqueante reprovou: só as verificações foram gravadas. */
        RECUSADO
    }

    record Processamento(long documentoId, YearMonth competencia, Situacao situacao, int linhas, String detalhe) {}

    /** Ids guardados de Relatório Gerencial do fundo, do mais antigo ao mais novo. */
    List<Long> guardados(String cnpj) {
        return arquivos.ids(cnpj, TipoColetado.RELATORIO_GERENCIAL);
    }

    @Transactional
    public Processamento processar(long documentoId, Instant agora) {
        // Trava o documento: duas execuções ao mesmo tempo não gravam o mesmo relatório duas vezes
        banco.queryForObject("select id from documento_fundosnet where id=? for update", Long.class, documentoId);
        var documento = arquivos.carregar(documentoId);
        if (!TipoColetado.RELATORIO_GERENCIAL.rotulo().equals(documento.tipo()))
            throw new IllegalArgumentException("documento " + documentoId + " não é Relatório Gerencial");
        var nome = "Fundos.NET id " + documentoId;
        var verificacoes = new ArrayList<Verificacao>();
        RelatorioGerencial relatorio = null;
        if (documento.competencia() == null) {
            verificacoes.add(Verificacao.bloqueante(
                    "competencia-da-listagem", false, "a listagem do Fundos.NET não informa a competência"));
        } else {
            try {
                relatorio = extrator.extrair(documento.conteudo(), nome, PERFIL);
                verificacoes.add(Verificacao.bloqueante(
                        "leitura-relatorio",
                        true,
                        "perfil " + PERFIL.nome() + ": " + relatorio.linhas().size() + " linhas"));
                verificacoes.addAll(relatorio.verificar(plDaCda(documento.cnpjFundo(), documento.competencia())));
            } catch (DocumentoRecusado | IllegalStateException | IllegalArgumentException e) {
                verificacoes.add(Verificacao.bloqueante(
                        "leitura-relatorio", false, "perfil " + PERFIL.nome() + ": " + e.getMessage()));
                relatorio = null;
            }
        }
        var gravaveis = semRegraRepetida(verificacoes);
        boolean recusado = gravaveis.stream().anyMatch(Verificacao::bloqueia);
        var sha = recusado ? null : sha256(relatorio);
        var anterior = banco.queryForList(
                "select extracao_sha256 from relatorio_gerencial where documento_id=?", String.class, documentoId);
        boolean mesmasVerificacoes = new HashSet<>(gravaveis).equals(new HashSet<>(verificacoesGravadas(documentoId)));
        if (!recusado && mesmasVerificacoes && List.of(sha).equals(anterior))
            return new Processamento(
                    documentoId,
                    documento.competencia(),
                    Situacao.IGUAL,
                    relatorio.linhas().size(),
                    "já gravado");

        var momento = OffsetDateTime.ofInstant(agora, ZoneOffset.UTC);
        banco.update("delete from verificacao_documento where documento_id=?", documentoId);
        banco.batchUpdate(
                """
                insert into verificacao_documento(documento_id,regra,gravidade,aprovada,detalhe,verificado_em)
                values (?,?,?,?,?,?)
                """,
                gravaveis.stream()
                        .map(v -> new Object[] {
                            documentoId, v.regra(), v.gravidade().name(), v.aprovada(), v.detalhe(), momento
                        })
                        .toList());
        banco.update("delete from linha_relatorio where documento_id=?", documentoId);
        banco.update("delete from relatorio_gerencial where documento_id=?", documentoId);
        if (recusado) {
            var motivo = gravaveis.stream()
                    .filter(Verificacao::bloqueia)
                    .map(v -> v.regra() + " (" + v.detalhe() + ")")
                    .toList();
            return new Processamento(
                    documentoId, documento.competencia(), Situacao.RECUSADO, 0, String.join("; ", motivo));
        }
        var total = relatorio.origemTotal();
        banco.update(
                """
                insert into relatorio_gerencial(documento_id,cnpj_fundo,competencia,perfil,total_milhoes,total_pagina,
                    total_x0,total_y0,total_x1,total_y1,extracao_sha256,importado_em)
                values (?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                documentoId,
                documento.cnpjFundo(),
                documento.competencia().atDay(1),
                relatorio.perfil(),
                relatorio.totalMilhoes(),
                total.pagina(),
                total.x0(),
                total.y0(),
                total.x1(),
                total.y1(),
                sha,
                momento);
        banco.batchUpdate(
                """
                insert into linha_relatorio(documento_id,ordem,devedor,setor,regiao,garantia,tipo,tipo_informado,
                    indexador,taxa,valor_milhoes,percentual_pl,pagina,x0,y0,x1,y1)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                relatorio.linhas().stream()
                        .map(l -> new Object[] {
                            documentoId,
                            l.ordem(),
                            l.devedor().orElse(null),
                            l.setor(),
                            l.regiao(),
                            l.garantia(),
                            l.tipo().orElse(null),
                            l.tipoInformado(),
                            l.indexador(),
                            l.taxa(),
                            l.valorMilhoes(),
                            l.percentualPl(),
                            l.origem().pagina(),
                            l.origem().x0(),
                            l.origem().y0(),
                            l.origem().x1(),
                            l.origem().y1()
                        })
                        .toList());
        var informativas = gravaveis.stream()
                .filter(v -> !v.aprovada())
                .map(Verificacao::regra)
                .toList();
        return new Processamento(
                documentoId,
                documento.competencia(),
                anterior.isEmpty() ? Situacao.NOVO : Situacao.ATUALIZADO,
                relatorio.linhas().size(),
                "total R$ " + relatorio.totalMilhoes() + " mi"
                        + (informativas.isEmpty() ? "" : ", divergências informativas " + informativas));
    }

    /**
     * A tabela como foi gravada, para a conciliação. Vazio se o relatório não foi aceito. As linhas incompletas não
     * são gravadas: um relatório com linha incompleta é recusado.
     */
    @Transactional(readOnly = true)
    public Optional<RelatorioGerencial> lido(long documentoId) {
        var cabecalho = banco.query(
                "select * from relatorio_gerencial where documento_id=?",
                (rs, i) -> new Object[] {
                    rs.getString("perfil"),
                    rs.getBigDecimal("total_milhoes"),
                    new Retangulo(
                            rs.getInt("total_pagina"),
                            rs.getFloat("total_x0"),
                            rs.getFloat("total_y0"),
                            rs.getFloat("total_x1"),
                            rs.getFloat("total_y1"))
                },
                documentoId);
        if (cabecalho.isEmpty()) return Optional.empty();
        var linhas = banco.query(
                "select * from linha_relatorio where documento_id=? order by ordem",
                (rs, i) -> new RelatorioGerencial.Linha(
                        rs.getInt("ordem"),
                        Optional.ofNullable(rs.getString("devedor")),
                        rs.getString("setor"),
                        rs.getString("regiao"),
                        rs.getString("garantia"),
                        Optional.ofNullable(rs.getString("tipo")),
                        rs.getString("tipo_informado"),
                        rs.getString("indexador"),
                        rs.getBigDecimal("taxa"),
                        rs.getBigDecimal("valor_milhoes"),
                        rs.getBigDecimal("percentual_pl"),
                        new Retangulo(
                                rs.getInt("pagina"),
                                rs.getFloat("x0"),
                                rs.getFloat("y0"),
                                rs.getFloat("x1"),
                                rs.getFloat("y1"))),
                documentoId);
        var c = cabecalho.getFirst();
        return Optional.of(
                new RelatorioGerencial((String) c[0], linhas, (BigDecimal) c[1], (Retangulo) c[2], List.of()));
    }

    /**
     * O documento vigente de cada competência para um tipo: status AC, maior versão, entrega mais recente. A vigente
     * recusada não é trocada por uma versão anterior: a competência fica sem dado, às claras.
     */
    SortedMap<YearMonth, Long> vigentes(String cnpj, TipoColetado tipo) {
        var vigentes = new TreeMap<YearMonth, Long>();
        banco.query(
                """
                select id, competencia from documento_fundosnet
                where cnpj_fundo=? and tipo=? and status='AC' and competencia is not null
                order by competencia, versao desc, data_entrega desc, id desc
                """,
                rs -> {
                    vigentes.putIfAbsent(
                            YearMonth.from(rs.getObject("competencia", LocalDate.class)), rs.getLong("id"));
                },
                cnpj,
                tipo.rotulo());
        return vigentes;
    }

    /** PL da CDA vigente e aceita da mesma competência, para conferir o TOTAL do relatório. */
    private Optional<BigDecimal> plDaCda(String cnpj, YearMonth competencia) {
        var id = vigentes(cnpj, TipoColetado.CDA).get(competencia);
        if (id == null) return Optional.empty();
        return banco
                .queryForList("select patrimonio_liquido from carteira_cda where documento_id=?", BigDecimal.class, id)
                .stream()
                .findFirst();
    }

    private List<Verificacao> verificacoesGravadas(long documentoId) {
        return banco.query(
                "select regra,gravidade,aprovada,detalhe from verificacao_documento where documento_id=?",
                (rs, i) -> new Verificacao(
                        rs.getString(1),
                        Verificacao.Gravidade.valueOf(rs.getString(2)),
                        rs.getBoolean(3),
                        rs.getString(4)),
                documentoId);
    }

    /**
     * A conferência do %PL gera uma verificação por linha incoerente, todas com a mesma regra; no banco a regra é
     * chave do documento, então a segunda em diante ganha o número da ocorrência ("percentual-coerente #2").
     */
    static List<Verificacao> semRegraRepetida(List<Verificacao> verificacoes) {
        var vistas = new HashMap<String, Integer>();
        var unicas = new ArrayList<Verificacao>();
        for (var v : verificacoes) {
            int n = vistas.merge(v.regra(), 1, Integer::sum);
            unicas.add(n == 1 ? v : new Verificacao(v.regra() + " #" + n, v.gravidade(), v.aprovada(), v.detalhe()));
        }
        return unicas;
    }

    private static String sha256(RelatorioGerencial relatorio) {
        try {
            var hash = MessageDigest.getInstance("SHA-256")
                    .digest(relatorio.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
