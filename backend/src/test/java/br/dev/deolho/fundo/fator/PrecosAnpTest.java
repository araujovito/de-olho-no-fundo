package br.dev.deolho.fundo.fator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class PrecosAnpTest {
    private static final String CABECALHO =
            "Regiao - Sigla;Estado - Sigla;Municipio;Revenda;CNPJ da Revenda;Nome da Rua;"
                    + "Numero Rua;Complemento;Bairro;Cep;Produto;Data da Coleta;Valor de Venda;Valor de Compra;Unidade de Medida;"
                    + "Bandeira";

    private static String linha(String uf, String produto, String data, String preco, String unidade) {
        return "N;" + uf + ";CIDADE;POSTO;00;RUA;1;;BAIRRO;00000-000;" + produto + ";" + data + ";" + preco + ";;"
                + unidade + ";BANDEIRA";
    }

    @Test
    void mediaSimplesDoS10PorUfNoMesSemOS500() {
        var pontos = PrecosAnp.mediasMensais(Recortes.texto("anp-diesel-2026-11.csv"));
        assertThat(pontos).hasSize(3);
        var porChave = PrecosAnp.porChave(pontos);
        var ac = porChave.get("2026-11 AC");
        assertThat(ac.valor()).isEqualByComparingTo("8.201");
        assertThat(ac.observacoes()).isEqualTo(39);
        assertThat(ac.referencia()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(ac.rotulo()).isNull();
        assertThat(porChave.get("2026-11 AP").valor()).isEqualByComparingTo("7.339");
        assertThat(porChave.get("2026-11 AP").observacoes()).isEqualTo(46);
        // Juiz de Fora: o complemento entre aspas tem ponto e vírgula dentro e não desloca as colunas
        assertThat(porChave.get("2026-11 MG").valor()).isEqualByComparingTo("6.880");
        assertThat(porChave.get("2026-11 MG").observacoes()).isEqualTo(1);
        assertThat(pontos).extracting(Ponto::recorte).containsExactly("AC", "AP", "MG");
    }

    @Test
    void separaPorMesEArredondaATresCasasPorPar() {
        var csv = String.join(
                "\n",
                CABECALHO,
                linha("SP", "DIESEL S10", "30/10/2026", "6,00", "R$ / litro"),
                linha("SP", "DIESEL S10", "02/11/2026", "6,0005", "R$ / litro"),
                linha("SP", "DIESEL S10", "03/11/2026", "6,00", "R$ / litro"),
                linha("SP", "DIESEL", "03/11/2026", "5,00", "R$ / litro"),
                linha("SP", "GNV", "03/11/2026", "4,00", "R$ / m³"),
                "");
        var pontos = PrecosAnp.porChave(PrecosAnp.mediasMensais(csv));
        assertThat(pontos).containsOnlyKeys("2026-10 SP", "2026-11 SP");
        assertThat(pontos.get("2026-10 SP").valor()).isEqualByComparingTo("6.000");
        // (6,0005 + 6,00) / 2 = 6,00025 -> 6,000 (meio para o par)
        assertThat(pontos.get("2026-11 SP").valor()).isEqualTo(new java.math.BigDecimal("6.000"));
        assertThat(pontos.get("2026-11 SP").observacoes()).isEqualTo(2);
    }

    @Test
    void recusaArquivoForaDoFormato() {
        assertThatThrownBy(() -> PrecosAnp.mediasMensais("")).hasMessageContaining("CSV vazio");
        assertThatThrownBy(() -> PrecosAnp.mediasMensais(CABECALHO.replace("Produto", "Combustivel")))
                .hasMessageContaining("sem a coluna Produto");
        assertThatThrownBy(() -> PrecosAnp.mediasMensais(CABECALHO + "\nN;SP;X"))
                .hasMessageContaining("Linha 2 tem 3 colunas; o cabeçalho tem 16");
        assertThatThrownBy(() -> PrecosAnp.mediasMensais(
                        CABECALHO + "\n" + linha("SP", "DIESEL S10", "02/11/2026", "6,00", "R$ / m³")))
                .hasMessageContaining("Linha 2 com unidade R$ / m³");
        assertThatThrownBy(() -> PrecosAnp.mediasMensais(
                        CABECALHO + "\n" + linha("São Paulo", "DIESEL S10", "02/11/2026", "6,00", "R$ / litro")))
                .hasMessageContaining("com UF São Paulo");
        assertThatThrownBy(() -> PrecosAnp.mediasMensais(
                        CABECALHO + "\n" + linha("SP", "DIESEL S10", "2026-11-02", "6,00", "R$ / litro")))
                .hasMessageContaining("Linha 2 com data 2026-11-02");
        assertThatThrownBy(() -> PrecosAnp.mediasMensais(
                        CABECALHO + "\n" + linha("SP", "DIESEL S10", "02/11/2026", "", "R$ / litro")))
                .hasMessageContaining("Linha 2 com preço");
        assertThatThrownBy(() -> PrecosAnp.mediasMensais(
                        CABECALHO + "\n" + linha("SP", "DIESEL S10", "02/11/2026", "0", "R$ / litro")))
                .hasMessageContaining("Linha 2 com preço 0");
        assertThatThrownBy(() -> PrecosAnp.mediasMensais(
                        CABECALHO + "\n" + linha("SP", "DIESEL", "02/11/2026", "6,00", "R$ / litro")))
                .hasMessageContaining("Nenhuma coleta de DIESEL S10");
    }

    @Test
    void camposRespeitamAspas() {
        assertThat(PrecosAnp.campos("a;\"b;c\";d")).containsExactly("a", "b;c", "d");
        assertThat(PrecosAnp.campos("a;\"diz \"\"oi\"\"\";")).containsExactly("a", "diz \"oi\"", "");
        assertThat(PrecosAnp.campos("\"\"")).containsExactly("");
        assertThat(PrecosAnp.campos(";")).containsExactly("", "");
        assertThatThrownBy(() -> PrecosAnp.campos("a;\"b")).hasMessageContaining("Aspas sem fechamento");
    }

    @Test
    void cabecalhoComBomELinhasEmBranco() {
        var csv = "﻿" + CABECALHO + "\r\n\r\n" + linha("RJ", "DIESEL S10", "02/11/2026", "7,10", "R$ / litro")
                + "\r\n  \r\n";
        var pontos = PrecosAnp.mediasMensais(csv);
        assertThat(pontos).hasSize(1);
        assertThat(pontos.getFirst().valor()).isEqualByComparingTo("7.1");
    }

    @Test
    void linksDosArquivosMensaisDeDieselDesdeOAno() {
        var html =
                """
                <a href="https://www.gov.br/anp/x/shpc/dsan/2023/precos-diesel-gnv-01.csv">jan</a>
                <a href="https://www.gov.br/anp/x/shpc/dsan/2023/precos-gasolina-etanol-01.csv">jan</a>
                <a href="https://www.gov.br/anp/x/shpc/dsan/2026/11-diesel-gnv.csv">nov</a>
                <a href="/anp/x/shpc/dsan/2026/04-dados-abertos-precos-diesel-gnv">abr</a>
                <a href="https://www.gov.br/anp/x/shpc/dsan/2026/11-diesel-gnv.csv">repetido</a>
                <a href="https://www.gov.br/anp/x/shpc/dsas/ca/ca-2026-01.zip">semestral</a>
                """;
        var pagina = URI.create("https://www.gov.br/anp/pt-br/pagina");
        assertThat(PrecosAnp.linksDiesel(html, pagina, 2026))
                .containsExactly(
                        URI.create("https://www.gov.br/anp/x/shpc/dsan/2026/04-dados-abertos-precos-diesel-gnv"),
                        URI.create("https://www.gov.br/anp/x/shpc/dsan/2026/11-diesel-gnv.csv"));
        assertThat(PrecosAnp.linksDiesel(html, pagina, 2023)).hasSize(3);
        assertThat(PrecosAnp.linksDiesel(html, pagina, 2027)).isEmpty();
    }
}
