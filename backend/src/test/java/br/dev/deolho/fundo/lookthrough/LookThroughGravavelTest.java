package br.dev.deolho.fundo.lookthrough;

import static org.assertj.core.api.Assertions.*;

import br.dev.deolho.fundo.carteira.lookthrough.Carteira;
import br.dev.deolho.fundo.carteira.lookthrough.Carteiras;
import br.dev.deolho.fundo.carteira.lookthrough.Item;
import br.dev.deolho.fundo.carteira.lookthrough.Item.Classe;
import br.dev.deolho.fundo.carteira.lookthrough.LookThrough;
import br.dev.deolho.fundo.carteira.lookthrough.ResultadoLookThrough.Motivo;
import br.dev.deolho.fundo.carteira.lookthrough.ResultadoLookThrough.Passo;
import br.dev.deolho.fundo.carteira.lookthrough.Sucessao;
import br.dev.deolho.fundo.lookthrough.LookThroughGravavel.Papel;
import br.dev.deolho.fundo.lookthrough.LookThroughGravavel.Tipo;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class LookThroughGravavelTest {
    static final String R = "42479593000160";
    static final String A = "61080311000100";
    static final String B = "63884798000100";
    static final String C = "64289974000110";
    static final String X = "68164780000149";
    static final String S1 = "02773542000122";
    static final YearMonth SET = YearMonth.of(2026, 9);
    static final YearMonth JUN = YearMonth.of(2026, 6);
    static final Instant COLETA = Instant.parse("2026-12-05T11:54:33Z");

    static Item item(int ordem, String caminho, Classe classe, String valor, String fundo, String emissor) {
        return new Item(
                ordem,
                caminho,
                classe,
                caminho.replaceAll("\\[.*", "") + "/1",
                new BigDecimal(valor),
                null,
                fundo,
                emissor == null ? null : new Item.Emissor(emissor, "SEC " + emissor, false),
                "desc " + caminho,
                LocalDate.of(2030, 1, 1));
    }

    static Carteira carteira(String cnpj, YearMonth competencia, String pl, long id, Item... itens) {
        return new Carteira(
                cnpj,
                competencia,
                LocalDate.of(2026, 10, id == 1 ? 10 : 20),
                new BigDecimal(pl),
                "Fundos.NET id " + id,
                List.of(itens),
                id == 2 ? List.of("CNPJ completado") : List.of());
    }

    /**
     * R (PL 1000): título 500, CRA de S1 200, a pagar 10, cota de A 200, cota de C 60, futuro 5; posições somam
     * 950, a diferença de 50 fica na direta. A (PL 400, posições 399): CRA de S1 259, não classificado 40, cota de B
     * 100. B (PL 40) recebe 50: PL incoerente. C não tem CDA.
     */
    static final Carteira RAIZ = carteira(
            R,
            SET,
            "1000",
            1,
            item(1, "LISTA_ATIV/TIT_PUB[1]", Classe.TITULO_PUBLICO, "500", null, null),
            item(2, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]", Classe.CREDITO_PRIVADO, "200", null, S1),
            item(3, "LISTA_ATIV/DEMAIS_N_CODIF[1]", Classe.VALOR_A_PAGAR, "10", null, null),
            item(4, "LISTA_ATIV/COTAS[1]", Classe.COTA_DE_FUNDO, "200", A, null),
            item(5, "LISTA_ATIV/COTAS[2]", Classe.COTA_DE_FUNDO, "60", C, null),
            item(6, "LISTA_ATIV/DEMAIS_N_CODIF[2]", Classe.DERIVATIVO, "5", null, null));

    static final Carteira CART_A = carteira(
            A,
            SET,
            "400",
            2,
            item(1, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]", Classe.CREDITO_PRIVADO, "259", null, S1),
            item(2, "LISTA_ATIV/SWAP[1]", Classe.NAO_CLASSIFICADO, "40", null, null),
            item(3, "LISTA_ATIV/COTAS[1]", Classe.COTA_DE_FUNDO, "100", B, null));

    static final Carteira CART_B =
            carteira(B, SET, "40", 3, item(1, "LISTA_ATIV/TIT_PUB[1]", Classe.TITULO_PUBLICO, "100", null, null));

    static final Carteiras CARTEIRAS = Carteiras.emMemoria(List.of(RAIZ, CART_A, CART_B));

    static LookThroughGravavel.Origem origem(long id) {
        var cnpj = Map.of(1L, R, 2L, A, 3L, B, 4L, B).get(id);
        if (cnpj == null) return null;
        return new LookThroughGravavel.Origem(
                id,
                cnpj,
                "nome " + cnpj,
                (int) id,
                OffsetDateTime.parse("2026-10-14T12:37-03:00"),
                "%064d".formatted(id),
                COLETA.plusSeconds(id));
    }

    static final Function<String, String> NOMES = c -> c.equals(C) ? null : "nome " + c;

    static Sucessao sucessao(String veiculo) {
        return new Sucessao(
                "Devedor " + veiculo,
                new Sucessao.CraOriginal(S1, LocalDate.of(2030, 5, 6), new BigDecimal("4.8"), JUN, "conciliação"),
                veiculo,
                "VEICULO " + veiculo,
                SET,
                List.of(
                        new Sucessao.Evidencia("Relatório Gerencial", 1385016, 4, "trecho", true),
                        new Sucessao.Evidencia("cadastro", 0, null, "cadastro", false)),
                List.of("lacuna"));
    }

    static LookThroughGravavel gravavel(LookThrough.Parametros p, List<Sucessao> sucessoes) {
        var r = new LookThrough(p).abrir(RAIZ, CARTEIRAS);
        return LookThroughGravavel.de(r, RAIZ, CARTEIRAS, LookThroughGravavelTest::origem, NOMES, sucessoes);
    }

    static LookThroughGravavel gravavel() {
        return gravavel(LookThrough.Parametros.PADRAO, List.of(sucessao(A), sucessao(C), sucessao(X)));
    }

    @Test
    void totaisSomamOPlEDocumentosUsadosVemDoManifesto() {
        var g = gravavel();

        assertThat(g.cnpjRaiz()).isEqualTo(R);
        assertThat(g.competencia()).isEqualTo(SET);
        assertThat(g.documentoRaiz()).isEqualTo(1);
        assertThat(g.patrimonioLiquido()).isEqualByComparingTo("1000");
        assertThat(g.diferencaSaldoPl()).isEqualByComparingTo("50");
        assertThat(g.totalDireto()).isEqualByComparingTo("740");
        assertThat(g.totalIndiretoDetalhado()).isEqualByComparingTo("129.5");
        assertThat(g.totalIndiretoNaoDetalhado()).isEqualByComparingTo("130.5");
        assertThat(g.parametros()).isEqualTo(LookThrough.Parametros.PADRAO);
        assertThat(g.regra())
                .isEqualTo(
                        "validação pelo valor declarado; posições restritas agregadas; proporção = valor da cota ÷ PL do investido; até 3 nível(is); defasagem máxima de 0 "
                                + "mês(es); diferença máxima entre PL e posições do investido de 0.02 do PL");

        assertThat(g.documentos())
                .extracting(LookThroughGravavel.Documento::id, LookThroughGravavel.Documento::papel)
                .containsExactly(tuple(1L, Papel.RAIZ), tuple(2L, Papel.INVESTIDO), tuple(3L, Papel.INVESTIDO));
        var b = g.documentos().get(2);
        assertThat(b.cnpjFundo()).isEqualTo(B);
        assertThat(b.nomeFundo()).isEqualTo("nome " + B);
        assertThat(b.competencia()).isEqualTo(SET);
        assertThat(b.versao()).isEqualTo(3);
        assertThat(b.geradoEm()).isEqualTo(LocalDate.of(2026, 10, 20));
        assertThat(b.dataEntrega()).isEqualTo(OffsetDateTime.parse("2026-10-14T12:37-03:00"));
        assertThat(b.sha256()).isEqualTo("%064d".formatted(3));
        assertThat(b.coletadoEm()).isEqualTo(COLETA.plusSeconds(3));
        assertThat(g.documentos().getFirst().geradoEm()).isEqualTo(LocalDate.of(2026, 10, 10));
    }

    @Test
    void cadaExposicaoApontaODocumentoEONoDoXml() {
        var g = gravavel();
        var porTipo = new EnumMap<Tipo, List<LookThroughGravavel.Exposicao>>(Tipo.class);
        g.exposicoes().forEach(e -> porTipo.computeIfAbsent(e.tipo(), k -> new ArrayList<>())
                .add(e));

        assertThat(g.exposicoes())
                .extracting(LookThroughGravavel.Exposicao::ordem)
                .containsExactly(1, 2, 3, 4, 5);
        assertThat(porTipo.get(Tipo.DIRETA))
                .extracting(e -> e.caminhoXml(), e -> e.valor().toPlainString())
                .containsExactly(
                        tuple("LISTA_ATIV/TIT_PUB[1]", "500"),
                        tuple("LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]", "200"),
                        tuple("LISTA_ATIV/DEMAIS_N_CODIF[1]", "-10"));
        assertThat(porTipo.get(Tipo.DIRETA)).allSatisfy(e -> {
            assertThat(e.nivel()).isZero();
            assertThat(e.documentoId()).isEqualTo(1);
            assertThat(e.cnpjFundoDeclarante()).isEqualTo(R);
            assertThat(e.nomeFundoDeclarante()).isEqualTo("nome " + R);
            assertThat(e.fator()).isNull();
        });
        var cra = porTipo.get(Tipo.DIRETA).get(1);
        assertThat(cra.emissorDeclaradoCnpj()).isEqualTo(S1);
        assertThat(cra.emissorDeclaradoNome()).isEqualTo("SEC " + S1);
        assertThat(cra.emissorDeclaradoPessoaFisica()).isFalse();
        assertThat(cra.classe()).isEqualTo(Classe.CREDITO_PRIVADO);
        assertThat(cra.codigo()).isEqualTo("LISTA_ATIV/TIT_AGRO_CRED_PRIV/1");
        assertThat(cra.descricao()).isEqualTo("desc LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]");
        assertThat(cra.vencimento()).isEqualTo(LocalDate.of(2030, 1, 1));
        assertThat(cra.valorDeclarado()).isEqualByComparingTo("200");
        assertThat(porTipo.get(Tipo.DIRETA).getFirst().emissorDeclaradoCnpj()).isNull();

        assertThat(porTipo.get(Tipo.INDIRETA)).singleElement().satisfies(e -> {
            assertThat(e.caminho()).containsExactly(new Passo(R, "LISTA_ATIV/COTAS[1]", A));
            assertThat(e.nivel()).isEqualTo(1);
            assertThat(e.cnpjFundoDeclarante()).isEqualTo(A);
            assertThat(e.documentoId()).isEqualTo(2);
            assertThat(e.caminhoXml()).isEqualTo("LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]");
            assertThat(e.fator()).isEqualByComparingTo("0.5");
            assertThat(e.valor()).isEqualByComparingTo("129.5");
            assertThat(e.valorDeclarado()).isEqualByComparingTo("259");
        });
        assertThat(porTipo.get(Tipo.FORA_DO_PATRIMONIO)).singleElement().satisfies(e -> {
            assertThat(e.documentoId()).isEqualTo(1);
            assertThat(e.fator()).isNull();
            assertThat(e.valor()).isEqualByComparingTo("5");
        });
    }

    @Test
    void naoDetalhadoApontaACotaOuAPosicaoEACdaDoInvestidoQuandoODetalheVemDela() {
        var g = gravavel();
        var porMotivo = new EnumMap<Motivo, LookThroughGravavel.NaoDetalhada>(Motivo.class);
        g.naoDetalhadas().forEach(n -> porMotivo.put(n.motivo(), n));

        assertThat(g.naoDetalhadas())
                .extracting(LookThroughGravavel.NaoDetalhada::ordem)
                .containsExactly(1, 2, 3, 4);
        assertThat(porMotivo.get(Motivo.ITEM_NAO_CLASSIFICADO)).satisfies(n -> {
            assertThat(n.cnpjFundo()).isEqualTo(A);
            assertThat(n.nomeFundo()).isEqualTo("nome " + A);
            assertThat(n.documentoId()).isEqualTo(2);
            assertThat(n.caminhoXml()).isEqualTo("LISTA_ATIV/SWAP[1]");
            assertThat(n.codigo()).isEqualTo("LISTA_ATIV/SWAP/1");
            assertThat(n.documentoInvestido()).isNull();
            assertThat(n.nivel()).isEqualTo(1);
            assertThat(n.valor()).isEqualByComparingTo("20");
        });
        assertThat(porMotivo.get(Motivo.PL_INCOERENTE)).satisfies(n -> {
            assertThat(n.cnpjFundo()).isEqualTo(B);
            assertThat(n.caminho()).hasSize(2);
            assertThat(n.nivel()).isEqualTo(2);
            assertThat(n.documentoId()).isEqualTo(2);
            assertThat(n.caminhoXml()).isEqualTo("LISTA_ATIV/COTAS[1]");
            assertThat(n.documentoInvestido()).isEqualTo(3);
            assertThat(n.codigo()).isNull();
            assertThat(n.detalhe()).contains("maior que o PL declarado 40");
            assertThat(n.valor()).isEqualByComparingTo("50");
        });
        assertThat(porMotivo.get(Motivo.CARTEIRA_NAO_DIVULGADA)).satisfies(n -> {
            assertThat(n.cnpjFundo()).isEqualTo(C);
            assertThat(n.nomeFundo()).isNull();
            assertThat(n.documentoId()).isEqualTo(1);
            assertThat(n.caminhoXml()).isEqualTo("LISTA_ATIV/COTAS[2]");
            assertThat(n.documentoInvestido()).isNull();
            assertThat(n.valor()).isEqualByComparingTo("60");
        });
        assertThat(porMotivo.get(Motivo.DIFERENCA_SALDO_PL)).satisfies(n -> {
            assertThat(n.cnpjFundo()).isEqualTo(A);
            assertThat(n.documentoId()).isEqualTo(1);
            assertThat(n.caminhoXml()).isEqualTo("LISTA_ATIV/COTAS[1]");
            assertThat(n.documentoInvestido()).isEqualTo(2);
            assertThat(n.valor()).isEqualByComparingTo("0.5");
        });
    }

    @Test
    void fundosAbertosComParticipacaoEAvisos() {
        assertThat(gravavel().fundosAbertos()).singleElement().satisfies(a -> {
            assertThat(a.ordem()).isEqualTo(1);
            assertThat(a.cnpjFundo()).isEqualTo(A);
            assertThat(a.nomeFundo()).isEqualTo("nome " + A);
            assertThat(a.nivel()).isEqualTo(1);
            assertThat(a.competenciaInvestido()).isEqualTo(SET);
            assertThat(a.defasagemMeses()).isZero();
            assertThat(a.documentoId()).isEqualTo(2);
            assertThat(a.valorAtribuido()).isEqualByComparingTo("200");
            assertThat(a.plInvestido()).isEqualByComparingTo("400");
            assertThat(a.saldoInvestido()).isEqualByComparingTo("399");
            assertThat(a.participacao()).isEqualByComparingTo("0.5");
            assertThat(a.avisos()).containsExactly("CNPJ completado");
        });
    }

    @Test
    void segundoNivelApontaACdaDoFundoDeNivelDois() {
        var b = carteira(B, SET, "100", 4, item(1, "LISTA_ATIV/TIT_PUB[1]", Classe.TITULO_PUBLICO, "100", null, null));
        var carteiras = Carteiras.emMemoria(List.of(RAIZ, CART_A, b));
        var r = new LookThrough(LookThrough.Parametros.PADRAO).abrir(RAIZ, carteiras);
        var g = LookThroughGravavel.de(r, RAIZ, carteiras, LookThroughGravavelTest::origem, NOMES, List.of());

        assertThat(g.exposicoes())
                .filteredOn(e -> e.cnpjFundoDeclarante().equals(B))
                .singleElement()
                .satisfies(e -> {
                    assertThat(e.documentoId()).isEqualTo(4);
                    assertThat(e.nivel()).isEqualTo(2);
                    assertThat(e.valor()).isEqualByComparingTo("50");
                });
        assertThat(g.fundosAbertos())
                .extracting(a -> a.ordem(), a -> a.documentoId(), a -> a.nivel())
                .containsExactly(tuple(1, 2L, 1), tuple(2, 4L, 2));
        assertThat(g.ligacoes()).isEmpty();
    }

    @Test
    void ligacoesDizemComoOVeiculoAparecenaCompetencia() {
        var g = gravavel();

        assertThat(g.ligacoes())
                .extracting(
                        LookThroughGravavel.Ligacao::veiculoCnpj,
                        l -> l.valorVeiculo().toPlainString(),
                        LookThroughGravavel.Ligacao::situacaoVeiculo)
                .containsExactly(
                        tuple(A, "200", "ABERTO"),
                        tuple(C, "60", "CARTEIRA_NAO_DIVULGADA"),
                        tuple(X, "0", "AUSENTE_NA_CARTEIRA"));
        var l = g.ligacoes().getFirst();
        assertThat(l.veiculoNome()).isEqualTo("VEICULO " + A);
        assertThat(l.devedorNoRelatorio()).isEqualTo("Devedor " + A);
        assertThat(l.craEmissorDeclaradoCnpj()).isEqualTo(S1);
        assertThat(l.craVencimento()).isEqualTo(LocalDate.of(2030, 5, 6));
        assertThat(l.craSpread()).isEqualByComparingTo("4.8");
        assertThat(l.craUltimaCompetencia()).isEqualTo(JUN);
        assertThat(l.craLigacaoAoDevedor()).isEqualTo("conciliação");
        assertThat(l.primeiraCompetenciaVeiculo()).isEqualTo(SET);
        assertThat(l.lacunas()).containsExactly("lacuna");
        assertThat(l.evidencias())
                .containsExactly(
                        new LookThroughGravavel.Evidencia("Relatório Gerencial", 1385016L, 4, "trecho", true),
                        new LookThroughGravavel.Evidencia("cadastro", null, null, "cadastro", false));
    }

    @Test
    void mesmoCalculoMesmoHashERegraDiferenteOutroHash() {
        var a = gravavel();
        var b = gravavel();
        assertThat(a.conteudoSha256()).matches("[0-9a-f]{64}").isEqualTo(b.conteudoSha256());

        // a tolerância muda e o resultado não: a regra gravada muda, e o hash também
        var outraRegra = gravavel(
                new LookThrough.Parametros(3, 0, new BigDecimal("0.05")),
                List.of(sucessao(A), sucessao(C), sucessao(X)));
        assertThat(outraRegra.totalIndiretoDetalhado()).isEqualByComparingTo(a.totalIndiretoDetalhado());
        assertThat(outraRegra.conteudoSha256()).isNotEqualTo(a.conteudoSha256());

        var semLigacoes = gravavel(LookThrough.Parametros.PADRAO, List.of());
        assertThat(semLigacoes.conteudoSha256()).isNotEqualTo(a.conteudoSha256());
    }

    @Test
    void recusaOQueNaoTemProveniencia() {
        var r = new LookThrough(LookThrough.Parametros.PADRAO).abrir(RAIZ, CARTEIRAS);
        assertThatThrownBy(() -> LookThroughGravavel.de(r, RAIZ, CARTEIRAS, id -> null, NOMES, List.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("documento 1 fora do manifesto");
        assertThatThrownBy(() ->
                        LookThroughGravavel.de(r, CART_A, CARTEIRAS, LookThroughGravavelTest::origem, NOMES, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("a carteira raiz não é a do resultado");
        var outroMes = carteira(R, JUN, "1000", 1);
        assertThatThrownBy(() -> LookThroughGravavel.de(
                        r, outroMes, CARTEIRAS, LookThroughGravavelTest::origem, NOMES, List.of()))
                .hasMessage("a carteira raiz não é a do resultado");
        // B some das carteiras depois do cálculo: o PL incoerente ficaria sem a CDA de onde vem o detalhe
        var semB = Carteiras.emMemoria(List.of(RAIZ, CART_A));
        assertThatThrownBy(
                        () -> LookThroughGravavel.de(r, RAIZ, semB, LookThroughGravavelTest::origem, NOMES, List.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("PL_INCOERENTE sem CDA lida de " + B);

        assertThat(LookThroughGravavel.idFundosNet("Fundos.NET id 1348746")).isEqualTo(1348746L);
        assertThatThrownBy(() -> LookThroughGravavel.idFundosNet("doc-1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("documento sem id do Fundos.NET: doc-1");
        assertThatThrownBy(() -> LookThroughGravavel.idFundosNet(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> LookThroughGravavel.idFundosNet("Fundos.NET id 12x"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void somaQueNaoFechaOPlERecusada() {
        var g = gravavel();
        assertThatThrownBy(() -> new LookThroughGravavel(
                        g.cnpjRaiz(),
                        g.competencia(),
                        g.regra(),
                        g.parametros(),
                        g.documentoRaiz(),
                        g.patrimonioLiquido(),
                        g.diferencaSaldoPl(),
                        g.totalDireto(),
                        g.totalIndiretoDetalhado().add(new BigDecimal("0.00000001")),
                        g.totalIndiretoNaoDetalhado(),
                        g.documentos(),
                        g.exposicoes(),
                        g.naoDetalhadas(),
                        g.fundosAbertos(),
                        g.ligacoes()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("não soma o PL");
    }

    @Test
    void carteiraDoInvestidoRespeitaADefasagem() {
        var jun = carteira(B, JUN, "40", 5);
        var ago = carteira(B, YearMonth.of(2026, 8), "40", 6);
        var depois = carteira(B, YearMonth.of(2026, 10), "40", 7);
        var carteiras = Carteiras.emMemoria(List.of(jun, ago, depois));

        assertThat(LookThroughGravavel.carteiraDoInvestido(carteiras, B, SET, LookThrough.Parametros.PADRAO))
                .isEmpty();
        assertThat(LookThroughGravavel.carteiraDoInvestido(
                        carteiras, B, SET, new LookThrough.Parametros(3, 1, new BigDecimal("0.02"))))
                .contains(ago);
        assertThat(LookThroughGravavel.carteiraDoInvestido(
                        carteiras, B, SET, new LookThrough.Parametros(3, 3, new BigDecimal("0.02"))))
                .contains(ago);
        assertThat(LookThroughGravavel.carteiraDoInvestido(
                        Carteiras.emMemoria(List.of(jun)), B, SET, new LookThrough.Parametros(3, 3, BigDecimal.ZERO)))
                .contains(jun);
        assertThat(LookThroughGravavel.carteiraDoInvestido(
                        Carteiras.emMemoria(List.of(jun)), B, SET, new LookThrough.Parametros(3, 2, BigDecimal.ZERO)))
                .isEmpty();
        assertThat(LookThroughGravavel.carteiraDoInvestido(
                        Carteiras.emMemoria(List.of(depois)), B, SET, LookThrough.Parametros.PADRAO))
                .isEmpty();
        assertThat(LookThroughGravavel.carteiraDoInvestido(
                        Carteiras.emMemoria(List.of(jun)), B, JUN, LookThrough.Parametros.PADRAO))
                .contains(jun);
    }
}
