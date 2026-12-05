package br.dev.deolho.fundo;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.*;
import java.time.*;
import java.util.*;

import static br.dev.deolho.fundo.SerieFiiAmostra.*;
import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class InformeFiiCvmTest {
    private final InformeFiiCvm parser = new InformeFiiCvm();

    @Test void juntaGeralEComplementoSoDoRura11() throws Exception {
        var lote = parser.lerMensal(mensal(), 2025, Instant.EPOCH);
        assertThat(lote.fonte()).hasToString("https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/inf_mensal_fii_2025.zip");
        assertThat(lote.arquivos()).containsExactly(MENSAL_GERAL, MENSAL_COMPLEMENTO);
        assertThat(lote.sha256()).hasSize(64);
        assertThat(lote.meses()).extracting(InformeFiiCvm.MesFii::competencia)
                .containsExactly(LocalDate.of(2025, 4, 1), LocalDate.of(2025, 5, 1));
        assertThat(lote.meses().getFirst()).satisfies(abr -> {
            assertThat(abr.versao()).isEqualTo(1);
            assertThat(abr.entrega()).isEqualTo(LocalDate.of(2025, 5, 12));
            assertThat(abr.nome()).isEqualTo("ITAÚ ASSET RURAL FIAGRO - IMOBILIÁRIO");
            assertThat(abr.isin()).isEqualTo("BRRURAR01M16");
            assertThat(abr.pl()).isEqualByComparingTo("1635392258.51");
            // a cota do FII vem com 13 casas e é guardada como veio
            assertThat(abr.vpc()).isEqualTo("10.2148486820781");
            assertThat(abr.cotistas()).isEqualTo(86703);
            assertThat(abr.cotas()).isEqualTo(160099509L);
            assertThat(abr.valorAtivo()).isEqualByComparingTo("1651959540.67");
            assertThat(abr.dataInformacaoCotistas()).isEqualTo(LocalDate.of(2025, 4, 30));
        });
    }

    @Test void mesSemAsDuasMetadesRecusaOArquivo() throws Exception {
        var semComplementoDeMaio = zip(Map.of(MENSAL_GERAL, recorte(MENSAL_GERAL),
                MENSAL_COMPLEMENTO, semLinha(MENSAL_COMPLEMENTO, "42.479.593/0001-60;2025-05-01")));
        assertThatThrownBy(() -> parser.lerMensal(semComplementoDeMaio, 2025, Instant.EPOCH))
                .hasMessageContaining("sem linha no complemento");
        var semGeralDeMaio = zip(Map.of(MENSAL_GERAL, semLinha(MENSAL_GERAL, "42.479.593/0001-60;2025-05-01"),
                MENSAL_COMPLEMENTO, recorte(MENSAL_COMPLEMENTO)));
        assertThatThrownBy(() -> parser.lerMensal(semGeralDeMaio, 2025, Instant.EPOCH))
                .hasMessageContaining("sem linha no geral");
        assertThatThrownBy(() -> parser.lerMensal(zip(MENSAL_GERAL), 2025, Instant.EPOCH))
                .hasMessageContaining("não localizado");
    }

    @Test void arquivoDeOutroAnoOuSemORura11ERecusado() throws Exception {
        assertThatThrownBy(() -> parser.lerMensal(mensal(), 2024, Instant.EPOCH)).isInstanceOf(IOException.class);
        var semRura = zip(Map.of(MENSAL_GERAL, semLinha(MENSAL_GERAL, "42.479.593"),
                MENSAL_COMPLEMENTO, semLinha(MENSAL_COMPLEMENTO, "42.479.593")));
        assertThatThrownBy(() -> parser.lerMensal(semRura, 2025, Instant.EPOCH)).hasMessageContaining("não consta");
    }

    @Test void leCarteiraNaOrdemDoArquivo() throws Exception {
        var lote = parser.lerTrimestral(trimestral(), 2025, Instant.EPOCH);
        assertThat(lote.fonte()).hasToString(
                "https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2025.zip");
        var tri = lote.trimestres().getFirst();
        assertThat(lote.trimestres()).hasSize(1);
        assertThat(tri.dataReferencia()).isEqualTo(LocalDate.of(2025, 3, 31));
        assertThat(tri.entrega()).isEqualTo(LocalDate.of(2025, 5, 12));
        assertThat(tri.ativos()).extracting(InformeFiiCvm.AtivoFii::ordem).containsExactly(1, 2, 3, 4, 5);
        assertThat(tri.ativos().getFirst()).satisfies(a -> {
            assertThat(a.tipo()).isEqualTo("CRI/CRA");
            assertThat(a.emissor()).isEqualTo("CERES SECURITIZ");
            assertThat(a.cnpjEmissorInformado()).isEqualTo("41.534.746/0001-62");
            assertThat(a.cnpjEmissor()).isEqualTo("41534746000162");
            assertThat(a.emissao()).isEqualTo("34");
            assertThat(a.serie()).isEqualTo("1");
            assertThat(a.vencimento()).isNull();
            assertThat(a.quantidade()).isEqualByComparingTo("16800");
            assertThat(a.valor()).isEqualByComparingTo("17796206.36");
        });
        assertThat(tri.ativos().getLast()).satisfies(a -> {
            assertThat(a.tipo()).isEqualTo("FIDC");
            assertThat(a.cnpjEmissorInformado()).isEqualTo("43616501000100");
            assertThat(a.cnpjEmissor()).isEqualTo("43616501000100");
        });
        assertThat(tri.valorTotal()).isEqualByComparingTo("100203396.98");
    }

    @Test void trimestreEntregueSemAtivoFicaComZeroPosicoesNaoSome() throws Exception {
        var semAtivos = zip(Map.of(TRIMESTRAL_GERAL, recorte(TRIMESTRAL_GERAL),
                TRIMESTRAL_ATIVO, semLinha(TRIMESTRAL_ATIVO, "42.479.593")));
        assertThat(parser.lerTrimestral(semAtivos, 2025, Instant.EPOCH).trimestres())
                .singleElement().satisfies(t -> assertThat(t.ativos()).isEmpty());
        var semGeral = zip(Map.of(TRIMESTRAL_GERAL, semLinha(TRIMESTRAL_GERAL, "42.479.593"),
                TRIMESTRAL_ATIVO, recorte(TRIMESTRAL_ATIVO)));
        assertThatThrownBy(() -> parser.lerTrimestral(semGeral, 2025, Instant.EPOCH))
                .hasMessageContaining("sem informe geral");
    }

    @Test void recompoeZeroAEsquerdaSoComVerificadorConferido() {
        assertThat(InformeFiiCvm.cnpjCompleto("8769451000108")).isEqualTo("08769451000108");
        assertThat(InformeFiiCvm.cnpjCompleto("360305000104")).isEqualTo("00360305000104");
        assertThat(InformeFiiCvm.cnpjCompleto("42.479.593/0001-60")).isEqualTo("42479593000160");
        assertThat(InformeFiiCvm.cnpjCompleto("8769451000109")).isNull();
        assertThat(InformeFiiCvm.cnpjCompleto("00000000000000")).isNull();
        assertThat(InformeFiiCvm.cnpjCompleto("SEM CNPJ")).isNull();
        assertThat(InformeFiiCvm.cnpjCompleto(null)).isNull();
    }

    /**
     * Opcional: com os ZIPs anuais oficiais numa pasta ({@code FUNDO_FIXTURE_CVM_FII_DIR}, nomes como na CVM),
     * confere a série inteira do período FII contra os números levantados em 05/12/2026.
     */
    @Test void confereArquivosOficiaisSeDisponiveis() throws Exception {
        var dir = System.getenv("FUNDO_FIXTURE_CVM_FII_DIR");
        assumeTrue(dir != null && !dir.isBlank(), "ZIPs oficiais locais opcionais");
        var meses = new ArrayList<InformeFiiCvm.MesFii>();
        var trimestres = new ArrayList<InformeFiiCvm.TrimestreFii>();
        for (int ano = 2022; ano <= 2025; ano++) {
            meses.addAll(parser.lerMensal(Files.readAllBytes(Path.of(dir, "inf_mensal_fii_" + ano + ".zip")), ano,
                    Instant.EPOCH).meses());
            trimestres.addAll(parser.lerTrimestral(Files.readAllBytes(Path.of(dir, "inf_trimestral_fii_" + ano + ".zip")),
                    ano, Instant.EPOCH).trimestres());
        }
        assertThat(meses).hasSize(40);
        assertThat(meses.getFirst()).satisfies(fev22 -> {
            assertThat(fev22.competencia()).isEqualTo(LocalDate.of(2022, 2, 1));
            assertThat(fev22.pl()).isEqualByComparingTo("600311737.55");
            assertThat(fev22.cotistas()).isEqualTo(5097);
            assertThat(fev22.cotas()).isEqualTo(59999509L);
        });
        assertThat(meses.getLast()).satisfies(mai25 -> {
            assertThat(mai25.competencia()).isEqualTo(LocalDate.of(2025, 5, 1));
            assertThat(mai25.pl()).isEqualByComparingTo("1638806127.60");
            assertThat(mai25.cotistas()).isEqualTo(87443);
        });
        for (int i = 1; i < meses.size(); i++)
            assertThat(meses.get(i).competencia()).isEqualTo(meses.get(i - 1).competencia().plusMonths(1));
        assertThat(meses).allSatisfy(m -> assertThat(m.vpc().doubleValue())
                .isCloseTo(m.pl().doubleValue() / m.cotas(), within(0.0001)));

        assertThat(trimestres).extracting(t -> t.dataReferencia().toString() + "=" + t.ativos().size()).containsExactly(
                "2022-03-31=0", "2022-06-30=17", "2022-09-30=34", "2022-12-31=49", "2023-03-31=53", "2023-06-30=60",
                "2023-09-29=68", "2023-12-29=94", "2024-03-28=96", "2024-06-28=96", "2024-09-30=80", "2024-12-31=83",
                "2025-03-31=84");
        assertThat(trimestres.getLast().valorTotal()).isEqualByComparingTo("1608628687.29");
        assertThat(trimestres).flatExtracting(InformeFiiCvm.TrimestreFii::ativos)
                .allSatisfy(a -> assertThat(a.cnpjEmissor()).isNotNull());
    }
}
