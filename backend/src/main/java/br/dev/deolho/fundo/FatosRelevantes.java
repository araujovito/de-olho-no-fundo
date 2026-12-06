package br.dev.deolho.fundo;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava e serve os fatos relevantes e comunicados ao mercado (IPE) das companhias do universo: o que a CVM lista,
 * sem resumo. Mesmas regras das outras séries: o mesmo documento (link) com o mesmo conteúdo não é gravado de novo;
 * com conteúdo diferente, a importação falha sem sobrescrever.
 */
@Service
class FatosRelevantes {
    static final String CRITERIO =
            "Documentos do IPE da CVM nas categorias \"Fato Relevante\" e \"Comunicado ao Mercado\", "
                    + "das companhias do universo, do mais recente para o mais antigo pela data de entrega na CVM.";
    static final int LIMITE_PADRAO = 20;
    static final int LIMITE_MAXIMO = 100;

    private final JdbcTemplate banco;
    private final Companhias companhias;

    FatosRelevantes(JdbcTemplate banco, Companhias companhias) {
        this.banco = banco;
        this.companhias = companhias;
    }

    /** Um documento como a CVM o lista, com o arquivo e a linha de onde saiu. Campos vazios na CVM vêm nulos. */
    public record Documento(
            LocalDate dataEntrega,
            LocalDate dataReferencia,
            String categoria,
            String tipo,
            String especie,
            String assunto,
            String tipoApresentacao,
            int versao,
            String protocolo,
            String linkDocumento,
            Companhias.Origem origem) {}

    public record Fatos(Companhias.Companhia companhia, String criterio, int total, List<Documento> documentos) {}

    /** Devolve quantos documentos novos foram gravados. Só entram companhias que estão no universo. */
    @Transactional
    public int gravarIpe(CompanhiasCvm.LoteIpe lote) {
        var coleta = lote.coleta().atOffset(ZoneOffset.UTC);
        var universo = companhias.universo();
        int novos = 0;
        for (var d : lote.documentos()) {
            if (!universo.contains(d.cnpj())) continue;
            var conteudo = CsvCvm.sha256(d.conteudo().getBytes(StandardCharsets.UTF_8));
            var atual = banco.queryForList(
                    "select conteudo_sha256 from ipe_documento where link_documento=?", String.class, d.link());
            if (!atual.isEmpty()) {
                if (!atual.getFirst().equals(conteudo))
                    throw new IllegalStateException("Documento existente com dados diferentes: " + d.link());
                continue;
            }
            banco.update(
                    """
                insert into ipe_documento(link_documento,cnpj,codigo_cvm,denominacao_informada,data_referencia,
                    data_entrega,categoria,tipo,especie,assunto,tipo_apresentacao,protocolo_entrega,versao,
                    conteudo_sha256,fonte_url,arquivo_csv,numero_linha,arquivo_sha256,coletado_em)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    d.link(),
                    d.cnpj(),
                    d.codigoCvm(),
                    d.denominacao(),
                    d.dataReferencia(),
                    d.dataEntrega(),
                    d.categoria(),
                    d.tipo(),
                    d.especie(),
                    d.assunto(),
                    d.tipoApresentacao(),
                    d.protocolo(),
                    d.versao(),
                    conteudo,
                    lote.fonte().toString(),
                    d.arquivo(),
                    d.linha(),
                    lote.sha256(),
                    coleta);
            novos++;
        }
        return novos;
    }

    /** Os {@code limite} documentos mais recentes da companhia, pela data de entrega; o total vai junto. */
    public Optional<Fatos> recentes(String cnpjInformado, int limite) {
        if (limite < 1 || limite > LIMITE_MAXIMO)
            throw new IllegalArgumentException("limite entre 1 e " + LIMITE_MAXIMO);
        var companhia = companhias.companhia(cnpjInformado);
        if (companhia.isEmpty()) return Optional.empty();
        var cnpj = companhia.get().cnpj();
        var total = banco.queryForObject("select count(*) from ipe_documento where cnpj=?", Integer.class, cnpj);
        var documentos = banco.query(
                """
            select * from ipe_documento where cnpj=?
            order by data_entrega desc, protocolo_entrega desc, link_documento
            limit ?
            """,
                (rs, i) -> new Documento(
                        rs.getObject("data_entrega", LocalDate.class),
                        rs.getObject("data_referencia", LocalDate.class),
                        rs.getString("categoria"),
                        rs.getString("tipo"),
                        rs.getString("especie"),
                        rs.getString("assunto"),
                        rs.getString("tipo_apresentacao"),
                        rs.getInt("versao"),
                        rs.getString("protocolo_entrega"),
                        rs.getString("link_documento"),
                        new Companhias.Origem(
                                rs.getString("fonte_url"),
                                rs.getString("arquivo_csv"),
                                rs.getInt("numero_linha"),
                                rs.getString("arquivo_sha256"),
                                rs.getObject("coletado_em", OffsetDateTime.class))),
                cnpj,
                limite);
        return Optional.of(new Fatos(companhia.get(), CRITERIO, total, documentos));
    }
}
