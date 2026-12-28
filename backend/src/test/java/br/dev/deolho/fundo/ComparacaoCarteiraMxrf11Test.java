package br.dev.deolho.fundo;

import static br.dev.deolho.fundo.ComparacaoCarteiraMxrf11.Estado.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ComparacaoCarteiraMxrf11Test {
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void separaZeroDeclaradoDeSaldoDesconhecido() throws Exception {
        var de = dados(posicao("24A1234567", 1, "0") + "," + posicao("24B1234567", 2, "2"));
        var ate = dados(posicao("24A1234567", 1, "4") + "," + posicao("24B1234567", 2, "0") + ","
                + posicao("24C1234567", 3, "5"));
        var r = ComparacaoCarteiraMxrf11.comparar(de, ate, new BigDecimal("2"), new BigDecimal("9"));

        assertThat(r.linhas())
                .extracting(ComparacaoCarteiraMxrf11.Linha::estado)
                .containsExactly(ENTRADA_DE_SALDO, SAIDA_DE_SALDO, ENTRADA_NO_CONJUNTO_IDENTIFICADO);
        assertThat(r.linhas())
                .extracting(ComparacaoCarteiraMxrf11.Linha::variacaoSaldoReais)
                .containsExactly(new BigDecimal("4"), new BigDecimal("-2"), null);
        assertThat(r.variacaoComparavelReais()).isEqualByComparingTo("2");
        assertThat(r.variacaoTotalCriCraReais()).isEqualByComparingTo("7");
    }

    @Test
    void mesmoCodigoComChaveDivergenteNaoComparaSaldo() throws Exception {
        var de = dados(posicao("24A1234567", 1, "1") + "," + posicao("24B1234567", 2, "2"));
        var ate = dados(posicao("24A1234567", 3, "4"));

        var r = ComparacaoCarteiraMxrf11.comparar(de, ate, new BigDecimal("3"), new BigDecimal("4"));
        assertThat(r.linhas())
                .extracting(ComparacaoCarteiraMxrf11.Linha::estado)
                .containsExactly(CHAVE_DIVERGENTE, SAIDA_NO_CONJUNTO_IDENTIFICADO);
        assertThat(r.linhas())
                .allSatisfy(l -> assertThat(l.variacaoSaldoReais()).isNull());
        assertThat(r.codigosComparaveis()).isZero();
        assertThat(r.variacaoComparavelReais()).isNull();
    }

    private JsonNode dados(String posicoes) throws Exception {
        return json.readTree("""
                {"posicoes":[%s],"linhas_relatorio_sem_ligacao":[]}
                """
                .formatted(posicoes));
    }

    private static String posicao(String codigo, int serie, String valor) {
        return """
                {"codigo_associado":"%s", "chave":["10608405000160",1,%d], "valor_fii_reais":"%s",
                 "registro_fii":2,"estado":"associacao_inequivoca","codigos_registro":["%s"],
                 "linhas_relatorio":[{"pagina":11,"linha":6}],
                 "provas_registro":[{"registro_geral":2,"registro_classe":3,"versao":1,"certificado":"sintetico"}]}
                """
                .formatted(codigo, serie, valor, codigo);
    }
}
