package br.dev.deolho.fundo;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.*;
import java.time.*;
import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class InformeCvmTest {
    private final InformeCvm parser = new InformeCvm();
    private static final YearMonth OUT = YearMonth.of(2026, 10);

    @Test void preservaCampoComAspasEImportaSomenteClasse() throws Exception {
        var lote = parser.ler(InformeAmostra.zip(OUT, InformeAmostra.linha(OUT, 1, 42)), OUT, Instant.EPOCH);
        assertThat(lote.sha256()).hasSize(64);
        assertThat(lote.linhas()).singleElement().satisfies(linha -> {
            assertThat(linha.nome()).isEqualTo("Fundo; agrícola \"teste\"");
            assertThat(linha.isin()).isEqualTo("BRRURAR01M16");
            assertThat(linha.cotistas()).isEqualTo(42);
        });
    }

    @Test void rejeitaArquivoSemClasseOuCompetenciaDivergente() throws Exception {
        assertThatThrownBy(() -> parser.ler(new byte[]{1, 2}, OUT, Instant.EPOCH)).isInstanceOf(IOException.class);
        var outraCompetencia = InformeAmostra.zip(OUT, InformeAmostra.linha(OUT.minusMonths(1), 1, 42));
        assertThatThrownBy(() -> parser.ler(outraCompetencia, OUT, Instant.EPOCH)).isInstanceOf(IOException.class);
    }

    @Test void rejeitaDuasLinhasDivergentesDaMesmaVersao() throws Exception {
        var zip = InformeAmostra.zip(OUT, InformeAmostra.linha(OUT, 1, 42) + "\n" + InformeAmostra.linha(OUT, 1, 43));
        assertThatThrownBy(() -> parser.ler(zip, OUT, Instant.EPOCH)).hasMessageContaining("conflitante");
    }

    @Test void confereAmostraOficialSeDisponivel() throws Exception {
        var arquivo = System.getenv("FUNDO_FIXTURE_OUTUBRO_ZIP");
        assumeTrue(arquivo != null && !arquivo.isBlank(), "Amostra oficial local opcional");
        var lote = parser.ler(Files.readAllBytes(Path.of(arquivo)), OUT, Instant.EPOCH);
        assertThat(lote.linhas().getLast()).satisfies(linha -> {
            assertThat(linha.entrega()).isEqualTo(LocalDate.of(2026, 11, 12));
            assertThat(linha.pl()).isEqualByComparingTo("1637532924.20");
            assertThat(linha.vpc()).isEqualByComparingTo("10.23");
            assertThat(linha.cotistas()).isEqualTo(112101);
            assertThat(linha.cotas()).isEqualTo(160099509);
        });
    }
}
