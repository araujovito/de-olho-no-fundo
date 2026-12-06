package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import br.dev.deolho.fundo.carteira.rastreabilidade.FundoComparado;
import br.dev.deolho.fundo.carteira.relatorio.PdfDeTeste;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Cálculo guardado e endpoint do comparador sobre PostgreSQL real. Os documentos entram direto em
 * {@code documento_fundosnet} (a coleta já tem o próprio teste); a métrica e a leitura têm testes de unidade.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ComparadorIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurar(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    @Autowired
    JdbcTemplate banco;

    @Autowired
    RastreabilidadeTrimestral rastreabilidade;

    @Autowired
    MockMvc mvc;

    @BeforeEach
    void limpar() {
        banco.execute("truncate rastreabilidade_trimestral, documento_fundosnet cascade");
    }

    /** A amostra sintética da CDA (set/2026), declarando o fundo dado. */
    private static byte[] cda(String cnpj) {
        try (var in = ComparadorIT.class.getResourceAsStream("/cda/amostra.xml")) {
            var texto = new String(Objects.requireNonNull(in).readAllBytes(), WINDOWS_1252);
            return texto.replace("<CNPJ_FDO>11111111000191</CNPJ_FDO>", "<CNPJ_FDO>" + cnpj + "</CNPJ_FDO>")
                    .getBytes(WINDOWS_1252);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void guardar(
            long id,
            String cnpj,
            String tipo,
            String formato,
            LocalDate competencia,
            int versao,
            String status,
            byte[] arquivo)
            throws Exception {
        banco.update(
                """
                insert into documento_fundosnet(id,cnpj_fundo,categoria,tipo,data_referencia_texto,competencia,
                    data_entrega,versao,status,fonte_url,arquivo_sha256,tamanho_bytes,formato,coletado_em,arquivo)
                values (?,?,'x',?,null,?,?,?,?,'https://fnet.example/x',?,?,?,?,?)
                """,
                id,
                cnpj,
                tipo,
                competencia,
                OffsetDateTime.parse("2026-10-14T12:00-03:00"),
                versao,
                status,
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(arquivo)),
                arquivo.length,
                formato,
                OffsetDateTime.parse("2026-12-05T12:00-03:00"),
                arquivo);
    }

    private static final LocalDate SET = LocalDate.of(2026, 9, 1);
    private static final String CDA = "Composição da Carteira (CDA)", RG = "Relatório Gerencial";

    @Test
    void cadaFalhaViraMotivoEACompetenciaNaoEhComparavel() throws Exception {
        var kinea = FundoComparado.KNCA11.cnpj();
        // versão 1 substituída pela 2; a 2 é lida
        guardar(10, kinea, CDA, "XML", SET, 1, "AC", cda("99999999000191"));
        guardar(11, kinea, CDA, "XML", SET, 2, "AC", cda(kinea));
        // relatório inativo não conta; o ativo não tem a tabela
        guardar(
                12,
                kinea,
                RG,
                "PDF",
                SET,
                3,
                "IN",
                new PdfDeTeste().em(40, 100, 8, "Carta do gestor").bytes());
        guardar(
                13,
                kinea,
                RG,
                "PDF",
                SET,
                1,
                "AC",
                new PdfDeTeste().em(40, 100, 8, "Carta do gestor").bytes());
        // XP: CDA sem relatório
        guardar(20, FundoComparado.XPAG11.cnpj(), CDA, "XML", SET, 1, "AC", cda(FundoComparado.XPAG11.cnpj()));
        // Itaú: CDA de outro fundo
        guardar(30, FundoComparado.RURA11.cnpj(), CDA, "XML", SET, 1, "AC", cda("99999999000191"));

        for (var f : FundoComparado.TODOS) rastreabilidade.calcular(f);
        for (var f : FundoComparado.TODOS) rastreabilidade.calcular(f); // recalcular substitui
        assertThat(banco.queryForObject("select count(*) from rastreabilidade_trimestral", Long.class))
                .isEqualTo(3);
        assertThat(banco.queryForMap("select * from rastreabilidade_trimestral where cnpj_fundo=?", kinea))
                .containsEntry("situacao", "LEITURA_RECUSADA")
                .containsEntry("documento_cda_id", 11L)
                .containsEntry("documento_relatorio_id", 13L)
                .containsEntry("perfil", "kinea-credito-agro");

        mvc.perform(get("/api/comparador/rastreabilidade"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metodo", containsString("mesma CDA")))
                .andExpect(jsonPath("$.foraDaComparacao", containsString("licença da B3")))
                .andExpect(jsonPath("$.fundos[*].ticker", contains("RURA11", "KNCA11", "XPAG11")))
                .andExpect(jsonPath("$.competenciasComparaveis", empty()))
                .andExpect(jsonPath("$.competencias[0].competencia").value("2026-09"))
                .andExpect(jsonPath("$.competencias[0].comparavel").value(false))
                .andExpect(jsonPath("$.competencias[0].faltas", hasSize(3)))
                .andExpect(jsonPath("$.competencias[0].fundos[0].situacao").value("DOCUMENTO_AUSENTE"))
                .andExpect(jsonPath(
                        "$.competencias[0].fundos[0].motivo",
                        startsWith("CDA reprovada na verificação: cnpj-do-fundo")))
                .andExpect(jsonPath("$.competencias[0].fundos[0].plCdaMilhoes").doesNotExist())
                .andExpect(jsonPath("$.competencias[0].fundos[1].situacao").value("LEITURA_RECUSADA"))
                .andExpect(jsonPath("$.competencias[0].fundos[1].plCdaMilhoes").value(0.00))
                .andExpect(
                        jsonPath("$.competencias[0].fundos[1].percentualDoPl").doesNotExist())
                .andExpect(jsonPath("$.competencias[0].fundos[1].cdaUrl", endsWith("exibirDocumento?id=11")))
                .andExpect(jsonPath("$.competencias[0].fundos[1].relatorioUrl", endsWith("exibirDocumento?id=13")))
                .andExpect(jsonPath(
                        "$.competencias[0].fundos[2].motivo",
                        is("sem Relatório Gerencial ativo de 2026-09 no Fundos.NET")))
                .andExpect(jsonPath("$.competencias[0].fundos[2].relatorioUrl").doesNotExist());
    }

    @Test
    void competenciaComNumeroDeTodosEhComparavel() throws Exception {
        int i = 0;
        for (var f : FundoComparado.TODOS) {
            i++;
            banco.update(
                    """
                    insert into rastreabilidade_trimestral(cnpj_fundo,competencia,situacao,pl_cda,valor_conciliado,
                        valor_credito,valor_cotas,pares,linhas_relatorio,motivo,perfil,calculado_em,apto_publicacao)
                    values (?,?,?,?,?,?,?,?,?,?,?,now(),true)
                    """,
                    f.cnpj(),
                    SET,
                    i == 3 ? "SEM_TABELA_POR_DEVEDOR" : "MEDIDA",
                    1_000_000_000L,
                    i == 3 ? 0 : 800_000_000L + i,
                    i == 3 ? 0 : 600_000_000L + i,
                    i == 3 ? 0 : 200_000_000L,
                    10,
                    12,
                    i == 3 ? "relatório só por setor" : null,
                    f.perfil().nome());
        }
        // competência anterior só do RURA11: aparece, com as faltas
        banco.update(
                """
                insert into rastreabilidade_trimestral(cnpj_fundo,competencia,situacao,pl_cda,valor_conciliado,
                    valor_credito,valor_cotas,pares,linhas_relatorio,perfil,calculado_em,apto_publicacao)
                values (?,'2026-06-01','MEDIDA',100,50,50,0,1,1,'x',now(),true)""",
                FundoComparado.RURA11.cnpj());
        // fundo fora do comparador não aparece
        banco.update(
                """
                insert into rastreabilidade_trimestral(cnpj_fundo,competencia,situacao,pl_cda,valor_conciliado,
                    valor_credito,valor_cotas,pares,linhas_relatorio,perfil,calculado_em,apto_publicacao)
                values ('12345678000199','2026-09-01','MEDIDA',100,50,50,0,1,1,'x',now(),true)""");

        mvc.perform(get("/api/comparador/rastreabilidade"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.competenciasComparaveis", contains("2026-09")))
                .andExpect(jsonPath("$.competencias[*].competencia", contains("2026-06", "2026-09")))
                .andExpect(jsonPath("$.competencias[0].comparavel").value(false))
                .andExpect(jsonPath("$.competencias[0].faltas", contains(startsWith("KNCA11:"), startsWith("XPAG11:"))))
                .andExpect(jsonPath("$.competencias[1].comparavel").value(true))
                .andExpect(
                        jsonPath("$.competencias[1].fundos[0].percentualDoPl").value(80.00))
                .andExpect(jsonPath("$.competencias[1].fundos[0].percentualCreditoDoPl")
                        .value(60.00))
                .andExpect(jsonPath("$.competencias[1].fundos[0].plCdaMilhoes").value(1000.00))
                .andExpect(jsonPath("$.competencias[1].fundos[0].conciliadoMilhoes")
                        .value(800.00))
                .andExpect(jsonPath("$.competencias[1].fundos[0].cotasMilhoes").value(200.00))
                .andExpect(jsonPath("$.competencias[1].fundos[0].motivo").doesNotExist())
                .andExpect(jsonPath("$.competencias[1].fundos[2].situacao").value("SEM_TABELA_POR_DEVEDOR"))
                .andExpect(
                        jsonPath("$.competencias[1].fundos[2].percentualDoPl").value(0.00))
                .andExpect(jsonPath("$.competencias[1].fundos[2].motivo").value("relatório só por setor"));
    }
}
