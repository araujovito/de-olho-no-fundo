package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import br.dev.deolho.fundo.carteira.lookthrough.Carteira;
import br.dev.deolho.fundo.carteira.lookthrough.Carteiras;
import br.dev.deolho.fundo.carteira.lookthrough.Item;
import br.dev.deolho.fundo.carteira.lookthrough.Item.Classe;
import br.dev.deolho.fundo.carteira.lookthrough.LookThrough;
import br.dev.deolho.fundo.carteira.lookthrough.Sucessao;
import br.dev.deolho.fundo.carteira.lookthrough.Sucessoes;
import br.dev.deolho.fundo.lookthrough.LookThroughDoDisco;
import br.dev.deolho.fundo.lookthrough.LookThroughGravavel;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class LookThroughIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    JdbcTemplate banco;

    @Autowired
    LookThroughGravado gravado;

    @Autowired
    MockMvc mvc;

    static final String R = InformeCvm.CNPJ;
    static final String A = "61080311000100";
    static final String B = "63884798000100";
    static final String C = "64289974000110";
    static final String S1 = "02773542000122";
    static final String S2 = "10753164000143";
    static final YearMonth SET = YearMonth.of(2026, 9);
    static final Instant COLETA = Instant.parse("2026-12-05T11:54:33Z");
    static final Instant IMPORTACAO = Instant.parse("2026-12-05T15:00:00Z");

    static Item item(int ordem, String caminho, Classe classe, String valor, String fundo, String emissor) {
        return new Item(
                ordem,
                caminho,
                classe,
                null,
                new BigDecimal(valor),
                null,
                fundo,
                emissor == null ? null : new Item.Emissor(emissor, "SEC " + emissor, false),
                null,
                null);
    }

    static Carteira carteira(String cnpj, String pl, long id, Item... itens) {
        return new Carteira(
                cnpj,
                SET,
                LocalDate.of(2026, 10, 1),
                new BigDecimal(pl),
                "Fundos.NET id " + id,
                List.of(itens),
                List.of());
    }

    /**
     * R (PL 1000): CRA de S1 300, CRA de S2 100, título 200, cota de A 300, cota de B 100. A (PL 600): CRA de S1
     * 400, CRA de S2 200. B (PL 10) recebe 100: PL incoerente. A soma fecha: 600 + 300 + 100.
     */
    static final Carteira RAIZ = carteira(
            R,
            "1000",
            1348746,
            item(1, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]", Classe.CREDITO_PRIVADO, "300", null, S1),
            item(2, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]", Classe.CREDITO_PRIVADO, "100", null, S2),
            item(3, "LISTA_ATIV/TIT_PUB[1]", Classe.TITULO_PUBLICO, "200", null, null),
            item(4, "LISTA_ATIV/COTAS[1]", Classe.COTA_DE_FUNDO, "300", A, null),
            item(5, "LISTA_ATIV/COTAS[2]", Classe.COTA_DE_FUNDO, "100", B, null));

    static final Carteira CART_A = carteira(
            A,
            "600",
            2,
            item(1, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]", Classe.CREDITO_PRIVADO, "400", null, S1),
            item(2, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]", Classe.CREDITO_PRIVADO, "200", null, S2));

    static final Carteira CART_B =
            carteira(B, "10", 3, item(1, "LISTA_ATIV/TIT_PUB[1]", Classe.TITULO_PUBLICO, "50", null, null));

    static LookThroughGravavel.Origem origem(long id) {
        var cnpj = Map.of(1348746L, R, 2L, A, 3L, B).get(id);
        return new LookThroughGravavel.Origem(
                id,
                cnpj,
                "FUNDO " + cnpj,
                1,
                OffsetDateTime.parse("2026-10-14T12:37-03:00"),
                "%064d".formatted(id),
                COLETA.plusSeconds(id % 60));
    }

    static LookThroughGravavel calculo(LookThrough.Parametros p, List<Sucessao> sucessoes) {
        var carteiras = Carteiras.emMemoria(List.of(RAIZ, CART_A, CART_B));
        var r = new LookThrough(p).abrir(RAIZ, carteiras);
        return LookThroughGravavel.de(
                r, RAIZ, carteiras, LookThroughIT::origem, c -> c.equals(C) ? null : "FUNDO " + c, sucessoes);
    }

    static LookThroughGravavel calculo() {
        return calculo(LookThrough.Parametros.PADRAO, Sucessoes.REGISTRADAS);
    }

    private int contar(String tabela) {
        return banco.queryForObject("select count(*) from " + tabela, Integer.class);
    }

    @Test
    void publicaSomenteOAgregadoRestritoEmTodosOsNiveis() throws Exception {
        var cotaRestrita = new Item(
                1,
                "NO_SIGILOSO",
                Classe.COTA_DE_FUNDO,
                "COD_SIGILOSO",
                new BigDecimal("200"),
                BigDecimal.ONE,
                B,
                null,
                "DESC_SIGILOSA",
                null,
                30);
        var creditoRestrito = new Item(
                1,
                "NO_SIGILOSO",
                Classe.CREDITO_PRIVADO,
                "COD_SIGILOSO",
                new BigDecimal("500"),
                BigDecimal.ONE,
                null,
                new Item.Emissor(S1, "EMISSOR_SIGILOSO", false),
                "DESC_SIGILOSA",
                null,
                30);
        var raiz = carteira(
                R,
                "1000",
                1348746,
                cotaRestrita,
                item(2, "LISTA_ATIV/COTAS[2]", Classe.COTA_DE_FUNDO, "600", A, null),
                item(3, "LISTA_ATIV/TIT_PUB[1]", Classe.TITULO_PUBLICO, "200", null, null));
        var a = carteira(
                A,
                "600",
                2,
                creditoRestrito,
                item(2, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]", Classe.CREDITO_PRIVADO, "100", null, S2));
        var carteiras = Carteiras.emMemoria(List.of(raiz, a, CART_B));
        var r = new LookThrough(LookThrough.Parametros.PADRAO).abrir(raiz, carteiras);
        assertThat(r.fundosAbertos()).extracting(f -> f.cnpj()).containsExactly(A);
        assertThat(r.total()).isEqualByComparingTo("1000");
        assertThat(r.totalIndiretoNaoDetalhado()).isEqualByComparingTo("700");
        gravado.gravar(
                LookThroughGravavel.de(r, raiz, carteiras, LookThroughIT::origem, c -> null, List.of()), IMPORTACAO);
        var p = "/api/fundos/rura11/lookthrough/2026-09";
        mvc.perform(get(p + "/nao-detalhado"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parcelas[*].motivo", contains("POSICOES_RESTRITAS", "POSICOES_RESTRITAS")))
                .andExpect(jsonPath("$.parcelas[*].nivel", contains(1, 0)))
                .andExpect(jsonPath("$.parcelas[*].caminhoXml", contains("LISTA_ATIV", "LISTA_ATIV")));
        var saida = mvc.perform(get(p + "/emissores"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(saida).contains(S2).doesNotContain(S1, "SIGILOSO", B);
    }

    @Test
    void versaoAnteriorASalvaguardaNaoSaiMesmoComVersaoExplicita() throws Exception {
        gravado.gravar(calculo(), IMPORTACAO);
        banco.update("update lookthrough_versao set apto_publicacao=false");
        var p = "/api/fundos/rura11/lookthrough";
        mvc.perform(get(p)).andExpect(jsonPath("$", empty()));
        for (var rota : List.of("", "/emissores", "/nao-detalhado", "/ligacoes-de-recuperacao")) {
            mvc.perform(get(p + "/2026-09" + rota).param("versao", "1")).andExpect(status().isNotFound());
            mvc.perform(get(p + "/2026-09" + rota)).andExpect(status().isNotFound());
        }
        assertThat(gravado.gravar(calculo(), IMPORTACAO.plusSeconds(1)).versao())
                .isEqualTo(2);
        mvc.perform(get(p + "/2026-09")).andExpect(status().isOk());
        mvc.perform(get(p + "/2026-09").param("versao", "1")).andExpect(status().isNotFound());
    }

    @Test
    void reprocessarAMesmaCompetenciaNaoGravaDeNovo() {
        var primeira = gravado.gravar(calculo(), IMPORTACAO);
        assertThat(primeira).isEqualTo(new LookThroughGravado.Gravacao(SET, 1, true));
        var linhas = List.of(
                contar("lookthrough_versao"),
                contar("lookthrough_documento"),
                contar("lookthrough_exposicao"),
                contar("lookthrough_nao_detalhada"),
                contar("lookthrough_fundo_aberto"),
                contar("lookthrough_ligacao"),
                contar("lookthrough_ligacao_evidencia"));
        assertThat(linhas).containsExactly(1, 3, 5, 1, 1, 2, 7);

        assertThat(gravado.gravar(calculo(), IMPORTACAO.plusSeconds(3600)))
                .isEqualTo(new LookThroughGravado.Gravacao(SET, 1, false));
        assertThat(List.of(
                        contar("lookthrough_versao"),
                        contar("lookthrough_documento"),
                        contar("lookthrough_exposicao"),
                        contar("lookthrough_nao_detalhada"),
                        contar("lookthrough_fundo_aberto"),
                        contar("lookthrough_ligacao"),
                        contar("lookthrough_ligacao_evidencia")))
                .isEqualTo(linhas);
    }

    @Test
    void regraNovaViraVersaoNovaEAAnteriorContinuaConsultavel() throws Exception {
        gravado.gravar(calculo(), IMPORTACAO);
        var outra = calculo(new LookThrough.Parametros(3, 0, new BigDecimal("0.05")), Sucessoes.REGISTRADAS);
        assertThat(gravado.gravar(outra, IMPORTACAO.plusSeconds(60)))
                .isEqualTo(new LookThroughGravado.Gravacao(SET, 2, true));
        assertThat(contar("lookthrough_versao")).isEqualTo(2);
        assertThat(contar("lookthrough_exposicao")).isEqualTo(10);

        mvc.perform(get("/api/fundos/rura11/lookthrough"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].competencia").value("2026-09"))
                .andExpect(jsonPath("$[0].versaoVigente").value(2))
                .andExpect(jsonPath("$[0].documentoRaiz").value(1348746))
                .andExpect(jsonPath("$[0].geradoEm").value("2026-10-01"))
                .andExpect(jsonPath("$[0].coletadoEm", startsWith("2026-12-05T11:54:39")))
                .andExpect(jsonPath("$[0].versoes[*].versao", contains(1, 2)))
                .andExpect(jsonPath("$[0].versoes[0].regra", containsString("0.02 do PL")))
                .andExpect(jsonPath("$[0].versoes[1].regra", containsString("0.05 do PL")))
                .andExpect(jsonPath("$[0].versoes[1].importadoEm", startsWith("2026-12-05T15:01")));
        mvc.perform(get("/api/fundos/rura11/lookthrough/2026-09"))
                .andExpect(jsonPath("$.versao.versao").value(2));
        mvc.perform(get("/api/fundos/rura11/lookthrough/2026-09?versao=1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versao.versao").value(1))
                .andExpect(jsonPath("$.versao.conteudoSha256").value(calculo().conteudoSha256()));
        mvc.perform(get("/api/fundos/rura11/lookthrough/2026-09?versao=3")).andExpect(status().isNotFound());
    }

    @Test
    void resumoSomaOPlComFonteEmCadaParte() throws Exception {
        gravado.gravar(calculo(), IMPORTACAO);
        mvc.perform(get("/api/fundos/rura11/lookthrough/2026-09"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cnpjRaiz").value(R))
                .andExpect(jsonPath("$.competencia").value("2026-09"))
                .andExpect(jsonPath("$.patrimonioLiquido").value(1000))
                .andExpect(jsonPath("$.fontePatrimonioLiquido.documentos", contains(1348746)))
                .andExpect(jsonPath("$.direta.valor").value(600))
                .andExpect(jsonPath("$.direta.percentualDoPl").value(60.0))
                .andExpect(jsonPath("$.direta.fonte.documentos", contains(1348746)))
                .andExpect(jsonPath("$.direta.fonte.coletadoEmDe", startsWith("2026-12-05T11:54:39")))
                .andExpect(jsonPath("$.diretaDiferencaSaldoPl").value(0))
                .andExpect(jsonPath("$.indiretaDetalhada.valor").value(300))
                .andExpect(jsonPath("$.indiretaDetalhada.fonte.documentos", contains(2)))
                .andExpect(jsonPath("$.indiretaDetalhada.fonte.coletadoEmAte", startsWith("2026-12-05T11:54:35")))
                .andExpect(jsonPath("$.indiretaNaoDetalhada.valor").value(100))
                .andExpect(jsonPath("$.indiretaNaoDetalhada.percentualDoPl").value(10.0))
                .andExpect(jsonPath("$.indiretaNaoDetalhada.fonte.documentos", contains(3, 1348746)))
                .andExpect(jsonPath("$.indiretaNaoDetalhada.fonte.coletadoEmDe", startsWith("2026-12-05T11:54:36")))
                .andExpect(jsonPath("$.indiretaNaoDetalhada.fonte.coletadoEmAte", startsWith("2026-12-05T11:54:39")))
                .andExpect(jsonPath("$.soma").value(1000))
                .andExpect(jsonPath("$.somaIgualAoPl").value(true))
                .andExpect(jsonPath("$.naoDetalhadoPorMotivo[*].motivo", contains("PL_INCOERENTE")))
                .andExpect(jsonPath("$.naoDetalhadoPorMotivo[0].descricao", containsString("não sustenta")))
                .andExpect(jsonPath("$.naoDetalhadoPorMotivo[0].fonte.documentos", contains(3, 1348746)))
                .andExpect(jsonPath("$.foraDoPatrimonio").value(0));
    }

    @Test
    void emissoresSeparamDiretaEIndiretaEDizemQueNaoSaoDevedores() throws Exception {
        gravado.gravar(calculo(), IMPORTACAO);
        mvc.perform(get("/api/fundos/rura11/lookthrough/2026-09/emissores"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aviso", containsString("não o devedor")))
                .andExpect(jsonPath("$.ordenadoPor").value("direta + indireta"))
                .andExpect(jsonPath("$.emissores[*].emissorDeclaradoCnpj", contains(S1, S2)))
                .andExpect(jsonPath("$.emissores[0].emissorDeclaradoNome").value("SEC " + S1))
                .andExpect(jsonPath("$.emissores[0].direta").value(300))
                .andExpect(jsonPath("$.emissores[0].indireta").value(200))
                .andExpect(jsonPath("$.emissores[0].total").value(500))
                .andExpect(jsonPath("$.emissores[0].percentualDoPl").value(50.0))
                .andExpect(
                        jsonPath("$.emissores[0].indiretaPorFundo[0].cnpjFundo").value(A))
                .andExpect(
                        jsonPath("$.emissores[0].indiretaPorFundo[0].nomeFundo").value("FUNDO " + A))
                .andExpect(jsonPath("$.emissores[0].indiretaPorFundo[0].valor").value(200))
                .andExpect(jsonPath("$.emissores[0].fonte.documentos", contains(2, 1348746)))
                .andExpect(jsonPath("$.emissores[1].total").value(200));
        // S2: direta 100, indireta 100; S1: direta 300, indireta 200. Pela indireta, S1 continua na frente
        mvc.perform(get("/api/fundos/rura11/lookthrough/2026-09/emissores?ordem=indireta&limite=1"))
                .andExpect(jsonPath("$.ordenadoPor").value("indireta"))
                .andExpect(jsonPath("$.emissores[*].emissorDeclaradoCnpj", contains(S1)));
        mvc.perform(get("/api/fundos/rura11/lookthrough/2026-09/emissores?ordem=DIRETA"))
                .andExpect(jsonPath("$.emissores[*].emissorDeclaradoCnpj", contains(S1, S2)));
        mvc.perform(get("/api/fundos/rura11/lookthrough/2026-09/emissores?ordem=devedor"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/fundos/rura11/lookthrough/2026-09/emissores?limite=0"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/fundos/rura11/lookthrough/2026-09/emissores?limite=101"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void naoDetalhadoComMotivoNoDoDocumentoEDocumentoDoInvestido() throws Exception {
        gravado.gravar(calculo(), IMPORTACAO);
        mvc.perform(get("/api/fundos/rura11/lookthrough/2026-09/nao-detalhado"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total.valor").value(100))
                .andExpect(jsonPath("$.parcelas", hasSize(1)))
                .andExpect(jsonPath("$.parcelas[0].motivo").value("PL_INCOERENTE"))
                .andExpect(jsonPath("$.parcelas[0].detalhe", containsString("maior que o PL declarado 10")))
                .andExpect(jsonPath("$.parcelas[0].cnpjFundo").value(B))
                .andExpect(jsonPath("$.parcelas[0].nomeFundo").value("FUNDO " + B))
                .andExpect(jsonPath("$.parcelas[0].nivel").value(1))
                .andExpect(jsonPath("$.parcelas[0].caminho[0].detentor").value(R))
                .andExpect(jsonPath("$.parcelas[0].caminho[0].caminhoXml").value("LISTA_ATIV/COTAS[2]"))
                .andExpect(jsonPath("$.parcelas[0].caminho[0].investido").value(B))
                .andExpect(jsonPath("$.parcelas[0].documentoId").value(1348746))
                .andExpect(jsonPath("$.parcelas[0].caminhoXml").value("LISTA_ATIV/COTAS[2]"))
                .andExpect(jsonPath("$.parcelas[0].documentoInvestidoId").value(3))
                .andExpect(jsonPath("$.parcelas[0].percentualDoPl").value(10.0))
                .andExpect(jsonPath("$.parcelas[0].coletadoEm", startsWith("2026-12-05T11:54:39")));
    }

    @Test
    void ligacoesComDocumentoEPagina() throws Exception {
        gravado.gravar(calculo(), IMPORTACAO);
        mvc.perform(get("/api/fundos/rura11/lookthrough/2026-09/ligacoes-de-recuperacao"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ligacoes[*].devedorNoRelatorio", contains("Consentini", "Portal Agro")))
                .andExpect(jsonPath("$.ligacoes[0].veiculoCnpj").value("61080311000100"))
                .andExpect(jsonPath("$.ligacoes[0].craEmissorDeclaradoCnpj").value("41811375000119"))
                .andExpect(jsonPath("$.ligacoes[0].craVencimento").value("2030-05-06"))
                .andExpect(jsonPath("$.ligacoes[0].craUltimaCompetencia").value("2026-06"))
                .andExpect(jsonPath("$.ligacoes[0].valorVeiculoNaCompetencia").value(300))
                .andExpect(jsonPath("$.ligacoes[0].situacaoVeiculo").value("ABERTO"))
                .andExpect(jsonPath("$.ligacoes[0].fonteValorVeiculo.documentos", contains(1348746)))
                .andExpect(jsonPath("$.ligacoes[0].lacunas", hasSize(2)))
                .andExpect(jsonPath("$.ligacoes[0].evidencias[0].documentoId").value(1385016))
                .andExpect(jsonPath("$.ligacoes[0].evidencias[0].pagina").value(4))
                .andExpect(jsonPath("$.ligacoes[0].evidencias[0].documental").value(true))
                .andExpect(jsonPath("$.ligacoes[0].evidencias[3].documentoId").value(nullValue()))
                .andExpect(jsonPath("$.ligacoes[1].situacaoVeiculo").value("PL_INCOERENTE"))
                .andExpect(jsonPath("$.ligacoes[1].evidencias[1].documentoId").value(1329258))
                .andExpect(jsonPath("$.ligacoes[1].evidencias[1].pagina").value(nullValue()));
    }

    @Test
    void competenciaInvalidaOuSemDados() throws Exception {
        mvc.perform(get("/api/fundos/rura11/lookthrough"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        for (var caminho : List.of("", "/emissores", "/nao-detalhado", "/ligacoes-de-recuperacao")) {
            mvc.perform(get("/api/fundos/rura11/lookthrough/2026-09" + caminho)).andExpect(status().isNotFound());
            mvc.perform(get("/api/fundos/rura11/lookthrough/2026-9x" + caminho)).andExpect(status().isBadRequest());
        }
    }

    @Test
    void bancoRecusaSomaQueNaoFechaOPl() {
        gravado.gravar(calculo(), IMPORTACAO);
        assertThatThrownBy(() -> banco.update("update lookthrough_versao set total_direto = total_direto + 0.01"))
                .hasMessageContaining("lookthrough_versao");
    }

    /**
     * Opcional: os quatro trimestres a partir da coleta real ({@code FUNDOSNET_LOOKTHROUGH}, a mesma variável de
     * {@code LookThroughDocumentosOficiaisTest}). Grava em {@code target/lookthrough-api.json} as respostas de
     * set/2026, de onde sai o exemplo do {@code docs/lookthrough.md}.
     */
    @Test
    void documentosReaisSeDisponiveis() throws Exception {
        var dir = System.getenv("FUNDOSNET_LOOKTHROUGH");
        Assumptions.assumeTrue(dir != null && !dir.isBlank(), "FUNDOSNET_LOOKTHROUGH não definido");
        var disco = LookThroughDoDisco.abrir(Path.of(dir));
        var competencias = disco.competencias(R);
        assertThat(competencias)
                .containsExactly(
                        YearMonth.of(2025, 12), YearMonth.of(2026, 3), YearMonth.of(2026, 6), YearMonth.of(2026, 9));
        for (var c : competencias) {
            var calculo = disco.calcular(R, c, LookThrough.Parametros.PADRAO, Sucessoes.REGISTRADAS);
            assertThat(gravado.gravar(calculo, IMPORTACAO).nova()).isTrue();
            assertThat(gravado.gravar(
                                    disco.calcular(R, c, LookThrough.Parametros.PADRAO, Sucessoes.REGISTRADAS),
                                    IMPORTACAO)
                            .nova())
                    .isFalse();
        }
        var set = gravado.resumo(SET, null).orElseThrow();
        assertThat(set.somaIgualAoPl()).isTrue();
        assertThat(set.direta().valor().divide(new BigDecimal("1000000"), 2, java.math.RoundingMode.HALF_UP))
                .isEqualByComparingTo("953.72");
        assertThat(set.indiretaDetalhada().valor().divide(new BigDecimal("1000000"), 2, java.math.RoundingMode.HALF_UP))
                .isEqualByComparingTo("427.43");
        assertThat(set.indiretaNaoDetalhada()
                        .valor()
                        .divide(new BigDecimal("1000000"), 2, java.math.RoundingMode.HALF_UP))
                .isEqualByComparingTo("263.98");
        var ligacoes = gravado.ligacoes(SET, null).orElseThrow().ligacoes();
        assertThat(ligacoes)
                .extracting(LookThroughGravado.Ligacao::devedorNoRelatorio, LookThroughGravado.Ligacao::situacaoVeiculo)
                .containsExactly(tuple("Consentini", "ABERTO"), tuple("Portal Agro", "PL_INCOERENTE"));

        var json = new StringBuilder("{");
        for (var caminho : List.of(
                "",
                "/2026-09",
                "/2026-09/emissores?limite=5",
                "/2026-09/nao-detalhado",
                "/2026-09/ligacoes-de-recuperacao")) {
            var corpo = mvc.perform(get("/api/fundos/rura11/lookthrough" + caminho))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            json.append(json.length() > 1 ? "," : "")
                    .append("\"")
                    .append(caminho)
                    .append("\":")
                    .append(corpo);
        }
        Files.createDirectories(Path.of("target"));
        Files.writeString(Path.of("target/lookthrough-api.json"), json.append("}"));
    }
}
