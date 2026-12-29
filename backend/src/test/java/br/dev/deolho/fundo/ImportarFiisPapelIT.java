package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class ImportarFiisPapelIT {
    private static PostgreSQLContainer<?> postgres;
    private static final String KNCR = "16706958000132";
    private static final String KNSC = "35864448000138";

    @DynamicPropertySource
    static void bancoDescartavel(DynamicPropertyRegistry propriedades) {
        String local = System.getenv("FUNDO_PG_TEST_IMPORT_URL");
        if (local != null) {
            if (!local.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/carteira_import_teste"))
                throw new IllegalArgumentException(
                        "FUNDO_PG_TEST_IMPORT_URL deve apontar para carteira_import_teste local");
            propriedades.add("spring.datasource.url", () -> local);
            propriedades.add("spring.datasource.username", () -> "testador");
            propriedades.add("spring.datasource.password", () -> "");
        } else {
            postgres = new PostgreSQLContainer<>("postgres:16-alpine");
            postgres.start();
            propriedades.add("spring.datasource.url", postgres::getJdbcUrl);
            propriedades.add("spring.datasource.username", postgres::getUsername);
            propriedades.add("spring.datasource.password", postgres::getPassword);
        }
    }

    @AfterAll
    static void pararBanco() {
        if (postgres != null) postgres.stop();
    }

    @Autowired
    JdbcTemplate banco;

    @Autowired
    InformeFiiCvm parser;

    @Autowired
    InformesFiiPapel gravador;

    @Autowired
    SerieLonga rura;

    @Test
    void reimportaSemDuplicarEConflitoTrimestralDesfazOMensalSemBloquearOutroFundo(@TempDir Path dir) throws Exception {
        // Fora de uma transação de teste, para que o rollback da transação real do serviço possa ser observado.
        var tickers = List.of("KNCR11", "KNSC11");
        var comando = new ImportarFiisPapel(parser, gravador);
        var argumentos = args(dir, "KNCR11,KNSC11");
        try {
            rura.gravarMensal(parser.lerMensal(SerieFiiAmostra.mensal(), 2025, Instant.EPOCH));
            rura.gravarTrimestral(parser.lerTrimestral(SerieFiiAmostra.trimestral(), 2025, Instant.EPOCH));
            var ruraAntes = banco.queryForList(
                    "select * from ativo_trimestral_fii where cnpj_classe=? order by data_referencia,versao,ordem",
                    InformeCvm.CNPJ);

            FiisPapelAmostra.gravar(dir, 2026, tickers, false);
            comando.run(argumentos);
            var mensaisAntes =
                    banco.queryForList("select * from informe_mensal_fii order by cnpj_classe,competencia,versao");
            var trimestresAntes = banco.queryForList(
                    "select * from informe_trimestral_fii order by cnpj_classe,data_referencia,versao");
            assertThat(contarMeses(KNCR)).isEqualTo(1);
            assertThat(contarMeses(KNSC)).isEqualTo(1);

            comando.run(argumentos);
            assertThat(banco.queryForList("select * from informe_mensal_fii order by cnpj_classe,competencia,versao"))
                    .isEqualTo(mensaisAntes);
            assertThat(banco.queryForList(
                            "select * from informe_trimestral_fii order by cnpj_classe,data_referencia,versao"))
                    .isEqualTo(trimestresAntes);

            // Novo mês para ambos. O trimestral de KNCR na mesma versão entra em conflito; KNSC sem conflito.
            FiisPapelAmostra.gravar(dir, 2026, tickers, true);
            assertThatThrownBy(() -> comando.run(argumentos))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("KNCR11 2026");
            assertThat(banco.queryForList(
                            """
                            select resultado from manifesto_coleta_fii
                            where ano=2026 and ticker='KNCR11' order by id
                            """,
                            String.class))
                    .containsExactly("APLICADA", "APLICADA", "FALHA_GRAVACAO");
            assertThat(contarMeses(KNCR)).isEqualTo(1);
            assertThat(contarMeses(KNSC)).isEqualTo(2);
            assertThat(banco.queryForObject(
                            "select valor_total from informe_trimestral_fii where cnpj_classe=?",
                            BigDecimal.class,
                            KNCR))
                    .isEqualByComparingTo("200");
            assertThat(banco.queryForList(
                            "select * from ativo_trimestral_fii where cnpj_classe=? order by"
                                    + " data_referencia,versao,ordem",
                            InformeCvm.CNPJ))
                    .isEqualTo(ruraAntes);
        } finally {
            banco.update("delete from manifesto_coleta_fii where ano=2026 and ticker in ('KNCR11', 'KNSC11')");
            // Somente as classes usadas neste banco descartável.
            for (String cnpj : List.of(KNCR, KNSC, InformeCvm.CNPJ)) {
                banco.update("delete from ativo_trimestral_fii where cnpj_classe=?", cnpj);
                banco.update("delete from informe_trimestral_fii where cnpj_classe=?", cnpj);
                banco.update("delete from informe_mensal_fii where cnpj_classe=?", cnpj);
                banco.update("delete from fundo where cnpj=?", cnpj);
            }
        }
    }

    @Test
    @Transactional
    void importaOsNoveFundosAPartirDosZipsOficiaisSeDisponiveis() throws Exception {
        String caminho = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(caminho != null && !caminho.isBlank(), "ZIPs oficiais de 2026 opcionais");
        Path dir = Path.of(caminho);
        var comando = new ImportarFiisPapel(parser, gravador);
        comando.run(args(dir, "HCTR11,IRIM11,KNCR11,KNSC11,KNUQ11,MCCI11,MXRF11,PCIP11,RECR11"));

        var mensal = dir.resolve("inf_mensal_fii_2026.zip");
        var trimestral = dir.resolve("inf_trimestral_fii_2026.zip");
        for (String cnpj : InformesFiiPapel.CLASSES.values()) {
            assertThat(contarMeses(cnpj)).isPositive();
            assertThat(banco.queryForList(
                            "select distinct arquivo_sha256 from informe_mensal_fii where cnpj_classe=?",
                            String.class,
                            cnpj))
                    .containsExactly(CsvCvm.sha256(Files.readAllBytes(mensal)));
            assertThat(banco.queryForList(
                            "select distinct arquivo_sha256 from informe_trimestral_fii where cnpj_classe=?",
                            String.class,
                            cnpj))
                    .containsExactly(CsvCvm.sha256(Files.readAllBytes(trimestral)));
        }
        int nomes = banco.queryForObject("select count(*) from fundo", Integer.class);
        assertThat(nomes).isEqualTo(9);
        assertThat(banco.queryForObject("select count(*) from fundo where cnpj=?", Integer.class, InformeCvm.CNPJ))
                .isZero();
        var cotasHctr = banco.queryForList(
                "select cotas_emitidas from informe_mensal_fii where cnpj_classe=?",
                BigDecimal.class,
                InformesFiiPapel.CLASSES.get("HCTR11"));
        assertThat(cotasHctr).isNotEmpty().allSatisfy(cotas -> assertThat(cotas).isEqualByComparingTo("22084202.904"));
        var posicoesAntes = posicoesDeclaradas();
        assertThat(posicoesAntes).isNotEmpty();
        var mensaisAntes =
                banco.queryForList("select * from informe_mensal_fii order by cnpj_classe,competencia,versao");
        var trimestresAntes =
                banco.queryForList("select * from informe_trimestral_fii order by cnpj_classe,data_referencia,versao");
        comando.run(args(dir, "HCTR11,IRIM11,KNCR11,KNSC11,KNUQ11,MCCI11,MXRF11,PCIP11,RECR11"));
        assertThat(banco.queryForList("select * from informe_mensal_fii order by cnpj_classe,competencia,versao"))
                .isEqualTo(mensaisAntes);
        assertThat(banco.queryForList(
                        "select * from informe_trimestral_fii order by cnpj_classe,data_referencia,versao"))
                .isEqualTo(trimestresAntes);
        assertThat(banco.queryForObject(
                        """
                select count(*) from manifesto_coleta_fii where jsonb_exists(detalhe, 'reutilizadoDe')
                """,
                        Integer.class))
                .isEqualTo(9);
        assertThat(posicoesDeclaradas()).isEqualTo(posicoesAntes);
    }

    @Test
    @Transactional
    void importaHistoricoOficialDe2016A2020SemPreencherMensaisAusentes() throws Exception {
        var caminho = System.getenv("FUNDO_FIXTURE_CVM_FII_2016_2020_DIR");
        assumeTrue(caminho != null && !caminho.isBlank(), "ZIPs históricos de 2016 a 2020 opcionais");
        var diretorio = Path.of(caminho);
        conferirZipsHistoricos(diretorio);
        var comando = new ImportarFiisPapel(parser, gravador);
        var argumentos = new DefaultApplicationArguments(
                "--fiis-papel.ano=2016",
                "--fiis-papel.ano=2017",
                "--fiis-papel.ano=2018",
                "--fiis-papel.ano=2019",
                "--fiis-papel.ano=2020",
                "--fiis-papel.ticker=HCTR11,IRIM11,KNCR11,KNSC11,KNUQ11,MCCI11,MXRF11,PCIP11,RECR11",
                "--fiis-papel.dir=" + diretorio);
        comando.run(argumentos);
        assertThat(banco.queryForObject("select count(*) from informe_mensal_fii", Integer.class))
                .isEqualTo(203);
        assertThat(banco.queryForObject("select count(*) from informe_trimestral_fii", Integer.class))
                .isEqualTo(70);
        assertThat(banco.queryForObject("select count(*) from ativo_trimestral_fii", Integer.class))
                .isEqualTo(3523);
        assertThat(banco.queryForList(
                        """
                        select cnpj_classe || ':' || data_referencia || ':v' || versao || ':' || posicoes
                        from informe_trimestral_fii where extract(year from data_referencia)=2016 order by cnpj_classe
                        """,
                        String.class))
                .containsExactly("16706958000132:2016-12-31:v1:63", "97521225000125:2016-12-31:v2:27");
        assertThat(banco.queryForObject(
                        "select count(*) from informe_mensal_fii where extract(year from competencia)=2016",
                        Integer.class))
                .isZero();
        assertThat(banco.queryForList(
                        """
                        select resultado || ':' || jsonb_array_length(detalhe #> '{coberturaMensal,lacunas}')
                        from manifesto_coleta_fii where ano=2016 and ticker in ('KNCR11','MXRF11')
                        """,
                        String.class))
                .containsExactly("APLICADA:12", "APLICADA:12");

        comando.run(new DefaultApplicationArguments(
                "--fiis-papel.ano=2016", "--fiis-papel.ticker=KNCR11,MXRF11", "--fiis-papel.dir=" + diretorio));
        assertThat(banco.queryForList(
                        """
                        select detalhe #>> '{inseridos,trimestrais}'
                        from manifesto_coleta_fii where ano=2016 and ticker in ('KNCR11','MXRF11') order by id
                        """,
                        String.class))
                .containsExactly("1", "1", "0", "0");
        assertThat(banco.queryForList(
                        """
                        select detalhe->>'inconsistencia' from manifesto_coleta_fii
                        where ano=2016 and ticker in ('KNCR11','MXRF11')
                        """,
                        String.class))
                .hasSize(4)
                .allSatisfy(motivo -> assertThat(motivo).contains("mensal oficial"));
    }

    private static void conferirZipsHistoricos(Path pasta) throws Exception {
        var hashes = Map.of(
                "inf_mensal_fii_2016.zip", "241371adbb9279811fc91dc9cb9ba8dfb6d9f23106b5f7c87b5bb5d810ee1594",
                "inf_mensal_fii_2017.zip", "4d24ef325dce8a532b9ae65f69ab19c47a01d2c78be136ea9d74d4490fea1f29",
                "inf_mensal_fii_2018.zip", "8ecca5956b4cec26c8c85b6ebcd12d5d78bd31697f8cdc54273187db46907695",
                "inf_mensal_fii_2019.zip", "ba542efca10362e6ab5a49b56add4374748f6f4eb81c0a2bedb107d144e385b9",
                "inf_mensal_fii_2020.zip", "aec2dbc88d324d002517e96cc2cf74f404bfe038c1a254f6935ef0af5c411ba5",
                "inf_trimestral_fii_2016.zip", "042079e6bd359145c723987732e1ffe2dd77fc192ec50134d0aec7e869ab5827",
                "inf_trimestral_fii_2017.zip", "18edef574db9d35f9620eedcb3123322c86931dbb2d25190205e3a703fe8c289",
                "inf_trimestral_fii_2018.zip", "61406daef4cdf406a8b205d4e70ef90c313fe5219412c1276f63e76bac39459d",
                "inf_trimestral_fii_2019.zip", "533551809790a518b2948993088aeaa249c5ddca741606293a253c98602db2fe",
                "inf_trimestral_fii_2020.zip", "30baf63f9534f49c0b1014eb5eb8dd527ac1835dad6490504088478295916965");
        for (var entrada : hashes.entrySet()) {
            assertThat(CsvCvm.sha256(Files.readAllBytes(pasta.resolve(entrada.getKey()))))
                    .as(entrada.getKey())
                    .isEqualTo(entrada.getValue());
        }
    }

    @Test
    @Transactional
    void importaCompetenciasDisponiveisDe2021(@TempDir Path dir) throws Exception {
        FiisPapelAmostra.gravar(dir, 2021, List.of("KNCR11"), false);
        var comando = new ImportarFiisPapel(parser, gravador);
        comando.run(new DefaultApplicationArguments(
                "--fiis-papel.ano=2021", "--fiis-papel.ticker=KNCR11", "--fiis-papel.dir=" + dir));

        assertThat(contarMeses(KNCR)).isEqualTo(1);
        assertThat(banco.queryForObject(
                        "select count(*) from informe_trimestral_fii where cnpj_classe=?", Integer.class, KNCR))
                .isEqualTo(1);
    }

    @Test
    @Transactional
    void carregaAmostraHistoricaOficialComLacunaDeCompetencias() throws Exception {
        // O acervo anual histórico costuma ficar separado do recorte de papel de 2026.
        // Procura o par completo em uma única pasta; não mistura ZIPs de coletas diferentes.
        var caminho = java.util.stream.Stream.of(
                        System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR"), System.getenv("FUNDO_FIXTURE_CVM_FII_DIR"))
                .filter(pasta -> pasta != null && !pasta.isBlank())
                .filter(pasta -> Files.isRegularFile(Path.of(pasta, "inf_mensal_fii_2021.zip"))
                        && Files.isRegularFile(Path.of(pasta, "inf_trimestral_fii_2021.zip")))
                .findFirst();
        assumeTrue(caminho.isPresent(), "Par de ZIPs históricos de 2021 opcional");
        String irim = InformesFiiPapel.CLASSES.get("IRIM11");
        var comando = new ImportarFiisPapel(parser, gravador);
        var argumentos = new DefaultApplicationArguments(
                "--fiis-papel.ano=2021",
                "--fiis-papel.ticker=IRIM11,KNUQ11",
                "--fiis-papel.dir=" + caminho.orElseThrow());
        comando.run(argumentos);
        comando.run(argumentos);

        assertThat(banco.queryForList(
                        "select resultado from manifesto_coleta_fii where ano=2021 and ticker='KNUQ11' order by id",
                        String.class))
                .containsExactly("CLASSE_AUSENTE", "CLASSE_AUSENTE");
        assertThat(contarMeses(InformesFiiPapel.CLASSES.get("KNUQ11"))).isZero();
        assertThat(banco.queryForList(
                        """
                select (detalhe #>> '{inseridos,mensais}')::int
                from manifesto_coleta_fii where ano=2021 and ticker='IRIM11' order by id
                """,
                        Integer.class))
                .containsExactly(8, 0);
        assertThat(banco.queryForObject(
                        """
                select jsonb_array_length(detalhe #> '{coberturaMensal,lacunas}')
                from manifesto_coleta_fii where ano=2021 and ticker='IRIM11' order by id desc limit 1
                """,
                        Integer.class))
                .isEqualTo(4);
        assertThat(contarMeses(irim)).isEqualTo(8);
        assertThat(banco.queryForObject(
                        "select count(*) from informe_trimestral_fii where cnpj_classe=?", Integer.class, irim))
                .isEqualTo(3);
    }

    @Test
    @Transactional
    void atualizaEntreColetasOficiaisEReprocessaSomenteOFundoEPeriodoPedidos() throws Exception {
        String anterior = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_ANTERIOR_DIR");
        String atual = System.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR");
        assumeTrue(anterior != null && atual != null, "Duas coletas oficiais de 2026 opcionais");
        var comando = new ImportarFiisPapel(parser, gravador);
        comando.run(args(Path.of(anterior), "HCTR11"));
        var cnpj = InformesFiiPapel.CLASSES.get("HCTR11");
        var antes = banco.queryForList("select * from informe_mensal_fii order by competencia,versao");
        assertThat(antes).hasSize(10);
        var posicoes = posicoesDeclaradas();
        comando.run(args(Path.of(atual), "HCTR11"));

        var depois = banco.queryForList("select * from informe_mensal_fii order by competencia,versao");
        assertThat(depois).hasSize(11).containsAll(antes);
        assertThat(posicoesDeclaradas()).isEqualTo(posicoes);
        assertThat(depois.getLast().get("arquivo_sha256"))
                .isEqualTo(CsvCvm.sha256(Files.readAllBytes(Path.of(atual, "inf_mensal_fii_2026.zip"))));

        var recorte = new DefaultApplicationArguments(
                "--fiis-papel.ticker=PCIP11", "--fiis-papel.competencia=2026-09", "--fiis-papel.dir=" + atual);
        comando.run(recorte);
        comando.run(recorte);
        var pcip = InformesFiiPapel.CLASSES.get("PCIP11");
        assertThat(contarMeses(pcip)).isEqualTo(1);
        assertThat(banco.queryForList(
                        "select cast(data_referencia as text) from informe_trimestral_fii where cnpj_classe=?",
                        String.class,
                        pcip))
                .containsExactly("2026-09-30");
        assertThat(banco.queryForList(
                        "select * from informe_mensal_fii where cnpj_classe=? order by competencia,versao", cnpj))
                .isEqualTo(depois);
        assertThat(banco.queryForList(
                        """
                select (detalhe #>> '{inseridos,mensais}')::int from manifesto_coleta_fii
                where ticker='PCIP11' and detalhe #>> '{recorte,mensal,0}'='2026-09' order by id
                """,
                        Integer.class))
                .containsExactly(1, 0);
    }

    @Test
    @Transactional
    void reprocessaRetificacaoTrimestralSemApagarEvidenciaAnterior(@TempDir Path dir) throws Exception {
        Files.write(
                dir.resolve("inf_trimestral_fii_2026.zip"),
                FiisPapelAmostra.trimestral(2026, List.of("KNCR11", "KNSC11"), false));
        var comando = new ImportarFiisPapel(parser, gravador);
        var recorte = new DefaultApplicationArguments(
                "--fiis-papel.ticker=KNCR11",
                "--fiis-papel.competencia=2026-03",
                "--fiis-papel.periodicidade=trimestral",
                "--fiis-papel.dir=" + dir);
        comando.run(recorte);
        var original = banco.queryForMap("select * from informe_trimestral_fii");
        var posicoesOriginais = posicoesDeclaradas();
        Files.write(
                dir.resolve("inf_trimestral_fii_2026.zip"),
                FiisPapelAmostra.trimestral(2026, List.of("KNCR11", "KNSC11"), true, 2));
        comando.run(recorte);
        comando.run(recorte);

        assertThat(banco.queryForList("select * from informe_trimestral_fii order by versao"))
                .hasSize(2)
                .first()
                .isEqualTo(original);
        assertThat(posicoesDeclaradas()).hasSize(2).containsAll(posicoesOriginais);
        assertThat(banco.queryForList(
                        "select valor_total from informe_trimestral_fii order by versao", BigDecimal.class))
                .extracting(BigDecimal::intValueExact)
                .containsExactly(200, 250);
        assertThat(contarMeses(KNCR)).isZero();
        assertThat(banco.queryForList("select ticker from fundo", String.class)).containsExactly("KNCR11");
    }

    @Test
    @Transactional
    void recorteComCompetenciaAusenteMantemOsDemaisPeriodosSemGravacao(@TempDir Path dir) throws Exception {
        FiisPapelAmostra.gravar(dir, 2026, List.of("KNCR11"), false);
        var comando = new ImportarFiisPapel(parser, gravador);
        var recorte = new DefaultApplicationArguments(
                "--fiis-papel.ticker=KNCR11",
                "--fiis-papel.competencia=2026-03",
                "--fiis-papel.competencia=2026-04",
                "--fiis-papel.periodicidade=mensal",
                "--fiis-papel.dir=" + dir);

        assertThatThrownBy(() -> comando.run(recorte)).hasMessageContaining("KNCR11 2026");
        assertThat(contarMeses(KNCR)).isZero();
        assertThat(banco.queryForObject(
                        """
                select detalhe #>> '{coberturaMensal,lacunas,0}' from manifesto_coleta_fii
                where ticker='KNCR11' and resultado='PAR_INCOMPLETO'
                """,
                        String.class))
                .isEqualTo("2026-04");
    }

    private List<Map<String, Object>> posicoesDeclaradas() {
        return banco.queryForList(
                "select * from ativo_trimestral_fii order by cnpj_classe,data_referencia,versao,ordem");
    }

    private int contarMeses(String cnpj) {
        return banco.queryForObject("select count(*) from informe_mensal_fii where cnpj_classe=?", Integer.class, cnpj);
    }

    private static DefaultApplicationArguments args(Path dir, String tickers) {
        return new DefaultApplicationArguments(
                "--fiis-papel.ano=2026", "--fiis-papel.ticker=" + tickers, "--fiis-papel.dir=" + dir);
    }
}
