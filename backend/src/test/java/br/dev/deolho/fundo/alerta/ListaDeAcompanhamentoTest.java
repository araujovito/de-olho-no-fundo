package br.dev.deolho.fundo.alerta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.fundosnet.OrigemFundosNet;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ListaDeAcompanhamentoTest {
    private static final String CODIGO =
            """
            {"codigo": "CRA022007KK", "descricao": "d", "criterios": ["INADIMPLENCIA_DOCUMENTADA"],
             "evidencia": "https://fnet.bmfbovespa.com.br/x", "desde": "2026-11-18",
             "origens": [{"tipo": "CERTIFICADO", "idFundosNet": "9082", "cnpj": "02773542000122", "nome": "CRA"},
                         {"tipo": "EMISSORA", "cnpj": "02773542000122", "nome": "Opea"}]}
            """;

    private static ListaDeAcompanhamento ler(String json) throws IOException {
        return ListaDeAcompanhamento.ler(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    private static String lista(String... codigos) {
        return "{\"criterio\": \"c\", \"codigos\": [" + String.join(",", codigos) + "]}";
    }

    @Test
    void aListaVersionadaCarregaComOCraDaCopagri() throws Exception {
        try (var entrada = getClass().getResourceAsStream("/alertas/acompanhamento.json")) {
            var lista = ListaDeAcompanhamento.ler(entrada);
            var cra = lista.codigos().getFirst();
            assertThat(cra.codigo()).isEqualTo("CRA022007KK");
            assertThat(cra.desde()).isEqualTo(LocalDate.of(2026, 11, 18));
            assertThat(cra.origens())
                    .extracting(o -> o.fundosNet().chave())
                    .containsExactly("certificado:9082", "emissora:02773542000122", "fundo:42479593000160");
            assertThat(cra.origens())
                    .extracting(ListaDeAcompanhamento.Origem::cnpj)
                    .containsExactly("02773542000122", "02773542000122", "42479593000160");
        }
    }

    @Test
    void leCodigoCriteriosEOrigens() throws Exception {
        var lista = ler(lista(CODIGO));
        assertThat(lista.criterio()).isEqualTo("c");
        var c = lista.codigos().getFirst();
        assertThat(c.criterios()).containsExactly(ListaDeAcompanhamento.Criterio.INADIMPLENCIA_DOCUMENTADA);
        assertThat(c.origens().get(0).fundosNet())
                .isEqualTo(new OrigemFundosNet(OrigemFundosNet.Tipo.CERTIFICADO, "9082"));
        assertThat(c.origens().get(1).fundosNet())
                .isEqualTo(new OrigemFundosNet(OrigemFundosNet.Tipo.EMISSORA, "02773542000122"));
        assertThat(c.origens().get(1).nome()).isEqualTo("Opea");
    }

    @Test
    void criteriosNaOrdemDoArquivo() throws Exception {
        // as duas ordens: um Set sem ordem definida devolve as duas iguais, e uma delas difere do arquivo
        var inad = ListaDeAcompanhamento.Criterio.INADIMPLENCIA_DOCUMENTADA;
        var venc = ListaDeAcompanhamento.Criterio.VENCIDO_SEM_LIQUIDACAO_CONFIRMADA;
        var umaOrdem = ler(lista(CODIGO.replace(
                "[\"INADIMPLENCIA_DOCUMENTADA\"]",
                "[\"INADIMPLENCIA_DOCUMENTADA\", \"VENCIDO_SEM_LIQUIDACAO_CONFIRMADA\"]")));
        var outra = ler(lista(CODIGO.replace(
                "[\"INADIMPLENCIA_DOCUMENTADA\"]",
                "[\"VENCIDO_SEM_LIQUIDACAO_CONFIRMADA\", \"INADIMPLENCIA_DOCUMENTADA\"]")));
        assertThat(umaOrdem.codigos().getFirst().criterios()).containsExactly(inad, venc);
        assertThat(outra.codigos().getFirst().criterios()).containsExactly(venc, inad);
        assertThatThrownBy(() -> outra.codigos().getFirst().criterios().add(inad))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void origemCompartilhadaPorDoisCodigosEhListadaUmaVez() throws Exception {
        var lista = ler(lista(CODIGO, CODIGO.replace("CRA022007KK", "CRA023006BT")));
        var porOrigem = lista.porOrigem();
        assertThat(porOrigem).hasSize(2);
        assertThat(porOrigem.values()).allSatisfy(cs -> assertThat(cs)
                .extracting(ListaDeAcompanhamento.Codigo::codigo)
                .containsExactly("CRA022007KK", "CRA023006BT"));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "\"codigo\": \"CRA022007KK\"|\"codigo\": \"cra022007kk\"|código fora do padrão",
                "\"codigo\": \"CRA022007KK\"|\"codigo\": \"CRA-22\"|código fora do padrão",
                "INADIMPLENCIA_DOCUMENTADA|CARTEIRA_PESSOAL|critério desconhecido",
                "\"criterios\": [\"INADIMPLENCIA_DOCUMENTADA\"]|\"criterios\": []|'criterios'",
                "https://fnet|http://fnet|https",
                "2026-11-18|18/11/2026|aaaa-mm-dd",
                "\"tipo\": \"EMISSORA\"|\"tipo\": \"PESSOA\"|tipo de origem desconhecido",
                "\"idFundosNet\": \"9082\", |\"idFundosNet\": \"02773542000122\", |id de certificado",
                "\"cnpj\": \"02773542000122\", \"nome\": \"Opea\"|\"cnpj\": \"2773542000122\", \"nome\": \"Opea\"|CNPJ",
                "\"descricao\": \"d\"|\"descricao\": \" \"|'descricao'",
                "\"idFundosNet\": \"9082\", |\"idFundosNet\": 9082, |'idFundosNet'",
            })
    void campoInvalidoImpedeALeitura(String de, String para, String mensagem) {
        assertThatThrownBy(() -> ler(lista(CODIGO.replace(de, para))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(mensagem);
    }

    @Test
    void listaSemCriterioSemCodigosOuComCodigoRepetidoEhRecusada() {
        assertThatThrownBy(() -> ler("{\"codigos\": [" + CODIGO + "]}")).hasMessageContaining("'criterio'");
        assertThatThrownBy(() -> ler("{\"criterio\": \"c\", \"codigos\": []}")).hasMessageContaining("'codigos'");
        assertThatThrownBy(() -> ler(lista(CODIGO, CODIGO))).hasMessageContaining("código repetido");
        assertThatThrownBy(() -> ler("[]")).hasMessageContaining("vazia");
        assertThatThrownBy(() -> ler("{")).hasMessageContaining("JSON");
        assertThatThrownBy(() -> new ListaDeAcompanhamento(" ", java.util.List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ListaDeAcompanhamento("c", java.util.List.of()))
                .hasMessageContaining("sem códigos");
    }
}
