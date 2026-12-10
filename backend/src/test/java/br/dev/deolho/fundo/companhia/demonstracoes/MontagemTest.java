package br.dev.deolho.fundo.companhia.demonstracoes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.companhia.Base;
import br.dev.deolho.fundo.companhia.EntregaDfp;
import br.dev.deolho.fundo.companhia.Escala;
import br.dev.deolho.fundo.companhia.Formulario;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MontagemTest {
    static final String AEGEA = "08827501000158";
    static final LocalDate REF = LocalDate.of(2025, 12, 31);

    static EntregaDfp entrega(String cnpj, int versao, long id, int linha) {
        return new EntregaDfp(
                cnpj,
                REF,
                versao,
                "AEGEA",
                "023396",
                id,
                LocalDate.of(2026, 4, 10 + versao),
                "http://www.rad.cvm.gov.br/x?d=" + id,
                "dfp_cia_aberta_2025.csv",
                linha);
    }

    static ContaLida conta(String cnpj, int versao, int linha, String codigo, String valor) {
        return new ContaLida(
                "dfp_cia_aberta_DRE_con_2025.csv",
                linha,
                Formulario.DFP,
                Quadro.DRE,
                Base.CONSOLIDADO,
                cnpj,
                REF,
                versao,
                Coluna.ULTIMO,
                LocalDate.of(2025, 1, 1),
                REF,
                null,
                codigo,
                "Conta " + codigo,
                new BigDecimal(valor),
                Escala.MIL,
                true);
    }

    @Test
    void indiceComTodasAsVersoesEContasSoDaUltima() {
        var r = Montagem.montar(
                List.of(entrega(AEGEA, 2, 156163, 3), entrega(AEGEA, 1, 156154, 2)),
                List.of(conta(AEGEA, 2, 10, "3.11", "1280100"), conta(AEGEA, 2, 11, "3.11.01", "712952")));
        assertThat(r.entregas()).extracting(EntregaDfp::versao).containsExactly(1, 2);
        assertThat(r.documentos()).hasSize(1);
        var d = r.documentos().getFirst();
        assertThat(d.entrega().idDocumento()).isEqualTo(156163);
        assertThat(d.contas()).hasSize(2);
        assertThat(d.conteudoSha256()).matches("[0-9a-f]{64}");
        assertThat(r.recusas()).isEmpty();
    }

    @Test
    void versaoRepetidaNoIndiceEContasSemIndiceSaoRecusadas() {
        var outra = "61532644000115";
        var r = Montagem.montar(
                List.of(entrega(AEGEA, 1, 1, 5), entrega(AEGEA, 1, 2, 4), entrega(outra, 1, 3, 6)),
                List.of(
                        conta(AEGEA, 1, 10, "3.11", "1"),
                        conta(outra, 2, 11, "3.11", "2"),
                        conta(outra, 1, 12, "3", "3")));
        assertThat(r.entregas()).extracting(EntregaDfp::cnpj).containsExactly(outra);
        assertThat(r.documentos()).hasSize(1);
        assertThat(r.documentos().getFirst().entrega().cnpj()).isEqualTo(outra);
        assertThat(r.recusas())
                .extracting(Recusa::motivo)
                .containsExactly(
                        "O índice tem 2 linhas para a mesma versão (linhas [4, 5]).",
                        "Contas sem linha correspondente no índice.");
        assertThat(r.recusas().getLast().chave().versao()).isEqualTo(2);
    }

    @Test
    void conteudoNaoDependeDeOrdemNemDeLinhaMasDeValor() {
        var a = conta(AEGEA, 2, 10, "3.11", "1280100");
        var b = conta(AEGEA, 2, 11, "3.11.01", "712952");
        var base = Montagem.conteudoSha256(List.of(a, b));
        var reordenado = new ArrayList<>(List.of(
                conta(AEGEA, 2, 99, "3.11.01", "712952.000"), conta(AEGEA, 2, 98, "3.11", "1280100.0000000000")));
        assertThat(Montagem.conteudoSha256(reordenado)).isEqualTo(base);
        assertThat(Montagem.conteudoSha256(List.of(a, conta(AEGEA, 2, 11, "3.11.01", "712953"))))
                .isNotEqualTo(base);
        assertThat(Montagem.conteudoSha256(List.of(a))).isNotEqualTo(base);
    }

    @Test
    void documentoSemContasNaoExiste() {
        assertThatThrownBy(() -> new DocumentoLido(entrega(AEGEA, 1, 1, 2), List.of(), "x"))
                .hasMessage("documento sem contas");
    }
}
