package br.dev.deolho.fundo.fator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

class PinkSheetTest {

    @Test
    void leOsOitoProdutosDaPlanilhaDeDezembro() {
        var leitura = PinkSheet.ler(Recortes.bytes("CMO-Historical-Data-Monthly.xlsx"));
        assertThat(leitura.atualizadaEm()).isEqualTo(LocalDate.of(2026, 12, 2));
        var series = PinkSheet.porSerie(leitura);
        assertThat(leitura.series())
                .extracting(s -> s.produto().serie())
                .containsExactly(
                        "pink-ureia",
                        "pink-dap",
                        "pink-cloreto-potassio",
                        "pink-brent",
                        "pink-soja",
                        "pink-milho",
                        "pink-algodao",
                        "pink-acucar");
        assertThat(series.values()).allSatisfy(s -> assertThat(s.pontos()).hasSize(12));

        var ureia = series.get("pink-ureia");
        assertThat(ureia.unidade()).isEqualTo("$/mt");
        assertThat(ureia.especificacao())
                .isEqualTo("Urea, (Ukraine), prill spot f.o.b. Middle East, beginning March 2022; previously, f.o.b."
                        + " Black Sea.");
        assertThat(ureia.pontos().get(10).periodo()).isEqualTo("2026M10");
        assertThat(ureia.pontos().get(10).valor()).isEqualByComparingTo("420");
        assertThat(ureia.pontos().getLast().referencia()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(ureia.pontos().getLast().valor()).isEqualByComparingTo("414.4");
        assertThat(ureia.pontos().getLast().recorte()).isEmpty();

        assertThat(series.get("pink-dap").pontos().getLast().valor()).isEqualByComparingTo("779.8");
        assertThat(series.get("pink-brent").unidade()).isEqualTo("$/bbl");
        assertThat(series.get("pink-brent").especificacao()).isEqualTo("Crude oil, UK Brent 38` API.");
        assertThat(series.get("pink-brent").pontos().get(10).valor()).isEqualByComparingTo("125");
        assertThat(series.get("pink-brent").pontos().getLast().valor()).isEqualByComparingTo("95.3");
        assertThat(series.get("pink-cloreto-potassio").especificacao()).startsWith("Potassium chloride (muriate");
        assertThat(series.get("pink-cloreto-potassio").pontos().getLast().valor())
                .isEqualByComparingTo("354.3");
        assertThat(series.get("pink-soja").pontos().getLast().valor()).isEqualByComparingTo("508");
        assertThat(series.get("pink-milho").pontos().getLast().valor()).isEqualByComparingTo("211.8");
        assertThat(series.get("pink-algodao").unidade()).isEqualTo("$/kg");
        assertThat(series.get("pink-algodao").pontos().getLast().valor()).isEqualByComparingTo("1.99");
        assertThat(series.get("pink-acucar").especificacao()).startsWith("Sugar (World), International Sugar");
        // 2026M02 do Brent está gravado como 71.099999999999994 no XML
        assertThat(series.get("pink-brent").pontos().get(2).valor()).isEqualTo(new BigDecimal("71.1"));
    }

    @Test
    void arredondaOBinarioDaPlanilhaParaSeisCasas() {
        assertThat(PinkSheet.arredondar(new BigDecimal("0.14000000000000001"))).isEqualTo(new BigDecimal("0.14"));
        assertThat(PinkSheet.arredondar(new BigDecimal("2.0299999999999998"))).isEqualTo(new BigDecimal("2.03"));
        assertThat(PinkSheet.arredondar(new BigDecimal("420"))).isEqualByComparingTo("420");
    }

    @Test
    void reticenciasSaoMesSemPreco() {
        assertThat(PinkSheet.semPreco("…")).isTrue();
        assertThat(PinkSheet.semPreco(" ... ")).isTrue();
        assertThat(PinkSheet.semPreco("0")).isFalse();
        var planilha = planilha(linhas -> linhas.get(7).set(1, "…"));
        var brent = PinkSheet.porSerie(PinkSheet.ler(planilha)).get("pink-brent");
        assertThat(brent.pontos()).extracting(Ponto::periodo).containsExactly("2026M11");
    }

    @Test
    void recusaValorNaoNumerico() {
        var planilha = planilha(linhas -> linhas.get(7).set(1, "n/d"));
        assertThatThrownBy(() -> PinkSheet.ler(planilha))
                .hasMessageContaining("Valor não numérico em B8 (Crude oil, Brent): n/d");
    }

    @Test
    void recusaPlanilhaSemColunaUnidadeOuDescricao() {
        assertThatThrownBy(() -> PinkSheet.ler(planilha(linhas -> linhas.get(5).set(5, "Soy"))))
                .hasMessageContaining("sem a coluna \"Soybeans\"");
        assertThatThrownBy(() -> PinkSheet.ler(planilha(linhas -> linhas.get(6).set(1, "$/bbl"))))
                .hasMessageContaining("Unidade ausente ou fora do formato em Crude oil, Brent");
        assertThatThrownBy(() -> PinkSheet.ler(planilha(linhas -> linhas.get(6).set(1, null))))
                .hasMessageContaining("Unidade ausente");
        assertThatThrownBy(() -> PinkSheet.ler(planilha(linhas -> linhas.get(5).set(7, "Maize"))))
                .hasMessageContaining("Coluna repetida na planilha: Maize");
        assertThatThrownBy(() -> PinkSheet.ler(planilha(linhas -> {}, descricoes -> descricoes.remove(0))))
                .hasMessageContaining("começando com \"Urea,\"; achadas 0");
        assertThatThrownBy(() -> PinkSheet.ler(planilha(
                        linhas -> {}, descricoes -> descricoes.add(Arrays.asList(null, "Maize (U.S.), outra")))))
                .hasMessageContaining("achadas 2");
    }

    @Test
    void recusaPlanilhaSemDataSemCabecalhoOuSemPrecos() {
        assertThatThrownBy(() -> PinkSheet.ler(planilha(linhas -> linhas.get(3).set(0, "Atualizada"))))
                .hasMessageContaining("sem a linha \"Updated on\"");
        assertThatThrownBy(() -> PinkSheet.ler(planilha(linhas -> linhas.get(3).set(0, "Updated on 2 Dec 2026"))))
                .hasMessageContaining("ilegível: 2 Dec 2026");
        assertThatThrownBy(() -> PinkSheet.ler(planilha(linhas -> linhas.get(5).set(1, "Brent"))))
                .hasMessageContaining("sem a linha dos nomes e a das unidades");
        assertThatThrownBy(() -> PinkSheet.ler(planilha(linhas -> {
                    linhas.remove(8);
                    linhas.remove(7);
                    linhas.remove(6);
                })))
                .hasMessageContaining("sem a linha dos nomes e a das unidades");
        assertThatThrownBy(() -> PinkSheet.ler(planilha(linhas -> {
                    linhas.get(7).set(1, "…");
                    linhas.get(8).set(1, null);
                })))
                .hasMessageContaining("Nenhum preço em \"Crude oil, Brent\"");
    }

    @Test
    void linhaQueNaoEMesNaoEntra() {
        var planilha = planilha(linhas -> linhas.add(
                new ArrayList<>(Arrays.asList("Nota: preços de 2026", "1", "1", "1", "1", "1", "1", "1", "1"))));
        assertThat(PinkSheet.porSerie(PinkSheet.ler(planilha)).get("pink-ureia").pontos())
                .hasSize(2);
    }

    @Test
    void xlsxRecusaArquivoQueNaoEPlanilhaEAbaAusente() {
        assertThatThrownBy(() -> Xlsx.abrir("texto".getBytes())).isInstanceOf(IllegalArgumentException.class);
        var semWorkbook = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(semWorkbook)) {
            Recortes.entrada(zip, "xl/outra.xml", "<a/>");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        assertThatThrownBy(() -> Xlsx.abrir(semWorkbook.toByteArray())).hasMessageContaining("não é uma planilha");
        var planilha = Xlsx.abrir(Recortes.planilha(Map.of("Uma", List.of(List.of("a")))));
        assertThatThrownBy(() -> planilha.aba("Outra")).hasMessageContaining("sem a aba \"Outra\"");
        assertThat(planilha.aba("Uma").getFirst().get("A")).isEqualTo("a");
        assertThat(planilha.aba("Uma").getFirst().numero()).isEqualTo(1);
    }

    @Test
    void xlsxRecusaXmlQuebradoEReferenciaSemParte() {
        var quebrada = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(quebrada)) {
            Recortes.entrada(zip, "xl/workbook.xml", "<workbook><sheets><sheet name=\"A\"");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        var x = Xlsx.abrir(quebrada.toByteArray());
        assertThatThrownBy(() -> x.aba("A")).hasMessageContaining("XML ilegível");

        var semRelacao = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(semRelacao)) {
            Recortes.entrada(
                    zip,
                    "xl/workbook.xml",
                    "<workbook xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>"
                            + "<sheet name=\"A\" r:id=\"rId1\"/></sheets></workbook>");
            Recortes.entrada(zip, "xl/_rels/workbook.xml.rels", "<Relationships/>");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        assertThatThrownBy(() -> Xlsx.abrir(semRelacao.toByteArray()).aba("A"))
                .hasMessageContaining("sem destino nas relações");
    }

    @Test
    void xlsxComTextoCompartilhadoComposto() {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            Recortes.entrada(
                    zip,
                    "xl/workbook.xml",
                    "<workbook xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>"
                            + "<sheet name=\"A\" r:id=\"rId1\"/></sheets></workbook>");
            Recortes.entrada(
                    zip,
                    "xl/_rels/workbook.xml.rels",
                    "<Relationships><Relationship Id=\"rId1\" Target=\"/xl/worksheets/a.xml\"/></Relationships>");
            Recortes.entrada(
                    zip,
                    "xl/sharedStrings.xml",
                    "<sst><si><r><t>Ure</t></r><r><t>ia</t></r><rPh><t>fonética</t></rPh></si><si><t>DAP</t></si></sst>");
            Recortes.entrada(
                    zip,
                    "xl/worksheets/a.xml",
                    "<worksheet><sheetData><row r=\"3\"><c r=\"A3\" t=\"s\"><v>0</v></c><c r=\"B3\" t=\"s\"><v>1</v>"
                            + "</c><c r=\"C3\"/></row></sheetData></worksheet>");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        var linha = Xlsx.abrir(bytes.toByteArray()).aba("A").getFirst();
        assertThat(linha.numero()).isEqualTo(3);
        assertThat(linha.get("A")).isEqualTo("Ureia");
        assertThat(linha.get("B")).isEqualTo("DAP");
        assertThat(linha.celulas()).hasSize(2);
    }

    @Test
    void xlsxSemParteDaAbaRecusa() {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            Recortes.entrada(
                    zip,
                    "xl/workbook.xml",
                    "<workbook xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>"
                            + "<sheet name=\"A\" r:id=\"rId1\"/></sheets></workbook>");
            Recortes.entrada(
                    zip,
                    "xl/_rels/workbook.xml.rels",
                    "<Relationships><Relationship Id=\"rId1\" Target=\"worksheets/a.xml\"/></Relationships>");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        assertThatThrownBy(() -> Xlsx.abrir(bytes.toByteArray()).aba("A"))
                .hasMessageContaining("Parte ausente na planilha: xl/worksheets/a.xml");
        var semRels = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(semRels)) {
            Recortes.entrada(
                    zip,
                    "xl/workbook.xml",
                    "<workbook xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>"
                            + "<sheet name=\"A\" r:id=\"rId1\"/></sheets></workbook>");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        assertThatThrownBy(() -> Xlsx.abrir(semRels.toByteArray()).aba("A"))
                .hasMessageContaining("Parte ausente na planilha: xl/_rels/workbook.xml.rels");
    }

    // Planilha mínima com as duas abas, no layout da Pink Sheet: título, data, nomes (linha 6), unidades (7) e dois
    // meses (8 e 9). As alterações de cada teste mexem nessas linhas.
    private interface Ajuste {
        void aplicar(List<List<String>> linhas);
    }

    private static byte[] planilha(Ajuste precos) {
        return planilha(precos, d -> {});
    }

    private static byte[] planilha(Ajuste precos, Ajuste descricoes) {
        var nomes = new ArrayList<String>();
        nomes.add(null);
        var unidades = new ArrayList<String>();
        unidades.add(null);
        var descricao = new ArrayList<List<String>>();
        for (var p : PinkSheet.PRODUTOS) {
            nomes.add(p.coluna());
            unidades.add("($/mt)");
            descricao.add(Arrays.asList(null, p.descricao() + " texto"));
        }
        var linhas = new ArrayList<List<String>>();
        linhas.add(new ArrayList<>(Arrays.asList("World Bank Commodity Price Data (The Pink Sheet)")));
        linhas.add(new ArrayList<>(Arrays.asList("monthly prices")));
        linhas.add(new ArrayList<>(Arrays.asList("nominal")));
        linhas.add(new ArrayList<>(Arrays.asList("Updated on December 02, 2026")));
        linhas.add(new ArrayList<>(Arrays.asList((String) null)));
        // nomes na 6ª linha (índice 5): Brent primeiro, para os ajustes por índice
        var ordem = new ArrayList<String>();
        ordem.add(null);
        ordem.add("Crude oil, Brent");
        for (var p : PinkSheet.PRODUTOS) if (!p.coluna().equals("Crude oil, Brent")) ordem.add(p.coluna());
        linhas.add(ordem);
        linhas.add(unidades);
        var outubro = new ArrayList<String>();
        outubro.add("2026M10");
        var novembro = new ArrayList<String>();
        novembro.add("2026M11");
        for (int i = 1; i < ordem.size(); i++) {
            outubro.add("100");
            novembro.add("101.5");
        }
        linhas.add(outubro);
        linhas.add(novembro);
        precos.aplicar(linhas);
        descricoes.aplicar(descricao);
        var abas = new LinkedHashMap<String, List<List<String>>>();
        abas.put(PinkSheet.ABA_PRECOS, linhas);
        abas.put(PinkSheet.ABA_DESCRICAO, descricao);
        return Recortes.planilha(abas);
    }
}
