package br.dev.deolho.fundo.companhia.demonstracoes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.companhia.Cnpj;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.Test;

/**
 * A lista versionada da camada funda ({@code itausa/camada-funda.json}) conferida contra o recorte do FRE 2026 da
 * Itaúsa e do cadastro da CVM ({@code src/test/resources/itausa/i2/}, README de lá).
 */
class CamadaFundaTest {
    static String recurso(String nome, java.nio.charset.Charset charset) throws IOException {
        try (var in = CamadaFundaTest.class.getResourceAsStream(nome)) {
            return new String(Objects.requireNonNull(in, nome).readAllBytes(), charset);
        }
    }

    static CamadaFunda camada() throws IOException {
        return CamadaFunda.ler(recurso("/itausa/camada-funda.json", StandardCharsets.UTF_8));
    }

    /** Linhas de um CSV da CVM (latin-1, ';') como mapas coluna → valor. */
    static List<Map<String, String>> csv(String nome) throws IOException {
        var linhas = recurso("/itausa/i2/" + nome, StandardCharsets.ISO_8859_1).split("\r?\n");
        var cab = linhas[0].split(";", -1);
        var registros = new ArrayList<Map<String, String>>();
        for (int i = 1; i < linhas.length; i++) {
            var v = linhas[i].split(";", -1);
            var m = new HashMap<String, String>();
            for (int j = 0; j < cab.length; j++) m.put(cab[j], v[j]);
            registros.add(m);
        }
        return registros;
    }

    @Test
    void investidasSaoAsDoFreComOMesmoPercentual() throws IOException {
        var camada = camada();
        var fre = csv("fre_cia_aberta_participacao_sociedade_2026.csv");
        assertThat(fre).hasSize(11);
        var investidas = camada.entidades().stream()
                .filter(e -> e.papel() == CamadaFunda.Papel.INVESTIDA)
                .toList();
        assertThat(investidas).hasSize(fre.size());
        for (var linha : fre) {
            assertThat(Cnpj.normalizar(linha.get("CNPJ_Companhia")))
                    .isEqualTo(camada.holding().cnpj());
            assertThat(Long.parseLong(linha.get("ID_Documento")))
                    .isEqualTo(camada.fre().documento());
            assertThat(Integer.parseInt(linha.get("Versao")))
                    .isEqualTo(camada.fre().versao());
            assertThat(LocalDate.parse(linha.get("Data_Referencia")))
                    .isEqualTo(camada.fre().dataReferencia());
            var cnpj = linha.get("CNPJ").equals("00000000000000") ? null : linha.get("CNPJ");
            var e = investidas.stream()
                    .filter(i -> Objects.equals(i.cnpj(), cnpj))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("FRE sem par na camada: " + linha.get("Razao_Social")));
            assertThat(e.participacaoFre())
                    .as(e.nome())
                    .isEqualByComparingTo(new BigDecimal(linha.get("Participacao_Emissor")));
        }
    }

    @Test
    void documentoDoFreEOdoIndice() throws IOException {
        var camada = camada();
        var indice = csv("fre_cia_aberta_2026.csv").stream()
                .filter(l -> l.get("ID_DOC").equals(String.valueOf(camada.fre().documento())))
                .toList();
        assertThat(indice).hasSize(1);
        assertThat(LocalDate.parse(indice.getFirst().get("DT_RECEB")))
                .isEqualTo(camada.fre().entregaEm());
        assertThat(indice.getFirst().get("LINK_DOC")).isEqualTo(camada.fre().url());
        assertThat(camada.fre().entregaEm()).isEqualTo(LocalDate.of(2026, 7, 3));
    }

    /** Com demonstrações: registro ativo no cadastro, com o código CVM; lacuna: sem registro ativo. */
    @Test
    void registroConferidoNoCadastro() throws IOException {
        var cadastro = csv("cad_cia_aberta_camada_funda.csv");
        var camada = camada();
        assertThat(camada.cnpjsComDemonstracoes())
                .containsExactlyInAnyOrder(
                        "61532644000115",
                        "60872504000123",
                        "08827501000158",
                        "02846056000197",
                        "61079117000105",
                        "97837181000147",
                        "04992714000184");
        for (var e : camada.entidades()) {
            if (e.cnpj() == null) continue;
            var ativas = cadastro.stream()
                    .filter(l -> e.cnpj().equals(Cnpj.normalizar(l.get("CNPJ_CIA"))))
                    .filter(l -> l.get("SIT").equals("ATIVO"))
                    .toList();
            if (e.temDemonstracoes()) {
                assertThat(ativas).as(e.nome()).isNotEmpty();
                assertThat(ativas).as(e.nome()).allMatch(l -> l.get("CD_CVM").equals(e.codigoCvm()));
            } else {
                assertThat(ativas).as(e.nome()).isEmpty();
                assertThat(e.lacuna()).isNotBlank();
            }
        }
        var copa = camada.entidade("03.237.583/0001-67").orElseThrow();
        assertThat(copa.temDemonstracoes()).isFalse();
        assertThat(copa.lacuna()).startsWith("Sem registro de companhia aberta na CVM");
        // Aegea (balcão) e NTS (categoria B) ficam fora do universo de bolsa, mas na camada funda
        assertThat(cadastro.stream().filter(l -> l.get("CNPJ_CIA").startsWith("04.992.714")))
                .allMatch(l -> l.get("CATEG_REG").equals("Categoria B"));
    }

    @Test
    void consultaPeloCnpj() throws IOException {
        var camada = camada();
        assertThat(camada.holding().nome()).isEqualTo("Itaúsa S.A.");
        assertThat(camada.entidade("61532644000115")).isPresent();
        assertThat(camada.entidade("33.000.167/0001-01")).isEmpty();
        assertThatThrownBy(() -> camada.entidade("123")).hasMessage("CNPJ inválido");
    }

    private static final String FRE = "\"fre\":{\"documento\":1,\"versao\":1,\"dataReferencia\":\"2026-12-31\","
            + "\"entregaEm\":\"2026-07-03\",\"url\":\"http://x\"}";

    private static String json(String entidades) {
        return "{" + FRE + ",\"entidades\":[" + entidades + "]}";
    }

    private static final String HOLDING = "{\"cnpj\":\"61532644000115\",\"nome\":\"H\",\"papel\":\"HOLDING\","
            + "\"codigoCvm\":\"7617\",\"registroCvm\":\"A\"}";

    @Test
    void validacoes() {
        assertThat(CamadaFunda.ler(json(HOLDING)).entidades()).hasSize(1);
        assertThatThrownBy(() -> CamadaFunda.ler(json(
                        "{\"cnpj\":\"60872504000123\",\"nome\":\"I\",\"papel\":\"INVESTIDA\",\"participacaoFre\":\"1\","
                                + "\"codigoCvm\":\"1\",\"registroCvm\":\"A\"}")))
                .hasMessage("a camada funda precisa de exatamente uma holding");
        assertThatThrownBy(() -> CamadaFunda.ler(json(HOLDING + "," + HOLDING)))
                .hasMessage("a camada funda precisa de exatamente uma holding");
        assertThatThrownBy(() -> CamadaFunda.ler(json(HOLDING + ","
                        + "{\"cnpj\":\"61532644000115\",\"nome\":\"I\",\"papel\":\"INVESTIDA\",\"participacaoFre\":\"1\","
                        + "\"lacuna\":\"x\"}")))
                .hasMessage("CNPJ repetido na camada funda: 61532644000115");
        assertThatThrownBy(
                        () -> CamadaFunda.ler(
                                json(
                                        HOLDING + ","
                                                + "{\"cnpj\":\"60872504000123\",\"nome\":\"I\",\"papel\":\"INVESTIDA\",\"participacaoFre\":\"1\"}")))
                .hasMessage("sociedade com demonstrações precisa de CNPJ e registro: I");
        assertThatThrownBy(() -> CamadaFunda.ler(json(HOLDING.replace(",\"registroCvm\":\"A\"", ""))))
                .hasMessage("sociedade com demonstrações precisa de CNPJ e registro: H");
        assertThatThrownBy(() -> CamadaFunda.ler(json(HOLDING.replace("\"codigoCvm\":\"7617\",", ""))))
                .hasMessage("sociedade com demonstrações precisa de CNPJ e registro: H");
        assertThatThrownBy(() -> CamadaFunda.ler(json(HOLDING + ","
                        + "{\"cnpj\":null,\"nome\":\"I\",\"papel\":\"INVESTIDA\",\"participacaoFre\":\"1\","
                        + "\"codigoCvm\":\"1\",\"registroCvm\":\"A\"}")))
                .hasMessage("sociedade com demonstrações precisa de CNPJ e registro: I");
        assertThatThrownBy(() -> CamadaFunda.ler(json(HOLDING + ","
                        + "{\"cnpj\":\"60872504000123\",\"nome\":\"I\",\"papel\":\"INVESTIDA\",\"lacuna\":\"x\"}")))
                .hasMessage("só a holding fica sem percentual do FRE: I");
        assertThatThrownBy(() -> CamadaFunda.ler(json(HOLDING.replace("}", ",\"participacaoFre\":\"5\"}"))))
                .hasMessage("só a holding fica sem percentual do FRE: H");
        for (var pct : new String[] {"0", "-1", "100.01"})
            assertThatThrownBy(() -> CamadaFunda.ler(json(HOLDING + ","
                            + "{\"cnpj\":\"60872504000123\",\"nome\":\"I\",\"papel\":\"INVESTIDA\",\"participacaoFre\":\""
                            + pct + "\",\"lacuna\":\"x\"}")))
                    .hasMessage("percentual fora de (0, 100]: I");
        assertThat(CamadaFunda.ler(json(HOLDING + ","
                                + "{\"cnpj\":\"60872504000123\",\"nome\":\"I\",\"papel\":\"INVESTIDA\","
                                + "\"participacaoFre\":\"100\",\"lacuna\":\"x\"}"))
                        .cnpjsComDemonstracoes())
                .containsExactly("61532644000115");
        assertThatThrownBy(() -> CamadaFunda.ler(json(HOLDING.replace("}", ",\"lacuna\":\"x\"}"))))
                .hasMessage("a holding não pode ser lacuna");
        assertThatThrownBy(() -> CamadaFunda.ler(json(HOLDING.replace("61532644000115", "61.532.644/0001-15"))))
                .hasMessage("CNPJ inválido ou com pontuação: 61.532.644/0001-15");
        assertThatThrownBy(() -> CamadaFunda.ler("{\"entidades\":[]}")).hasMessage("campo obrigatório ausente: fre");
        assertThatThrownBy(() -> CamadaFunda.ler("{\"fre\":null,\"entidades\":[]}"))
                .hasMessage("campo obrigatório ausente: fre");
        // a holding não precisa ser a primeira da lista
        var investidaPrimeiro = CamadaFunda.ler(json("{\"cnpj\":\"60872504000123\",\"nome\":\"I\",\"papel\":"
                + "\"INVESTIDA\",\"participacaoFre\":\"1\",\"lacuna\":\"x\"}," + HOLDING));
        assertThat(investidaPrimeiro.holding().nome()).isEqualTo("H");
        assertThatThrownBy(() -> CamadaFunda.ler("{" + FRE + "}")).hasMessage("campo obrigatório ausente: entidades");
        assertThatThrownBy(() -> CamadaFunda.ler("{")).hasMessageStartingWith("camada funda ilegível");
    }
}
