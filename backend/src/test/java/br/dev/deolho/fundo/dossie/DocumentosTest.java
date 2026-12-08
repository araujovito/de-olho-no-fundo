package br.dev.deolho.fundo.dossie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.dossie.Documentos.SituacaoFundosNet;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DocumentosTest {
    private static final Documentos.Leitura LEITURA = Recortes.leitura();

    private static List<Evento> eventos(String chave) {
        return LEITURA.eventos().stream().filter(e -> e.chave().equals(chave)).toList();
    }

    private static Evento evento(String chave, TipoEvento tipo) {
        return eventos(chave).stream().filter(e -> e.tipo() == tipo).findFirst().orElseThrow();
    }

    @Test
    void ligaPorCodigoEListaQuemFicaForaDoInventario() {
        assertThat(LEITURA.foraDoInventario()).containsExactly("Agrológica (CRA02200ENW)");
        assertThat(LEITURA.buscas().keySet())
                .containsExactlyInAnyOrder(
                        "hohl",
                        "dacalda",
                        "agronorte",
                        "leal",
                        "copagri",
                        "nativa",
                        "solinftec",
                        "portalagro",
                        "terrafortecmaa",
                        "morroverde",
                        "comber",
                        "alibem",
                        "solubio");
        assertThat(LEITURA.buscas().get("hohl").situacao()).isEqualTo(SituacaoFundosNet.LOCALIZADO);
        assertThat(LEITURA.buscas().get("leal").situacao()).isEqualTo(SituacaoFundosNet.NAO_LOCALIZADO);
        assertThat(LEITURA.buscas().get("solinftec").situacao()).isEqualTo(SituacaoFundosNet.NAO_LOCALIZADO);
        assertThat(LEITURA.buscas().get("solinftec").nota()).contains("não localizada");
        assertThat(LEITURA.emissoes()).anySatisfy(e -> {
            assertThat(e.chave()).isEqualTo("dacalda");
            assertThat(e.idFundo()).isEqualTo(9964);
            assertThat(e.descricao()).contains("DACALDA");
        });
        assertThat(eventos("solinftec")).isEmpty();
    }

    @Test
    void dacaldaTemOInformeAdimplenteEOsFatosDeNovembroComADataDoFato() {
        var informe = evento("dacalda", TipoEvento.ADIMPLENTE_INFORMADO);
        assertThat(informe.codigo()).isEqualTo("CRA02200AYH");
        assertThat(informe.dataBase()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(informe.dataDocumento()).isEqualTo(LocalDate.of(2026, 11, 27));
        assertThat(informe.documentoId()).isEqualTo(1394661);
        assertThat(informe.rotuloDocumento()).isEqualTo("Informe Mensal");
        assertThat(informe.informe().situacao()).isEqualTo("Adimplente");
        assertThat(informe.informe().vencimento()).isEqualTo(LocalDate.of(2028, 10, 19));
        assertThat(informe.informe().nota()).isNull();
        assertThat(informe.trecho()).contains("<Situacao>Adimplente</Situacao>");

        var va = evento("dacalda", TipoEvento.VENCIMENTO_ANTECIPADO);
        assertThat(va.dataFato()).isNull();
        assertThat(va.dataDocumento()).isEqualTo(LocalDate.of(2026, 11, 23));
        assertThat(va.dataBase()).isEqualTo(LocalDate.of(2026, 11, 23));
        assertThat(va.trecho())
                .isEqualTo("foi caracterizado o Evento de Vencimento Antecipado Automático das Notas Comerciais");
        assertThat(va.codigo()).isNull();
        var resgate = evento("dacalda", TipoEvento.RESGATE_ANTECIPADO);
        assertThat(resgate.dataFato()).isEqualTo(LocalDate.of(2026, 11, 24));
        assertThat(resgate.dataBase()).isEqualTo(LocalDate.of(2026, 11, 24));
        assertThat(resgate.observacao()).contains("efetivação não foi localizada");
        assertThat(resgate.link()).endsWith("id=1390449");
        // trecho da carta de set/2026 (documento do fundo, sem data de entrega): data-base da classificação
        var carta = eventos("dacalda").stream()
                .filter(e -> e.documentoId() == 1350030)
                .findFirst()
                .orElseThrow();
        assertThat(carta.tipo()).isEqualTo(TipoEvento.NAO_PAGAMENTO);
        assertThat(carta.dataDocumento()).isNull();
        assertThat(carta.dataBase()).isEqualTo(LocalDate.of(2026, 9, 30));
        assertThat(carta.rotuloDocumento()).isEqualTo("Carta do gestor 09/2026");
        assertThat(eventos("dacalda")).hasSize(6);
        assertThat(LEITURA.citados()).anySatisfy(c -> {
            assertThat(c.chave()).isEqualTo("dacalda");
            assertThat(c.documentoId()).isEqualTo(1385016);
            assertThat(c.trecho()).startsWith("tivemos o pagamento de juros e amortização");
            assertThat(c.motivo()).contains("não é um dos tipos");
            assertThat(c.dataDocumento()).isNull();
        });
    }

    @Test
    void agroNorteAdimplenteComVencidoNaoPagoDaEmissaoDeDuasSeries() {
        var informe = evento("agronorte", TipoEvento.ADIMPLENTE_INFORMADO);
        assertThat(informe.informe().direitosCreditoriosVencidosNaoPagos()).isEqualByComparingTo("90481279.17");
        assertThat(informe.informe().seriesDoInforme()).containsExactly("CRA0230060P", "CRA0230060Q");
        assertThat(informe.informe().nota()).startsWith("O Informe cobre 2 séries");
        assertThat(informe.trecho()).contains("<DirCredVencidosNaoPagos>90481279.17</DirCredVencidosNaoPagos>");
        // waiver e não pagamento a partir do mesmo trecho da ata 1270609
        assertThat(eventos("agronorte").stream().filter(e -> e.documentoId() == 1270609))
                .extracting(Evento::tipo)
                .containsExactly(TipoEvento.WAIVER, TipoEvento.NAO_PAGAMENTO);
    }

    @Test
    void informeSemXmlSaiDoJsonComANota() {
        var solubio = evento("solubio", TipoEvento.ADIMPLENTE_INFORMADO);
        assertThat(solubio.informe().nota()).startsWith("XML do Informe não lido");
        assertThat(solubio.informe().seriesDoInforme()).containsExactly("CRA024008C2");
        assertThat(solubio.informe().vencimento()).isEqualTo(LocalDate.of(2029, 8, 20));
        assertThat(solubio.informe().direitosCreditoriosVencidosNaoPagos()).isEqualByComparingTo("0");
        assertThat(solubio.dataBase()).isEqualTo(LocalDate.of(2026, 10, 31));
        assertThat(solubio.trecho())
                .isEqualTo(
                        "<CodigoNegociacaoMercadoSec>CRA024008C2</CodigoNegociacaoMercadoSec> … <Situacao>Adimplente</Situacao>");
    }

    @Test
    void copagriEmAtrasoEARecuperacaoJudicialNaDfDoFundo() {
        assertThat(evento("copagri", TipoEvento.EM_ATRASO).codigo()).isEqualTo("CRA022007KK");
        assertThat(eventos("copagri").stream().filter(e -> e.documentoId() == 1329258))
                .extracting(Evento::tipo)
                .containsExactlyInAnyOrder(TipoEvento.NAO_PAGAMENTO, TipoEvento.RECUPERACAO_JUDICIAL);
        // o trecho do Informe lido como "-" vira citado, não evento
        assertThat(LEITURA.citados()).anyMatch(c -> c.chave().equals("copagri") && c.documentoId() == 1396708);
        assertThat(evento("leal", TipoEvento.NAO_PAGAMENTO).dataBase()).isEqualTo(LocalDate.of(2026, 9, 30));
    }

    // ------------------------------------------------------------ casos de recusa, com um levantamento mínimo

    private static final String DOC =
            """
            {"gerado_em":"07/12/2026","devedores":[{"nome":"A Ltda.","codigos":["C1"],"situacao":"nota",
             "emissoes_fundosnet":[],"informes":[%s],
             "documentos":[{"id":10,"dataEntrega":"05/11/2026 10:00"}],
             "destaques":[{"id":10,"rotulo":"fato relevante","link":"https://x/10","trecho":"não pagou em 1º de novembro"}]}
            ],"documentos_do_fundo":[{"id":20,"tipo":"Carta","link":"https://x/20","destaques":["Texto da carta"]}]}
            """;
    private static final String INFORME =
            "{\"codigo\":\"C1\",\"id\":30,\"competencia\":\"2026-10-31\",\"dataEntrega\":\"20/11/2026 09:00\","
                    + "\"Situacao\":\"Em atraso\",\"link\":\"https://x/30\"}";
    private static final String CAB = Classificacao.CABECALHO + "\n";

    private static Documentos.Leitura ler(String doc, Map<String, List<String>> codigos, String csv) {
        return ler(doc, codigos, csv, Map.of());
    }

    private static Documentos.Leitura ler(
            String doc, Map<String, List<String>> codigos, String csv, Map<Long, byte[]> xmls) {
        return Documentos.ler(doc.getBytes(StandardCharsets.UTF_8), codigos, xmls, Classificacao.ler(csv));
    }

    @Test
    void levantamentoMinimoComCartaDoFundoEInformeSemXml() {
        var l = ler(
                DOC.formatted(INFORME),
                Map.of("a", List.of("C1")),
                CAB + "a;10;1;nao_pagamento;;;não pagou;\n" + "a;20;1;waiver;;2026-10-31;;Carta\n");
        assertThat(l.eventos()).hasSize(3);
        assertThat(l.eventos().getFirst().tipo()).isEqualTo(TipoEvento.EM_ATRASO);
        assertThat(l.eventos().getFirst().dataDocumento()).isEqualTo(LocalDate.of(2026, 11, 20));
        var fato = l.eventos().get(1);
        assertThat(fato.trecho()).isEqualTo("não pagou");
        assertThat(fato.dataBase()).isEqualTo(LocalDate.of(2026, 11, 5));
        assertThat(fato.link()).isEqualTo("https://x/10");
        var carta = l.eventos().get(2);
        assertThat(carta.trecho()).isEqualTo("Texto da carta");
        assertThat(carta.rotuloDocumento()).isEqualTo("Carta");
        assertThat(carta.dataBase()).isEqualTo(LocalDate.of(2026, 10, 31));
        assertThat(l.buscas().get("a").situacao()).isEqualTo(SituacaoFundosNet.LOCALIZADO);
        assertThat(l.buscas().get("a").nota()).isEqualTo("nota");
    }

    @Test
    void semInformeNemEmissaoONaoLocalizado() {
        var l = ler(DOC.formatted(""), Map.of("a", List.of("C1")), CAB + "a;10;1;-;;;;Pauta\n");
        assertThat(l.buscas().get("a").situacao()).isEqualTo(SituacaoFundosNet.NAO_LOCALIZADO);
        assertThat(l.eventos()).isEmpty();
        assertThat(l.citados()).hasSize(1);
        assertThat(l.citados().getFirst().dataDocumento()).isEqualTo(LocalDate.of(2026, 11, 5));
        assertThat(l.citados().getFirst().motivo()).isEqualTo("Pauta");
    }

    @Test
    void recusas() {
        var a = Map.of("a", List.of("C1"));
        assertThatThrownBy(() -> ler(DOC.formatted(""), a, CAB))
                .hasMessageContaining("sem classificação (chave|documento|ordem): [a|10|1]");
        assertThatThrownBy(() -> ler(DOC.formatted(""), a, CAB + "a;10;1;waiver;;;quitou;\n"))
                .hasMessageContaining("Recorte não está no trecho");
        assertThatThrownBy(() -> ler(DOC.formatted(""), a, CAB + "a;10;1;-;;;;x\na;20;2;waiver;;2026-10-01;;\n"))
                .hasMessageContaining("sem trecho correspondente: a|20|2");
        assertThatThrownBy(() -> ler(DOC.formatted(""), a, CAB + "a;10;1;-;;;;x\na;99;1;waiver;;2026-10-01;;\n"))
                .hasMessageContaining("sem trecho correspondente: a|99|1");
        assertThatThrownBy(() -> ler(DOC.formatted(""), a, CAB + "a;10;1;-;;;;x\nb;20;1;waiver;;2026-10-01;;\n"))
                .hasMessageContaining("fora do inventário: b");
        assertThatThrownBy(() -> ler(DOC.formatted(""), a, CAB + "a;10;1;-;;;;x\na;20;1;waiver;;;;\n"))
                .hasMessageContaining("precisa da data-base");
        assertThatThrownBy(() -> ler(DOC.formatted(""), Map.of("a", List.of("C1"), "b", List.of("C1", "C2")), CAB))
                .hasMessageContaining("em dois devedores");
        assertThatThrownBy(() -> ler("{}", a, CAB)).hasMessageContaining("sem a lista");
        assertThatThrownBy(() -> ler("{", a, CAB)).hasMessageContaining("ilegível");
        var dois = DOC.formatted("").replace("\"codigos\":[\"C1\"]", "\"codigos\":[\"C1\",\"C2\"]");
        var duas = new HashMap<String, List<String>>();
        duas.put("a", List.of("C1"));
        duas.put("b", List.of("C2"));
        assertThatThrownBy(() -> ler(dois, duas, CAB)).hasMessageContaining("ligam a");
        var repetido = DOC.formatted("")
                .replace(
                        "],\"documentos_do_fundo\"",
                        ",{\"nome\":\"B\",\"codigos\":[\"C1\"],\"informes\":[],\"emissoes_fundosnet\":[]}],\"documentos_do_fundo\"");
        assertThatThrownBy(() -> ler(repetido, a, CAB + "a;10;1;-;;;;x\n")).hasMessageContaining("Duas entradas");
    }

    @Test
    void situacaoDoXmlDiferenteDoLevantamentoRecusa() {
        var xml = Recortes.devedores("1396708.xml"); // Copagri, Em atraso
        var informe = INFORME.replace("\"codigo\":\"C1\"", "\"codigo\":\"CRA022007KK\"")
                .replace("Em atraso", "Adimplente");
        var doc = DOC.formatted(informe).replace("\"codigos\":[\"C1\"]", "\"codigos\":[\"CRA022007KK\"]");
        assertThatThrownBy(
                        () -> ler(doc, Map.of("a", List.of("CRA022007KK")), CAB + "a;10;1;-;;;;x\n", Map.of(30L, xml)))
                .hasMessageContaining("diverge entre o XML (Em atraso) e o levantamento (Adimplente)");
        var igual = ler(
                doc.replace("Adimplente", "Em atraso"),
                Map.of("a", List.of("CRA022007KK")),
                CAB + "a;10;1;-;;;;x\n",
                Map.of(30L, xml));
        assertThat(igual.eventos().getFirst().dataBase()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(igual.eventos().getFirst().informe().nota()).isNull();
    }

    @Test
    void semEntradaNoLevantamentoOMotivoDependeDoTipo() {
        var por = new HashMap<String, Devedor>();
        for (var d : Recortes.inventario()) por.put(d.chave(), d);
        // pessoa física fictícia: o recorte versionado não traz pessoas físicas, só empresas, cooperativas e fundos
        var h = por.get("hohl");
        var pessoaFisica = new Devedor(
                "pf",
                "Pessoa física (teste)",
                "pessoa física",
                null,
                h.competencia(),
                h.linhas(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of());
        assertThat(Documentos.semEntrada(pessoaFisica).situacao()).isEqualTo(SituacaoFundosNet.FORA_DO_ESCOPO);
        assertThat(Documentos.semEntrada(pessoaFisica).nota()).startsWith("Pessoa física");
        assertThat(Documentos.semEntrada(por.get("fiagroquatrogeracoes")).nota())
                .startsWith("Fundo investido");
        assertThat(Documentos.semEntrada(por.get("hohl")).situacao()).isEqualTo(SituacaoFundosNet.NAO_PESQUISADO);
        assertThat(Documentos.semEntrada(por.get("hohl")).nota()).startsWith("Código sem entrada");
        var semCodigo = new Devedor(
                "x",
                "X",
                "PJ",
                null,
                por.get("hohl").competencia(),
                por.get("hohl").linhas(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of());
        assertThat(Documentos.semEntrada(semCodigo).nota()).startsWith("Sem código de título");
        assertThat(SituacaoFundosNet.de("não localizado")).isEqualTo(SituacaoFundosNet.NAO_LOCALIZADO);
        assertThatThrownBy(() -> SituacaoFundosNet.de("x")).hasMessageContaining("desconhecida");
        assertThat(Documentos.codigos(Recortes.inventario()).get("uisa")).isNull();
        assertThat(Documentos.codigos(Recortes.inventario()).get("hohl")).containsExactly("CRA02300LWZ");
    }

    @Test
    void entregaSoComAData() {
        assertThat(Documentos.entrega(new com.fasterxml.jackson.databind.ObjectMapper()
                        .createObjectNode()
                        .put("dataEntrega", "30/11/2026 15:45")))
                .isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(Documentos.entrega(new com.fasterxml.jackson.databind.ObjectMapper().createObjectNode()))
                .isNull();
    }
}
