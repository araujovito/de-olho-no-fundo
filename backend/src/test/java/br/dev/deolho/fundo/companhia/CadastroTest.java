package br.dev.deolho.fundo.companhia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class CadastroTest {
    private static RegistroCadastro registro(int linha, String cnpj, String sit, String categoria, String mercado) {
        return new RegistroCadastro(linha, cnpj, Cnpj.normalizar(cnpj), "X S.A.", "1", null, sit, categoria, mercado);
    }

    @Test
    void recorteRealTemSeteCompanhiasNoCriterioUmaPorCnpj() {
        var cadastro = LeitorCadastro.ler(Recorte.texto("cad_cia_aberta.csv"));
        assertThat(cadastro).hasSize(13);
        var universo = Universo.selecionar(cadastro);
        assertThat(universo).extracting(RegistroCadastro::cnpj).containsExactlyInAnyOrderElementsOf(Recorte.UNIVERSO);
        // A Petrobras tem duas linhas (balcão organizado e bolsa); a de bolsa é a origem
        var petrobras = universo.stream()
                .filter(r -> r.cnpj().equals(Recorte.PETROBRAS))
                .findFirst()
                .orElseThrow();
        assertThat(petrobras.linha()).isEqualTo(13);
        assertThat(petrobras.cnpjInformado()).isEqualTo("33.000.167/0001-01");
        assertThat(petrobras.denominacaoSocial()).isEqualTo("PETRÓLEO BRASILEIRO S.A. - PETROBRAS");
        assertThat(petrobras.codigoCvm()).isEqualTo("9512");
        assertThat(petrobras.setorAtividade()).isEqualTo("Petróleo e Gás");
        assertThat(petrobras.tipoMercado()).isEqualTo("BOLSA");
        assertThat(petrobras.situacao()).isEqualTo("ATIVO");
        assertThat(petrobras.categoriaRegistro()).isEqualTo("Categoria A");
    }

    @Test
    void campoVazioViraNulo() {
        var cadastro = LeitorCadastro.ler(Recorte.texto("cad_cia_aberta.csv"));
        var votorantim = cadastro.stream()
                .filter(r -> r.cnpj().equals("59588111000103"))
                .findFirst()
                .orElseThrow();
        assertThat(votorantim.tipoMercado()).isEmpty();
        assertThat(LeitorCadastro.vazioNulo("")).isNull();
        assertThat(LeitorCadastro.vazioNulo("Bancos")).isEqualTo("Bancos");
    }

    @Test
    void criterioExigeOsTresCampos() {
        assertThat(Universo.noCriterio(registro(2, "33000167000101", "ATIVO", "Categoria A", "BOLSA")))
                .isTrue();
        assertThat(Universo.noCriterio(registro(2, "33000167000101", "CANCELADA", "Categoria A", "BOLSA")))
                .isFalse();
        assertThat(Universo.noCriterio(registro(2, "33000167000101", "ATIVO", "Categoria B", "BOLSA")))
                .isFalse();
        assertThat(Universo.noCriterio(registro(2, "33000167000101", "ATIVO", "Categoria A", "BALCÃO ORGANIZADO")))
                .isFalse();
    }

    @Test
    void cnpjDuasVezesNoCriterioOuInvalidoRecusaOCadastro() {
        var duas = List.of(
                registro(2, "33000167000101", "ATIVO", "Categoria A", "BOLSA"),
                registro(3, "33.000.167/0001-01", "ATIVO", "Categoria A", "BOLSA"));
        assertThatThrownBy(() -> Universo.selecionar(duas))
                .hasMessage("CNPJ 33000167000101 satisfaz o critério em mais de uma linha do cadastro");
        var invalido = List.of(registro(7, "33000167000102", "ATIVO", "Categoria A", "BOLSA"));
        assertThatThrownBy(() -> Universo.selecionar(invalido))
                .hasMessage("CNPJ inválido na linha 7 do cadastro: 33000167000102");
        // fora do critério, um CNPJ inválido não importa
        assertThat(Universo.selecionar(List.of(registro(7, "x", "CANCELADA", "", ""))))
                .isEmpty();
    }
}
