package br.dev.deolho.fundo;

import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.demonstracao.DemonstracaoFinanceira;
import br.dev.deolho.fundo.carteira.demonstracao.ExtratorDemonstracaoFinanceira;
import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.ArquivosFundosNet;
import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import br.dev.deolho.fundo.fundosnet.Formato;
import br.dev.deolho.fundo.lookthrough.ArquivoLocalFundosNet;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A Demonstração Financeira anual como fonte de produção: guarda o PDF em {@code documento_fundosnet} (vindo do
 * diretório da coleta, sem ir à rede) e grava o que o {@link ExtratorDemonstracaoFinanceira} leu, com as verificações,
 * como o {@link RelatoriosGerenciaisImportados} faz com o Relatório Gerencial: numa transação, ou a DF entra inteira com
 * as verificações que a aprovaram, ou entram só as verificações que explicam a recusa.
 *
 * <p>Reimportar é seguro: o arquivo já guardado com o mesmo SHA-256 não muda, e a mesma leitura com as mesmas
 * verificações não grava nada. Leitura diferente (extrator corrigido) substitui as linhas do documento.
 */
@Service
class DemonstracoesFinanceirasImportadas {
    /** O {@code tipoDocumento} do Fundos.NET. */
    static final String TIPO = "Demonstrações Financeiras";

    static final String BAIXAR = "https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=";

    private final JdbcTemplate banco;
    private final ArquivosFundosNet arquivos;
    private final ExtratorDemonstracaoFinanceira extrator = new ExtratorDemonstracaoFinanceira();
    private final ObjectMapper json = new ObjectMapper();

    DemonstracoesFinanceirasImportadas(JdbcTemplate banco, ArquivosFundosNet arquivos) {
        this.banco = banco;
        this.arquivos = arquivos;
    }

    enum Situacao {
        NOVO,
        IGUAL,
        ATUALIZADO,
        RECUSADO
    }

    record Processamento(
            long documentoId, LocalDate dataBase, Situacao situacao, int titulos, int provisoes, String detalhe) {}

    record Guarda(long documentoId, String dataReferencia, ArquivosFundosNet.Guarda situacao) {}

    /**
     * Guarda no banco cada DF do fundo que está no manifesto do diretório de coleta ({@code manifesto.tsv} e
     * {@code <cnpj>/<id>.pdf}, o mesmo diretório do look-through). Não vai ao Fundos.NET: um id fora do manifesto não é
     * baixado. O SHA-256 do arquivo tem de ser o do manifesto.
     */
    List<Guarda> guardarDoDiretorio(Path raiz, String cnpj) throws IOException, InterruptedException {
        var local = new ArquivoLocalFundosNet(raiz, new ArquivoLocalFundosNet.Fonte() {
            @Override
            public List<DocumentoListado> listar(String c) throws IOException {
                throw new IOException("listagem de " + c + " não guardada no diretório");
            }

            @Override
            public ArquivoBaixado baixar(long id) throws IOException {
                throw new IOException("a importação da DF não baixa documentos (id " + id + ")");
            }
        });
        Map<Long, String> categorias = new HashMap<>();
        try {
            local.documentos(cnpj).forEach(d -> categorias.put(d.id(), d.categoria()));
        } catch (IOException e) {
            // sem listagem guardada: a categoria fica como "não informada"
        }
        var guardas = new ArrayList<Guarda>();
        for (var r : local.registros()) {
            if (!r.cnpj().equals(cnpj) || !TIPO.equals(r.tipo())) continue;
            var conteudo = Files.readAllBytes(local.caminho(r));
            var sha = sha256(conteudo);
            if (!sha.equals(r.sha256()))
                throw new IllegalStateException("DF " + r.id() + ": SHA-256 " + sha + " diferente do manifesto "
                        + r.sha256() + "; confira " + r.arquivo());
            var listado = new DocumentoListado(
                    r.id(),
                    categorias.getOrDefault(r.id(), "Não informada na coleta"),
                    r.tipo(),
                    r.dataReferencia(),
                    r.competencia(),
                    r.dataEntrega(),
                    r.versao(),
                    r.status(),
                    null);
            var arquivo = new ArquivoBaixado(
                    r.id(), URI.create(BAIXAR + r.id()), conteudo, Formato.PDF, sha, Instant.parse(r.coletadoEm()));
            guardas.add(new Guarda(r.id(), r.dataReferencia(), arquivos.guardar(cnpj, listado, arquivo)));
        }
        return guardas;
    }

    /** Ids das DFs guardadas do fundo, do mais antigo ao mais novo. */
    List<Long> guardadas(String cnpj) {
        return banco.queryForList(
                "select id from documento_fundosnet where cnpj_fundo=? and tipo=? order by id", Long.class, cnpj, TIPO);
    }

    @Transactional
    public Processamento processar(long documentoId, Instant agora) {
        banco.queryForObject("select id from documento_fundosnet where id=? for update", Long.class, documentoId);
        var documento = arquivos.carregar(documentoId);
        if (!TIPO.equals(documento.tipo()))
            throw new IllegalArgumentException("documento " + documentoId + " não é Demonstração Financeira");
        var verificacoes = new ArrayList<Verificacao>();
        DemonstracaoFinanceira df = null;
        try {
            df = extrator.extrair(documento.conteudo());
            verificacoes.addAll(df.verificacoes());
            verificacoes.add(Verificacao.bloqueante(
                    "cnpj-da-listagem",
                    documento.cnpjFundo().equals(df.cnpjFundo()),
                    "listagem " + documento.cnpjFundo() + ", impresso " + df.cnpjFundo()));
            if (documento.competencia() != null && df.dataBase() != null)
                verificacoes.add(Verificacao.bloqueante(
                        "data-base-da-listagem",
                        documento.competencia().equals(YearMonth.from(df.dataBase())),
                        "listagem " + documento.competencia() + ", impresso " + df.dataBase()));
        } catch (IllegalArgumentException | IllegalStateException e) {
            verificacoes.add(Verificacao.bloqueante("leitura-df", false, e.getMessage()));
        }
        var gravaveis = semRegraRepetida(verificacoes);
        boolean recusado = df == null || gravaveis.stream().anyMatch(Verificacao::bloqueia);
        var sha = recusado ? null : sha256(conteudo(df));
        var anterior = banco.queryForList(
                "select extracao_sha256 from demonstracao_financeira where documento_id=?", String.class, documentoId);
        boolean mesmasVerificacoes = new HashSet<>(gravaveis).equals(new HashSet<>(verificacoesGravadas(documentoId)));
        if (!recusado && mesmasVerificacoes && List.of(sha).equals(anterior))
            return new Processamento(
                    documentoId,
                    df.dataBase(),
                    Situacao.IGUAL,
                    df.titulos().size(),
                    df.provisoes().size(),
                    "já gravada");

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
        apagar(documentoId);
        if (recusado) {
            var motivo = gravaveis.stream()
                    .filter(Verificacao::bloqueia)
                    .map(v -> v.regra() + " (" + v.detalhe() + ")")
                    .toList();
            return new Processamento(
                    documentoId, df == null ? null : df.dataBase(), Situacao.RECUSADO, 0, 0, String.join("; ", motivo));
        }
        gravar(documentoId, df, sha, momento);
        var informativas = gravaveis.stream()
                .filter(v -> !v.aprovada())
                .map(Verificacao::regra)
                .toList();
        return new Processamento(
                documentoId,
                df.dataBase(),
                anterior.isEmpty() ? Situacao.NOVO : Situacao.ATUALIZADO,
                df.titulos().size(),
                df.provisoes().size(),
                informativas.isEmpty()
                        ? "todas as verificações aprovadas"
                        : "divergências informativas " + informativas);
    }

    /**
     * Último recurso quando o banco recusa a gravação de uma DF que passou nas verificações (uma restrição que o
     * extrator ainda não confere). Só para violação de restrição: apaga as linhas da DF, então não serve para erro
     * transitório. A transação de {@link #processar} já foi desfeita; esta grava, numa transação nova, a
     * recusa com o erro do banco como verificação bloqueante, para que a DF apareça como recusada (e não suma) e a
     * importação siga com a próxima.
     */
    @Transactional
    public Processamento recusarPorFalhaNoBanco(long documentoId, Instant agora, DataAccessException erro) {
        var causa = erro.getMostSpecificCause().getMessage();
        var detalhe = "o banco recusou a gravação: "
                + (causa == null ? erro.getClass().getSimpleName() : causa);
        banco.update("delete from verificacao_documento where documento_id=?", documentoId);
        banco.update(
                """
                insert into verificacao_documento(documento_id,regra,gravidade,aprovada,detalhe,verificado_em)
                values (?,?,?,?,?,?)
                """,
                documentoId,
                "gravacao-no-banco",
                Verificacao.Gravidade.BLOQUEANTE.name(),
                false,
                detalhe,
                OffsetDateTime.ofInstant(agora, ZoneOffset.UTC));
        apagar(documentoId);
        return new Processamento(documentoId, null, Situacao.RECUSADO, 0, 0, "gravacao-no-banco (" + detalhe + ")");
    }

    private void apagar(long documentoId) {
        banco.update("delete from df_provisao_subitem where documento_id=?", documentoId);
        banco.update("delete from df_provisao where documento_id=?", documentoId);
        banco.update("delete from df_titulo_valor where documento_id=?", documentoId);
        banco.update("delete from df_titulo where documento_id=?", documentoId);
        banco.update("delete from demonstracao_financeira where documento_id=?", documentoId);
    }

    private void gravar(long documentoId, DemonstracaoFinanceira df, String sha, OffsetDateTime momento) {
        banco.update(
                """
                insert into demonstracao_financeira(documento_id,cnpj_fundo,data_base,exercicio_anterior,paginas,
                    extracao_sha256,importado_em)
                values (?,?,?,?,?,?,?)
                """,
                documentoId,
                df.cnpjFundo(),
                df.dataBase(),
                df.exercicioAnterior(),
                df.paginas(),
                sha,
                momento);
        banco.batchUpdate(
                """
                insert into df_titulo(documento_id,tipo,numero,secao,codigo,emissor,devedor,vencimento,
                    vencimento_impresso,pagina,x0,y0,x1,y1,garantia_estado,garantias,nota_pagina,nota_texto,emitido_em,
                    taxa_aquisicao)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?::jsonb,?,?,?,?)
                """,
                df.titulos().stream()
                        .map(t -> new Object[] {
                            documentoId,
                            t.tipo().name(),
                            t.numero(),
                            t.secao(),
                            t.codigo(),
                            t.emissor(),
                            t.devedor(),
                            t.vencimento(),
                            t.vencimentoImpresso(),
                            t.origem().pagina(),
                            t.origem().x0(),
                            t.origem().y0(),
                            t.origem().x1(),
                            t.origem().y1(),
                            t.garantia().name(),
                            emJson(t.nota() == null ? List.of() : t.nota().garantias()),
                            t.nota() == null ? null : t.nota().pagina(),
                            t.nota() == null ? null : t.nota().texto(),
                            t.nota() == null ? null : t.nota().emitidoEm(),
                            t.nota() == null ? null : t.nota().taxaAquisicao()
                        })
                        .toList());
        banco.batchUpdate(
                """
                insert into df_titulo_valor(documento_id,tipo,numero,exercicio,valor_mil,impresso)
                values (?,?,?,?,?,?)
                """,
                df.titulos().stream()
                        .flatMap(t -> t.valores().stream().map(v -> new Object[] {
                            documentoId, t.tipo().name(), t.numero(), v.exercicio(), v.valorMil(), v.impresso()
                        }))
                        .toList());
        banco.batchUpdate(
                """
                insert into df_provisao(documento_id,nota,item,pagina,total_mil,texto,codigos,percentual,
                    percentual_impresso)
                values (?,?,?,?,?,?,?::jsonb,?,?)
                """,
                df.provisoes().stream()
                        .map(p -> new Object[] {
                            documentoId,
                            p.nota(),
                            p.item(),
                            p.pagina(),
                            p.totalMil(),
                            p.texto(),
                            emJson(p.codigos()),
                            p.percentual(),
                            p.percentualImpresso()
                        })
                        .toList());
        var subitens = new ArrayList<Object[]>();
        for (var p : df.provisoes())
            for (int i = 0; i < p.subitens().size(); i++) {
                var s = p.subitens().get(i);
                subitens.add(new Object[] {
                    documentoId,
                    p.nota(),
                    p.item(),
                    i + 1,
                    s.rotulo(),
                    s.codigo(),
                    s.texto(),
                    s.percentual(),
                    s.percentualImpresso(),
                    s.pagina()
                });
            }
        banco.batchUpdate(
                """
                insert into df_provisao_subitem(documento_id,nota,item,ordem,rotulo,codigo,texto,percentual,
                    percentual_impresso,pagina)
                values (?,?,?,?,?,?,?,?,?,?)
                """,
                subitens);
    }

    private String emJson(List<String> lista) {
        try {
            return json.writeValueAsString(lista);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Tudo o que foi lido, numa ordem fixa: o SHA-256 decide se uma leitura nova mudou alguma coisa. */
    static String conteudo(DemonstracaoFinanceira df) {
        var sb = new StringBuilder();
        sb.append(df.cnpjFundo())
                .append('|')
                .append(df.dataBase())
                .append('|')
                .append(df.exercicioAnterior())
                .append('|')
                .append(df.paginas())
                .append('\n');
        for (var t : df.titulos()) sb.append(t).append('\n');
        for (var p : df.provisoes()) sb.append(p).append('\n');
        return sb.toString();
    }

    private List<Verificacao> verificacoesGravadas(long documentoId) {
        return banco.query(
                "select regra,gravidade,aprovada,detalhe from verificacao_documento where documento_id=?",
                (rs, i) -> new Verificacao(
                        rs.getString("regra"),
                        Verificacao.Gravidade.valueOf(rs.getString("gravidade")),
                        rs.getBoolean("aprovada"),
                        rs.getString("detalhe")),
                documentoId);
    }

    /** Uma regra por documento: a primeira ocorrência vale (a chave da tabela é documento e regra). */
    private static List<Verificacao> semRegraRepetida(List<Verificacao> verificacoes) {
        var vistas = new LinkedHashMap<String, Verificacao>();
        verificacoes.forEach(v -> vistas.putIfAbsent(v.regra(), v));
        return List.copyOf(vistas.values());
    }

    static String sha256(String texto) {
        return sha256(texto.getBytes(StandardCharsets.UTF_8));
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
