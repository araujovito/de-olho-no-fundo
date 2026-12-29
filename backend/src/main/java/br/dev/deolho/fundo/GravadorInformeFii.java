package br.dev.deolho.fundo;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;

/** Chamado dentro da transação, após validar a classe e travar sua linha em fundo. */
final class GravadorInformeFii {
    private final JdbcTemplate banco;

    /** Evidência tipada: a versão trimestral existente conflita com a fonte recém-lida. */
    static final class ConflitoTrimestral extends IllegalStateException {
        private final LocalDate dataReferencia;
        private final int versao;

        ConflitoTrimestral(LocalDate dataReferencia, int versao) {
            super("Versão existente com valores diferentes: " + dataReferencia + " v" + versao);
            this.dataReferencia = dataReferencia;
            this.versao = versao;
        }

        LocalDate dataReferencia() {
            return dataReferencia;
        }

        int versao() {
            return versao;
        }
    }

    GravadorInformeFii(JdbcTemplate banco) {
        this.banco = banco;
    }

    int gravarMensal(InformeFiiCvm.LoteMensal lote) {
        var cnpj = lote.cnpjClasse();
        int inseridas = 0;
        for (var m : lote.meses()) {
            var atual = mensalExistente(cnpj, m);
            if (atual != null) {
                if (conflitoMensal(m, atual) != null)
                    throw new IllegalStateException(
                            "Versão existente com valores diferentes: " + m.competencia() + " v" + m.versao());
                continue;
            }
            inseridas += banco.update(
                    """
                insert into informe_mensal_fii(cnpj_classe,competencia,versao,data_entrega,nome_informado,
                    isin_informado,patrimonio_liquido,valor_patrimonial_cota,numero_cotistas,cotas_emitidas,
                    valor_ativo,data_informacao_cotistas,fonte_url,arquivos_csv,arquivo_sha256,coletado_em)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    cnpj,
                    m.competencia(),
                    m.versao(),
                    m.entrega(),
                    m.nome(),
                    m.isin(),
                    m.pl(),
                    m.vpc(),
                    m.cotistas(),
                    m.cotasDeclaradas(),
                    m.valorAtivo(),
                    m.dataInformacaoCotistas(),
                    lote.fonte().toString(),
                    String.join(" + ", lote.arquivos()),
                    lote.sha256(),
                    lote.coleta().atOffset(ZoneOffset.UTC));
        }
        return inseridas;
    }

    record ConflitoMensal(LocalDate competencia, int versao, String sha256ArquivoAnterior, String motivo) {}

    /** Compara todo o recorte lido, mesmo se a transação falhou por outra competência ou fonte. */
    List<ConflitoMensal> conflitosMensais(InformeFiiCvm.LoteMensal lote) {
        var conflitos = new ArrayList<ConflitoMensal>();
        for (var m : lote.meses()) {
            var atual = mensalExistente(lote.cnpjClasse(), m);
            if (atual == null) continue;
            var conflito = conflitoMensal(m, atual);
            if (conflito != null) conflitos.add(conflito);
        }
        return List.copyOf(conflitos);
    }

    private Map<String, Object> mensalExistente(String cnpj, InformeFiiCvm.MesFii m) {
        var atuais = banco.queryForList(
                """
                select data_entrega, isin_informado, patrimonio_liquido, valor_patrimonial_cota, numero_cotistas,
                       cotas_emitidas, valor_ativo, data_informacao_cotistas, arquivo_sha256
                from informe_mensal_fii where cnpj_classe=? and competencia=? and versao=?
                """,
                cnpj,
                m.competencia(),
                m.versao());
        return atuais.isEmpty() ? null : atuais.getFirst();
    }

    private static ConflitoMensal conflitoMensal(InformeFiiCvm.MesFii m, Map<String, Object> a) {
        var motivos = new ArrayList<String>();
        if (!m.entrega().equals(data(a.get("data_entrega")))) motivos.add("DATA_ENTREGA");
        if (!Objects.equals(m.isin(), a.get("isin_informado"))) motivos.add("ISIN");
        if (!igual(m.pl(), a.get("patrimonio_liquido"))) motivos.add("PATRIMONIO_LIQUIDO");
        if (!igual(m.vpc(), a.get("valor_patrimonial_cota"))) motivos.add("VALOR_PATRIMONIAL_COTA");
        if (m.cotistas() != ((Number) a.get("numero_cotistas")).intValue()) motivos.add("NUMERO_COTISTAS");
        if (!igual(m.cotasDeclaradas(), a.get("cotas_emitidas"))) motivos.add("COTAS_EMITIDAS");
        if (!igual(m.valorAtivo(), a.get("valor_ativo"))) motivos.add("VALOR_ATIVO");
        if (!Objects.equals(m.dataInformacaoCotistas(), data(a.get("data_informacao_cotistas"))))
            motivos.add("DATA_INFORMACAO_COTISTAS");
        return motivos.isEmpty()
                ? null
                : new ConflitoMensal(
                        m.competencia(), m.versao(), (String) a.get("arquivo_sha256"), String.join("+", motivos));
    }

    int gravarTrimestral(InformeFiiCvm.LoteTrimestral lote) {
        var cnpj = lote.cnpjClasse();
        int inseridos = 0;
        for (var t : lote.trimestres()) {
            var conteudo = conteudo(t.ativos());
            var atual = trimestreExistente(cnpj, t);
            if (atual != null) {
                if (conflito(cnpj, t, conteudo, atual) != null)
                    throw new ConflitoTrimestral(t.dataReferencia(), t.versao());
                continue;
            }
            banco.update(
                    """
                insert into informe_trimestral_fii(cnpj_classe,data_referencia,versao,data_entrega,nome_informado,
                    posicoes,valor_total,conteudo_sha256,fonte_url,arquivos_csv,arquivo_sha256,coletado_em)
                values (?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    cnpj,
                    t.dataReferencia(),
                    t.versao(),
                    t.entrega(),
                    t.nome(),
                    t.ativos().size(),
                    t.valorTotal(),
                    conteudo,
                    lote.fonte().toString(),
                    String.join(" + ", lote.arquivos()),
                    lote.sha256(),
                    lote.coleta().atOffset(ZoneOffset.UTC));
            banco.batchUpdate(
                    """
                insert into ativo_trimestral_fii(cnpj_classe,data_referencia,versao,ordem,tipo,emissor,
                    cnpj_emissor_informado,cnpj_emissor,emissao,serie,codigo_acao,nome_ativo,data_vencimento,
                    quantidade,valor,codigo_titulo,registro_csv)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    t.ativos().stream()
                            .map(x -> new Object[] {
                                cnpj,
                                t.dataReferencia(),
                                t.versao(),
                                x.ordem(),
                                x.tipo(),
                                x.emissor(),
                                x.cnpjEmissorInformado(),
                                x.cnpjEmissor(),
                                x.emissao(),
                                x.serie(),
                                x.codigoAcao(),
                                x.nomeAtivo(),
                                x.vencimento(),
                                x.quantidade(),
                                x.valor(),
                                x.codigoTitulo().orElse(null),
                                x.registroCsv()
                            })
                            .toList());
            inseridos++;
        }
        return inseridos;
    }

    record ConflitoObservado(
            LocalDate dataReferencia,
            int versao,
            String sha256ArquivoAnterior,
            String sha256ConteudoAnterior,
            String sha256ConteudoRecebido,
            String motivo) {}

    /** Apenas comparação, sem gravar posição ou versão; chamada sob trava da classe. */
    List<ConflitoObservado> conflitosTrimestrais(InformeFiiCvm.LoteTrimestral lote) {
        var conflitos = new ArrayList<ConflitoObservado>();
        for (var t : lote.trimestres()) {
            var atual = trimestreExistente(lote.cnpjClasse(), t);
            if (atual == null) continue;
            var divergencia = conflito(lote.cnpjClasse(), t, conteudo(t.ativos()), atual);
            if (divergencia != null) conflitos.add(divergencia);
        }
        return List.copyOf(conflitos);
    }

    private Map<String, Object> trimestreExistente(String cnpj, InformeFiiCvm.TrimestreFii t) {
        var atuais = banco.queryForList(
                """
                select data_entrega,nome_informado,conteudo_sha256,arquivo_sha256
                from informe_trimestral_fii where cnpj_classe=? and data_referencia=? and versao=?
                """,
                cnpj,
                t.dataReferencia(),
                t.versao());
        return atuais.isEmpty() ? null : atuais.getFirst();
    }

    private ConflitoObservado conflito(
            String cnpj, InformeFiiCvm.TrimestreFii t, String conteudo, Map<String, Object> anterior) {
        var motivos = new ArrayList<String>();
        if (!t.entrega().equals(data(anterior.get("data_entrega")))) motivos.add("DATA_ENTREGA");
        if (!Objects.equals(t.nome(), anterior.get("nome_informado"))) motivos.add("NOME_INFORMADO");
        if (!conteudo.equals(anterior.get("conteudo_sha256")) && !mesmasPosicoes(cnpj, t)) motivos.add("POSICOES");
        return motivos.isEmpty()
                ? null
                : new ConflitoObservado(
                        t.dataReferencia(),
                        t.versao(),
                        (String) anterior.get("arquivo_sha256"),
                        (String) anterior.get("conteudo_sha256"),
                        conteudo,
                        String.join("+", motivos));
    }

    /**
     * O ZIP anual pode trocar a ordem física das linhas sem alterar o informe.
     * A comparação considera multiplicidade e mantém a ordem, os hashes e a fonte gravados na primeira coleta.
     */
    private boolean mesmasPosicoes(String cnpj, InformeFiiCvm.TrimestreFii trimestre) {
        var gravadas = banco.query(
                """
                select tipo, emissor, cnpj_emissor_informado, emissao, serie, codigo_acao,
                       nome_ativo, data_vencimento, quantidade, valor
                from ativo_trimestral_fii where cnpj_classe=? and data_referencia=? and versao=?
                """,
                (r, linha) -> new Posicao(
                        r.getString("tipo"),
                        r.getString("emissor"),
                        r.getString("cnpj_emissor_informado"),
                        r.getString("emissao"),
                        r.getString("serie"),
                        r.getString("codigo_acao"),
                        r.getString("nome_ativo"),
                        r.getObject("data_vencimento", LocalDate.class),
                        plano(r.getBigDecimal("quantidade")),
                        plano(r.getBigDecimal("valor"))),
                cnpj,
                trimestre.dataReferencia(),
                trimestre.versao());
        var recebidas = trimestre.ativos().stream()
                .map(a -> new Posicao(
                        a.tipo(),
                        a.emissor(),
                        a.cnpjEmissorInformado(),
                        a.emissao(),
                        a.serie(),
                        a.codigoAcao(),
                        a.nomeAtivo(),
                        a.vencimento(),
                        plano(a.quantidade()),
                        plano(a.valor())));
        var contar = Collectors.groupingBy(java.util.function.Function.<Posicao>identity(), Collectors.counting());
        return gravadas.stream().collect(contar).equals(recebidas.collect(contar));
    }

    private record Posicao(
            String tipo,
            String emissor,
            String cnpjEmissor,
            String emissao,
            String serie,
            String codigoAcao,
            String nome,
            LocalDate vencimento,
            String quantidade,
            String valor) {}

    static String conteudo(List<InformeFiiCvm.AtivoFii> ativos) {
        var texto = ativos.stream()
                .map(a -> String.join(
                        "\u001f",
                        String.valueOf(a.ordem()),
                        a.tipo(),
                        Objects.toString(a.emissor(), ""),
                        Objects.toString(a.cnpjEmissorInformado(), ""),
                        Objects.toString(a.emissao(), ""),
                        Objects.toString(a.serie(), ""),
                        Objects.toString(a.codigoAcao(), ""),
                        Objects.toString(a.nomeAtivo(), ""),
                        Objects.toString(a.vencimento(), ""),
                        plano(a.quantidade()),
                        plano(a.valor())))
                .collect(Collectors.joining("\n"));
        return CsvCvm.sha256(texto.getBytes(StandardCharsets.UTF_8));
    }

    private static String plano(BigDecimal v) {
        return v == null ? "" : v.stripTrailingZeros().toPlainString();
    }

    private static boolean igual(BigDecimal novo, Object gravado) {
        if (novo == null || gravado == null) return novo == null && gravado == null;
        return novo.compareTo((BigDecimal) gravado) == 0;
    }

    private static LocalDate data(Object valor) {
        return valor == null ? null : valor instanceof java.sql.Date d ? d.toLocalDate() : (LocalDate) valor;
    }
}
