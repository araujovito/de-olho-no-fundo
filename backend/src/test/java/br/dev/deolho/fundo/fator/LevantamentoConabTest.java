package br.dev.deolho.fundo.fator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class LevantamentoConabTest {
    private static final String CABECALHO = String.join(";", LevantamentoConab.COLUNAS);

    private static String linha(String ano, String uf, String lev, String area, String producao, String produtividade) {
        return ano + "    ;UNICA     ;" + uf + ";SOJA       ;4744; " + lev + ";" + Integer.parseInt(lev) + "º LEV     ;"
                + area + ";" + producao + ";" + produtividade;
    }

    @Test
    void ficaSoOUltimoLevantamentoDeCadaAnoAgricola() {
        var series = LevantamentoConab.ler(Recortes.latin1("LevantamentoGraos.txt"));
        assertThat(series)
                .containsOnlyKeys(LevantamentoConab.AREA, LevantamentoConab.PRODUCAO, LevantamentoConab.PRODUTIVIDADE);
        var producao = series.get(LevantamentoConab.PRODUCAO);
        // 2025/26: milho de BA (3 safras) e de MT (1ª e 2ª), soja de BA e MT; 2025: trigo do PR. As linhas zeradas
        // (milho 3ª safra de AC e de MT) ficam de fora.
        assertThat(producao).hasSize(8);
        assertThat(producao).allSatisfy(p -> assertThat(p.periodo()).endsWith("12º LEV"));
        var milhoMt = producao.stream()
                .filter(p -> p.recorte().equals("MT · MILHO · 2ª SAFRA"))
                .findFirst()
                .orElseThrow();
        assertThat(milhoMt.valor()).isEqualByComparingTo("57965.4");
        assertThat(milhoMt.periodo()).isEqualTo("2025/26 · 12º LEV");
        assertThat(milhoMt.referencia()).isEqualTo(LocalDate.of(2025, 7, 1));
        var trigo = series.get(LevantamentoConab.AREA).stream()
                .filter(p -> p.recorte().equals("PR · TRIGO · UNICA"))
                .findFirst()
                .orElseThrow();
        assertThat(trigo.valor()).isEqualByComparingTo("727.3");
        assertThat(trigo.referencia()).isEqualTo(LocalDate.of(2025, 1, 1));
        assertThat(series.get(LevantamentoConab.PRODUTIVIDADE)).hasSize(8);
        assertThat(series.get(LevantamentoConab.PRODUTIVIDADE).stream()
                        .filter(p -> p.recorte().equals("MT · SOJA · UNICA"))
                        .findFirst()
                        .orElseThrow()
                        .valor())
                .isEqualByComparingTo("4");
    }

    @Test
    void zeroEmUmDosDoisNaoTiraALinhaMasAreaZeroTiraAProdutividade() {
        var texto = String.join(
                "\r\n",
                CABECALHO,
                linha("2025/26", "SP", "012", "0", "5", "0"),
                linha("2025/26", "PR", "012", "10", "0", "0"),
                linha("2025/26", "RS", "012", "0", "0", "0"),
                "");
        var series = LevantamentoConab.ler(texto);
        assertThat(series.get(LevantamentoConab.PRODUCAO))
                .extracting(Ponto::recorte)
                .containsExactly("SP · SOJA · UNICA", "PR · SOJA · UNICA");
        assertThat(series.get(LevantamentoConab.AREA)).hasSize(2);
        assertThat(series.get(LevantamentoConab.PRODUTIVIDADE))
                .extracting(Ponto::recorte)
                .containsExactly("PR · SOJA · UNICA");
    }

    @Test
    void cadaAnoTemOSeuUltimoLevantamento() {
        var texto = String.join(
                "\n",
                CABECALHO,
                linha("2024/25", "MT", "012", "1", "2", "2"),
                linha("2025/26", "MT", "002", "3", "4", "1.3"),
                linha("2025/26", "MT", "003", "5", "6", "1.2"));
        var producao = LevantamentoConab.ler(texto).get(LevantamentoConab.PRODUCAO);
        assertThat(producao).extracting(Ponto::periodo).containsExactly("2024/25 · 12º LEV", "2025/26 · 3º LEV");
        assertThat(producao)
                .extracting(Ponto::valor)
                .map(v -> v.toPlainString())
                .containsExactly("2", "6");
    }

    @Test
    void referenciaDoAnoAgricola() {
        assertThat(LevantamentoConab.referencia("2025/26")).isEqualTo(LocalDate.of(2025, 7, 1));
        assertThat(LevantamentoConab.referencia("1999/00")).isEqualTo(LocalDate.of(1999, 7, 1));
        assertThat(LevantamentoConab.referencia("2025")).isEqualTo(LocalDate.of(2025, 1, 1));
        assertThatThrownBy(() -> LevantamentoConab.referencia("2025/27")).hasMessageContaining("incoerente");
        assertThatThrownBy(() -> LevantamentoConab.referencia("25/26")).hasMessageContaining("ilegível");
    }

    @Test
    void recusaArquivoForaDoFormato() {
        assertThatThrownBy(() -> LevantamentoConab.ler("ano;safra\n")).hasMessageContaining("Cabeçalho da Conab");
        assertThatThrownBy(() -> LevantamentoConab.ler(CABECALHO + "\n2025/26;UNICA;MT"))
                .hasMessageContaining("Linha 2 com 3 colunas");
        assertThatThrownBy(() -> LevantamentoConab.ler(CABECALHO + "\n" + linha("2025/26", "Mt", "012", "1", "1", "1")))
                .hasMessageContaining("com UF Mt");
        assertThatThrownBy(
                        () -> LevantamentoConab.ler(CABECALHO + "\n" + linha("2025/26", "MT", "012", "1,5", "1", "1")))
                .hasMessageContaining("Linha 2 com número 1,5");
        assertThatThrownBy(
                        () -> LevantamentoConab.ler(CABECALHO + "\n" + linha("2025/26", "MT", "012", "-1", "1", "1")))
                .hasMessageContaining("com número -1");
        assertThatThrownBy(() -> LevantamentoConab.ler(CABECALHO + "\n" + linha("2025-26", "MT", "012", "1", "1", "1")))
                .hasMessageContaining("ilegível: 2025-26");
        assertThatThrownBy(() -> LevantamentoConab.ler(CABECALHO + "\n" + linha("2025/26", "MT", "012", "0", "0", "0")))
                .hasMessageContaining("sem nenhuma estimativa");
        assertThatThrownBy(() -> LevantamentoConab.ler(CABECALHO + "\n\n"))
                .hasMessageContaining("sem nenhuma estimativa");
    }

    @Test
    void colunasDoArquivo() {
        assertThat(LevantamentoConab.COLUNAS).hasSize(10);
        assertThat(List.copyOf(LevantamentoConab.COLUNAS).getFirst()).isEqualTo("ano_agricola");
    }
}
