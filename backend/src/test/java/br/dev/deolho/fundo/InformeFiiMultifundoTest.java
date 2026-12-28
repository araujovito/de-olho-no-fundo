package br.dev.deolho.fundo;

import static br.dev.deolho.fundo.SerieFiiAmostra.*;
import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class InformeFiiMultifundoTest {
    private static final String OUTRO_FUNDO = "00332266000131";
    private final InformeFiiCvm parser = new InformeFiiCvm();

    @Test
    void separaDoisFundosDoMesmoZipMensal() throws IOException {
        var zip = mensal();
        var rura = parser.lerMensal(zip, 2025, Instant.EPOCH);
        var outro = parser.lerMensalFundo(zip, 2025, Instant.EPOCH, "00.332.266/0001-31");
        assertThat(rura.cnpjClasse()).isEqualTo(InformeFiiCvm.CNPJ);
        assertThat(outro.cnpjClasse()).isEqualTo(OUTRO_FUNDO);
        assertThat(rura.meses()).hasSize(2);
        assertThat(outro.meses()).singleElement().satisfies(m -> {
            assertThat(m.competencia()).isEqualTo(LocalDate.of(2025, 1, 1));
            assertThat(m.isin()).isEqualTo("BRFVPQCTF015");
        });
        assertThat(outro.sha256()).isEqualTo(rura.sha256());
    }

    @Test
    void separaAtivosEConservaRegistroDoCsvCompleto() throws IOException {
        var zip = trimestral();
        var rura = parser.lerTrimestral(zip, 2025, Instant.EPOCH);
        var outro = parser.lerTrimestralFundo(zip, 2025, Instant.EPOCH, OUTRO_FUNDO);
        assertThat(outro.cnpjClasse()).isEqualTo(OUTRO_FUNDO);
        assertThat(rura.cnpjClasse()).isEqualTo(InformeFiiCvm.CNPJ);
        assertThat(outro.trimestres().getFirst().ativos()).singleElement().satisfies(a -> {
            assertThat(a.ordem()).isEqualTo(1);
            assertThat(a.registroCsv()).isEqualTo(2);
            assertThat(a.tipo()).isEqualTo("Outras Cotas de FI");
            assertThat(a.codigoTitulo()).isEmpty();
        });
        assertThat(rura.trimestres().getFirst().ativos()).hasSize(5);
        assertThat(rura.trimestres().getFirst().ativos().getFirst().registroCsv())
                .isEqualTo(3);
        assertThat(rura.trimestres().getFirst().ativos().getFirst().codigoTitulo())
                .isEmpty();
    }

    @Test
    void codigoDoEmissorNaoViraChaveQuandoAmbiguo() throws IOException {
        var t = Charset.forName("windows-1252");
        var original = new String(recorte(TRIMESTRAL_ATIVO), t);
        var alterado = original.replace("CERES SECURITIZ;", "CERES - 26A1234567;")
                .replace("VIRGO COMPANHIA DE SECURITIZAÇÃO;", "VIRGO - 26A1234567 26B1234567;");
        var zip = zip(Map.of(TRIMESTRAL_GERAL, recorte(TRIMESTRAL_GERAL), TRIMESTRAL_ATIVO, alterado.getBytes(t)));
        var ativos = parser.lerTrimestral(zip, 2025, Instant.EPOCH)
                .trimestres()
                .getFirst()
                .ativos();
        assertThat(ativos.getFirst().codigoTitulo()).contains("26A1234567");
        assertThat(ativos.get(3).emissor()).contains("26A1234567", "26B1234567");
        assertThat(ativos.get(3).codigoTitulo()).isEmpty();
    }

    @Test
    void versaoFaltandoDoOutroFundoNaoECompletadaComRura() throws IOException {
        var zip = zip(Map.of(
                MENSAL_GERAL, recorte(MENSAL_GERAL), MENSAL_COMPLEMENTO, semLinha(MENSAL_COMPLEMENTO, "00.332.266")));
        assertThat(parser.lerMensal(zip, 2025, Instant.EPOCH).meses()).hasSize(2);
        assertThatThrownBy(() -> parser.lerMensalFundo(zip, 2025, Instant.EPOCH, OUTRO_FUNDO))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("sem linha no complemento");
    }

    @Test
    void classeInvalidaOuAusenteNaoReusaRura() throws IOException {
        var zip = mensal();
        assertThatThrownBy(() -> parser.lerMensalFundo(zip, 2025, Instant.EPOCH, "KNCR11"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> parser.lerMensalFundo(zip, 2025, Instant.EPOCH, "16.706.958/0001-32"))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("não consta");
    }

    @Test
    void gravadorHistoricoRecusaOutroFundoAntesDeTocarBanco() throws IOException {
        // Sem JdbcTemplate: prova que a identidade é verificada antes de qualquer consulta ou gravação.
        var gravador = new SerieLonga(null, null);
        var m = parser.lerMensalFundo(mensal(), 2025, Instant.EPOCH, OUTRO_FUNDO);
        var t = parser.lerTrimestralFundo(trimestral(), 2025, Instant.EPOCH, OUTRO_FUNDO);
        assertThatThrownBy(() -> gravador.gravarMensal(m))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("própria classe");
        assertThatThrownBy(() -> gravador.gravarTrimestral(t))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("própria classe");
    }

    @Test
    void conferePilotosNosZipsOficiaisSeDisponiveis() throws IOException {
        String dir = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(dir != null && !dir.isBlank(), "ZIPs oficiais de 2026 opcionais");
        byte[] m = Files.readAllBytes(Path.of(dir, "inf_mensal_fii_2026.zip"));
        byte[] t = Files.readAllBytes(Path.of(dir, "inf_trimestral_fii_2026.zip"));
        record Caso(String cnpj, String plNov, int cotistas, int lotesCriSet, int codigosSet) {}
        var casos = List.of(
                new Caso("16706958000132", "12685640162.14", 603529, 153, 153),
                new Caso("97521225000125", "5271703285.17", 1636540, 98, 0),
                new Caso("35864448000138", "2160113907.91", 274728, 149, 149));
        for (var c : casos) {
            var mensal = parser.lerMensalFundo(m, 2026, Instant.EPOCH, c.cnpj());
            assertThat(mensal.cnpjClasse()).isEqualTo(c.cnpj());
            var mes = mensal.meses().stream()
                    .filter(x -> x.competencia().equals(LocalDate.of(2026, 11, 1)))
                    .max(java.util.Comparator.comparingInt(InformeFiiCvm.MesFii::versao))
                    .orElseThrow();
            assertThat(mes.pl()).isEqualByComparingTo(c.plNov());
            assertThat(mes.cotistas()).isEqualTo(c.cotistas());
            var trimestre = parser.lerTrimestralFundo(t, 2026, Instant.EPOCH, c.cnpj());
            assertThat(trimestre.cnpjClasse()).isEqualTo(c.cnpj());
            var set = trimestre.trimestres().stream()
                    .filter(x -> x.dataReferencia().equals(LocalDate.of(2026, 9, 30)))
                    .max(java.util.Comparator.comparingInt(InformeFiiCvm.TrimestreFii::versao))
                    .orElseThrow();
            var cri = set.ativos().stream()
                    .filter(x -> x.tipo().equals("CRI/CRA"))
                    .toList();
            assertThat(cri).hasSize(c.lotesCriSet());
            assertThat(cri.stream().filter(x -> x.codigoTitulo().isPresent()).count())
                    .isEqualTo(c.codigosSet());
            assertThat(cri.stream()
                            .map(InformeFiiCvm.AtivoFii::registroCsv)
                            .distinct()
                            .count())
                    .isEqualTo(cri.size());
        }
    }
}
