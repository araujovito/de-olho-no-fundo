package br.dev.deolho.fundo.lookthrough;

import static br.dev.deolho.fundo.lookthrough.FonteFalsa.cda;
import static org.assertj.core.api.Assertions.*;

import br.dev.deolho.fundo.carteira.lookthrough.LeitorCarteiraInvestida;
import br.dev.deolho.fundo.carteira.lookthrough.ResultadoLookThrough.Motivo;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ColetorLookThroughTest {
    static final String R = "42479593000160";
    static final String A = "61080311000100";
    static final String B = "63884798000100";
    static final String C = "64289974000110";
    static final String D = "68164780000149";
    static final YearMonth JUN = YearMonth.of(2026, 6);
    static final YearMonth SET = YearMonth.of(2026, 9);
    static final String ENTREGA = "2026-10-14T12:00-03:00";
    static final BigDecimal TOLERANCIA = new BigDecimal("0.02");

    @TempDir
    Path dir;

    static String xml(String cnpj, YearMonth competencia, String pl, String... cotasEValores) {
        var ativos = new StringBuilder();
        for (int i = 0; i < cotasEValores.length; i += 2) {
            var aplic = "<APLIC><POS_FIM><MERC_POS_FIM>" + cotasEValores[i + 1] + "</MERC_POS_FIM></POS_FIM></APLIC>";
            ativos.append(
                    cotasEValores[i] == null
                            ? "<TIT_PUB><COD_SELIC>1</COD_SELIC>" + aplic + "</TIT_PUB>"
                            : "<COTAS><CNPJ_FDO>" + cotasEValores[i] + "</CNPJ_FDO>" + aplic + "</COTAS>");
        }
        return """
                <?xml version="1.0"?>
                <DOC_ARQ xmlns="urn:cda"><CAB_INFORM><DT_COMPT>%02d/%d</DT_COMPT><DT_GERAC_ARQ>01/11/2026</DT_GERAC_ARQ></CAB_INFORM>
                <LISTA_INFORM><INFORM><CNPJ_FDO>%s</CNPJ_FDO><VL_PL>%s</VL_PL><LISTA_ATIV>%s</LISTA_ATIV></INFORM></LISTA_INFORM></DOC_ARQ>
                """
                .formatted(competencia.getMonthValue(), competencia.getYear(), cnpj, pl, ativos);
    }

    /** R tem A (300) e B (100) em set, e só A em jun; A tem C e uma cota de R; C tem D. */
    static FonteFalsa rede() {
        return new FonteFalsa()
                .fundo(R, cda(1, SET, 1, "AC", ENTREGA), cda(2, JUN, 1, "AC", ENTREGA))
                .arquivo(1, xml(R, SET, "1000", null, "600", A, "300", B, "100"))
                .arquivo(2, xml(R, JUN, "1000", null, "800", A, "200"))
                .fundo(A, cda(3, SET, 1, "AC", ENTREGA), cda(4, JUN, 1, "AC", ENTREGA))
                .arquivo(3, xml(A, SET, "600", null, "420", C, "120", R, "60"))
                .arquivo(4, xml(A, JUN, "600", null, "600"))
                .fundo(B)
                .fundo(C, cda(5, SET, 1, "AC", ENTREGA))
                .arquivo(5, xml(C, SET, "200", null, "100", D, "100"))
                .fundo(D, cda(6, SET, 1, "AC", ENTREGA))
                .arquivo(6, xml(D, SET, "1000", null, "1000"));
    }

    @Test
    void coletaNivelANivelDoMaiorParaOMenorSemRepetirFundo() throws Exception {
        var fonte = rede();
        var log = new ArrayList<String>();
        var coletor =
                new ColetorLookThrough(new ArquivoLocalFundosNet(dir, fonte), new LeitorCarteiraInvestida(), log::add);

        var resumo = coletor.coletar(R, List.of(JUN, SET), 3, BigDecimal.ZERO, TOLERANCIA);

        assertThat(fonte.listados).containsExactly(R, A, B, C, D);
        assertThat(fonte.baixados).containsExactly(2L, 1L, 4L, 3L, 5L, 6L);
        assertThat(resumo.cdas()).containsOnlyKeys(R, A, C, D);
        assertThat(resumo.cdas().get(R)).containsExactly(Map.entry(JUN, 2L), Map.entry(SET, 1L));
        assertThat(resumo.semCda()).containsOnlyKeys(B);
        assertThat(resumo.semCda().get(B)).containsExactly(SET);
        assertThat(resumo.abaixoDoMinimo()).isEmpty();
        assertThat(resumo.downloads()).isEqualTo(6);
        assertThat(resumo.listagens()).isEqualTo(5);
        assertThat(log)
                .contains("nível 1: " + B + " sem CDA ativa em " + SET, "nível 0: " + R + " " + SET + " CDA id 1");

        // de novo: nada vai à rede
        var outro =
                new ColetorLookThrough(new ArquivoLocalFundosNet(dir, fonte), new LeitorCarteiraInvestida(), s -> {});
        var segundo = outro.coletar(R, List.of(JUN, SET), 3, BigDecimal.ZERO, TOLERANCIA);
        assertThat(segundo.downloads()).isZero();
        assertThat(segundo.listagens()).isZero();
        assertThat(segundo.cdas()).isEqualTo(resumo.cdas());
    }

    @Test
    void valorMinimoUsaOValorAtribuidoARaiz() throws Exception {
        var fonte = rede();
        var log = new ArrayList<String>();
        var coletor =
                new ColetorLookThrough(new ArquivoLocalFundosNet(dir, fonte), new LeitorCarteiraInvestida(), log::add);

        // C recebe 300 ÷ 600 × 120 = 60; D recebe 60 ÷ 200 × 100 = 30
        var resumo = coletor.coletar(R, List.of(SET), 3, new BigDecimal("60"), TOLERANCIA);

        assertThat(resumo.cdas()).containsOnlyKeys(R, A, C); // C fica exatamente no mínimo e é coletado
        assertThat(resumo.abaixoDoMinimo()).containsOnlyKeys(D);
        assertThat(resumo.abaixoDoMinimo().get(D)).isEqualByComparingTo("30");
        assertThat(fonte.listados).containsExactly(R, A, B, C);
        assertThat(log).anyMatch(l -> l.startsWith("nível 3: " + D + " abaixo do mínimo"));
    }

    @Test
    void niveisLimitamAColetaEZeroSoBuscaARaiz() throws Exception {
        var fonte = rede();
        var coletor =
                new ColetorLookThrough(new ArquivoLocalFundosNet(dir, fonte), new LeitorCarteiraInvestida(), s -> {});

        assertThat(coletor.coletar(R, List.of(SET), 0, BigDecimal.ZERO, TOLERANCIA)
                        .cdas())
                .containsOnlyKeys(R);
        assertThat(coletor.coletar(R, List.of(SET), 1, BigDecimal.ZERO, TOLERANCIA)
                        .cdas())
                .containsOnlyKeys(R, A);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> coletor.coletar(R, List.of(SET), -1, BigDecimal.ZERO, TOLERANCIA));
    }

    @Test
    void naoAbreFilhosDeFundoComPlIncoerenteNemDeCdaIlegivel() throws Exception {
        var fonte = rede().arquivo(3, xml(A, SET, "10", null, "420", C, "120")); // PL 10 e posições 540
        var log = new ArrayList<String>();
        var coletor =
                new ColetorLookThrough(new ArquivoLocalFundosNet(dir, fonte), new LeitorCarteiraInvestida(), log::add);

        var resumo = coletor.coletar(R, List.of(SET), 3, BigDecimal.ZERO, TOLERANCIA);
        assertThat(resumo.cdas()).containsOnlyKeys(R, A);

        var ilegivel = rede().arquivo(3, "<?xml version=\"1.0\"?><OUTRO/>");
        var outroDir = Files.createDirectory(dir.resolve("outro"));
        var log2 = new ArrayList<String>();
        var resumo2 = new ColetorLookThrough(
                        new ArquivoLocalFundosNet(outroDir, ilegivel), new LeitorCarteiraInvestida(), log2::add)
                .coletar(R, List.of(SET), 3, BigDecimal.ZERO, TOLERANCIA);
        assertThat(resumo2.cdas()).containsOnlyKeys(R, A);
        assertThat(log2).anyMatch(l -> l.startsWith("nível 1: " + A + " " + SET + " CDA recusada"));
    }

    @Test
    void raizComPlZeroNaoAbreFilhos() throws Exception {
        var fonte = rede().arquivo(1, xml(R, SET, "0", A, "300"));
        var coletor =
                new ColetorLookThrough(new ArquivoLocalFundosNet(dir, fonte), new LeitorCarteiraInvestida(), s -> {});

        assertThat(coletor.coletar(R, List.of(SET), 3, BigDecimal.ZERO, TOLERANCIA)
                        .cdas())
                .containsOnlyKeys(R);
    }

    @Test
    void diferencaEntrePlEPosicoesDaRaizNaoImpedeAColeta() throws Exception {
        // PL 1000 e posições 1300: na raiz a diferença fica na exposição direta, e as cotas são abertas
        var fonte = rede().arquivo(1, xml(R, SET, "1000", null, "900", A, "300", B, "100"));
        var coletor =
                new ColetorLookThrough(new ArquivoLocalFundosNet(dir, fonte), new LeitorCarteiraInvestida(), s -> {});

        assertThat(coletor.coletar(R, List.of(SET), 3, BigDecimal.ZERO, TOLERANCIA)
                        .cdas())
                .containsOnlyKeys(R, A, C, D);
    }

    @Test
    void noUltimoNivelACdaEGuardadaSemSerLida() throws Exception {
        var fonte = rede().arquivo(3, "<?xml version=\"1.0\"?><OUTRO/>");
        var log = new ArrayList<String>();
        var coletor =
                new ColetorLookThrough(new ArquivoLocalFundosNet(dir, fonte), new LeitorCarteiraInvestida(), log::add);

        assertThat(coletor.coletar(R, List.of(SET), 1, BigDecimal.ZERO, TOLERANCIA)
                        .cdas())
                .containsOnlyKeys(R, A);
        assertThat(log).noneMatch(l -> l.contains("recusada"));
    }

    @Test
    void ordemPeloMaiorValorEEmpatePeloCnpj() {
        var ordem = ColetorLookThrough.emOrdemDeValor(Map.of(
                "B", Map.of(SET, new BigDecimal("5")),
                "A", Map.of(SET, new BigDecimal("5")),
                "C", Map.of(JUN, new BigDecimal("1"), SET, new BigDecimal("9")),
                "D", Map.of()));
        assertThat(ordem).containsExactly("C", "A", "B", "D");
    }

    @Test
    void carteirasEmDiscoDizemPorQueFaltam() throws Exception {
        var fonte = rede().fundo(B, cda(7, SET, 1, "AC", ENTREGA), cda(8, JUN, 1, "AC", ENTREGA))
                .arquivo(7, "<?xml version=\"1.0\"?><OUTRO/>")
                .arquivo(8, xml(C, JUN, "1", null, "1"));
        var arquivo = new ArquivoLocalFundosNet(dir, fonte);
        new ColetorLookThrough(arquivo, new LeitorCarteiraInvestida(), s -> {})
                .coletar(R, List.of(SET), 1, BigDecimal.ZERO, TOLERANCIA);
        arquivo.guardar(B, arquivo.documentos(B).get(1)); // CDA de jun declara outro fundo
        Files.createDirectories(dir.resolve("listagens"));
        Files.writeString(
                dir.resolve("listagens/" + D + ".tsv"),
                "id\tcategoria\ttipo\tdata_referencia\tcompetencia\tdata_entrega\tversao\tstatus\tdescricao_fundo\n");

        var carteiras = new CarteirasEmDisco(new ArquivoLocalFundosNet(dir, new FonteFalsa()));

        assertThat(carteiras.doFundo(R)).hasSize(1);
        assertThat(carteiras.doFundo(A)).singleElement().satisfies(c -> {
            assertThat(c.competencia()).isEqualTo(SET);
            assertThat(c.documento()).isEqualTo("Fundos.NET id 3");
        });
        assertThat(carteiras.carteira(A, SET)).isPresent();
        assertThat(carteiras.carteira(A, JUN)).isEmpty();
        assertThat(carteiras.doFundo(B)).isEmpty();
        assertThat(carteiras.motivoDaFalta(B, SET).motivo()).isEqualTo(Motivo.CDA_ILEGIVEL);
        assertThat(carteiras.motivoDaFalta(B, JUN).motivo()).isEqualTo(Motivo.CDA_ILEGIVEL);
        assertThat(carteiras.motivoDaFalta(B, JUN).detalhe()).contains("declara o fundo " + C);
        assertThat(carteiras.motivoDaFalta(A, JUN)).satisfies(f -> {
            assertThat(f.motivo()).isEqualTo(Motivo.NAO_COLETADO);
            assertThat(f.detalhe()).isEqualTo("CDA id 4 listada e não baixada");
        });
        assertThat(carteiras.motivoDaFalta(A, SET.plusMonths(3)).motivo()).isEqualTo(Motivo.CARTEIRA_NAO_DIVULGADA);
        assertThat(carteiras.motivoDaFalta(C, SET)).satisfies(f -> {
            assertThat(f.motivo()).isEqualTo(Motivo.NAO_COLETADO);
            assertThat(f.detalhe()).contains("fora da coleta");
        });
        assertThat(carteiras.motivoDaFalta(D, SET)).satisfies(f -> {
            assertThat(f.motivo()).isEqualTo(Motivo.CARTEIRA_NAO_DIVULGADA);
            assertThat(f.detalhe()).contains("não lista nenhum documento");
        });
    }

    @Test
    void carteirasEmDiscoUsamACdaAtivaDeMaiorVersaoEIgnoramOResto() throws Exception {
        var fonte = new FonteFalsa()
                .fundo(
                        A,
                        cda(10, SET, 1, "AC", ENTREGA),
                        cda(11, SET, 2, "AC", ENTREGA),
                        cda(12, SET, 3, "IC", ENTREGA),
                        FonteFalsa.relatorio(13, SET))
                .arquivo(10, xml(A, SET, "1", null, "1"))
                .arquivo(11, xml(A, SET, "2", null, "2"))
                .arquivo(12, xml(A, SET, "3", null, "3"))
                .arquivo(13, "%PDF-1.4");
        var arquivo = new ArquivoLocalFundosNet(dir, fonte);
        for (var d : arquivo.documentos(A)) arquivo.guardar(A, d);

        var carteiras = new CarteirasEmDisco(new ArquivoLocalFundosNet(dir, new FonteFalsa()));

        assertThat(carteiras.doFundo(A)).singleElement().satisfies(c -> assertThat(c.patrimonioLiquido())
                .isEqualByComparingTo("2"));
    }

    @Test
    void versaoMaiorVenceEmQualquerOrdemDeListagem() throws Exception {
        var fonte = new FonteFalsa()
                .fundo(A, cda(11, SET, 2, "AC", ENTREGA), cda(10, SET, 1, "AC", ENTREGA))
                .arquivo(10, xml(A, SET, "1", null, "1"))
                .arquivo(11, xml(A, SET, "2", null, "2"));
        var arquivo = new ArquivoLocalFundosNet(dir, fonte);
        for (var d : arquivo.documentos(A)) arquivo.guardar(A, d);

        assertThat(new CarteirasEmDisco(arquivo).doFundo(A))
                .singleElement()
                .satisfies(c -> assertThat(c.patrimonioLiquido()).isEqualByComparingTo("2"));
    }

    @Test
    void cdaComCompetenciaDiferenteDaListadaEIlegivel() throws Exception {
        var fonte = new FonteFalsa().fundo(A, cda(10, SET, 1, "AC", ENTREGA)).arquivo(10, xml(A, JUN, "1", null, "1"));
        var arquivo = new ArquivoLocalFundosNet(dir, fonte);
        arquivo.guardar(A, arquivo.documentos(A).getFirst());

        var carteiras = new CarteirasEmDisco(new ArquivoLocalFundosNet(dir, new FonteFalsa()));

        assertThat(carteiras.doFundo(A)).isEmpty();
        assertThat(carteiras.motivoDaFalta(A, SET).detalhe()).contains("declara a competência " + JUN);
    }
}
