package br.dev.deolho.fundo;

import static br.dev.deolho.fundo.LookThroughIT.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import br.dev.deolho.fundo.carteira.cda.ProcessadorCda;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.Fonte;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.Ligacoes;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.LinhaDevedor;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.Motivo;
import br.dev.deolho.fundo.carteira.lookthrough.Carteiras;
import br.dev.deolho.fundo.carteira.lookthrough.Item;
import br.dev.deolho.fundo.carteira.lookthrough.Item.Classe;
import br.dev.deolho.fundo.carteira.lookthrough.LookThrough;
import br.dev.deolho.fundo.carteira.lookthrough.Sucessoes;
import br.dev.deolho.fundo.fundosnet.ArquivosFundosNet;
import br.dev.deolho.fundo.lookthrough.DevedoresDosInvestidos;
import br.dev.deolho.fundo.lookthrough.LookThroughDoDisco;
import br.dev.deolho.fundo.lookthrough.LookThroughGravavel;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.BiFunction;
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

/**
 * A exposição por devedor (direta + indireta) gravada sobre um look-through e uma conciliação montados no teste: a
 * soma das cinco partes, a proveniência de cada parcela, versões, sigilo e os casos em que não há cálculo.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class LookThroughPorDevedorIT {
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
    LookThroughPorDevedor porDevedor;

    @Autowired
    MockMvc mvc;

    static final String ROTA = "/api/fundos/rura11/lookthrough/2026-09/devedores";

    /** A conciliação do fundo A (CDA 2, relatório 20): o CRA de S1 é do devedor "HOHL"; o de S2 ficou sem par. */
    static final Fonte A_CONCILIADO = new Fonte.Conciliada(new Ligacoes(
            A,
            2,
            20,
            "perfil-de-teste",
            Map.of("LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]", List.of(new LinhaDevedor(5, "HOHL", new BigDecimal("400"), 3))),
            Map.of("LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]", "SEM_LINHA_NAS_TOLERANCIAS: nada perto")));

    static final BiFunction<String, Long, Fonte> SEM_RELATORIO =
            (c, d) -> new Fonte.SemDevedor(Motivo.SEM_RELATORIO_GERENCIAL, "listagem sem relatório", null, null);

    /**
     * Conciliação do RURA11 (CDA 1348746, relatório 1350030): o CRA de S1 (300) é "Hohl", linha 1, p. 11; a cota de A é
     * "Fiagro Consentini" (cota: não é direta, a indireta abre o fundo); o resto sobra.
     */
    void conciliacaoDoRaiz(long documentoCda) {
        long id = banco.queryForObject(
                """
                insert into conciliacao_versao(cnpj_fundo,competencia,versao,regra,tolerancia_so_valor_milhoes,
                    tolerancia_cota_relativa,historico,documento_cda,documento_relatorio,patrimonio_liquido_cda,
                    total_relatorio_milhoes,valor_conciliavel_milhoes,valor_conciliado_milhoes,fracao_conciliada,
                    conteudo_sha256,importado_em,apto_publicacao)
                values (?,?,1,'teste',0.14,0.065,'[]'::jsonb,?,1350030,1000,0.001,0.0007,0.0006,0.85,?,now(),true) returning id
                """,
                Long.class,
                R,
                LocalDate.of(2026, 9, 1),
                documentoCda,
                "a".repeat(64));
        for (int par = 1; par <= 2; par++)
            banco.update(
                    """
                    insert into conciliacao_par(versao_id,ordem,etapa,etapa_descricao,confianca,candidatos,
                        concordancia_historico,regra,erro_normalizado,valor_relatorio_milhoes,valor_cda_milhoes,
                        percentual_pl_relatorio,percentual_pl_cda,posicao)
                    values (?,?,2,'só valor','ALTA',1,'SEM_HISTORICO','r',0,0.0003,0.0003,30,30,?)
                    """,
                    id,
                    par,
                    par == 1 ? 1 : 4);
        linha(id, 1, "Hohl", "PAR", 1, 11);
        linha(id, 2, "Fiagro Consentini", "PAR", 2, 12);
        linha(id, 3, null, "CAIXA", null, 12);
        posicao(id, 1, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]", 1);
        posicao(id, 2, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]", null);
        posicao(id, 3, "LISTA_ATIV/TIT_PUB[1]", null);
        posicao(id, 4, "LISTA_ATIV/COTAS[1]", 2);
        posicao(id, 5, "LISTA_ATIV/COTAS[2]", null);
    }

    private void linha(long id, int ordem, String devedor, String situacao, Integer par, int pagina) {
        banco.update(
                """
                insert into conciliacao_linha(versao_id,ordem,devedor,setor,regiao,garantia,tipo_informado,indexador,
                    valor_milhoes,percentual_pl,pagina,x0,y0,x1,y1,situacao,par)
                values (?,?,?,'s','r','g','CRA','CDI+',0.0003,30,?,1,1,2,2,?,?)
                """,
                id,
                ordem,
                devedor,
                pagina,
                situacao,
                par);
    }

    private void posicao(long id, int ordem, String caminho, Integer par) {
        banco.update(
                """
                insert into conciliacao_posicao(versao_id,ordem,caminho_xml,bloco,valor,percentual_pl,situacao,par,
                    motivo_sobra,detalhe_sobra)
                values (?,?,?,'B',1,1,?,?,?,?)
                """,
                id,
                ordem,
                caminho,
                par == null ? "SOBRA" : "PAR",
                par,
                par == null ? "CAIXA_E_EQUIVALENTES" : null,
                par == null ? "fora do crédito" : null);
    }

    LookThroughPorDevedor.Gravacao gravar(BiFunction<String, Long, Fonte> fontes) {
        return porDevedor.gravar(SET, fontes, IMPORTACAO);
    }

    @Test
    void somaDiretaEIndiretaPorDevedorESeparaOQueNaoChegaComOMotivo() throws Exception {
        gravado.gravar(calculo(), IMPORTACAO);
        conciliacaoDoRaiz(1348746);
        var g = gravar((c, d) -> A_CONCILIADO);
        assertThat(g.nova()).isTrue();
        assertThat(g.versao()).isEqualTo(1);
        var r = g.resultado();
        // look-through: direta 600, A aberto (fator 0,5): 200 + 100, B não detalhado: 100
        assertThat(r.diretaPorDevedor()).isEqualByComparingTo("300");
        assertThat(r.indiretaPorDevedor()).isEqualByComparingTo("200");
        assertThat(r.diretaSemDevedor()).isEqualByComparingTo("300");
        assertThat(r.indiretaAteEmissor()).isEqualByComparingTo("100");
        assertThat(r.totalNaoDetalhado()).isEqualByComparingTo("100");

        mvc.perform(get(ROTA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.competencia").value("2026-09"))
                .andExpect(jsonPath("$.aviso", containsString("nada é atribuído a devedor")))
                .andExpect(jsonPath("$.versao.versao").value(1))
                .andExpect(jsonPath("$.versao.versaoLookThrough").value(1))
                .andExpect(jsonPath("$.versao.versaoConciliacao").value(1))
                .andExpect(jsonPath("$.patrimonioLiquido").value(1000))
                .andExpect(jsonPath("$.documentoCdaRaiz").value(1348746))
                .andExpect(jsonPath("$.documentoRelatorioRaiz").value(1350030))
                .andExpect(jsonPath("$.coletadoEmCdaRaiz").exists())
                .andExpect(jsonPath("$.somaIgualAoPl").value(true))
                .andExpect(jsonPath("$.soma").value(1000))
                .andExpect(jsonPath("$.diretaPorDevedor.percentualDoPl").value(30.0))
                .andExpect(jsonPath("$.indiretaPorDevedor.valor").value(200))
                .andExpect(jsonPath("$.indiretaAteEmissor.valor").value(100))
                .andExpect(jsonPath("$.naoDetalhada.valor").value(100))
                .andExpect(jsonPath("$.numeroDeDevedores").value(1))
                .andExpect(jsonPath("$.devedores[0].posicao").value(1))
                .andExpect(jsonPath("$.devedores[0].chave").value("hohl"))
                .andExpect(jsonPath("$.devedores[0].nome").value("Hohl"))
                .andExpect(jsonPath("$.devedores[0].grafias", contains("HOHL", "Hohl")))
                .andExpect(jsonPath("$.devedores[0].direta").value(300))
                .andExpect(jsonPath("$.devedores[0].indireta").value(200))
                .andExpect(jsonPath("$.devedores[0].total").value(500))
                .andExpect(jsonPath("$.devedores[0].percentualDoPl").value(50.0))
                .andExpect(
                        jsonPath("$.devedores[0].diretaDetalhe[0].documentoCda").value(1348746))
                .andExpect(jsonPath("$.devedores[0].diretaDetalhe[0].caminhoXml")
                        .value("LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]"))
                .andExpect(jsonPath("$.devedores[0].diretaDetalhe[0].documentoRelatorio")
                        .value(1350030))
                .andExpect(jsonPath("$.devedores[0].diretaDetalhe[0].pagina").value(11))
                .andExpect(
                        jsonPath("$.devedores[0].diretaDetalhe[0].coletadoEm").exists())
                .andExpect(
                        jsonPath("$.devedores[0].indiretaPorFundo[0].cnpjFundo").value(A))
                .andExpect(
                        jsonPath("$.devedores[0].indiretaPorFundo[0].nomeFundo").value("FUNDO " + A))
                .andExpect(jsonPath("$.devedores[0].indiretaPorFundo[0].parcelas[0].documentoCda")
                        .value(2))
                .andExpect(jsonPath("$.devedores[0].indiretaPorFundo[0].parcelas[0].documentoRelatorio")
                        .value(20))
                .andExpect(jsonPath("$.devedores[0].indiretaPorFundo[0].parcelas[0].pagina")
                        .value(3))
                .andExpect(jsonPath("$.devedores[0].indiretaPorFundo[0].parcelas[0].cotaNaRaiz")
                        .value("LISTA_ATIV/COTAS[1]"))
                .andExpect(jsonPath("$.devedores[0].indiretaPorFundo[0].parcelas[0].fator")
                        .value(0.5))
                .andExpect(
                        jsonPath("$.semDevedor[*].categoria", hasItems("DIRETA_SEM_DEVEDOR", "INDIRETA_ATE_EMISSOR")))
                .andExpect(jsonPath("$.semDevedor[?(@.categoria=='INDIRETA_ATE_EMISSOR')].motivo")
                        .value(contains("SEM_PAR_NO_RELATORIO")))
                .andExpect(jsonPath("$.semDevedor[?(@.categoria=='DIRETA_SEM_DEVEDOR')].posicoes")
                        .value(contains(2)))
                .andExpect(jsonPath("$.naoDetalhadoPorMotivo[0].motivo").value("PL_INCOERENTE"))
                .andExpect(jsonPath("$.investidos[0].conciliado").value(true))
                .andExpect(jsonPath("$.investidos[0].perfil").value("perfil-de-teste"))
                .andExpect(jsonPath("$.ambiguos", empty()));
        // a cota do raiz, que a conciliação liga a "Fiagro Consentini", não vira devedor direto
        var corpo = mvc.perform(get(ROTA)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(corpo).doesNotContain("Consentini");
        mvc.perform(get(ROTA).param("limite", "1")).andExpect(jsonPath("$.devedores", hasSize(1)));
        mvc.perform(get(ROTA).param("limite", "0")).andExpect(status().isBadRequest());
        mvc.perform(get(ROTA).param("limite", "101")).andExpect(status().isBadRequest());
    }

    @Test
    void investidoSemRelatorioFicaSoAteOEmissor() throws Exception {
        gravado.gravar(calculo(), IMPORTACAO);
        conciliacaoDoRaiz(1348746);
        var r = gravar(SEM_RELATORIO).resultado();
        assertThat(r.indiretaPorDevedor()).isEqualByComparingTo("0");
        assertThat(r.indiretaAteEmissor()).isEqualByComparingTo("300");
        mvc.perform(get(ROTA))
                .andExpect(jsonPath("$.devedores[0].indireta").value(0))
                .andExpect(jsonPath("$.investidos[0].conciliado").value(false))
                .andExpect(jsonPath("$.investidos[0].motivo").value("SEM_RELATORIO_GERENCIAL"))
                .andExpect(jsonPath("$.investidos[0].detalhe").value("listagem sem relatório"))
                .andExpect(jsonPath("$.semDevedor[?(@.categoria=='INDIRETA_ATE_EMISSOR')].motivo")
                        .value(contains("SEM_RELATORIO_GERENCIAL")))
                .andExpect(jsonPath("$.semDevedor[?(@.categoria=='INDIRETA_ATE_EMISSOR')].valor")
                        .value(contains(300.0)));
    }

    @Test
    void mesmoConteudoNaoGravaEFonteNovaViraVersaoNova() throws Exception {
        gravado.gravar(calculo(), IMPORTACAO);
        conciliacaoDoRaiz(1348746);
        assertThat(gravar(SEM_RELATORIO).versao()).isEqualTo(1);
        var deNovo = gravar(SEM_RELATORIO);
        assertThat(deNovo.nova()).isFalse();
        assertThat(deNovo.versao()).isEqualTo(1);
        assertThat(gravar((c, d) -> A_CONCILIADO).versao()).isEqualTo(2);
        mvc.perform(get(ROTA)).andExpect(jsonPath("$.versao.versao").value(2));
        mvc.perform(get(ROTA).param("versao", "1"))
                .andExpect(jsonPath("$.versao.versao").value(1))
                .andExpect(jsonPath("$.indiretaPorDevedor.valor").value(0));
        mvc.perform(get(ROTA).param("versao", "3")).andExpect(status().isNotFound());
    }

    @Test
    void semLookThroughSemConciliacaoOuDeOutraCdaNaoCalcula() throws Exception {
        assertThat(gravar(SEM_RELATORIO).pulada()).contains("sem look-through");
        gravado.gravar(calculo(), IMPORTACAO);
        assertThat(gravar(SEM_RELATORIO).pulada()).contains("sem conciliação");
        conciliacaoDoRaiz(999);
        var g = gravar(SEM_RELATORIO);
        assertThat(g.pulada()).contains("CDA 999").contains("1348746");
        assertThat(g.versao()).isNull();
        mvc.perform(get(ROTA)).andExpect(status().isNotFound());
        mvc.perform(get("/api/fundos/rura11/lookthrough/2026-13/devedores")).andExpect(status().isBadRequest());
    }

    @Test
    void lookThroughSemSalvaguardaNaoEServido() throws Exception {
        gravado.gravar(calculo(), IMPORTACAO);
        conciliacaoDoRaiz(1348746);
        gravar(SEM_RELATORIO);
        banco.update("update lookthrough_versao set apto_publicacao=false");
        mvc.perform(get(ROTA)).andExpect(status().isNotFound());
        mvc.perform(get(ROTA).param("versao", "1")).andExpect(status().isNotFound());
    }

    @Test
    void conciliacaoNaoAptaBloqueiaConsultaERecalculo() throws Exception {
        gravado.gravar(calculo(), IMPORTACAO);
        conciliacaoDoRaiz(1348746);
        gravar(SEM_RELATORIO);
        banco.update("update conciliacao_versao set apto_publicacao=false");
        mvc.perform(get(ROTA)).andExpect(status().isNotFound());
        mvc.perform(get(ROTA).param("versao", "1")).andExpect(status().isNotFound());
        assertThat(gravar(SEM_RELATORIO).pulada()).contains("sem conciliação");
    }

    @Test
    void posicaoRestritaNaoAparece() throws Exception {
        var creditoRestrito = new Item(
                1,
                "NO_SIGILOSO",
                Classe.CREDITO_PRIVADO,
                "COD_SIGILOSO",
                new BigDecimal("400"),
                BigDecimal.ONE,
                null,
                new Item.Emissor(S1, "EMISSOR_SIGILOSO", false),
                "DESC_SIGILOSA",
                null,
                30);
        var a = carteira(
                A,
                "600",
                2,
                creditoRestrito,
                item(2, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]", Classe.CREDITO_PRIVADO, "200", null, S2));
        var carteiras = Carteiras.emMemoria(List.of(RAIZ, a, CART_B));
        var r = new LookThrough(LookThrough.Parametros.PADRAO).abrir(RAIZ, carteiras);
        gravado.gravar(
                LookThroughGravavel.de(r, RAIZ, carteiras, LookThroughIT::origem, c -> null, List.of()), IMPORTACAO);
        conciliacaoDoRaiz(1348746);
        // mesmo que a conciliação do investido ligue o nó restrito a um devedor, ele não é exposição gravada
        var fonte = new Fonte.Conciliada(new Ligacoes(
                A,
                2,
                20,
                "p",
                Map.of("NO_SIGILOSO", List.of(new LinhaDevedor(1, "Devedor Sigiloso", BigDecimal.ONE, 1))),
                Map.of()));
        var g = gravar((c, d) -> fonte);
        assertThat(g.resultado().total()).isEqualByComparingTo("1000");
        var corpo = mvc.perform(get(ROTA))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat(corpo).doesNotContain("SIGILOSO", "Sigiloso", "NO_SIGILOSO");
    }

    @Test
    void bancoRecusaPartesQueNaoFechamOPl() {
        gravado.gravar(calculo(), IMPORTACAO);
        conciliacaoDoRaiz(1348746);
        gravar(SEM_RELATORIO);
        assertThatThrownBy(() -> banco.update(
                        "update lookthrough_devedor_versao set direta_por_devedor = direta_por_devedor + 0.01"))
                .hasMessageContaining("lookthrough_devedor_versao");
    }

    // ------------------------------------------------------------------ documentos reais

    @Autowired
    ArquivosFundosNet arquivos;

    @Autowired
    ProcessadorCda processadorCda;

    @Autowired
    RelatoriosGerenciaisImportados relatorios;

    @Autowired
    ConciliacoesGravadas conciliacoes;

    private final ObjectMapper json = new ObjectMapper();

    /**
     * Opcional: precisa de {@code COMPARADOR_FIXTURES} (CDAs e relatórios do RURA11, para a conciliação) e de
     * {@code FUNDOSNET_LOOKTHROUGH} (a coleta do look-through, com as listagens dos investidos). Confere a soma nas
     * quatro competências e grava as respostas e um resumo em {@code target/lookthrough-devedores/}, de onde saem os
     * números do docs/lookthrough.md.
     */
    @Test
    void documentosReaisSeDisponiveis() throws Exception {
        var comparador = System.getenv("COMPARADOR_FIXTURES");
        var coleta = System.getenv("FUNDOSNET_LOOKTHROUGH");
        Assumptions.assumeTrue(
                comparador != null && !comparador.isBlank() && coleta != null && !coleta.isBlank(),
                "COMPARADOR_FIXTURES e FUNDOSNET_LOOKTHROUGH são opcionais");
        var dir = Path.of(comparador);
        var cdas = new ArrayList<Long>();
        for (var linha : Files.readAllLines(dir.resolve("manifesto.tsv"))) {
            var c = linha.split("\t");
            if (!c[0].equals("rura11")) continue;
            boolean cda = c[1].equals("CDA");
            var arquivo = dir.resolve("rura11").resolve((cda ? "cda-" : "relatorio-") + c[2] + (cda ? ".xml" : ".pdf"));
            long id = Long.parseLong(c[3]);
            guardar(
                    id,
                    cda ? "Composição da Carteira (CDA)" : "Relatório Gerencial",
                    cda ? "XML" : "PDF",
                    c[2],
                    Integer.parseInt(c[4]),
                    OffsetDateTime.parse(c[5].replaceFirst("([+-]\\d\\d:\\d\\d)$", ":00$1")),
                    c[6],
                    Instant.parse(c[7]),
                    Files.readAllBytes(arquivo));
            if (cda) cdas.add(id);
        }
        for (long id : cdas)
            assertThat(processadorCda.processar(arquivos.carregar(id)).aceito()).isTrue();
        for (long id : relatorios.guardados(InformeCvm.CNPJ)) relatorios.processar(id, IMPORTACAO);
        assertThat(conciliacoes.conciliar(InformeCvm.CNPJ, IMPORTACAO).gravadas())
                .hasSize(4);

        var disco = LookThroughDoDisco.abrir(Path.of(coleta));
        var investidos = disco.devedoresDosInvestidos(DevedoresDosInvestidos.PERFIS_REGISTRADOS);
        var saida = Path.of("target", "lookthrough-devedores");
        Files.createDirectories(saida);
        var resumo = new StringBuilder(
                "| Competência | PL | Direta por devedor | Indireta por devedor | Direta sem devedor | Indireta só até o"
                        + " emissor | Não detalhada |\n|---|---|---|---|---|---|---|\n");
        for (var c : disco.competencias(R)) {
            gravado.gravar(disco.calcular(R, c, LookThrough.Parametros.PADRAO, Sucessoes.REGISTRADAS), IMPORTACAO);
            var g = porDevedor.gravar(c, investidos::fonte, IMPORTACAO);
            assertThat(g.pulada()).as(c.toString()).isNull();
            assertThat(porDevedor.gravar(c, investidos::fonte, IMPORTACAO).nova())
                    .isFalse();
            var r = g.resultado();
            assertThat(r.total()).isEqualByComparingTo(r.patrimonioLiquido());
            // nenhum investido do RURA11 publica Relatório Gerencial no Fundos.NET (listagens de 05/12/2026)
            assertThat(r.investidos()).allMatch(i -> !i.conciliado());
            resumo.append("| %s | %s | %s | %s | %s | %s | %s |\n"
                    .formatted(
                            c,
                            mi(r.patrimonioLiquido()),
                            mi(r.diretaPorDevedor()),
                            mi(r.indiretaPorDevedor()),
                            mi(r.diretaSemDevedor()),
                            mi(r.indiretaAteEmissor()),
                            mi(r.totalNaoDetalhado())));
            var resposta = pegar("/api/fundos/rura11/lookthrough/" + c + "/devedores", saida.resolve(c + ".json"));
            assertThat(resposta.get("somaIgualAoPl").asBoolean()).isTrue();
            resumo.append("\nTop 10 de ")
                    .append(c)
                    .append(":\n\n| # | Devedor | Direta | Indireta | Total | % PL |\n")
                    .append("|---|---|---|---|---|---|\n");
            for (var d : resposta.get("devedores")) {
                if (d.get("posicao").asInt() > 10) break;
                resumo.append("| %d | %s | %s | %s | %s | %s |\n"
                        .formatted(
                                d.get("posicao").asInt(),
                                d.get("nome").asText(),
                                mi(d.get("direta").decimalValue()),
                                mi(d.get("indireta").decimalValue()),
                                mi(d.get("total").decimalValue()),
                                d.get("percentualDoPl").asText()));
            }
            resumo.append("\nInvestidos:\n\n");
            for (var i : r.investidos())
                resumo.append(
                        "- %s (CDA %d): %s, %s\n".formatted(i.cnpjFundo(), i.documentoCda(), i.motivo(), i.detalhe()));
            resumo.append("\nSem devedor (categoria, motivo, valor):\n\n");
            var porMotivo = new TreeMap<String, BigDecimal>();
            r.semDevedor().forEach(s -> porMotivo.merge(s.categoria() + " " + s.motivo(), s.valor(), BigDecimal::add));
            porMotivo.forEach((k, v) ->
                    resumo.append("- ").append(k).append(": ").append(mi(v)).append('\n'));
            resumo.append('\n');
        }
        Files.writeString(saida.resolve("resumo.md"), resumo);
    }

    static String mi(BigDecimal v) {
        return v.divide(new BigDecimal("1000000"), 2, RoundingMode.HALF_UP).toPlainString();
    }

    private JsonNode pegar(String caminho, Path destino) throws Exception {
        var corpo = mvc.perform(get(caminho)).andReturn().getResponse();
        assertThat(corpo.getStatus()).as(caminho).isEqualTo(200);
        var no = json.readTree(corpo.getContentAsString(StandardCharsets.UTF_8));
        Files.writeString(destino, json.writerWithDefaultPrettyPrinter().writeValueAsString(no));
        return no;
    }

    private void guardar(
            long id,
            String tipo,
            String formato,
            String competencia,
            int versao,
            OffsetDateTime entrega,
            String sha256,
            Instant coleta,
            byte[] arquivo)
            throws Exception {
        assertThat(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(arquivo)))
                .isEqualTo(sha256);
        banco.update(
                """
                insert into documento_fundosnet(id,cnpj_fundo,categoria,tipo,data_referencia_texto,competencia,
                    data_entrega,versao,status,fonte_url,arquivo_sha256,tamanho_bytes,formato,coletado_em,arquivo)
                values (?,?,'Relatórios',?,?,?,?,?,'AC',?,?,?,?,?,?)
                """,
                id,
                InformeCvm.CNPJ,
                tipo,
                competencia,
                LocalDate.parse(competencia + "-01"),
                entrega,
                versao,
                "https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=" + id,
                sha256,
                arquivo.length,
                formato,
                coleta.atOffset(ZoneOffset.UTC),
                arquivo);
    }
}
