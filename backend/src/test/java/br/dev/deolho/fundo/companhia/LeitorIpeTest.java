package br.dev.deolho.fundo.companhia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LeitorIpeTest {
    private static final String ARQUIVO = "ipe_cia_aberta_2025.csv";
    private static final String BEMOBI = "09042817000105";
    private static final String CABECALHO =
            "CNPJ_Companhia;Nome_Companhia;Codigo_CVM;Data_Referencia;Categoria;Tipo;Especie;Assunto;Data_Entrega;Tipo_Apresentacao;Protocolo_Entrega;Versao;Link_Download\r\n";
    private static final String LINK = "https://www.rad.cvm.gov.br/ENET/frmDownloadDocumento.aspx?numSequencia=1";

    private static String linha(String categoria, String versao, String protocolo, String link) {
        return "33.000.167/0001-01;PETROBRAS;9512;2025-02-20;" + categoria + ";;;Assunto;2025-02-20;AP - Apresentação;"
                + protocolo + ";" + versao + ";" + link + "\r\n";
    }

    @Test
    void recorteSoComFatosEComunicadosDoUniverso() {
        var docs = LeitorIpe.ler(ARQUIVO, Recorte.texto(ARQUIVO), Recorte.UNIVERSO);
        // fora: o BRB e a Bemobi (fora do universo do recorte) e o aviso aos debenturistas da Petrobras
        assertThat(docs).hasSize(15);
        assertThat(docs).extracting(DocumentoIpe::linha).doesNotContain(2, 5, 6);
        assertThat(docs).extracting(DocumentoIpe::categoria).containsOnly("Fato Relevante", "Comunicado ao Mercado");
        assertThat(docs.stream().filter(d -> d.cnpj().equals(Recorte.BRADESCO))).hasSize(8);
        assertThat(LeitorIpe.arquivo(2026)).isEqualTo("ipe_cia_aberta_2026.csv");
    }

    @Test
    void camposComoVieram() {
        var docs = LeitorIpe.ler(ARQUIVO, Recorte.texto(ARQUIVO), Recorte.UNIVERSO);
        var gnl = docs.stream().filter(d -> d.linha() == 9).findFirst().orElseThrow();
        assertThat(gnl)
                .isEqualTo(new DocumentoIpe(
                        Recorte.PETROBRAS,
                        "9512",
                        "PETRÓLEO BRASILEIRO S.A. - PETROBRAS",
                        LocalDate.of(2025, 2, 20),
                        LocalDate.of(2025, 2, 20),
                        "Comunicado ao Mercado",
                        "Outros Comunicados Não Considerados Fatos Relevantes",
                        null,
                        "Petrobras firma contrato de compra e venda de GNL com a companhia britânica Centrica",
                        "AP - Apresentação",
                        "009512IPE200220250104570805-02",
                        1,
                        "https://www.rad.cvm.gov.br/ENET/frmDownloadDocumento.aspx?Tela=ext&descTipo=IPE&CodigoInstituicao=1&numProtocolo=1337188&numSequencia=861914&numVersao=1",
                        ARQUIVO,
                        9));
        // mesmo protocolo, outro documento e outro link
        var outro = docs.stream().filter(d -> d.linha() == 10).findFirst().orElseThrow();
        assertThat(outro.protocolo()).isEqualTo(gnl.protocolo());
        assertThat(outro.link()).isNotEqualTo(gnl.link());
        // fato relevante sem tipo; comunicado sem assunto, com espécie
        var fato = docs.stream().filter(d -> d.linha() == 11).findFirst().orElseThrow();
        assertThat(fato.tipo()).isNull();
        assertThat(fato.versao()).isEqualTo(2);
        assertThat(fato.tipoApresentacao()).isEqualTo("RE - Reapresentação Espontânea");
        var semAssunto = docs.stream().filter(d -> d.linha() == 8).findFirst().orElseThrow();
        assertThat(semAssunto.assunto()).isNull();
        assertThat(semAssunto.especie()).startsWith("Declaração de Alienação");
        // a TIM entregou a apresentação um dia antes da data de referência que informou
        var tim = docs.stream().filter(d -> d.linha() == 3).findFirst().orElseThrow();
        assertThat(tim.dataEntrega()).isBefore(tim.dataReferencia());
    }

    @Test
    void aspasNoAssuntoFicamComoVieram() {
        var universo = new HashSet<>(Recorte.UNIVERSO);
        universo.add(BEMOBI);
        var bemobi = LeitorIpe.ler(ARQUIVO, Recorte.texto(ARQUIVO), universo).stream()
                .filter(d -> d.cnpj().equals(BEMOBI))
                .findFirst()
                .orElseThrow();
        assertThat(bemobi.assunto()).startsWith("A subsidiária Bemobi Paytech Ltda. (\"Paytech\") celebrou");
    }

    @Test
    void linkRepetidoRecusaOArquivo() {
        var texto =
                CABECALHO + linha("Fato Relevante", "1", "P1", LINK) + linha("Comunicado ao Mercado", "1", "P2", LINK);
        assertThatThrownBy(() -> LeitorIpe.ler("i.csv", texto, Set.of(Recorte.PETROBRAS)))
                .hasMessage("Linha 3 de i.csv: link repetido da linha 2");
        // de outra categoria ou de fora do universo, a repetição não importa
        var outra = CABECALHO + linha("Fato Relevante", "1", "P1", LINK) + linha("Assembleia", "1", "P2", LINK);
        assertThat(LeitorIpe.ler("i.csv", outra, Set.of(Recorte.PETROBRAS))).hasSize(1);
        assertThat(LeitorIpe.ler("i.csv", texto, Set.of())).isEmpty();
    }

    @Test
    void versaoProtocoloLinkEDatasInvalidosRecusamOArquivo() {
        var universo = Set.of(Recorte.PETROBRAS);
        assertThatThrownBy(() -> LeitorIpe.ler("i.csv", CABECALHO + linha("Fato Relevante", "0", "P", LINK), universo))
                .hasMessage("Linha 2 de i.csv: versão, protocolo ou link inválidos");
        assertThatThrownBy(() -> LeitorIpe.ler("i.csv", CABECALHO + linha("Fato Relevante", "1", "", LINK), universo))
                .hasMessage("Linha 2 de i.csv: versão, protocolo ou link inválidos");
        assertThatThrownBy(() ->
                        LeitorIpe.ler("i.csv", CABECALHO + linha("Fato Relevante", "1", "P", "http://x"), universo))
                .hasMessage("Linha 2 de i.csv: versão, protocolo ou link inválidos");
        assertThatThrownBy(() -> LeitorIpe.ler("i.csv", CABECALHO + linha("Fato Relevante", "x", "P", LINK), universo))
                .hasMessageStartingWith("Linha 2 de i.csv");
        var dataErrada = CABECALHO + linha("Fato Relevante", "1", "P", LINK).replace("2025-02-20;F", "20/02/2025;F");
        assertThatThrownBy(() -> LeitorIpe.ler("i.csv", dataErrada, universo))
                .hasMessageStartingWith("Linha 2 de i.csv");
        assertThat(LeitorIpe.ler("i.csv", CABECALHO + linha("Fato Relevante", "1", "P", LINK), universo))
                .singleElement()
                .satisfies(d -> assertThat(d.versao()).isEqualTo(1));
        assertThatThrownBy(() -> LeitorIpe.ler("i.csv", "CNPJ_Companhia;Categoria\r\n", universo))
                .hasMessage("Cabeçalho de i.csv sem a coluna Nome_Companhia");
    }

    @Test
    void conteudoIgnoraArquivoELinhaEMudaComQualquerCampo() {
        var d = LeitorIpe.ler(ARQUIVO, Recorte.texto(ARQUIVO), Recorte.UNIVERSO).getFirst();
        var deslocado = new DocumentoIpe(
                d.cnpj(),
                d.codigoCvm(),
                "OUTRO NOME",
                d.dataReferencia(),
                d.dataEntrega(),
                d.categoria(),
                d.tipo(),
                d.especie(),
                d.assunto(),
                d.tipoApresentacao(),
                d.protocolo(),
                d.versao(),
                d.link(),
                "outro.csv",
                999);
        assertThat(deslocado.conteudo()).isEqualTo(d.conteudo());
        var outroAssunto = new DocumentoIpe(
                d.cnpj(),
                d.codigoCvm(),
                d.denominacao(),
                d.dataReferencia(),
                d.dataEntrega(),
                d.categoria(),
                d.tipo(),
                d.especie(),
                d.assunto() + ".",
                d.tipoApresentacao(),
                d.protocolo(),
                d.versao(),
                d.link(),
                d.arquivo(),
                d.linha());
        assertThat(outroAssunto.conteudo()).isNotEqualTo(d.conteudo());
        assertThat(d.conteudo())
                .isEqualTo(String.join(
                        "|",
                        d.cnpj(),
                        d.dataReferencia().toString(),
                        d.dataEntrega().toString(),
                        d.categoria(),
                        String.valueOf(d.tipo()),
                        String.valueOf(d.especie()),
                        String.valueOf(d.assunto()),
                        d.tipoApresentacao(),
                        d.protocolo(),
                        String.valueOf(d.versao()),
                        d.link()));
    }
}
