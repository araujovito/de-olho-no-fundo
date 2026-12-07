package br.dev.deolho.fundo;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * A fonte de um número servido: o documento do Fundos.NET de onde saiu, com o link de visualização, a competência,
 * a versão, a entrega à CVM, a data em que foi coletado e o SHA-256 do arquivo guardado. O arquivo não é
 * redistribuído (docs/fontes.md): o link leva ao Fundos.NET.
 */
@Component
class DocumentosDeOrigem {
    private final JdbcTemplate banco;

    DocumentosDeOrigem(JdbcTemplate banco) {
        this.banco = banco;
    }

    /**
     * @param url        página de visualização no Fundos.NET
     * @param coletadoEm quando o arquivo foi baixado e guardado
     */
    record Fonte(
            String descricao,
            long documentoId,
            String url,
            YearMonth competencia,
            int versao,
            String status,
            OffsetDateTime entregueEm,
            OffsetDateTime coletadoEm,
            String arquivoSha256) {}

    /** Página e área de um documento: onde o leitor confere o número. Coordenadas em pontos, origem no topo. */
    record Trecho(long documentoId, String url, int pagina, float x0, float y0, float x1, float y1) {}

    Fonte fonte(long id) {
        return fontes(List.of(id)).get(id);
    }

    /** Fontes dos ids pedidos; um id que não está guardado fica de fora do mapa. */
    Map<Long, Fonte> fontes(Collection<Long> ids) {
        var fontes = new HashMap<Long, Fonte>();
        if (ids.isEmpty()) return fontes;
        var lista = new ArrayList<>(new TreeSet<>(ids));
        banco.query(
                """
                select id, tipo, competencia, versao, status, data_entrega, coletado_em, arquivo_sha256
                from documento_fundosnet where id = any (?)
                """,
                rs -> {
                    var competencia = rs.getObject("competencia", LocalDate.class);
                    long id = rs.getLong("id");
                    fontes.put(
                            id,
                            new Fonte(
                                    descricao(rs.getString("tipo")),
                                    id,
                                    CarteirasImportadas.VISUALIZAR + id,
                                    competencia == null ? null : YearMonth.from(competencia),
                                    rs.getInt("versao"),
                                    rs.getString("status"),
                                    rs.getObject("data_entrega", OffsetDateTime.class),
                                    rs.getObject("coletado_em", OffsetDateTime.class),
                                    rs.getString("arquivo_sha256")));
                },
                (Object) lista.toArray(Long[]::new));
        return fontes;
    }

    static Trecho trecho(long documentoId, int pagina, float x0, float y0, float x1, float y1) {
        return new Trecho(documentoId, CarteirasImportadas.VISUALIZAR + documentoId, pagina, x0, y0, x1, y1);
    }

    private static String descricao(String tipo) {
        return switch (tipo) {
            case "Relatório Gerencial" -> "Relatório Gerencial (PDF da gestora) entregue no Fundos.NET";
            case "Composição da Carteira (CDA)" -> "CDA (Composição da Carteira, XML) entregue no Fundos.NET";
            case "Demonstrações Financeiras" -> "Demonstrações Financeiras auditadas (PDF) entregues no Fundos.NET";
            default -> tipo + " entregue no Fundos.NET";
        };
    }
}
