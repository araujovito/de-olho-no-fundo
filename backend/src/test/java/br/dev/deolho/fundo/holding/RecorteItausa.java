package br.dev.deolho.fundo.holding;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** Recortes reais de src/test/resources/itausa/i3-motor (ver o README de lá) e os recursos versionados do motor. */
final class RecorteItausa {
    static final String SHA_FALSO = "0".repeat(64);
    static final Charset LATIN1 = Charset.forName("windows-1252");

    private RecorteItausa() {}

    static byte[] bytes(String caminho) throws IOException {
        try (var in = RecorteItausa.class.getResourceAsStream(caminho)) {
            return Objects.requireNonNull(in, caminho).readAllBytes();
        }
    }

    static String csv(String nome) throws IOException {
        return new String(bytes("/itausa/i3-motor/" + nome), LATIN1);
    }

    static String recurso(String nome) throws IOException {
        return new String(bytes("/holding/itausa-2026-09-30/" + nome), StandardCharsets.UTF_8);
    }

    static byte[] pdf() throws IOException {
        return bytes("/itausa/i3-motor/itr-2026-09-30-doc162174-paginas.pdf");
    }

    static Importacao.Fontes fontes() throws IOException {
        return fontes(recurso("nota-12-2-movimentacao.csv"), recurso("causas-declaradas.csv"));
    }

    static Importacao.Fontes fontes(String movimentacao, String causas) throws IOException {
        return new Importacao.Fontes(
                "itr_cia_aberta_2026.zip",
                SHA_FALSO,
                csv("itr_cia_aberta_2026.csv"),
                csv("itr_cia_aberta_DRE_ind_2026.csv"),
                csv("itr_cia_aberta_DRE_con_2026.csv"),
                csv("itr_cia_aberta_DFC_MI_ind_2026.csv"),
                "fre_cia_aberta_2026.zip",
                SHA_FALSO,
                csv("fre_cia_aberta_2026.csv"),
                csv("fre_cia_aberta_participacao_sociedade_2026.csv"),
                "itr-2026-09-30-doc162174-paginas.pdf",
                SHA_FALSO,
                pdf(),
                movimentacao,
                recurso("nota-12-3-reconciliacao.csv"),
                recurso("soma-das-partes.csv"),
                causas);
    }
}
