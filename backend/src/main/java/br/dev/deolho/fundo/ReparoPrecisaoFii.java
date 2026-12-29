package br.dev.deolho.fundo;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reparo estrito e explícito de precisão; não é caminho normal da ingestão nem reparo de conflitos da fonte. */
@Service
class ReparoPrecisaoFii {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final JdbcTemplate banco;

    ReparoPrecisaoFii(JdbcTemplate banco) {
        this.banco = banco;
    }

    record Cabecalho(
            String arquivoSha256,
            String conteudoSha256,
            String fonte,
            LocalDate entrega,
            String nome,
            int posicoes,
            BigDecimal valorTotal) {}

    record Linha(
            int ordem,
            Integer registroCsv,
            String tipo,
            String emissor,
            String cnpjEmissorInformado,
            String cnpjEmissor,
            String emissao,
            String serie,
            String codigoAcao,
            String nomeAtivo,
            LocalDate vencimento,
            BigDecimal quantidade,
            BigDecimal valor,
            String codigoTitulo) {
        static Linha de(InformeFiiCvm.AtivoFii a) {
            return new Linha(
                    a.ordem(),
                    a.registroCsv(),
                    a.tipo(),
                    a.emissor(),
                    a.cnpjEmissorInformado(),
                    a.cnpjEmissor(),
                    a.emissao(),
                    a.serie(),
                    a.codigoAcao(),
                    a.nomeAtivo(),
                    a.vencimento(),
                    a.quantidade(),
                    a.valor(),
                    a.codigoTitulo().orElse(null));
        }

        private Linha semNumeros() {
            return new Linha(
                    ordem,
                    registroCsv,
                    tipo,
                    emissor,
                    cnpjEmissorInformado,
                    cnpjEmissor,
                    emissao,
                    serie,
                    codigoAcao,
                    nomeAtivo,
                    vencimento,
                    null,
                    null,
                    codigoTitulo);
        }
    }

    record Ajuste(
            int ordem,
            int registroCsv,
            BigDecimal quantidadeAnterior,
            BigDecimal quantidadeExata,
            BigDecimal valorAnterior,
            BigDecimal valorExato) {}

    record Plano(BigDecimal totalAnterior, BigDecimal totalExato, List<Ajuste> ajustes) {}

    /** Exige os mesmos bytes oficiais aceitos inicialmente; nunca aceita um ZIP posterior como substituto. */
    static Plano provar(
            InformeFiiCvm.LoteTrimestral lote,
            InformeFiiCvm.TrimestreFii original,
            Cabecalho cabecalho,
            List<Linha> linhas) {
        if (!lote.sha256().equals(cabecalho.arquivoSha256())
                || !GravadorInformeFii.conteudo(original.ativos()).equals(cabecalho.conteudoSha256())
                || !lote.fonte().toString().equals(cabecalho.fonte())
                || !original.entrega().equals(cabecalho.entrega())
                || !original.nome().equals(cabecalho.nome())
                || original.ativos().size() != cabecalho.posicoes()
                || linhas.size() != original.ativos().size())
            throw new IllegalArgumentException("ZIP, conteúdo ou cabeçalho original divergente");
        var ajustes = new ArrayList<Ajuste>();
        for (int i = 0; i < linhas.size(); i++) {
            var antes = linhas.get(i);
            var depois = Linha.de(original.ativos().get(i));
            if (!antes.semNumeros().equals(depois.semNumeros())
                    || antes.registroCsv() == null
                    || !igualOuArredondado(antes.quantidade(), depois.quantidade(), 8)
                    || !igualOuArredondado(antes.valor(), depois.valor(), 10))
                throw new IllegalArgumentException(
                        "Posição não comprova arredondamento antigo: ordem " + antes.ordem());
            if (!igual(antes.quantidade(), depois.quantidade()) || !igual(antes.valor(), depois.valor()))
                ajustes.add(new Ajuste(
                        antes.ordem(),
                        antes.registroCsv(),
                        antes.quantidade(),
                        depois.quantidade(),
                        antes.valor(),
                        depois.valor()));
        }
        var total = original.valorTotal();
        if (!igualOuArredondado(cabecalho.valorTotal(), total, 10)
                || ajustes.isEmpty() && !igual(cabecalho.valorTotal(), total))
            throw new IllegalArgumentException("Total não comprova arredondamento antigo");
        return new Plano(cabecalho.valorTotal(), total, List.copyOf(ajustes));
    }

    private static boolean igual(BigDecimal a, BigDecimal b) {
        return a == null || b == null ? a == b : a.compareTo(b) == 0;
    }

    private static boolean igualOuArredondado(BigDecimal gravado, BigDecimal original, int escala) {
        return igual(gravado, original)
                || original != null && igual(gravado, original.setScale(escala, RoundingMode.HALF_UP));
    }

    @Transactional
    public int reparar(String ticker, InformeFiiCvm.LoteTrimestral lote, LocalDate referencia, int versao) {
        String cnpj = InformesFiiPapel.CLASSES.get(ticker);
        if (cnpj == null || !cnpj.equals(lote.cnpjClasse()) || versao < 1)
            throw new IllegalArgumentException("Classe ou versão inválida");
        var original = lote.trimestres().stream()
                .filter(t -> t.dataReferencia().equals(referencia) && t.versao() == versao)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Versão não localizada no ZIP original"));
        banco.queryForObject("select cnpj from fundo where cnpj=? for update", String.class, cnpj);
        var cabecalho = banco.queryForObject(
                """
                select arquivo_sha256,conteudo_sha256,fonte_url,data_entrega,nome_informado,posicoes,valor_total
                from informe_trimestral_fii where cnpj_classe=? and data_referencia=? and versao=? for update
                """,
                (r, i) -> new Cabecalho(
                        r.getString("arquivo_sha256"),
                        r.getString("conteudo_sha256"),
                        r.getString("fonte_url"),
                        r.getObject("data_entrega", LocalDate.class),
                        r.getString("nome_informado"),
                        r.getInt("posicoes"),
                        r.getBigDecimal("valor_total")),
                cnpj,
                referencia,
                versao);
        var linhas = banco.query(
                """
                select ordem,registro_csv,tipo,emissor,cnpj_emissor_informado,cnpj_emissor,emissao,serie,
                       codigo_acao,nome_ativo,data_vencimento,quantidade,valor,codigo_titulo
                from ativo_trimestral_fii where cnpj_classe=? and data_referencia=? and versao=? order by ordem for update
                """,
                (r, i) -> new Linha(
                        r.getInt("ordem"),
                        r.getObject("registro_csv", Integer.class),
                        r.getString("tipo"),
                        r.getString("emissor"),
                        r.getString("cnpj_emissor_informado"),
                        r.getString("cnpj_emissor"),
                        r.getString("emissao"),
                        r.getString("serie"),
                        r.getString("codigo_acao"),
                        r.getString("nome_ativo"),
                        r.getObject("data_vencimento", LocalDate.class),
                        r.getBigDecimal("quantidade"),
                        r.getBigDecimal("valor"),
                        r.getString("codigo_titulo")),
                cnpj,
                referencia,
                versao);
        var plano = provar(lote, original, Objects.requireNonNull(cabecalho), linhas);
        if (plano.ajustes().isEmpty()) return 0;

        // Não alterar o significado de um snapshot de conciliação já existente.
        if (Boolean.TRUE.equals(banco.queryForObject(
                """
                select exists(select 1 from conciliacao_fii_papel_versao
                where cnpj_classe=? and data_referencia=? and versao_informe=?
                union all select 1 from conciliacao_pcip_snapshot
                where cnpj_classe=? and data_referencia=? and versao_informe=?
                union all select 1 from conciliacao_mxrf_snapshot
                where cnpj_classe=? and data_referencia=? and versao_informe=?)
                """,
                Boolean.class,
                cnpj,
                referencia,
                versao,
                cnpj,
                referencia,
                versao,
                cnpj,
                referencia,
                versao)))
            throw new IllegalStateException("Há conciliação desta versão; exige revisão independente antes do reparo");

        var ajustes = JSON.createArrayNode();
        for (var a : plano.ajustes()) {
            ajustes.add(JSON.valueToTree(a));
            if (banco.update(
                            """
                    update ativo_trimestral_fii set quantidade=?, valor=?
                    where cnpj_classe=? and data_referencia=? and versao=? and ordem=? and registro_csv=?
                    """,
                            a.quantidadeExata(),
                            a.valorExato(),
                            cnpj,
                            referencia,
                            versao,
                            a.ordem(),
                            a.registroCsv())
                    != 1) throw new IllegalStateException("Posição mudou durante o reparo");
        }
        if (banco.update(
                        """
                update informe_trimestral_fii set valor_total=? where cnpj_classe=? and data_referencia=? and versao=?
                """,
                        plano.totalExato(),
                        cnpj,
                        referencia,
                        versao)
                != 1) throw new IllegalStateException("Informe mudou durante o reparo");
        banco.update(
                """
                insert into reparo_precisao_fii(cnpj_classe,data_referencia,versao,arquivo_sha256,conteudo_sha256,
                    total_anterior,total_exato,ajustes) values (?,?,?,?,?,?,?,cast(? as jsonb))
                """,
                cnpj,
                referencia,
                versao,
                lote.sha256(),
                cabecalho.conteudoSha256(),
                plano.totalAnterior(),
                plano.totalExato(),
                ajustes.toString());
        return plano.ajustes().size();
    }
}
