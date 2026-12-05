package br.dev.deolho.fundo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.time.*;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers
class FundacaoIT {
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

    @Test
    @Transactional
    void mantemSerieMensalSeparadaDoPrecoESemConverterAusenciaEmZero() {
        banco.update("""
                insert into fundo(cnpj,nome,categoria,ticker,fonte_url,data_referencia)
                values ('00000000000000','Fundo de teste','FIAGRO','TSTE11','https://example.invalid',date '2026-01-31')
                """);
        banco.update("""
                insert into cota_mensal(fundo_cnpj,identificador_serie,data_referencia,
                valor_patrimonial_cota,fonte_url)
                values ('00000000000000','classe-teste',date '2026-01-31',null,'https://example.invalid')
                """);
        banco.update("""
                insert into preco_mercado(fundo_cnpj,ticker,data_pregao,preco_fechamento,fonte_url)
                values ('00000000000000','TSTE11',date '2026-01-30',8.50,'https://example.invalid')
                """);
        assertThat(banco.queryForObject("select count(*) from cota_diaria", Long.class)).isZero();
        assertThat(banco.queryForObject("select valor_patrimonial_cota from cota_mensal", java.math.BigDecimal.class))
                .isNull();
        assertThat(banco.queryForObject("select preco_fechamento from preco_mercado", java.math.BigDecimal.class))
                .isEqualByComparingTo("8.50");
    }

    @Test
    void flywayCriaAsTabelasSemInventarDados() {
        assertThat(banco.queryForList("""
                select table_name::text from information_schema.tables
                where table_schema = 'public' and table_type = 'BASE TABLE'
                """, String.class)).containsAll(List.of("fundo", "cota_diaria", "cota_mensal",
                "posicao_carteira", "empresa", "preco_mercado", "flyway_schema_history"));
        assertThat(banco.queryForObject("select count(*) from fundo", Long.class)).isZero();
    }

    @Autowired InformeCvm parser;
    @Autowired InformesMensais informes;

    @Test
    @Transactional
    void preservaVersoesEReprocessaSemDuplicar() throws Exception {
        var out = YearMonth.of(2026, 10);
        var set = out.minusMonths(1);
        var primeiro = parser.ler(InformeAmostra.zip(out, InformeAmostra.linha(out, 1, 42)), out, Instant.EPOCH);
        var revisao = parser.ler(InformeAmostra.zip(out, InformeAmostra.linha(out, 2, 43)), out, Instant.EPOCH);
        var outroMes = parser.ler(InformeAmostra.zip(set, InformeAmostra.linha(set, 1, 41)), set, Instant.EPOCH);
        assertThat(informes.gravar(primeiro)).isEqualTo(1);
        assertThat(informes.gravar(primeiro)).isZero();
        assertThat(informes.gravar(outroMes)).isEqualTo(1);
        assertThat(informes.gravar(revisao)).isEqualTo(1);
        assertThat(informes.gravar(primeiro)).isZero();
        assertThat(informes.vigentes()).extracting(InformesMensais.Observacao::numeroCotistas)
                .containsExactly(43, 41);
        assertThat(informes.consultar(out.atDay(1), null)).extracting(InformesMensais.Observacao::versao)
                .containsExactly(2, 1);
        assertThat(banco.queryForObject("select numero_cotistas from cota_mensal where data_referencia='2026-10-01'",
                Integer.class)).isEqualTo(43);
    }

    @Test
    @Transactional
    void conflitoNaoSobrescreveVersaoGravada() throws Exception {
        var out = YearMonth.of(2026, 10);
        var primeiro = parser.ler(InformeAmostra.zip(out, InformeAmostra.linha(out, 1, 42)), out, Instant.EPOCH);
        var conflito = parser.ler(InformeAmostra.zip(out, InformeAmostra.linha(out, 1, 99)), out, Instant.EPOCH);
        informes.gravar(primeiro);
        assertThatThrownBy(() -> informes.gravar(conflito)).hasMessageContaining("valores diferentes");
        assertThat(informes.vigentes()).singleElement().satisfies(linha -> assertThat(linha.numeroCotistas()).isEqualTo(42));
    }
}
