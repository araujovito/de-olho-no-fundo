package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReparoPrecisaoFiiTest {
    private final InformeFiiCvm.AtivoFii ativo = new InformeFiiCvm.AtivoFii(
            1,
            "CRI",
            "Emissor fictício",
            null,
            null,
            "10",
            "1",
            null,
            null,
            null,
            new BigDecimal("783955.003802895"),
            new BigDecimal("0.00000000000027"),
            12);
    private final InformeFiiCvm.TrimestreFii trimestre = new InformeFiiCvm.TrimestreFii(
            LocalDate.of(2022, 9, 30), 1, LocalDate.of(2022, 10, 25), "FII fictício", List.of(ativo));
    private final InformeFiiCvm.LoteTrimestral lote = new InformeFiiCvm.LoteTrimestral(
            "97521225000125",
            List.of(trimestre),
            InformeFiiCvm.fonteTrimestral(2022),
            List.of("geral.csv", "ativo.csv"),
            "a".repeat(64),
            Instant.EPOCH);
    private final ReparoPrecisaoFii.Cabecalho cabecalho =
            cabecalho(lote.sha256(), GravadorInformeFii.conteudo(trimestre.ativos()), BigDecimal.ZERO);

    @Test
    void provaSomenteArredondamentoDaEscalaAntigaERepeticaoSemMudanca() {
        var plano = ReparoPrecisaoFii.provar(lote, trimestre, cabecalho, List.of(linha(12, "783955.00380290", "0")));
        assertThat(plano.ajustes()).singleElement().satisfies(a -> {
            assertThat(a.registroCsv()).isEqualTo(12);
            assertThat(a.quantidadeAnterior()).isEqualByComparingTo("783955.00380290");
            assertThat(a.quantidadeExata()).isEqualByComparingTo("783955.003802895");
            assertThat(a.valorExato()).isEqualByComparingTo("0.00000000000027");
        });
        assertThat(plano.totalExato()).isEqualByComparingTo("0.00000000000027");
        var corrigido = cabecalho(lote.sha256(), cabecalho.conteudoSha256(), trimestre.valorTotal());
        assertThat(ReparoPrecisaoFii.provar(lote, trimestre, corrigido, List.of(ReparoPrecisaoFii.Linha.de(ativo)))
                        .ajustes())
                .isEmpty();
    }

    @Test
    void rejeitaOutraFonteOutroHashOutraLinhaOuAlteracaoQueNaoArredondamento() {
        var l = List.of(linha(12, "783955.00380290", "0"));
        assertThatThrownBy(() -> ReparoPrecisaoFii.provar(
                        lote, trimestre, cabecalho("b".repeat(64), cabecalho.conteudoSha256(), BigDecimal.ZERO), l))
                .hasMessageContaining("original divergente");
        assertThatThrownBy(() -> ReparoPrecisaoFii.provar(
                        lote, trimestre, cabecalho(lote.sha256(), "b".repeat(64), BigDecimal.ZERO), l))
                .hasMessageContaining("original divergente");
        assertThatThrownBy(() -> ReparoPrecisaoFii.provar(
                        lote, trimestre, cabecalho, List.of(linha(13, "783955.00380290", "0"))))
                .hasMessageContaining("ordem");
        assertThatThrownBy(() -> ReparoPrecisaoFii.provar(
                        lote, trimestre, cabecalho, List.of(linha(12, "783955.00380289", "0"))))
                .hasMessageContaining("ordem");
        assertThatThrownBy(() -> ReparoPrecisaoFii.provar(
                        lote, trimestre, cabecalho(lote.sha256(), cabecalho.conteudoSha256(), BigDecimal.ONE), l))
                .hasMessageContaining("Total");
    }

    private ReparoPrecisaoFii.Cabecalho cabecalho(String zip, String conteudo, BigDecimal total) {
        return new ReparoPrecisaoFii.Cabecalho(
                zip, conteudo, lote.fonte().toString(), trimestre.entrega(), trimestre.nome(), 1, total);
    }

    private static ReparoPrecisaoFii.Linha linha(int registro, String quantidade, String valor) {
        return new ReparoPrecisaoFii.Linha(
                1,
                registro,
                "CRI",
                "Emissor fictício",
                null,
                null,
                "10",
                "1",
                null,
                null,
                null,
                new BigDecimal(quantidade),
                new BigDecimal(valor),
                null);
    }
}
