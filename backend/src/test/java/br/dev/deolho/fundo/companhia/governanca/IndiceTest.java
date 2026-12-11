package br.dev.deolho.fundo.companhia.governanca;

import static br.dev.deolho.fundo.companhia.governanca.RecorteGovernanca.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

class IndiceTest {
    @Test
    void freComAsDuasVersoesDaItausa() {
        var nome = Formulario.FRE.indice(2026);
        var indice = Indice.ler(Formulario.FRE, nome, texto(nome), PEDIDAS);
        assertThat(indice.recusas()).isEmpty();
        assertThat(indice.documentos()).hasSize(5);
        var itausa = indice.documentos().stream()
                .filter(d -> d.chave().cnpj().equals(ITAUSA))
                .toList();
        assertThat(itausa).extracting(d -> d.chave().versao()).containsExactly(1, 2);
        var v2 = itausa.get(1);
        assertThat(v2.idDocumento()).isEqualTo("159348");
        assertThat(v2.dataEntrega()).isEqualTo(LocalDate.of(2026, 7, 3));
        assertThat(v2.chave().dataReferencia()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(v2.link()).endsWith("NumeroSequencialDocumento=159348");
        assertThat(v2.nome()).isEqualTo("ITAÚSA S.A.");
        assertThat(v2.tipoApresentacao()).isNull();
        assertThat(v2.arquivo()).isEqualTo("fre_cia_aberta_2026.csv");
        assertThat(v2.linha()).isGreaterThan(1);
        assertThat(v2.conteudo()).contains("159348").doesNotContain("fre_cia_aberta_2026.csv");
    }

    @Test
    void vlmoUsaOProtocoloEATipoDeApresentacao() {
        var nome = Formulario.VLMO.indice(2026);
        var indice = Indice.ler(Formulario.VLMO, nome, texto(nome), Set.of(ITAUSA));
        assertThat(indice.documentos()).hasSize(10);
        var janeiro = indice.documentos().getFirst();
        assertThat(janeiro.chave().dataReferencia()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(janeiro.idDocumento()).isEqualTo("007617IPE010120260147596766-49");
        assertThat(janeiro.tipoApresentacao()).isEqualTo("AP - Apresentação");
        assertThat(janeiro.link()).startsWith("https://www.rad.cvm.gov.br/");
    }

    @Test
    void duasEntregasComAMesmaVersaoSaoRecusadas() {
        var nome = Formulario.VLMO.indice(2026);
        var indice = Indice.ler(Formulario.VLMO, nome, texto(nome), Set.of(ITAUSA, DUPLICADA));
        assertThat(indice.documentos()).hasSize(10);
        assertThat(indice.recusas()).hasSize(1);
        var r = indice.recusas().getFirst();
        assertThat(r.chave()).isEqualTo(new Chave(Formulario.VLMO, DUPLICADA, LocalDate.of(2026, 1, 1), 1));
        assertThat(r.motivo()).contains("2 entregas").contains("linhas [");
    }

    @Test
    void cgvnEFca() {
        var cgvn = Indice.ler(Formulario.CGVN, "cgvn_cia_aberta_2026.csv", texto("cgvn_cia_aberta_2026.csv"), PEDIDAS);
        assertThat(cgvn.documentos()).extracting(Documento::idDocumento).containsExactlyInAnyOrder("159892", "159930");
        var fca = Indice.ler(Formulario.FCA, "fca_cia_aberta_2026.csv", texto("fca_cia_aberta_2026.csv"), PEDIDAS);
        assertThat(fca.documentos()).allMatch(d -> d.chave().formulario() == Formulario.FCA);
        assertThat(fca.documentos()).extracting(d -> d.chave().cnpj()).contains(ITAUSA, DEXCO);
    }

    @Test
    void nomesDosArquivos() {
        assertThat(Formulario.FRE.zip(2026)).isEqualTo("fre_cia_aberta_2026.zip");
        assertThat(Formulario.CGVN.arquivo("praticas", 2025)).isEqualTo("cgvn_cia_aberta_praticas_2025.csv");
        assertThat(Formulario.VLMO.indice(2024)).isEqualTo("vlmo_cia_aberta_2024.csv");
    }

    private static final String CABECALHO =
            "CNPJ_CIA;DT_REFER;VERSAO;DENOM_CIA;CD_CVM;CATEG_DOC;ID_DOC;DT_RECEB;LINK_DOC\r\n";

    private static String linha(String versao, String id, String link) {
        return "61.532.644/0001-15;2026-12-31;" + versao + ";ITAÚSA S.A.;007617;FRE WEB;" + id + ";2026-05-29;" + link
                + "\r\n";
    }

    @Test
    void recusasDoArquivo() {
        var ok = "http://www.rad.cvm.gov.br/x";
        assertThatThrownBy(() -> Indice.ler(Formulario.FRE, "f.csv", CABECALHO + linha("0", "1", ok), PEDIDAS))
                .hasMessageContaining("versão inválida");
        assertThatThrownBy(() -> Indice.ler(Formulario.FRE, "f.csv", CABECALHO + linha("1", "1", "ftp://x"), PEDIDAS))
                .hasMessageContaining("link inválido");
        assertThatThrownBy(() -> Indice.ler(Formulario.FRE, "f.csv", CABECALHO + linha("1", "", ok), PEDIDAS))
                .hasMessageContaining("sem identificador");
        assertThatThrownBy(() -> Indice.ler(Formulario.FRE, "f.csv", "CNPJ_CIA;DT_REFER\r\n", PEDIDAS))
                .hasMessageContaining("sem a coluna VERSAO");
        assertThatThrownBy(() -> Indice.ler(Formulario.FRE, "f.csv", "", PEDIDAS))
                .hasMessageContaining("CSV vazio");
        assertThatThrownBy(() -> Indice.ler(Formulario.FRE, "f.csv", CABECALHO + "a;b\r\n", PEDIDAS))
                .hasMessageContaining("Linha 2 de f.csv tem 2 colunas");
        assertThatThrownBy(() -> Indice.ler(Formulario.FRE, "f.csv", "A;A\r\n", PEDIDAS))
                .hasMessageContaining("Coluna repetida");
        // outra companhia e CNPJ inválido ficam de fora sem recusar
        var outra = Indice.ler(
                Formulario.FRE,
                "f.csv",
                CABECALHO
                        + linha("1", "1", ok).replace("61.532.644/0001-15", "00.000.000/0001-91")
                        + linha("1", "1", ok).replace("61.532.644/0001-15", "x"),
                PEDIDAS);
        assertThat(outra.documentos()).isEmpty();
        // https também é aceito
        assertThat(Indice.ler(Formulario.FRE, "f.csv", CABECALHO + linha("1", "9", "https://a"), PEDIDAS)
                        .documentos())
                .hasSize(1);
    }
}
