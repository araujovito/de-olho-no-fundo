package br.dev.deolho.fundo.holding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.holding.Conciliacao.Estado;
import br.dev.deolho.fundo.holding.Insumo.Tipo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** As regras do motor com insumos sintéticos: limites de tolerância, causa declarada e lado ausente. */
class MotorHoldingTest {
    static final LocalDate SET = LocalDate.of(2026, 9, 30);
    static final LocalDate JUL = LocalDate.of(2026, 7, 3);
    static final Origem O = new Origem("a.csv", 2, null, 1, "1", SET, null, "https://x", "teste");

    static Insumo n(Tipo tipo, String investida, LocalDate data, String valor, String unidade) {
        return new Insumo(tipo, investida, data, Valor.informado(new BigDecimal(valor), unidade, O), null);
    }

    static Insumo causa(Tipo tipo, String investida) {
        return new Insumo(tipo, investida, SET, Valor.naoSeAplica("texto", "trecho", O), "o documento diz por quê");
    }

    static Conciliacao unica(List<Conciliacao> todas, Conciliacao.Tipo tipo, String investida) {
        var achadas = todas.stream()
                .filter(c -> c.tipo() == tipo && java.util.Objects.equals(investida, c.investida()))
                .toList();
        assertThat(achadas).hasSize(1);
        return achadas.getFirst();
    }

    @Test
    void participacaoNoLimiteDaMeiaUnidade() {
        // 13,98 × 13,984: tolerância 0,005 (a fonte menos precisa tem duas casas)
        var dentro = MotorHolding.conciliar(List.of(
                n(Tipo.PARTICIPACAO_NOTA, "aegea", SET, "13.98", "%"),
                n(Tipo.PARTICIPACAO_RI, "aegea", SET, "13.984", "%")));
        assertThat(dentro.getFirst().estado()).isEqualTo(Estado.CONCILIADO);
        assertThat(dentro.getFirst().tolerancia().valor()).isEqualByComparingTo("0.005");
        var fora = MotorHolding.conciliar(List.of(
                n(Tipo.PARTICIPACAO_NOTA, "aegea", SET, "13.98", "%"),
                n(Tipo.PARTICIPACAO_RI, "aegea", SET, "14.0", "%")));
        assertThat(fora.getFirst().tolerancia().valor()).isEqualByComparingTo("0.05");
        assertThat(fora.getFirst().estado()).isEqualTo(Estado.CONCILIADO);
        var justo = MotorHolding.conciliar(List.of(
                n(Tipo.PARTICIPACAO_NOTA, "aegea", SET, "13.95", "%"),
                n(Tipo.PARTICIPACAO_RI, "aegea", SET, "14.0", "%")));
        assertThat(justo.getFirst().estado()).isEqualTo(Estado.CONCILIADO);
        var passou = MotorHolding.conciliar(List.of(
                n(Tipo.PARTICIPACAO_NOTA, "aegea", SET, "13.94", "%"),
                n(Tipo.PARTICIPACAO_RI, "aegea", SET, "14.0", "%")));
        assertThat(passou.getFirst().estado()).isEqualTo(Estado.DIVERGENTE_SEM_CAUSA);
        assertThat(passou.getFirst().causas()).isEmpty();
        assertThat(passou.getFirst().observacao()).isNull();
        assertThat(passou.getFirst().diferenca().valor()).isEqualByComparingTo("0.06");
        assertThat(passou.getFirst().comparacao()).isEqualTo("nota-x-ri-2026-09-30");
    }

    @Test
    void participacaoComCausaEDatasDiferentes() {
        var todas = MotorHolding.conciliar(List.of(
                n(Tipo.PARTICIPACAO_FRE, "aegea", JUL, "13.27", "%"),
                n(Tipo.PARTICIPACAO_NOTA, "aegea", SET, "13.98", "%"),
                causa(Tipo.CAUSA_PARTICIPACAO, "aegea")));
        var c = todas.getFirst();
        assertThat(c.comparacao()).isEqualTo("fre-x-nota");
        assertThat(c.estado()).isEqualTo(Estado.DIVERGENTE_COM_CAUSA_DECLARADA);
        assertThat(c.causas()).hasSize(1);
        assertThat(c.observacao()).contains("03/07/2026 e 30/09/2026");
        assertThat(c.etapas()).extracting(Conciliacao.Etapa::ordem).containsExactly(1, 2, 3);
        // o nome da fonte vai entre parênteses, sem artigo ("pelo nota explicativa" saía antes)
        assertThat(c.etapas())
                .extracting(Conciliacao.Etapa::descricao)
                .startsWith("Participação no capital total (FRE)", "Participação no capital total (nota explicativa)");
        // conciliada, a causa não é mostrada
        var igual = MotorHolding.conciliar(List.of(
                n(Tipo.PARTICIPACAO_FRE, "aegea", JUL, "13.98", "%"),
                n(Tipo.PARTICIPACAO_NOTA, "aegea", SET, "13.98", "%"),
                causa(Tipo.CAUSA_PARTICIPACAO, "aegea")));
        assertThat(igual.getFirst().estado()).isEqualTo(Estado.CONCILIADO);
        assertThat(igual.getFirst().causas()).isEmpty();
    }

    @Test
    void semNotaOFreEhComparadoComORi() {
        var todas = MotorHolding.conciliar(List.of(
                n(Tipo.PARTICIPACAO_FRE, "nts", JUL, "8.50", "%"),
                n(Tipo.PARTICIPACAO_RI, "nts", LocalDate.of(2026, 10, 30), "8.5", "%")));
        assertThat(todas).hasSize(1);
        assertThat(todas.getFirst().comparacao()).isEqualTo("fre-x-ri-2026-10-30");
        assertThat(todas.getFirst().estado()).isEqualTo(Estado.CONCILIADO);
        assertThat(MotorHolding.conciliar(List.of(n(Tipo.PARTICIPACAO_FRE, "nts", JUL, "8.50", "%"))))
                .isEmpty();
    }

    @Test
    void equivalenciaNoLimiteDaTolerancia() {
        // lucro 1.000 × 10,00% = 100; tolerância 0,5 + 1.000 × 0,00005 = 0,55
        var base = new ArrayList<>(List.of(
                n(Tipo.LUCRO_INVESTIDA, "motiva", SET, "1000", Valor.MILHOES),
                n(Tipo.PARTICIPACAO_NOTA_DIRETA, "motiva", SET, "10.00", "%")));
        base.add(n(Tipo.EQUIVALENCIA_NOTA, "motiva", SET, "100.55", Valor.MILHOES));
        var c = unica(MotorHolding.conciliar(base), Conciliacao.Tipo.EQUIVALENCIA, "motiva");
        assertThat(c.estado()).isEqualTo(Estado.CONCILIADO);
        assertThat(c.tolerancia().valor()).isEqualByComparingTo("0.55");
        assertThat(c.etapas()).hasSize(5);
        assertThat(c.etapas().get(3).valor().valor()).isEqualByComparingTo("100.00");
        assertThat(c.observacao()).contains("30/09/2026");
        base.set(2, n(Tipo.EQUIVALENCIA_NOTA, "motiva", SET, "100.56", Valor.MILHOES));
        assertThat(unica(MotorHolding.conciliar(base), Conciliacao.Tipo.EQUIVALENCIA, "motiva")
                        .estado())
                .isEqualTo(Estado.DIVERGENTE_SEM_CAUSA);
        base.add(causa(Tipo.CAUSA_EQUIVALENCIA, "motiva"));
        var comCausa = unica(MotorHolding.conciliar(base), Conciliacao.Tipo.EQUIVALENCIA, "motiva");
        assertThat(comCausa.estado()).isEqualTo(Estado.DIVERGENTE_COM_CAUSA_DECLARADA);
        assertThat(comCausa.diferenca().valor()).isEqualByComparingTo("0.56");
        base.set(2, n(Tipo.EQUIVALENCIA_NOTA, "motiva", SET, "99.45", Valor.MILHOES));
        assertThat(unica(MotorHolding.conciliar(base), Conciliacao.Tipo.EQUIVALENCIA, "motiva")
                        .estado())
                .isEqualTo(Estado.CONCILIADO);
    }

    @Test
    void prejuizoUsaOValorAbsolutoNaTolerancia() {
        var c = unica(
                MotorHolding.conciliar(List.of(
                        n(Tipo.LUCRO_INVESTIDA, "dexco", SET, "-1000", Valor.MILHOES),
                        n(Tipo.PARTICIPACAO_NOTA_DIRETA, "dexco", SET, "10.00", "%"),
                        n(Tipo.EQUIVALENCIA_NOTA, "dexco", SET, "-100.5", Valor.MILHOES))),
                Conciliacao.Tipo.EQUIVALENCIA,
                "dexco");
        assertThat(c.tolerancia().valor()).isEqualByComparingTo("0.55");
        assertThat(c.estado()).isEqualTo(Estado.CONCILIADO);
    }

    @Test
    void ladoAusenteNaoViraZero() {
        var semLucro = unica(
                MotorHolding.conciliar(List.of(
                        new Insumo(
                                Tipo.LUCRO_INVESTIDA,
                                "copa-energia",
                                SET,
                                Valor.naoLocalizado(Valor.MILHOES, "sem registro na CVM"),
                                null),
                        n(Tipo.PARTICIPACAO_NOTA_DIRETA, "copa-energia", SET, "48.93", "%"),
                        n(Tipo.EQUIVALENCIA_NOTA, "copa-energia", SET, "316", Valor.MILHOES))),
                Conciliacao.Tipo.EQUIVALENCIA,
                "copa-energia");
        assertThat(semLucro.estado()).isEqualTo(Estado.SEM_FONTE_PARA_COMPARAR);
        assertThat(semLucro.diferenca().valor()).isNull();
        assertThat(semLucro.diferenca().motivo()).isEqualTo("sem registro na CVM");
        assertThat(semLucro.etapas()).hasSize(3);
        var semPct = unica(
                MotorHolding.conciliar(List.of(
                        n(Tipo.LUCRO_INVESTIDA, "aguas-do-rio", SET, "10", Valor.MILHOES),
                        n(Tipo.EQUIVALENCIA_NOTA, "aguas-do-rio", SET, "0", Valor.MILHOES))),
                Conciliacao.Tipo.EQUIVALENCIA,
                "aguas-do-rio");
        assertThat(semPct.estado()).isEqualTo(Estado.SEM_FONTE_PARA_COMPARAR);
        assertThat(semPct.diferenca().motivo()).contains("percentual");
        var nada = unica(
                MotorHolding.conciliar(List.of(n(Tipo.EQUIVALENCIA_NOTA, "itautec", SET, "871", Valor.MILHOES))),
                Conciliacao.Tipo.EQUIVALENCIA,
                "itautec");
        assertThat(nada.etapas().get(1).valor().estado()).isEqualTo(Valor.Estado.NAO_LOCALIZADO);
    }

    @Test
    void metodoSemEquivalenciaNaoSeAplica() {
        var c = unica(
                MotorHolding.conciliar(List.of(causa(Tipo.METODO_SEM_EQUIVALENCIA, "nts"))),
                Conciliacao.Tipo.EQUIVALENCIA,
                "nts");
        assertThat(c.estado()).isEqualTo(Estado.NAO_SE_APLICA);
        assertThat(c.causas()).hasSize(1);
        assertThat(c.diferenca().valor()).isNull();
    }

    @Test
    void proventos() {
        var recebidos = MotorHolding.conciliar(List.of(
                n(Tipo.PROVENTO_RECEBIDO_CVM, null, SET, "5503", Valor.MILHOES),
                n(Tipo.PROVENTO_RECEBIDO_RI, null, SET, "5503.5", Valor.MILHOES)));
        assertThat(recebidos.getFirst().estado()).isEqualTo(Estado.CONCILIADO);
        assertThat(recebidos.getFirst().observacao()).contains("nunca se somam");
        var fora = MotorHolding.conciliar(List.of(
                n(Tipo.PROVENTO_RECEBIDO_CVM, null, SET, "5503", Valor.MILHOES),
                n(Tipo.PROVENTO_RECEBIDO_RI, null, SET, "5503.51", Valor.MILHOES)));
        assertThat(fora.getFirst().estado()).isEqualTo(Estado.DIVERGENTE_SEM_CAUSA);
        var comCausa = MotorHolding.conciliar(List.of(
                n(Tipo.PROVENTO_PAGO_CVM, null, SET, "-3330", Valor.MILHOES),
                n(Tipo.PROVENTO_PAGO_RI, null, SET, "-3340", Valor.MILHOES),
                causa(Tipo.CAUSA_PROVENTOS, null)));
        assertThat(comCausa.getFirst().tipo()).isEqualTo(Conciliacao.Tipo.PROVENTOS_PAGOS);
        assertThat(comCausa.getFirst().estado()).isEqualTo(Estado.DIVERGENTE_COM_CAUSA_DECLARADA);
        assertThat(comCausa.getFirst().diferenca().valor()).isEqualByComparingTo("-10");
        var umLado = MotorHolding.conciliar(List.of(n(Tipo.PROVENTO_RECEBIDO_RI, null, SET, "5564", Valor.MILHOES)));
        assertThat(umLado.getFirst().estado()).isEqualTo(Estado.SEM_FONTE_PARA_COMPARAR);
        assertThat(umLado.getFirst().etapas().getFirst().valor().estado()).isEqualTo(Valor.Estado.NAO_LOCALIZADO);
        assertThat(MotorHolding.conciliar(List.of())).isEmpty();
    }

    @Test
    void insumoRepetidoEhErro() {
        assertThatThrownBy(() -> MotorHolding.conciliar(List.of(
                        n(Tipo.PROVENTO_RECEBIDO_CVM, null, SET, "1", Valor.MILHOES),
                        n(Tipo.PROVENTO_RECEBIDO_CVM, null, SET, "2", Valor.MILHOES))))
                .hasMessageContaining("Mais de um insumo");
    }

    @Test
    void contratosDosTipos() {
        assertThatThrownBy(() -> new Insumo(Tipo.CAUSA_EQUIVALENCIA, "x", SET, Valor.naoSeAplica("t", "m", O), " "))
                .hasMessageContaining("trecho");
        assertThatThrownBy(() -> new Conciliacao(
                        Conciliacao.Tipo.EQUIVALENCIA,
                        "x",
                        "c",
                        Estado.DIVERGENTE_COM_CAUSA_DECLARADA,
                        List.of(),
                        null,
                        null,
                        List.of(),
                        null))
                .hasMessageContaining("trecho");
        assertThatThrownBy(() -> Valor.informado(BigDecimal.ONE, "u", null)).hasMessageContaining("origem");
        assertThatThrownBy(() -> Valor.naoLocalizado("u", " ")).hasMessageContaining("motivo");
        assertThatThrownBy(() -> new Valor(BigDecimal.ONE, "u", Valor.Estado.NAO_LOCALIZADO, "m", null))
                .hasMessageContaining("não tem número");
        assertThatThrownBy(() -> Valor.calculado(BigDecimal.ONE, "u", null)).hasMessageContaining("fórmula");
        assertThatThrownBy(() -> new Origem(null, null, null, null, null, null, "abc", null, "r"))
                .hasMessageContaining("SHA-256");
        assertThat(Valor.Estado.deCodigo("nao-se-aplica")).isEqualTo(Valor.Estado.NAO_SE_APLICA);
        assertThat(Insumo.Tipo.deCodigo("lucro-investida")).isEqualTo(Tipo.LUCRO_INVESTIDA);
        assertThat(Estado.DIVERGENTE_COM_CAUSA_DECLARADA.codigo()).isEqualTo("divergente-com-causa-declarada");
        assertThat(Investida.porCnpj("08827501000158").orElseThrow().chave()).isEqualTo("aegea");
        assertThatThrownBy(() -> Investida.exigir("nenhuma")).hasMessageContaining("desconhecida");
    }
}
