package br.dev.deolho.fundo.dossie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.dossie.Devedor.TipoAtributo;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

class InventarioTest {
    private static Devedor devedor(String chave) {
        return Recortes.inventario().stream()
                .filter(d -> d.chave().equals(chave))
                .findFirst()
                .orElseThrow();
    }

    private static List<Devedor> ler(String json) {
        return Inventario.ler(json.getBytes(StandardCharsets.UTF_8));
    }

    private static final String LINHA =
            "{\"ordem\":3,\"devedor_impresso\":\"X\",\"setor\":\"Agtech\",\"regiao\":\"%s\","
                    + "\"valor_milhoes\":1.5,\"valor_impresso\":\"1,5\",\"percentual_pl\":0.1,\"percentual_pl_impresso\":\"0,1%%\","
                    + "\"fontes\":[{\"documentoId\":1385016,\"pagina\":12}]}";
    private static final String HISTORICO = "\"historico\":[{\"mes\":\"set/26\",\"documentoId\":1350030},"
            + "{\"mes\":\"out/26\",\"documentoId\":1385016}]";

    private static String entrada(String chave, String tipo, String regiao, String extra) {
        return "{\"chave\":\"" + chave + "\",\"nome_impresso\":\"Nome " + chave + "\",\"tipo\":\"" + tipo
                + "\",\"linhas_out26\":[" + LINHA.formatted(regiao) + "]," + HISTORICO + extra + "}";
    }

    @Test
    void leOsQuatorzeDevedoresDoRecorteSemAsLinhasDeCaixa() {
        var devedores = Recortes.inventario();
        assertThat(devedores).hasSize(14);
        assertThat(devedores).extracting(Devedor::chave).containsAll(Recortes.CHAVES);
    }

    @Test
    void hohlTemALinhaDaCartaComAPaginaEOsAtributosDeclarados() {
        var d = devedor("hohl");
        assertThat(d.nome()).isEqualTo("Hohl");
        assertThat(d.tipo()).isEqualTo("PJ");
        assertThat(d.fundo()).isFalse();
        assertThat(d.competencia()).isEqualTo(YearMonth.of(2026, 10));
        assertThat(d.linhas()).hasSize(1);
        var l = d.linhas().getFirst();
        assertThat(l.valorMilhoes()).isEqualByComparingTo("61.0");
        assertThat(l.percentualPlImpresso()).isEqualTo("3,7%");
        assertThat(l.fonte()).isEqualTo(new Fonte(1385016, 11, null, null));
        assertThat(d.valores(TipoAtributo.UF)).containsExactly("GO");
        assertThat(d.valores(TipoAtributo.REGIAO)).containsExactly("GO");
        assertThat(d.valores(TipoAtributo.SETOR)).containsExactly("Máquinas Agrícolas");
        assertThat(d.atributos(TipoAtributo.CULTURA)).isEmpty();
        assertThat(d.codigos()).containsExactly("CRA02300LWZ");
        // o nome na carta e o devedor do título na DF, cada um com a fonte
        assertThat(d.nomes()).extracting(Devedor.Nome::origem).first().isEqualTo("carta do gestor");
        assertThat(d.nomes()).hasSizeGreaterThan(1);
        assertThat(d.nomes().get(1).fonte().documentoId()).isEqualTo(1329258);
        assertThat(d.nomes().get(1).origem()).startsWith("DF, devedor do título CRA02300LWZ");
    }

    @Test
    void regiaoComVariasUfsViraUmaUfPorSiglaEDiversasNaoViraUf() {
        assertThat(devedor("josedomingoslot").valores(TipoAtributo.UF)).containsExactly("SP", "MS");
        var solubio = devedor("solubio");
        assertThat(solubio.valores(TipoAtributo.UF)).isEmpty();
        assertThat(solubio.valores(TipoAtributo.REGIAO)).containsExactly("Diversas");
        assertThat(Inventario.ufs("PR - SP - MS")).containsExactly("PR", "SP", "MS");
        assertThat(Inventario.ufs("GO - GO")).containsExactly("GO");
        assertThat(Inventario.ufs("Diversas")).isEmpty();
    }

    @Test
    void culturaSoEntraComAFonteDoDocumento() {
        var lermen = devedor("lermen");
        assertThat(lermen.tipo()).isEqualTo("pessoa física");
        var culturas = lermen.atributos(TipoAtributo.CULTURA);
        assertThat(culturas)
                .extracting(Devedor.Atributo::valor)
                .containsExactly("algodão", "grãos (não especificados)");
        assertThat(culturas.getFirst().fonte().documentoId()).isEqualTo(1385016);
        assertThat(culturas.getFirst().fonte().obs()).contains("Produtor Rural - Algodão e Grãos");
        assertThat(devedor("dacalda").atributos(TipoAtributo.CULTURA)).isEmpty();
    }

    @Test
    void securitizadoraPorFonteEDivergenciasFicamComAsFontes() {
        var leal = devedor("leal");
        assertThat(leal.securitizadoras())
                .extracting(Devedor.Securitizadora::nome)
                .containsExactly("Vert Companhia Securitizadora", "OPEA SECURITIZADORA S.A.");
        assertThat(leal.securitizadoras().get(1).cnpj()).isEqualTo("02773542000122");
        assertThat(leal.securitizadoras().get(1).fonte().noXml()).isEqualTo("LISTA_ATIV/TIT_AGRO_CRED_PRIV[14]");
        assertThat(leal.divergencias()).isNotEmpty();
        var securitizadora = leal.divergencias().stream()
                .filter(v -> v.tipo().equals("securitizadora"))
                .findFirst()
                .orElseThrow();
        assertThat(securitizadora.fontes()).extracting(Fonte::documentoId).containsExactly(1329258L, 1348746L);
        assertThat(devedor("fiagroquatrogeracoes").fundo()).isTrue();
    }

    @Test
    void entradaMontadaAMaoComDuasLinhasESemCulturaInformada() {
        var json = "[" + entrada("abc", "PJ", "PR - XX", ",\"culturas\":\"não informado\"") + ","
                + "{\"nome_impresso\":\"Caixa\",\"tipo\":\"sem devedor\"}]";
        var d = ler(json).getFirst();
        assertThat(d.valores(TipoAtributo.UF)).containsExactly("PR");
        assertThat(d.valores(TipoAtributo.REGIAO)).containsExactly("PR - XX");
        assertThat(d.atributos(TipoAtributo.CULTURA)).isEmpty();
        assertThat(d.linhas().getFirst().ordem()).isEqualTo(3);
        assertThat(d.linhas().getFirst().fonte().pagina()).isEqualTo(12);
        assertThat(d.nomes()).hasSize(1);
        assertThat(d.codigos()).isEmpty();
    }

    @Test
    void recusaOQueNaoTemFonteOuForma() {
        assertThatThrownBy(() -> ler("{}")).hasMessageContaining("não é uma lista");
        assertThatThrownBy(() -> ler("[" + entrada("a", "PJ", "GO", "") + "," + entrada("a", "PJ", "GO", "") + "]"))
                .hasMessageContaining("Chave repetida");
        assertThatThrownBy(() -> ler("[" + entrada("a", "empresa", "GO", "") + "]"))
                .hasMessageContaining("Tipo desconhecido");
        assertThatThrownBy(() -> ler("[{\"chave\":\"a\",\"tipo\":\"PJ\"}]")).hasMessageContaining("sem nome");
        assertThatThrownBy(() -> ler("[{\"chave\":\"a\",\"nome_impresso\":\"A\",\"tipo\":\"PJ\"," + HISTORICO + "}]"))
                .hasMessageContaining("sem linha");
        assertThatThrownBy(() -> ler("["
                        + entrada("a", "PJ", "GO", "")
                                .replace("\"fontes\":[{\"documentoId\":1385016,\"pagina\":12}]", "\"fontes\":[]")
                        + "]"))
                .hasMessageContaining("sem fonte");
        assertThatThrownBy(() -> ler("[" + entrada("a", "PJ", "GO", "").replace("out/26", "out/2026") + "]"))
                .hasMessageContaining("mmm/aa");
        assertThatThrownBy(() -> ler(
                        "[" + entrada("a", "PJ", "GO", "").replace("\"documentoId\":1385016}]", "\"documentoId\":1}]")
                                + "]"))
                .hasMessageContaining("Sem o mês do relatório 1385016");
        assertThatThrownBy(() -> Inventario.ler("[".getBytes(StandardCharsets.UTF_8)))
                .hasMessageContaining("ilegível");
        assertThatThrownBy(() -> new Fonte(0, null, null, null)).hasMessageContaining("sem id");
        assertThatThrownBy(() -> new Fonte(1, 0, null, null)).hasMessageContaining("Página");
    }

    @Test
    void mesDoHistorico() {
        assertThat(Inventario.mes("jan/25")).isEqualTo(YearMonth.of(2025, 1));
        assertThat(Inventario.mes("dez/26")).isEqualTo(YearMonth.of(2026, 12));
        assertThatThrownBy(() -> Inventario.mes("xyz/26")).hasMessageContaining("mmm/aa");
        assertThatThrownBy(() -> Inventario.mes("out/2a")).hasMessageContaining("mmm/aa");
        assertThatThrownBy(() -> Inventario.mes("out")).isInstanceOf(RuntimeException.class);
    }

    @Test
    void localizadorDaFonte() {
        assertThat(new Fonte(1, 11, null, null).localizador()).isEqualTo("p. 11");
        assertThat(new Fonte(1, null, "LISTA[1]", null).localizador()).isEqualTo("LISTA[1]");
        assertThat(new Fonte(1, null, null, null).localizador()).isEmpty();
    }
}
