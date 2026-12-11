package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.dev.deolho.fundo.companhia.governanca.Formulario;
import br.dev.deolho.fundo.companhia.governanca.LeitorRecompra;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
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
 * Governança da camada funda com o recorte real (src/test/resources/itausa/i5-governanca): gravação, reimportação,
 * conflito, recusa, a API e a varredura de dados pessoais na resposta. Também grava as amostras do frontend.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class GovernancaApiIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    static final String ITAUSA = "61532644000115";
    static final String DEXCO = "97837181000147";
    static final String AEGEA = "08827501000158";
    static final String DUPLICADA = "07857093000114";
    private static final Instant COLETA = Instant.parse("2026-12-10T22:01:43Z");
    private static final LocalDateTime DATA_FIXA = LocalDateTime.of(2026, 12, 10, 12, 0);

    /**
     * Pseudônimos das pessoas físicas do recorte (parte relacionada da Dexco; README da fase I5). Nenhum pode sair na
     * API.
     */
    static final List<String> PESSOAS_DO_RECORTE = List.of("PESSOA FISICA 001", "PESSOA FISICA 002");

    private static final Pattern CPF_FORMATADO = Pattern.compile("\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}");
    private static final Pattern ONZE_DIGITOS = Pattern.compile("\\d{11}");

    @Autowired
    GovernancaCvm leitor;

    @Autowired
    Governanca governanca;

    @Autowired
    JdbcTemplate banco;

    @Autowired
    MockMvc mvc;

    private GovernancaCvm.LoteFre fre;

    static byte[] recorte(String nome) throws IOException {
        try (var in = GovernancaApiIT.class.getResourceAsStream("/itausa/i5-governanca/" + nome)) {
            return Objects.requireNonNull(in, nome).readAllBytes();
        }
    }

    static byte[] zip(Map<String, byte[]> arquivos) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            for (var a : arquivos.entrySet()) {
                // data fixa: o mesmo recorte dá sempre o mesmo SHA-256 (as amostras do frontend o citam)
                var entrada = new ZipEntry(a.getKey());
                entrada.setTimeLocal(DATA_FIXA);
                zip.putNextEntry(entrada);
                zip.write(a.getValue());
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    static byte[] zipDe(String... nomes) throws IOException {
        var arquivos = new LinkedHashMap<String, byte[]>();
        for (var n : nomes) arquivos.put(n, recorte(n));
        // um CSV que a leitura não usa, como no ZIP real
        arquivos.put("nao_usado.csv", "X;Y\r\n".getBytes(StandardCharsets.US_ASCII));
        return zip(arquivos);
    }

    static byte[] zipFre() throws IOException {
        var f = Formulario.FRE;
        return zipDe(
                f.indice(2026),
                f.arquivo("transacao_parte_relacionada", 2026),
                f.arquivo("remuneracao_total_orgao", 2026),
                f.arquivo("auditor", 2026));
    }

    static byte[] zipFca() throws IOException {
        return zipDe(Formulario.FCA.indice(2026), Formulario.FCA.arquivo("valor_mobiliario", 2026));
    }

    static byte[] zipCgvn() throws IOException {
        return zipDe(Formulario.CGVN.indice(2026), Formulario.CGVN.arquivo("praticas", 2026));
    }

    static byte[] zipVlmo() throws IOException {
        return zipDe(Formulario.VLMO.indice(2026), Formulario.VLMO.arquivo("con", 2026));
    }

    static byte[] zipRecompra() throws IOException {
        return zipDe(
                LeitorRecompra.PROGRAMAS, LeitorRecompra.QUANTIDADES, "cia_aberta_recompra_acoes_intermediarios.csv");
    }

    @BeforeEach
    void importar() throws Exception {
        var cnpjs = governanca.escopo().cnpjs();
        fre = leitor.lerFre(zipFre(), 2026, cnpjs, COLETA);
        var r = governanca.gravarFre(fre);
        assertThat(r.entregasNovas()).isEqualTo(5);
        assertThat(r.detalhesNovos()).isEqualTo(2);
        assertThat(r.recusas()).isEmpty();
        assertThat(governanca
                        .gravarFca(leitor.lerFca(zipFca(), 2026, cnpjs, COLETA))
                        .detalhesNovos())
                .isEqualTo(2);
        assertThat(governanca
                        .gravarCgvn(leitor.lerCgvn(zipCgvn(), 2026, cnpjs, COLETA))
                        .detalhesNovos())
                .isEqualTo(2);
        // a companhia com entrega duplicada é pedida de propósito: índice e detalhe dela são recusados
        var comDuplicada = new HashSet<>(cnpjs);
        comDuplicada.add(DUPLICADA);
        var vlmo = governanca.gravarVlmo(leitor.lerVlmo(zipVlmo(), 2026, comDuplicada, COLETA));
        assertThat(vlmo.entregasNovas()).isEqualTo(21);
        assertThat(vlmo.detalhesNovos()).isEqualTo(21);
        assertThat(vlmo.recusas()).hasSize(2);
        assertThat(vlmo.recusas().get(0)).contains(DUPLICADA).contains("2 entregas para a mesma versão");
        assertThat(vlmo.recusas().get(1)).contains(DUPLICADA).contains("sem entrega correspondente no índice");
        assertThat(governanca.gravarRecompras(leitor.lerRecompra(zipRecompra(), cnpjs, COLETA)))
                .isEqualTo(31);
    }

    @Test
    void itausaComPartesRelacionadasEOrigemDeCadaNumero() throws Exception {
        mvc.perform(get("/api/companhias/61.532.644-0001-15/governanca")).andExpect(status().isOk());
        mvc.perform(get("/api/companhias/" + ITAUSA + "/governanca"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companhia.cnpj").value(ITAUSA))
                .andExpect(jsonPath("$.companhia.papel").value("holding"))
                .andExpect(jsonPath("$.criterio").value(GovernancaServida.CRITERIO_ESCOPO))
                .andExpect(jsonPath("$.partesRelacionadas.total").value(30))
                .andExpect(jsonPath("$.partesRelacionadas.nomesOmitidos").value(0))
                .andExpect(jsonPath("$.partesRelacionadas.documento.versao").value(2))
                .andExpect(
                        jsonPath("$.partesRelacionadas.documento.idDocumento").value("159348"))
                .andExpect(
                        jsonPath("$.partesRelacionadas.documento.dataEntrega").value("2026-07-03"))
                .andExpect(jsonPath("$.partesRelacionadas.transacoes", hasSize(30)))
                .andExpect(jsonPath("$.partesRelacionadas.transacoes[0].parte").value("Itaú Unibanco S.A"))
                .andExpect(jsonPath("$.partesRelacionadas.transacoes[0].montante.valor")
                        .value(4799169.26))
                .andExpect(jsonPath("$.partesRelacionadas.transacoes[0].montante.unidade")
                        .value("BRL"))
                .andExpect(jsonPath("$.partesRelacionadas.transacoes[0].montante.estado")
                        .value("informado"))
                .andExpect(jsonPath("$.partesRelacionadas.transacoes[0].montante.origem.arquivo")
                        .value("fre_cia_aberta_transacao_parte_relacionada_2026.csv"))
                .andExpect(jsonPath("$.partesRelacionadas.transacoes[0].montante.origem.linha")
                        .value(3))
                .andExpect(jsonPath("$.partesRelacionadas.transacoes[0].montante.origem.versao")
                        .value(2))
                .andExpect(jsonPath("$.partesRelacionadas.transacoes[0].montante.origem.documento")
                        .value("159348"))
                .andExpect(jsonPath("$.partesRelacionadas.transacoes[0].montante.origem.entregaEm")
                        .value("2026-07-03"))
                .andExpect(jsonPath("$.partesRelacionadas.transacoes[0].montante.origem.sha256")
                        .value(fre.sha256()))
                .andExpect(jsonPath("$.partesRelacionadas.transacoes[0].montante.origem.url")
                        .value(startsWith("http://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?")))
                .andExpect(jsonPath("$.partesRelacionadas.documento.fonteUrl")
                        .value("https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/FRE/DADOS/fre_cia_aberta_2026.zip"))
                .andExpect(jsonPath("$.partesRelacionadas.documento.coletadoEm").value("2026-12-10T22:01:43Z"))
                .andExpect(jsonPath("$.partesRelacionadas.transacoes[0].saldo.valor")
                        .value(4799169.26))
                .andExpect(jsonPath("$.partesRelacionadas.transacoes[0].saldo.informado")
                        .value("4.799.169,26"))
                // aval à Dexco: saldo em texto da companhia, lido
                .andExpect(jsonPath("$.partesRelacionadas.transacoes[9].parte").value("Dexco S.A."))
                .andExpect(jsonPath("$.partesRelacionadas.transacoes[9].saldo.valor")
                        .value(372476000.00))
                // ITSA3 e ITSA4 separadas, pelo FCA
                .andExpect(jsonPath("$.classes[*].classe", contains("ON", "PN")))
                .andExpect(jsonPath("$.classes[*].codigoNegociacao", contains("ITSA3", "ITSA4")))
                .andExpect(jsonPath("$.classes[0].origem.arquivo").value("fca_cia_aberta_valor_mobiliario_2026.csv"))
                .andExpect(jsonPath("$.lacunas", hasSize(0)));
    }

    @Test
    void textoLivreSemValorInequivocoNaoViraNumero() throws Exception {
        // Dexco: a linha com os nomes das pessoas físicas tem montante de interesse "Não há"
        var corpo = resposta(DEXCO);
        var transacoes = corpo.path("partesRelacionadas").path("transacoes");
        JsonNode omitida = null;
        for (var t : transacoes) if (t.path("parteOmitida").asBoolean()) omitida = t;
        assertThat(omitida).isNotNull();
        assertThat(omitida.path("parte").isNull()).isTrue();
        assertThat(omitida.path("relacao").asText()).isEqualTo("Membro do Conselho de Administração");
        assertThat(omitida.path("objeto").isNull()).isTrue();
        assertThat(omitida.path("natureza").isNull()).isTrue();
        assertThat(omitida.path("montante").path("valor").decimalValue()).isEqualByComparingTo("230010000");
        var interesse = omitida.path("montanteInteresse");
        assertThat(interesse.path("valor").isNull()).isTrue();
        assertThat(interesse.path("estado").asText()).isEqualTo("nao-localizado");
        assertThat(interesse.path("informado").asText()).isEqualTo("Não há");
        assertThat(interesse.path("motivo").asText()).contains("sem valor numérico inequívoco");
        assertThat(corpo.path("partesRelacionadas").path("nomesOmitidos").asInt())
                .isEqualTo(1);
    }

    @Test
    void remuneracaoAuditorECgvn() throws Exception {
        mvc.perform(get("/api/companhias/" + ITAUSA + "/governanca"))
                .andExpect(jsonPath("$.remuneracao.exercicios", hasSize(4)))
                .andExpect(jsonPath(
                        "$.remuneracao.exercicios[*].conferencia",
                        contains("CONFERE", "CONFERE", "CONFERE", "CONFERE")))
                .andExpect(jsonPath("$.remuneracao.exercicios[*].previsao", contains(false, false, false, true)))
                .andExpect(jsonPath("$.remuneracao.exercicios[2].fim").value("2025-12-31"))
                .andExpect(jsonPath("$.remuneracao.exercicios[2].totalDeclarado.valor")
                        .value(51469626.00))
                .andExpect(
                        jsonPath("$.remuneracao.exercicios[2].somaOrgaos.valor").value(51469626.00))
                .andExpect(jsonPath("$.remuneracao.exercicios[2].somaOrgaos.estado")
                        .value("calculado"))
                .andExpect(jsonPath("$.remuneracao.exercicios[2].somaOrgaos.origem.linhas", hasSize(3)))
                .andExpect(jsonPath(
                        "$.remuneracao.exercicios[2].orgaos[*].orgao",
                        containsInAnyOrder("Conselho de Administração", "Diretoria Estatutária", "Conselho Fiscal")))
                .andExpect(jsonPath("$.remuneracao.exercicios[0].orgaos[0].numeroMembros.valor")
                        .value(8.67))
                .andExpect(jsonPath("$.remuneracao.exercicios[0].orgaos[0].numeroMembros.unidade")
                        .value("pessoas (média anual)"))
                .andExpect(jsonPath("$.remuneracao.exercicios[0].orgaos[0].componentes.salario.valor")
                        .value(8970000.00))
                .andExpect(jsonPath("$.auditores.auditores", hasSize(1)))
                .andExpect(jsonPath("$.auditores.auditores[0].nome")
                        .value("BDO RCS Auditores Independentes - Sociedade Simples Limitada"))
                .andExpect(jsonPath("$.auditores.auditores[0].cnpj").value("54276936000179"))
                .andExpect(jsonPath("$.cgvn.documento.idDocumento").value("159892"))
                .andExpect(jsonPath("$.cgvn.resumo.ADOTADA").value(40))
                .andExpect(jsonPath("$.cgvn.resumo.PARCIAL").value(4))
                .andExpect(jsonPath("$.cgvn.resumo.NAO_ADOTADA").value(4))
                .andExpect(jsonPath("$.cgvn.resumo.NAO_SE_APLICA").value(6))
                .andExpect(jsonPath("$.cgvn.historico", hasSize(1)))
                .andExpect(jsonPath("$.cgvn.praticas", hasSize(54)))
                .andExpect(
                        jsonPath("$.cgvn.praticas[?(@.item=='1.2.1')].adocao").value("PARCIAL"))
                .andExpect(jsonPath("$.cgvn.praticas[?(@.item=='1.2.1')].explicacao")
                        .value(contains(startsWith("Conforme descrito no item 1.13 do Formulário de Referência"))))
                .andExpect(jsonPath("$.cgvn.praticas[?(@.item=='1.2.1')].origem.documento")
                        .value("159892"))
                .andExpect(jsonPath("$.cgvn.praticas[?(@.item=='1.2.1')].origem.entregaEm")
                        .value("2026-07-31"))
                .andExpect(jsonPath("$.cgvn.praticas[?(@.item=='1.2.1')].origem.arquivo")
                        .value("cgvn_cia_aberta_praticas_2026.csv"));
    }

    @Test
    void vlmoAgregadoComItsa3EItsa4() throws Exception {
        // padrão: os 3 meses mais recentes
        assertThat(resposta(ITAUSA).path("vlmo").path("meses")).hasSize(3);
        var corpo = resposta(ITAUSA + "/governanca?meses=24");
        var vlmo = corpo.path("vlmo");
        assertThat(vlmo.path("mesesImportados")).hasSize(10);
        assertThat(vlmo.path("meses")).hasSize(10);
        var outubro = vlmo.path("meses").get(0);
        assertThat(outubro.path("mes").asText()).isEqualTo("2026-10-01");
        var janeiro = vlmo.path("meses").get(9);
        assertThat(janeiro.path("mes").asText()).isEqualTo("2026-01-01");
        assertThat(janeiro.path("documento").path("idDocumento").asText()).isEqualTo("007617IPE010120260147596766-49");
        assertThat(janeiro.path("versoesEntregues").asInt()).isEqualTo(1);
        JsonNode on = null;
        JsonNode pn = null;
        for (var g : janeiro.path("grupos"))
            if (g.path("tipoCargo").asText().equals("Controlador ou Vinculado")
                    && g.path("empresa").asText().equals("ITAÚSA S.A.")) {
                if (g.path("classe").asText().equals("ON")) on = g;
                if (g.path("classe").asText().equals("PN")) pn = g;
            }
        assertThat(on.path("codigoNegociacao").asText()).isEqualTo("ITSA3");
        assertThat(pn.path("codigoNegociacao").asText()).isEqualTo("ITSA4");
        assertThat(on.path("saldoInicial").path("valor").decimalValue()).isEqualByComparingTo("2453270164");
        assertThat(on.path("saldoInicial").path("estado").asText()).isEqualTo("informado");
        assertThat(on.path("saldoInicial").path("origem").path("arquivo").asText())
                .isEqualTo("vlmo_cia_aberta_con_2026.csv");
        assertThat(on.path("saldoFinalCalculado").path("estado").asText()).isEqualTo("calculado");
        assertThat(pn.path("saldoInicial").path("valor").decimalValue()).isEqualByComparingTo("1317119832");
        // a controlada fica separada, sem código de negociação da Itaúsa
        for (var g : janeiro.path("grupos"))
            if (g.path("empresa").asText().equals("DEXCO S.A."))
                assertThat(g.path("codigoNegociacao").isNull()).isTrue();
        // nenhuma descrição, intermediário ou preço no VLMO
        var texto = vlmo.toString();
        assertThat(texto).doesNotContain("Itaú Corretora").doesNotContain("13.9800008467");
    }

    @Test
    void recomprasComQuantidadeAusenteNula() throws Exception {
        mvc.perform(get("/api/companhias/" + ITAUSA + "/governanca"))
                .andExpect(jsonPath("$.recompras.criterio").value(GovernancaServida.CRITERIO_RECOMPRAS))
                .andExpect(jsonPath("$.recompras.programas", hasSize(21)))
                .andExpect(jsonPath("$.recompras.programas[0].idPrograma").value(1680))
                .andExpect(jsonPath("$.recompras.programas[0].quantidadeOrdinarias.valor")
                        .value(nullValue()))
                .andExpect(jsonPath("$.recompras.programas[0].quantidadeOrdinarias.estado")
                        .value("nao-localizado"))
                .andExpect(jsonPath("$.recompras.programas[0].quantidadePreferenciais.valor")
                        .value(10000000))
                .andExpect(jsonPath("$.recompras.programas[0].quantidadePreferenciais.origem.arquivo")
                        .value(LeitorRecompra.PROGRAMAS))
                .andExpect(jsonPath("$.recompras.programas[0].quantidadePreferenciais.origem.url")
                        .value(GovernancaCvm.FONTE_RECOMPRA.toString()))
                .andExpect(jsonPath("$.recompras.programas[0].quantidadePreferenciais.origem.versao")
                        .doesNotExist())
                .andExpect(jsonPath("$.recompras.programas[0].quantidades[0].classe")
                        .value("PN"))
                .andExpect(jsonPath("$.recompras.programas[0].quantidades[0].codigoNegociacao")
                        .value("ITSA4"))
                .andExpect(jsonPath("$.recompras.programas[0].quantidades[0].emCirculacao.valor")
                        .value(5227297232L))
                .andExpect(
                        jsonPath("$.recompras.programas[0].leiturasAnteriores").value(0));
    }

    @Test
    void investidaSemDadosImportadosMostraAsLacunasSemZero() throws Exception {
        mvc.perform(get("/api/companhias/" + AEGEA + "/governanca"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companhia.nome").value("Aegea Saneamento e Participações S.A."))
                .andExpect(jsonPath("$.partesRelacionadas").value(nullValue()))
                .andExpect(jsonPath("$.remuneracao").value(nullValue()))
                .andExpect(jsonPath("$.cgvn").value(nullValue()))
                .andExpect(jsonPath("$.vlmo.meses", hasSize(0)))
                .andExpect(jsonPath("$.recompras.programas", hasSize(0)))
                .andExpect(jsonPath("$.lacunas", hasSize(5)));
        // CNPJ válido fora da camada funda: 404; inválido: 400
        mvc.perform(get("/api/companhias/33000167000101/governanca")).andExpect(status().isNotFound());
        mvc.perform(get("/api/companhias/123/governanca")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/companhias/" + AEGEA + "/governanca?meses=0")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/companhias/" + AEGEA + "/governanca?meses=25")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/companhias/" + AEGEA + "/governanca?meses=24")).andExpect(status().isOk());
        mvc.perform(get("/api/companhias/" + DUPLICADA + "/governanca")).andExpect(status().isNotFound());
    }

    @Test
    void reimportarNaoGravaEmDobro() throws Exception {
        var antes = contagens();
        var cnpjs = governanca.escopo().cnpjs();
        var r = governanca.gravarFre(leitor.lerFre(zipFre(), 2026, cnpjs, Instant.parse("2026-12-11T10:00:00Z")));
        assertThat(r.entregasNovas()).isZero();
        assertThat(r.detalhesNovos()).isZero();
        assertThat(governanca
                        .gravarVlmo(leitor.lerVlmo(zipVlmo(), 2026, cnpjs, COLETA))
                        .detalhesNovos())
                .isZero();
        assertThat(governanca
                        .gravarCgvn(leitor.lerCgvn(zipCgvn(), 2026, cnpjs, COLETA))
                        .detalhesNovos())
                .isZero();
        assertThat(governanca
                        .gravarFca(leitor.lerFca(zipFca(), 2026, cnpjs, COLETA))
                        .detalhesNovos())
                .isZero();
        assertThat(governanca.gravarRecompras(leitor.lerRecompra(zipRecompra(), cnpjs, COLETA)))
                .isZero();
        assertThat(contagens()).isEqualTo(antes);
        // a proveniência continua a da primeira coleta
        assertThat(banco.queryForObject(
                        "select count(distinct coletado_em) from gov_documento where formulario='FRE'", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void conteudoDiferenteNaMesmaVersaoFalhaSemSobrescrever() throws Exception {
        var nome = Formulario.FRE.arquivo("transacao_parte_relacionada", 2026);
        var alterado = new String(recorte(nome), StandardCharsets.ISO_8859_1)
                .replace("Contrato de alugue;3643921.00", "Contrato de alugue;3643922.00")
                .getBytes(StandardCharsets.ISO_8859_1);
        var arquivos = new LinkedHashMap<String, byte[]>();
        arquivos.put(Formulario.FRE.indice(2026), recorte(Formulario.FRE.indice(2026)));
        arquivos.put(nome, alterado);
        arquivos.put(
                Formulario.FRE.arquivo("remuneracao_total_orgao", 2026),
                recorte(Formulario.FRE.arquivo("remuneracao_total_orgao", 2026)));
        arquivos.put(Formulario.FRE.arquivo("auditor", 2026), recorte(Formulario.FRE.arquivo("auditor", 2026)));
        var lote = leitor.lerFre(zip(arquivos), 2026, governanca.escopo().cnpjs(), COLETA);
        assertThatThrownBy(() -> governanca.gravarFre(lote))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Detalhe existente com dados diferentes");
        assertThat(banco.queryForObject(
                        "select count(*) from gov_parte_relacionada where montante=3643922.00", Integer.class))
                .isZero();
        // índice com outro link na mesma versão também falha
        var indice = new String(recorte(Formulario.FRE.indice(2026)), StandardCharsets.ISO_8859_1)
                .replace("NumeroSequencialDocumento=159348", "NumeroSequencialDocumento=999999")
                .getBytes(StandardCharsets.ISO_8859_1);
        arquivos.put(Formulario.FRE.indice(2026), indice);
        arquivos.put(nome, recorte(nome));
        var outro = leitor.lerFre(zip(arquivos), 2026, governanca.escopo().cnpjs(), COLETA);
        assertThatThrownBy(() -> governanca.gravarFre(outro)).hasMessageContaining("Entrega existente");
    }

    @Test
    void zipSemOCsvRecusa() throws Exception {
        assertThatThrownBy(() -> leitor.lerFre(
                        zipDe(Formulario.FRE.indice(2026)),
                        2026,
                        governanca.escopo().cnpjs(),
                        COLETA))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("CSV não localizado: fre_cia_aberta_transacao_parte_relacionada_2026.csv");
    }

    /**
     * Varre a resposta inteira, de todas as companhias da camada funda, atrás de CPF (formatado, ou 11 dígitos num
     * texto) e dos nomes das pessoas físicas que estão no recorte. Nenhuma coluna da V24 tem CPF; o teste garante que
     * nenhum caminho os traga para a API.
     */
    @Test
    void nenhumCpfNemNomeDePessoaFisicaNaResposta() throws Exception {
        assertThat(new String(
                        recorte("fre_cia_aberta_transacao_parte_relacionada_2026.csv"), StandardCharsets.ISO_8859_1))
                .as("o recorte tem os nomes que a API não pode mostrar")
                .contains("PESSOA FISICA 001 e PESSOA FISICA 002");
        for (var cnpj : governanca.escopo().cnpjs()) {
            var corpo = mvc.perform(get("/api/companhias/" + cnpj + "/governanca"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString(StandardCharsets.UTF_8);
            assertThat(CPF_FORMATADO.matcher(corpo).find()).as(cnpj).isFalse();
            for (var nome : PESSOAS_DO_RECORTE) assertThat(corpo).as(cnpj).doesNotContain(nome);
            var textos = new ArrayList<String>();
            textos(new ObjectMapper().readTree(corpo), textos);
            for (var t : textos)
                assertThat(ONZE_DIGITOS.matcher(t.replaceAll("[.\\-/ ]", "")).matches())
                        .as(cnpj + ": " + t)
                        .isFalse();
            assertThat(corpo.toLowerCase()).doesNotContain("\"cpf");
        }
        assertThat(banco.queryForList("select column_name from information_schema.columns where table_name like 'gov_%'"
                        + " and column_name ilike '%cpf%'"))
                .isEmpty();
    }

    private static void textos(JsonNode no, List<String> saida) {
        if (no.isTextual()) saida.add(no.asText());
        for (var filho : no) textos(filho, saida);
    }

    private JsonNode resposta(String cnpj) throws Exception {
        var rota = cnpj.contains("/") ? cnpj : cnpj + "/governanca";
        return new ObjectMapper()
                .readTree(mvc.perform(get("/api/companhias/" + rota))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(StandardCharsets.UTF_8));
    }

    private Map<String, Integer> contagens() {
        var m = new LinkedHashMap<String, Integer>();
        for (var t : List.of(
                "gov_documento",
                "gov_parte_relacionada",
                "gov_remuneracao",
                "gov_auditor",
                "gov_valor_mobiliario",
                "gov_pratica_cgvn",
                "gov_vlmo_grupo",
                "gov_vlmo_movimento",
                "gov_recompra",
                "gov_recompra_quantidade")) m.put(t, banco.queryForObject("select count(*) from " + t, Integer.class));
        return m;
    }

    /**
     * As respostas da API para a Itaúsa e para a Dexco, gravadas como amostras do frontend em
     * frontend/scripts/amostras/itausa-i5-governanca-&lt;cnpj&gt;.json. Sem {@code -Damostras.atualizar=true}, compara e
     * falha se o contrato mudar. O SHA-256 citado é o do ZIP montado com o recorte, não o do arquivo da CVM.
     */
    @Test
    void amostrasDoFrontendSaoARespostaDaApi() throws Exception {
        var json = new ObjectMapper();
        var pasta = Path.of("../frontend/scripts/amostras");
        var atualizar = Boolean.getBoolean("amostras.atualizar");
        for (var cnpj : List.of(ITAUSA, DEXCO)) {
            var resposta = resposta(cnpj);
            var arquivo = pasta.resolve("itausa-i5-governanca-" + cnpj + ".json");
            if (atualizar)
                Files.writeString(arquivo, json.writerWithDefaultPrettyPrinter().writeValueAsString(resposta) + "\n");
            else
                assertThat(json.readTree(Files.readString(arquivo)))
                        .as(arquivo.toString())
                        .isEqualTo(resposta);
        }
    }
}
