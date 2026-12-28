package br.dev.deolho.fundo;

import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.ArquivosFundosNet;
import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Guarda o PDF verificado do piloto sem interferir no coletor/relatórios históricos do RURA11. */
@Service
class RelatoriosFiiPapelGuardados {
    private final JdbcTemplate banco;
    private final ArquivosFundosNet arquivos;

    RelatoriosFiiPapelGuardados(JdbcTemplate banco, ArquivosFundosNet arquivos) {
        this.banco = banco;
        this.arquivos = arquivos;
    }

    private record Identidade(
            String cnpj,
            String categoria,
            String tipo,
            String referencia,
            LocalDate competencia,
            OffsetDateTime entrega,
            int versao,
            String formato,
            String status,
            String fonte) {}

    /** Só IC/CC expressamente informados na listagem atual podem alterar a situação de documento guardado. */
    @Transactional
    public void atualizarInativos(List<DocumentoListado> inativos) {
        for (var documento : inativos) {
            if (!List.of("IC", "CC").contains(documento.status()))
                throw new IllegalArgumentException("Situação inativa não confirmada pela listagem");
            var gravado = identidade(documento.id());
            if (gravado.isEmpty()) continue;
            conferirIdentidade(gravado.getFirst(), documento);
            banco.update(
                    "update documento_fundosnet set status=? where id=? and status<>?",
                    documento.status(),
                    documento.id(),
                    documento.status());
        }
    }

    @Transactional
    public ArquivosFundosNet.Guarda guardar(DocumentoListado documento, ArquivoBaixado arquivo) {
        if (!"AC".equals(documento.status())) throw new IllegalArgumentException("Relatório não ativo");
        var gravado = identidade(documento.id());
        if (!gravado.isEmpty()) conferirAtivo(gravado.getFirst(), documento);
        var guarda = arquivos.guardar(ColetarRelatoriosFiiPapel.CNPJ, documento, arquivo);
        // A identidade também é conferida depois do INSERT, protegendo uma colisão concorrente de ID/SHA.
        conferirAtivo(identidade(documento.id()).getFirst(), documento);
        if (guarda != ArquivosFundosNet.Guarda.DIVERGENTE) {
            var original = arquivos.carregar(documento.id());
            if (!arquivo.sha256().equals(original.sha256())
                    || !CsvCvm.sha256(original.conteudo()).equals(original.sha256()))
                throw new IllegalStateException("PDF guardado não corresponde ao SHA-256 confirmado");
        }
        // DIVERGENTE volta ao coletor; a divergência de arquivo é persistida e só então a execução falha.
        return guarda;
    }

    private List<Identidade> identidade(long id) {
        return banco.query(
                """
                select cnpj_fundo,categoria,tipo,data_referencia_texto,competencia,data_entrega,versao,formato,status,fonte_url
                from documento_fundosnet where id=? for update
                """,
                (rs, i) -> new Identidade(
                        rs.getString("cnpj_fundo"),
                        rs.getString("categoria"),
                        rs.getString("tipo"),
                        rs.getString("data_referencia_texto"),
                        rs.getObject("competencia", LocalDate.class),
                        rs.getObject("data_entrega", OffsetDateTime.class),
                        rs.getInt("versao"),
                        rs.getString("formato"),
                        rs.getString("status"),
                        rs.getString("fonte_url")),
                id);
    }

    private static void conferirAtivo(Identidade gravado, DocumentoListado documento) {
        conferirIdentidade(gravado, documento);
        // Nunca ressuscita uma versão já observada como inativa: pode ser listagem desatualizada/conflitante.
        if (!"AC".equals(gravado.status()))
            throw new IllegalStateException("Relatório " + documento.id() + " já observado como inativo");
    }

    private static void conferirIdentidade(Identidade gravado, DocumentoListado documento) {
        if (!ColetarRelatoriosFiiPapel.CNPJ.equals(gravado.cnpj())
                || !Objects.equals(gravado.categoria(), documento.categoria())
                || !Objects.equals(gravado.tipo(), documento.tipo())
                || !Objects.equals(gravado.referencia(), documento.dataReferenciaTexto())
                || !Objects.equals(
                        gravado.competencia(), documento.competencia().atDay(1))
                || !gravado.entrega().isEqual(documento.dataEntrega())
                || gravado.versao() != documento.versao()
                || !"PDF".equals(gravado.formato())
                || !Objects.equals(
                        gravado.fonte(),
                        "https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=" + documento.id()))
            throw new IllegalStateException(
                    "Metadados conflitantes no documento " + documento.id() + "; não sobrescrito");
    }
}
