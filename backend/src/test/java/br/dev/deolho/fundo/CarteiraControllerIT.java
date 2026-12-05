package br.dev.deolho.fundo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@Testcontainers
@Transactional
class CarteiraControllerIT {
    @Container static final PostgreSQLContainer<?> PG = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", PG::getJdbcUrl);
        registro.add("spring.datasource.username", PG::getUsername);
        registro.add("spring.datasource.password", PG::getPassword);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired CarteiraController api;

    @Test
    void mantemPosicoesSeparadasSemExporRestritasNemInventarDevedor() {
        documento(10101, 1, "AC", true);
        posicao(10101, 1, 0, 200);
        posicao(10101, 2, 0, 100);
        posicao(10101, 3, 10, 900);
        var resultado = api.consultar("2026-09");
        assertThat(resultado.competencia().toString()).isEqualTo("2026-09-01");
        assertThat(resultado.documentoId()).isEqualTo(10101);
        assertThat(resultado.patrimonioLiquido()).isEqualByComparingTo("10000");
        assertThat(resultado.posicoesRestritas()).isEqualTo(1);
        assertThat(resultado.posicoes()).extracting(CarteiraController.Posicao::ordem).containsExactly(1, 2);
        assertThat(resultado.posicoes()).extracting(CarteiraController.Posicao::estadoDevedor)
                .containsOnly("NAO_CONFIRMADO");
        assertThat(resultado.fonteUrl()).endsWith("id=10101");
    }

    @Test
    void naoPromoveVersaoAnteriorQuandoAtualFoiRecusada() {
        documento(10101, 1, "AC", true);
        documento(10102, 2, "AC", false);
        assertThatThrownBy(() -> api.consultar(null)).isInstanceOfSatisfying(ResponseStatusException.class,
                ex -> assertThat(ex.getStatusCode().value()).isEqualTo(404));
    }

    @Test
    void naoServeDocumentoCanceladoOuMesInvalido() {
        documento(10101, 1, "CC", true);
        assertThatThrownBy(() -> api.consultar("2026-09")).isInstanceOfSatisfying(ResponseStatusException.class,
                ex -> assertThat(ex.getStatusCode().value()).isEqualTo(404));
        assertThatThrownBy(() -> api.consultar("2026-13")).isInstanceOfSatisfying(ResponseStatusException.class,
                ex -> assertThat(ex.getStatusCode().value()).isEqualTo(400));
    }

    void documento(long id, int versao, String status, boolean aceita) {
        jdbc.update("""
            insert into documento_fundosnet(id,cnpj_fundo,categoria,tipo,competencia,data_entrega,
                versao,status,fonte_url,arquivo_sha256,tamanho_bytes,formato,coletado_em,arquivo)
            values (?,'42479593000160','CDA','Composição da Carteira (CDA)',date '2026-09-01',now(),
                ?,?,'https://example.invalid',repeat('a',64),1,'XML',now(),decode('41','hex'))
            """, id, versao, status);
        if (aceita) jdbc.update("""
            insert into carteira_cda(documento_id,cnpj_fundo,competencia,gerado_em,patrimonio_liquido,importado_em)
            values (?,'42479593000160',date '2026-09-01',date '2026-09-30',10000,now())
            """, id);
    }

    void posicao(long id, int ordem, int dias, int valor) {
        jdbc.update("""
            insert into posicao_cda(documento_id,ordem,bloco,caminho_xml,emissor_cnpj,emissor_nome,
                vencimento,remuneracao,dias_confidencialidade,valor,natureza)
            values (?,?,'TIT_AGRO_CRED_PRIV',?,'11111111000191','Emissor de teste',date '2027-12-28',
                'NAO_INFORMADA',?,?,'ATIVO')
            """, id, ordem, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[" + ordem + "]", dias, valor);
    }
}
