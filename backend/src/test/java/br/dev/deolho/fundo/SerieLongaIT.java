package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.*;
import java.util.ArrayList;
import java.util.List;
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
class SerieLongaIT {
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
    InformeFiiCvm parser;

    @Autowired
    InformeCvm parserFiagro;

    @Autowired
    InformesMensais fiagro;

    @Autowired
    SerieLonga serie;

    @Autowired
    MockMvc mvc;

    private static final Instant COLETA = Instant.parse("2026-12-05T11:50:00Z");

    /** Linha do CSV Fiagro com os valores reais da competência (o nome não importa para a série). */
    private byte[] fiagro(YearMonth mes, String entrega, int versao, String pl, String vpc, int cotistas)
            throws Exception {
        return InformeAmostra.zip(
                mes,
                "42479593000160;RURA11;" + mes.atDay(1) + ";" + entrega + ";" + versao + ";BRRURAR01M16;" + pl + ";"
                        + vpc + ";" + cotistas + ";160099509");
    }

    private void gravarFiagro(YearMonth mes, String entrega, String pl, String vpc, int cotistas) throws Exception {
        fiagro.gravar(parserFiagro.ler(fiagro(mes, entrega, 1, pl, vpc, cotistas), mes, COLETA));
    }

    @Test
    void reimportarNaoDuplicaEVersaoNovaViraVigente() throws Exception {
        var lote = parser.lerMensal(SerieFiiAmostra.mensal(), 2025, COLETA);
        assertThat(serie.gravarMensal(lote)).isEqualTo(2);
        assertThat(serie.gravarMensal(lote)).isZero();

        var abr = lote.meses().getFirst();
        var reapresentado = new InformeFiiCvm.MesFii(
                abr.competencia(),
                2,
                LocalDate.of(2025, 7, 1),
                abr.nome(),
                abr.isin(),
                abr.pl(),
                abr.vpc(),
                86704,
                abr.cotas(),
                abr.valorAtivo(),
                abr.dataInformacaoCotistas());
        var revisao = new InformeFiiCvm.LoteMensal(
                lote.cnpjClasse(),
                List.of(reapresentado),
                lote.fonte(),
                lote.arquivos(),
                lote.sha256(),
                COLETA.plusSeconds(60));
        assertThat(serie.gravarMensal(revisao)).isEqualTo(1);
        assertThat(serie.gravarMensal(lote)).isZero();

        assertThat(banco.queryForObject("select count(*) from informe_mensal_fii", Integer.class))
                .isEqualTo(3);
        assertThat(serie.serie().serie().getFirst().pontos()).singleElement().satisfies(p -> {
            assertThat(p.versao()).isEqualTo(2);
            assertThat(p.numeroCotistas()).isEqualTo(86704);
        });
    }

    @Test
    void mesmaVersaoComValorDiferenteFalhaSemSobrescrever() throws Exception {
        var lote = parser.lerMensal(SerieFiiAmostra.mensal(), 2025, COLETA);
        serie.gravarMensal(lote);
        var abr = lote.meses().getFirst();
        var conflito = new InformeFiiCvm.LoteMensal(
                lote.cnpjClasse(),
                List.of(new InformeFiiCvm.MesFii(
                        abr.competencia(),
                        1,
                        abr.entrega(),
                        abr.nome(),
                        abr.isin(),
                        abr.pl().add(java.math.BigDecimal.ONE),
                        abr.vpc(),
                        abr.cotistas(),
                        abr.cotas(),
                        abr.valorAtivo(),
                        abr.dataInformacaoCotistas())),
                lote.fonte(),
                lote.arquivos(),
                lote.sha256(),
                COLETA);
        assertThatThrownBy(() -> serie.gravarMensal(conflito)).hasMessageContaining("valores diferentes");
        assertThat(banco.queryForObject(
                        "select patrimonio_liquido from informe_mensal_fii where competencia='2025-04-01'",
                        java.math.BigDecimal.class))
                .isEqualByComparingTo("1635392258.51");
    }

    @Test
    void carteiraTrimestralIdempotenteEConflitoDeConteudoFalha() throws Exception {
        var lote = parser.lerTrimestral(SerieFiiAmostra.trimestral(), 2025, COLETA);
        assertThat(serie.gravarTrimestral(lote)).isEqualTo(1);
        assertThat(serie.gravarTrimestral(lote)).isZero();
        assertThat(banco.queryForObject("select count(*) from ativo_trimestral_fii", Integer.class))
                .isEqualTo(5);

        var t = lote.trimestres().getFirst();
        var ativos = new ArrayList<>(t.ativos());
        ativos.removeLast();
        var conflito = new InformeFiiCvm.LoteTrimestral(
                lote.cnpjClasse(),
                List.of(new InformeFiiCvm.TrimestreFii(t.dataReferencia(), t.versao(), t.entrega(), t.nome(), ativos)),
                lote.fonte(),
                lote.arquivos(),
                lote.sha256(),
                COLETA);
        assertThatThrownBy(() -> serie.gravarTrimestral(conflito)).hasMessageContaining("valores diferentes");
        assertThat(banco.queryForObject("select count(*) from ativo_trimestral_fii", Integer.class))
                .isEqualTo(5);
    }

    @Test
    void serieJuntaFiiEFiagroComLacunaExplicitaECotaIncoerenteMarcada() throws Exception {
        serie.gravarMensal(parser.lerMensal(SerieFiiAmostra.mensal(), 2025, COLETA));
        serie.gravarTrimestral(parser.lerTrimestral(SerieFiiAmostra.trimestral(), 2025, COLETA));
        // Valores reais do Fiagro: em jun/2025 a cota declarada é igual ao PL; jul e ago/2025 não são gravados aqui.
        gravarFiagro(YearMonth.of(2025, 6), "2025-07-15", "1638848963.18", "1638848963.18", 87262);
        gravarFiagro(YearMonth.of(2025, 9), "2025-10-10", "1647757171.54", "10.29", 85489);

        mvc.perform(get("/api/fundos/rura11/serie-longa"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inicio").value("2025-04"))
                .andExpect(jsonPath("$.fim").value("2025-09"))
                .andExpect(jsonPath("$.meses").value(6))
                .andExpect(jsonPath("$.lacunas", contains("2025-07", "2025-08")))
                .andExpect(jsonPath(
                        "$.serie[*].situacao",
                        contains("INFORMADO", "INFORMADO", "INFORMADO", "LACUNA", "LACUNA", "INFORMADO")))
                .andExpect(jsonPath("$.serie[3].pontos", hasSize(0)))
                .andExpect(jsonPath("$.serie[0].pontos[0].regime").value("FII"))
                .andExpect(jsonPath("$.serie[0].pontos[0].patrimonioLiquido").value(1635392258.51))
                .andExpect(jsonPath("$.serie[0].pontos[0].fonteUrl")
                        .value("https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/inf_mensal_fii_2025.zip"))
                .andExpect(jsonPath("$.serie[0].pontos[0].arquivosCsv")
                        .value("inf_mensal_fii_geral_2025.csv + inf_mensal_fii_complemento_2025.csv"))
                .andExpect(jsonPath("$.serie[0].pontos[0].dataEntrega").value("2025-05-12"))
                .andExpect(jsonPath("$.serie[0].pontos[0].coletadoEm", startsWith("2026-12-05T11:50")))
                .andExpect(jsonPath("$.serie[0].pontos[0].cotaCoerente").value(true))
                .andExpect(jsonPath("$.serie[2].pontos[0].regime").value("FIAGRO"))
                .andExpect(jsonPath("$.serie[2].pontos[0].arquivosCsv").value("inf_mensal_fiagro_202506.csv"))
                .andExpect(jsonPath("$.serie[2].pontos[0].valorPatrimonialCota").value(1638848963.18))
                .andExpect(jsonPath("$.serie[2].pontos[0].cotaCoerente").value(false))
                .andExpect(jsonPath("$.serie[2].pontos[0].observacao", containsString("dá 10.2364")))
                .andExpect(jsonPath("$.serie[5].pontos[0].cotaCoerente").value(true));
    }

    @Test
    void mesComDuasFontesMostraAsDuasSemEscolher() throws Exception {
        serie.gravarMensal(parser.lerMensal(SerieFiiAmostra.mensal(), 2025, COLETA));
        // sintético: nos arquivos reais o Fiagro de mai/2025 não traz o RURA11
        gravarFiagro(YearMonth.of(2025, 5), "2025-06-20", "1638806127.60", "10.24", 87443);
        var maio = serie.serie().serie().getLast();
        assertThat(maio.situacao()).isEqualTo("DUAS_FONTES");
        assertThat(maio.pontos()).extracting(SerieLonga.Ponto::regime).containsExactly("FII", "FIAGRO");
    }

    @Test
    void carteiraFiiPorDataComAtivosNaOrdem() throws Exception {
        serie.gravarTrimestral(parser.lerTrimestral(SerieFiiAmostra.trimestral(), 2025, COLETA));
        mvc.perform(get("/api/fundos/rura11/serie-longa/carteiras-fii/2025-03-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.informe.posicoes").value(5))
                .andExpect(jsonPath("$.informe.valorTotal").value(100203396.98))
                .andExpect(jsonPath("$.informe.dataEntrega").value("2025-05-12"))
                .andExpect(jsonPath("$.ativos[*].ordem", contains(1, 2, 3, 4, 5)))
                .andExpect(jsonPath("$.ativos[0].emissor").value("CERES SECURITIZ"))
                .andExpect(jsonPath("$.ativos[0].cnpjEmissor").value("41534746000162"));
        mvc.perform(get("/api/fundos/rura11/serie-longa/carteiras-fii/2025-06-30"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/fundos/rura11/serie-longa/carteiras-fii/2025-13")).andExpect(status().isBadRequest());
    }

    /**
     * Opcional: a série inteira a partir dos ZIPs oficiais numa pasta ({@code FUNDO_FIXTURE_CVM_FII_DIR}), com os
     * anuais do FII de 2022 a 2025 e os mensais do Fiagro de 202505 a 202610, nomes como na CVM.
     */
    @Test
    void serieRealDosArquivosOficiaisSeDisponiveis() throws Exception {
        var dir = System.getenv("FUNDO_FIXTURE_CVM_FII_DIR");
        org.junit.jupiter.api.Assumptions.assumeTrue(dir != null && !dir.isBlank(), "ZIPs oficiais locais opcionais");
        for (int ano = 2022; ano <= 2025; ano++) {
            serie.gravarMensal(parser.lerMensal(
                    java.nio.file.Files.readAllBytes(java.nio.file.Path.of(dir, "inf_mensal_fii_" + ano + ".zip")),
                    ano,
                    COLETA));
            serie.gravarTrimestral(parser.lerTrimestral(
                    java.nio.file.Files.readAllBytes(java.nio.file.Path.of(dir, "inf_trimestral_fii_" + ano + ".zip")),
                    ano,
                    COLETA));
        }
        var mai25 = YearMonth.of(2025, 5);
        var zipMaio = java.nio.file.Files.readAllBytes(java.nio.file.Path.of(dir, "inf_mensal_fiagro_202505.zip"));
        assertThatThrownBy(() -> parserFiagro.ler(zipMaio, mai25, COLETA)).hasMessageContaining("não consta");
        for (var mes = YearMonth.of(2025, 6); !mes.isAfter(YearMonth.of(2026, 10)); mes = mes.plusMonths(1))
            fiagro.gravar(parserFiagro.ler(
                    java.nio.file.Files.readAllBytes(
                            java.nio.file.Path.of(dir, "inf_mensal_fiagro_" + InformeCvm.MES.format(mes) + ".zip")),
                    mes,
                    COLETA));

        var s = serie.serie();
        assertThat(s.inicio()).isEqualTo(YearMonth.of(2022, 2));
        assertThat(s.fim()).isEqualTo(YearMonth.of(2026, 10));
        assertThat(s.meses()).isEqualTo(57);
        assertThat(s.lacunas()).isEmpty();
        assertThat(s.serie()).allSatisfy(m -> assertThat(m.situacao()).isEqualTo("INFORMADO"));
        assertThat(s.serie())
                .filteredOn(m -> m.pontos().getFirst().regime().equals("FII"))
                .hasSize(40);
        var abr25 = s.serie().get(38);
        assertThat(abr25.competencia()).isEqualTo(YearMonth.of(2025, 4));
        assertThat(abr25.pontos().getFirst()).satisfies(p -> {
            assertThat(p.regime()).isEqualTo("FII");
            assertThat(p.patrimonioLiquido()).isEqualByComparingTo("1635392258.51");
            assertThat(p.numeroCotistas()).isEqualTo(86703);
        });
        assertThat(s.serie())
                .filteredOn(m -> Boolean.FALSE.equals(m.pontos().getFirst().cotaCoerente()))
                .extracting(SerieLonga.Mes::competencia)
                .containsExactly(YearMonth.of(2025, 6), YearMonth.of(2025, 7), YearMonth.of(2025, 8));
        assertThat(s.serie()).flatExtracting(SerieLonga.Mes::carteirasFii).hasSize(13);
    }

    @Test
    void semImportacaoASerieEVazia() throws Exception {
        mvc.perform(get("/api/fundos/rura11/serie-longa"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meses").value(0))
                .andExpect(jsonPath("$.serie", hasSize(0)));
    }
}
