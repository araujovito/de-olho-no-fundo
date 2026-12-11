package br.dev.deolho.fundo;

import br.dev.deolho.fundo.holding.Importacao;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Set;
import java.util.zip.ZipInputStream;
import org.springframework.stereotype.Component;

/**
 * Abre os arquivos que o motor da holding lê (ZIP anual do ITR, ZIP anual do FRE e o pacote do ITR baixado do RAD,
 * com o PDF dentro) e carrega os recursos versionados. As regras ficam no pacote {@code holding}; aqui só ZIP,
 * limites e decodificação, como em {@link CompanhiasCvm}.
 */
@Component
class HoldingsCvm {
    static final String RECURSOS = "/holding/itausa-2026-09-30/";
    /** O pacote do ITR da Itaúsa de 30/09/2026 tem 31 MB; o PDF dentro dele, 32 MB. */
    static final int LIMITE_PACOTE = 96 * 1024 * 1024;

    Importacao.Fontes fontes(byte[] zipItr, byte[] zipFre, byte[] pdfOuPacote, String nomePdf) throws IOException {
        int ano = Importacao.PERIODO.getYear();
        var itr = CsvCvm.entradas(
                zipItr,
                Set.of(
                        "itr_cia_aberta_" + ano + ".csv",
                        "itr_cia_aberta_DRE_ind_" + ano + ".csv",
                        "itr_cia_aberta_DRE_con_" + ano + ".csv",
                        "itr_cia_aberta_DFC_MI_ind_" + ano + ".csv"),
                (int) Math.min(Integer.MAX_VALUE - 8L, CompanhiasCvm.LIMITE_EXPANDIDO));
        var fre = CsvCvm.entradas(
                zipFre,
                Set.of("fre_cia_aberta_" + ano + ".csv", "fre_cia_aberta_participacao_sociedade_" + ano + ".csv"),
                (int) Math.min(Integer.MAX_VALUE - 8L, CompanhiasCvm.LIMITE_EXPANDIDO));
        var pdf = pdfOuPacote;
        var nome = nomePdf;
        if (pdfOuPacote.length > 2 && pdfOuPacote[0] == 'P' && pdfOuPacote[1] == 'K') {
            try (var zip = new ZipInputStream(new ByteArrayInputStream(pdfOuPacote))) {
                pdf = null;
                for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                    if (e.getName().toLowerCase().endsWith(".pdf")) {
                        if (pdf != null) throw new IOException("Pacote do ITR com mais de um PDF");
                        pdf = zip.readNBytes(LIMITE_PACOTE + 1);
                        if (pdf.length > LIMITE_PACOTE) throw new IOException("PDF acima do limite");
                        nome = e.getName();
                    }
                }
            }
            if (pdf == null) throw new IOException("Pacote do ITR sem PDF");
        }
        return new Importacao.Fontes(
                "itr_cia_aberta_" + ano + ".zip",
                CsvCvm.sha256(zipItr),
                texto(itr.get("itr_cia_aberta_" + ano + ".csv"), "índice do ITR"),
                texto(itr.get("itr_cia_aberta_DRE_ind_" + ano + ".csv"), "DRE individual"),
                texto(itr.get("itr_cia_aberta_DRE_con_" + ano + ".csv"), "DRE consolidada"),
                texto(itr.get("itr_cia_aberta_DFC_MI_ind_" + ano + ".csv"), "DFC individual"),
                "fre_cia_aberta_" + ano + ".zip",
                CsvCvm.sha256(zipFre),
                texto(fre.get("fre_cia_aberta_" + ano + ".csv"), "índice do FRE"),
                texto(fre.get("fre_cia_aberta_participacao_sociedade_" + ano + ".csv"), "participações do FRE"),
                nome,
                CsvCvm.sha256(pdf),
                pdf,
                recurso("nota-12-2-movimentacao.csv"),
                recurso("nota-12-3-reconciliacao.csv"),
                recurso("soma-das-partes.csv"),
                recurso("causas-declaradas.csv"));
    }

    private static String texto(byte[] csv, String nome) throws IOException {
        if (csv == null) throw new IOException("ZIP sem o CSV: " + nome);
        return CsvCvm.texto(csv);
    }

    static String recurso(String nome) throws IOException {
        try (var in = HoldingsCvm.class.getResourceAsStream(RECURSOS + nome)) {
            return new String(Objects.requireNonNull(in, nome).readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
