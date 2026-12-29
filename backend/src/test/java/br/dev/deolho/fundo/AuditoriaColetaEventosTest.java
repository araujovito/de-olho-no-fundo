package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import br.dev.deolho.fundo.AuditoriaColetaEventos.Coleta;
import br.dev.deolho.fundo.AuditoriaColetaEventos.Estado;
import br.dev.deolho.fundo.AuditoriaColetaEventos.Pedido;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AuditoriaColetaEventosTest {
    private static final String LOT = "CRA023006BT";
    private static final String CNPJ = "02.773.542/0001-22";
    private static final String SET = "2026-09";

    @Test
    void preservaLacunasSemConfundirBuscaComAusenciaDeEventos(@TempDir Path dir) throws Exception {
        pdf(dir.resolve("1.pdf"), "Notícia sem código de título");
        pdf(dir.resolve("2.pdf"), "");
        pdf(dir.resolve("3.pdf"), "Notícia sem código de título", "");
        pdf(dir.resolve("4.pdf"), "Aviso de " + LOT);
        Files.writeString(dir.resolve("5.pdf"), "não é PDF");
        pdf(dir.resolve("6.pdf"), "Aviso " + LOT);
        try (var out = Files.newByteChannel(
                dir.resolve("7.pdf"),
                java.nio.file.StandardOpenOption.CREATE,
                java.nio.file.StandardOpenOption.WRITE)) {
            out.position(16L * 1024 * 1024);
            out.write(java.nio.ByteBuffer.wrap(new byte[] {0}));
        }
        var lista = List.of(
                p(1),
                p(2),
                p(3),
                p(4),
                p(5),
                new Pedido(6, LOT, SET, "0".repeat(64), Coleta.BAIXADO),
                p(7),
                new Pedido(8, LOT, SET, null, Coleta.FALHA_ACESSO),
                new Pedido(9, LOT, SET, null, Coleta.LIMITE_DOWNLOAD),
                p(10));
        var r = AuditoriaColetaEventos.auditar(lista, dir, dir);
        assertThat(r.resultados())
                .extracting(AuditoriaColetaEventos.Resultado::estado)
                .containsExactly(
                        Estado.SEM_CITACAO_NO_TEXTO_EXAMINADO,
                        Estado.PDF_ILEGIVEL,
                        Estado.LEITURA_PARCIAL,
                        Estado.FONTE_IDENTIDADE_INDISPONIVEL,
                        Estado.PDF_ILEGIVEL,
                        Estado.HASH_DIVERGENTE,
                        Estado.LIMITE_ATINGIDO,
                        Estado.FONTE_INACESSIVEL,
                        Estado.LIMITE_ATINGIDO,
                        Estado.FONTE_INACESSIVEL);
        assertThat(r.documentosDistintos()).isEqualTo(10);
        assertThat(r.recortesSemPaginaVazia()).isEqualTo(2);
        assertThat(r.resultados().get(2).paginasSemTexto()).containsExactly(2);
        assertThat(r.aviso()).contains("Zero citações não demonstra ausência");
        assertThatThrownBy(() -> AuditoriaColetaEventos.auditar(List.of(p(1), p(1)), dir, dir))
                .hasMessageContaining("repetido");
        assertThatThrownBy(() -> AuditoriaColetaEventos.auditar(
                        List.of(p(1), new Pedido(1, "CRA020001P7", SET, null, Coleta.FALHA_ACESSO)), dir, dir))
                .hasMessageContaining("conflitantes");
    }

    @Test
    void fontesOficiaisEIdentidadeAmbiguaSemInferirPagamento(@TempDir Path dir) throws Exception {
        String documentos = System.getenv("FUNDO_FIXTURE_EVENTOS_OFICIAIS_DIR");
        String fontes = System.getenv("FUNDO_FIXTURE_CVM_CRA_DIR");
        assumeTrue(documentos != null && fontes != null, "PDFs e ZIPs oficiais opcionais");
        for (long id : new long[] {1414580, 1418843, 1419245, 1308646})
            Files.copy(Path.of(documentos, id + ".pdf"), dir.resolve(id + ".pdf"));
        pdf(dir.resolve("99.pdf"), LOT, CNPJ);
        pdf(dir.resolve("100.pdf"), "CRA023006BTX " + CNPJ);
        pdf(dir.resolve("101.pdf"), "24D3314338");
        var pedidos = List.of(
                new Pedido(
                        1414580,
                        LOT,
                        SET,
                        "d857b6da5873b07c43a90f7e88e16fb00af1dc2a687959b21412e0b60c3b7770",
                        Coleta.BAIXADO),
                new Pedido(
                        1418843,
                        LOT,
                        SET,
                        "cc6d3ad77156e4996a319e963940782054eb0ab523c086bea88bc350fc77ba1f",
                        Coleta.BAIXADO),
                new Pedido(
                        1419245,
                        LOT,
                        SET,
                        "304d4760081029415b47f8ea1b4e476ca075a3eb19c93565fd42e918be84d8fa",
                        Coleta.BAIXADO),
                new Pedido(
                        1308646,
                        "CRA02300ID5",
                        SET,
                        "0ecc14f1b9724f0a58bd7fd5859a0635bdee1f1d5e9b4371cd2710900d84b73f",
                        Coleta.BAIXADO),
                p(99),
                p(100),
                new Pedido(101, "24D3314338", SET, null, Coleta.BAIXADO));
        var r = AuditoriaColetaEventos.auditar(pedidos, dir, Path.of(fontes));
        assertThat(r.resultados())
                .extracting(AuditoriaColetaEventos.Resultado::estado)
                .containsExactly(
                        Estado.CANDIDATO_REVISAO_MANUAL,
                        Estado.CANDIDATO_REVISAO_MANUAL,
                        Estado.PDF_ILEGIVEL,
                        Estado.PDF_ILEGIVEL,
                        Estado.IDENTIDADE_NAO_COMPROVADA,
                        Estado.SEM_CITACAO_NO_TEXTO_EXAMINADO,
                        Estado.IDENTIDADE_AMBIGUA);
        var lot = r.resultados().getFirst();
        assertThat(lot.paginasCodigoECnpj()).containsExactly(1);
        assertThat(lot.candidatosIdentidade()).hasSize(1);
        assertThat(lot.candidatosIdentidade().getFirst().certificado()).isEqualTo("BRRBRACRA348");
        assertThat(r.resultados().get(1).paginasCodigoECnpj()).containsExactly(1);
        assertThat(r.resultados().get(2).paginasSemTexto()).hasSize(6);
        assertThat(r.resultados().get(3).paginasSemTexto()).hasSize(6);
        assertThat(r.resultados().get(6).candidatosIdentidade()).hasSize(2);
    }

    private static Pedido p(long id) {
        return new Pedido(id, LOT, SET, null, Coleta.BAIXADO);
    }

    private static void pdf(Path path, String... paginas) throws IOException {
        try (var documento = new PDDocument()) {
            for (String texto : paginas) {
                var pagina = new PDPage();
                documento.addPage(pagina);
                if (texto.isBlank()) continue;
                try (var corrente = new PDPageContentStream(documento, pagina)) {
                    corrente.beginText();
                    corrente.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
                    corrente.newLineAtOffset(45, 700);
                    corrente.showText(texto);
                    corrente.endText();
                }
            }
            documento.save(path.toFile());
        }
    }
}
