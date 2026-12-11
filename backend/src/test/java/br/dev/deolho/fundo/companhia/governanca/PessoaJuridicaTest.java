package br.dev.deolho.fundo.companhia.governanca;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PessoaJuridicaTest {
    /** Partes relacionadas e auditores dos FRE de 2023 a 2026 da camada funda, como vieram. */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "Itaú Unibanco S.A",
                "Itaú Unibanco S.A.",
                "O. E. Setubal S.A.",
                "Rudric ITH Participações Ltda",
                "Fundação Itaú",
                "Instituto Itaúsa",
                "Fundo NTS",
                "LD Celulose",
                "Léo Madeiras Máquinas e Ferragens",
                "Ligna Florestal Ltda",
                "Mysa S.A.",
                "Águas do Rio Investimentos S.A",
                "Banco Itaú BBA S. A.",
                "ITAU UNIBANCO S/A",
                "Cia. E. Johnston de Participações",
                "FUNBEP - Fundo de Pensão Multipatrocinado",
                "Credito Universitário II FIDC",
                "Municípios do RS (Rio Grande do Sul)",
                "BDO RCS Auditores Independentes - Sociedade Simples Limitada",
                "PRICEWATERHOUSECOOPERS AUDITORES INDEPENDENTES LTDA",
                "ERNST & YOUNG AUDITORES INDEPENDENTES S/S Ltda",
                "Ouro Verde Locação e Serviço S/A (Unidas)",
                "Corporación Quiport S.A.",
            })
    void empresasAparecem(String nome) {
        assertThat(PessoaJuridica.nomeVisivel(nome, null)).as(nome).isTrue();
        assertThat(PessoaJuridica.nomeVisivel(nome, "PJ")).as(nome).isTrue();
        assertThat(PessoaJuridica.nomeVisivel(nome, "")).as(nome).isTrue();
    }

    /**
     * Sem marca de pessoa jurídica: ficam omitidos. Os dois primeiros são pessoas físicas (o primeiro veio marcado "PJ"
     * no FRE de 2023 da Dexco); os outros são empresas sem marca no nome, o custo aceito da regra.
     */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "PESSOA FISICA 001 e PESSOA FISICA 002",
                "Maria de Sá",
                "João da Silva",
                "VLT x Invepar",
                "Motiva x ViaRio",
                "Liquigás",
                "",
                "   ",
            })
    void semMarcaFicaOmitido(String nome) {
        assertThat(PessoaJuridica.nomeVisivel(nome, "PJ")).as(nome).isFalse();
        assertThat(PessoaJuridica.nomeVisivel(nome, null)).as(nome).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PF", "pf", " PF "})
    void marcadoComoPessoaFisicaNuncaAparece(String tipo) {
        assertThat(PessoaJuridica.nomeVisivel("Fulano Participações Ltda", tipo))
                .isFalse();
    }

    @org.junit.jupiter.api.Test
    void marcaSoComoPalavraInteira() {
        assertThat(PessoaJuridica.nomeVisivel(null, null)).isFalse();
        // "sa" sem ponto não é marca (sobrenome Sá); "S.A" e "SA." com ponto são
        assertThat(PessoaJuridica.nomeVisivel("Alguma Coisa SA", null)).isFalse();
        assertThat(PessoaJuridica.nomeVisivel("Alguma Coisa S.A", null)).isTrue();
        // palavra contida em outra não conta
        assertThat(PessoaJuridica.nomeVisivel("Bancoso Fundoso", null)).isFalse();
        assertThat(PessoaJuridica.nomeVisivel("Grupo BANCO", null)).isTrue();
        assertThat(PessoaJuridica.normalizar("ÁGUAS Ção")).isEqualTo("aguas cao");
    }
}
