package br.dev.deolho.fundo.companhia.governanca;

import static br.dev.deolho.fundo.companhia.governanca.RecorteGovernanca.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ConferenciaRemuneracaoTest {
    private static final String ARQUIVO = Formulario.FRE.arquivo(LeitorFre.REMUNERACAO, 2026);
    private static final LocalDate ENTREGA_V2 = LocalDate.of(2026, 7, 3);

    @Test
    void itausaConfereNosQuatroExercicios() {
        var linhas = LeitorFre.remuneracoes(ARQUIVO, texto(ARQUIVO), Set.of(ITAUSA));
        var exercicios = ConferenciaRemuneracao.conferir(linhas, ENTREGA_V2);
        assertThat(exercicios).hasSize(4);
        assertThat(exercicios).extracting(e -> e.fim().getYear()).containsExactly(2023, 2024, 2025, 2026);
        assertThat(exercicios).allMatch(e -> e.estado() == ConferenciaRemuneracao.Estado.CONFERE);
        assertThat(exercicios).allMatch(e -> e.motivo() == null);
        assertThat(exercicios).allMatch(e -> e.orgaos().size() == 3);
        var e2023 = exercicios.getFirst();
        assertThat(e2023.inicio()).isEqualTo(LocalDate.of(2023, 1, 1));
        assertThat(e2023.totalDeclarado()).isEqualByComparingTo("46355136");
        assertThat(e2023.somaOrgaos()).isEqualByComparingTo("46355136");
        assertThat(e2023.previsao()).isFalse();
        // o exercício de 2026 termina depois da entrega: é a previsão da companhia
        assertThat(exercicios.getLast().previsao()).isTrue();
        assertThat(exercicios.getLast().totalDeclarado()).isEqualByComparingTo("59920000");
    }

    private static RemuneracaoOrgao orgao(String nome, String total, String totalCompanhia) {
        return new RemuneracaoOrgao(
                null,
                LocalDate.of(2025, 1, 1),
                LocalDate.of(2025, 12, 31),
                nome,
                null,
                null,
                total == null ? null : new BigDecimal(total),
                totalCompanhia == null ? null : new BigDecimal(totalCompanhia),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                "r.csv",
                2);
    }

    @Test
    void divergenciaEIncompletoSaoMostrados() {
        var diverge = ConferenciaRemuneracao.conferir(
                        List.of(orgao("A", "10", "25.00"), orgao("B", "10", "25")), ENTREGA_V2)
                .getFirst();
        assertThat(diverge.estado()).isEqualTo(ConferenciaRemuneracao.Estado.DIVERGE);
        assertThat(diverge.somaOrgaos()).isEqualByComparingTo("20");
        assertThat(diverge.totalDeclarado()).isEqualByComparingTo("25");
        assertThat(diverge.motivo()).isEqualTo("A soma dos órgãos difere do total declarado em 5.");
        assertThat(diverge.previsao()).isFalse();

        var totaisDiferentes = ConferenciaRemuneracao.conferir(
                        List.of(orgao("A", "10", "20"), orgao("B", "10", "21")), ENTREGA_V2)
                .getFirst();
        assertThat(totaisDiferentes.estado()).isEqualTo(ConferenciaRemuneracao.Estado.DIVERGE);
        assertThat(totaisDiferentes.totalDeclarado()).isNull();
        assertThat(totaisDiferentes.motivo()).contains("totais da companhia diferentes");

        var semOrgao = ConferenciaRemuneracao.conferir(
                        List.of(orgao("A", null, "20"), orgao("B", "10", "20")), ENTREGA_V2)
                .getFirst();
        assertThat(semOrgao.estado()).isEqualTo(ConferenciaRemuneracao.Estado.INCOMPLETO);
        assertThat(semOrgao.somaOrgaos()).isNull();
        assertThat(semOrgao.totalDeclarado()).isEqualByComparingTo("20");
        assertThat(semOrgao.motivo()).isEqualTo("Um órgão veio sem a remuneração total.");

        var semTotal = ConferenciaRemuneracao.conferir(
                        List.of(orgao("A", "10", null), orgao("B", "10", "20")), ENTREGA_V2)
                .getFirst();
        assertThat(semTotal.estado()).isEqualTo(ConferenciaRemuneracao.Estado.INCOMPLETO);
        assertThat(semTotal.somaOrgaos()).isEqualByComparingTo("20");
        assertThat(semTotal.totalDeclarado()).isNull();
        assertThat(semTotal.motivo()).isEqualTo("Um órgão veio sem o total da companhia.");

        var confere = ConferenciaRemuneracao.conferir(List.of(orgao("A", "20", "20")), LocalDate.of(2025, 12, 30))
                .getFirst();
        assertThat(confere.estado()).isEqualTo(ConferenciaRemuneracao.Estado.CONFERE);
        assertThat(confere.previsao()).isTrue();
        assertThat(ConferenciaRemuneracao.conferir(List.of(orgao("A", "20", "20")), LocalDate.of(2025, 12, 31))
                        .getFirst()
                        .previsao())
                .isFalse();
    }
}
