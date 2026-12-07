package br.dev.deolho.fundo;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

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
 * A API da carteira contra um PostgreSQL real, com linhas gravadas como o importador grava. O que se confere é o
 * contrato da ficha: versão vigente escolhida às claras, fonte de cada número, competência da CDA e ausência que
 * continua ausência.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CarteiraApiIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final String SHA = "a".repeat(64);

    @Autowired
    MockMvc http;

    @Autowired
    JdbcTemplate banco;

    @BeforeEach
    void gravarCarteiras() {
        banco.execute("truncate demonstracao_financeira cascade");
        banco.update("delete from posicao_cda");
        banco.update("delete from carteira_cda");
        banco.update("delete from verificacao_documento");
        banco.update("delete from documento_fundosnet");
        // set/2026 reapresentada: a versão 1 ficou inativa (IC) e a 2 é a ativa
        documento(100, "2026-09-01", 1, "IC", "2026-10-14 12:37-03");
        documento(101, "2026-09-01", 2, "AC", "2026-10-20 10:00-03");
        documento(90, "2026-06-01", 1, "AC", "2026-07-15 10:00-03");
        // CDA de outro fundo não aparece na ficha do RURA11
        banco.update(
                """
                insert into documento_fundosnet(id,cnpj_fundo,categoria,tipo,data_referencia_texto,competencia,data_entrega,
                  versao,status,fonte_url,arquivo_sha256,tamanho_bytes,formato,coletado_em,arquivo)
                values (200,'11111111000191','Informes Periódicos','Composição da Carteira (CDA)','10/2026',date '2026-10-01',
                  now(),1,'AC','https://example.invalid',?,1,'XML',now(),'\\x00'::bytea)""",
                SHA);
        banco.update(
                "insert into carteira_cda values (200,'11111111000191',date '2026-10-01',date '2026-11-01',1,now())");
        for (long id : new long[] {100, 101, 90}) {
            banco.update(
                    "insert into carteira_cda values (?,?,(select competencia from documento_fundosnet where id=?),"
                            + "date '2026-10-09',?,now())",
                    id,
                    InformeCvm.CNPJ,
                    id,
                    id == 90 ? 1600 : 1645);
            banco.update(
                    """
                    insert into posicao_cda(documento_id,ordem,bloco,caminho_xml,codigo_tipo_ativo,emissor_cnpj,emissor_nome,
                      vencimento,remuneracao,indexador,percentual_indexador,spread,dias_confidencialidade,quantidade,valor,natureza)
                    values (?,1,'TIT_AGRO_CRED_PRIV','LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]',36,'33333333000191',null,
                      date '2027-12-29','POS_FIXADA','DI1',100,null,0,16800,450.00,'ATIVO')""",
                    id);
            banco.update(
                    """
                    insert into posicao_cda(documento_id,ordem,bloco,caminho_xml,cnpj_fundo_investido,dias_confidencialidade,
                      quantidade,valor,natureza)
                    values (?,2,'COTAS','LISTA_ATIV/COTAS[1]','22222222000191',0,null,300.00,'ATIVO')""",
                    id);
        }
        banco.update(
                """
                insert into verificacao_documento values
                  (101,'saldo-contra-pl','INFORMATIVA',false,'ativos − a pagar − PL = R$ 17,3 mi',now()),
                  (101,'cnpj-do-fundo','BLOQUEANTE',true,'ok',now())""");
    }

    private void documento(long id, String competencia, int versao, String status, String entrega) {
        banco.update(
                """
                insert into documento_fundosnet(id,cnpj_fundo,categoria,tipo,data_referencia_texto,competencia,data_entrega,
                  versao,status,fonte_url,arquivo_sha256,tamanho_bytes,formato,coletado_em,arquivo)
                values (?,?,'Informes Periódicos','Composição da Carteira (CDA)',?,?::date,?::timestamptz,?,?,
                  'https://example.invalid/download',?,1,'XML',now(),'\\x00'::bytea)""",
                id,
                InformeCvm.CNPJ,
                competencia.substring(5, 7) + "/" + competencia.substring(0, 4),
                competencia,
                entrega,
                versao,
                status,
                SHA);
    }

    @Test
    void listaUmaCarteiraVigentePorCompetenciaComAsOutrasVersoesAVista() throws Exception {
        http.perform(get("/api/fundos/rura11/carteiras"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].documento.competencia").value("2026-09"))
                .andExpect(jsonPath("$[0].documento.id").value(101))
                .andExpect(jsonPath("$[0].documento.status").value("AC"))
                .andExpect(jsonPath("$[0].outrasVersoes", contains(100)))
                .andExpect(jsonPath("$[0].posicoes").value(2))
                .andExpect(jsonPath("$[1].documento.competencia").value("2026-06"))
                .andExpect(jsonPath("$[1].outrasVersoes", empty()));
    }

    @Test
    void cadaNumeroLevaAoDocumentoDeOrigem() throws Exception {
        http.perform(get("/api/fundos/rura11/carteiras/2026-09"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumo.documento.fonteUrl")
                        .value("https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=101"))
                .andExpect(jsonPath("$.resumo.documento.arquivoSha256").value(SHA))
                .andExpect(jsonPath("$.resumo.documento.geradoEm").value("2026-10-09"))
                .andExpect(jsonPath("$.posicoes[0].caminhoXml").value("LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]"))
                .andExpect(jsonPath("$.verificacoes[*].regra", contains("cnpj-do-fundo", "saldo-contra-pl")))
                .andExpect(jsonPath("$.verificacoes[1].aprovada").value(false));
    }

    @Test
    void oQueODocumentoNaoTrazSaiNuloENaoZero() throws Exception {
        http.perform(get("/api/fundos/rura11/carteiras/2026-09"))
                .andExpect(jsonPath("$.posicoes[0].remuneracao.spread").value(nullValue()))
                .andExpect(content().string(containsString("\"spread\":null"))) // o campo existe e é nulo
                .andExpect(jsonPath("$.posicoes[0].emissor.cnpj").value("33333333000191"))
                .andExpect(jsonPath("$.posicoes[0].emissor.nome").value(nullValue()))
                .andExpect(jsonPath("$.posicoes[1].emissor").value(nullValue()))
                .andExpect(jsonPath("$.posicoes[1].remuneracao").value(nullValue()))
                .andExpect(jsonPath("$.posicoes[1].quantidade").value(nullValue()))
                .andExpect(jsonPath("$.posicoes[1].cnpjFundoInvestido").value("22222222000191"))
                .andExpect(jsonPath("$.posicoes[1].tipoAtivo").value(nullValue())); // cotas: o XML não traz COD_TP_ATIV
    }

    @Test
    void tipoDoTituloSaiComOCodigoEONomeDaTabelaDaCvm() throws Exception {
        http.perform(get("/api/fundos/rura11/carteiras/2026-09"))
                .andExpect(jsonPath("$.posicoes[0].tipoAtivo.codigo").value(36))
                .andExpect(jsonPath("$.posicoes[0].tipoAtivo.nome").value("CRA"));
    }

    @Test
    void versaoMaisRecenteRecusadaOuInativaNaoPromoveVersaoAntiga() throws Exception {
        documento(102, "2026-09-01", 3, "AC", "2026-10-21 10:00-03");
        http.perform(get("/api/fundos/rura11/carteiras/2026-09")).andExpect(status().isNotFound());
        http.perform(get("/api/fundos/rura11/carteiras/atual")).andExpect(status().isNotFound());
        banco.update("update documento_fundosnet set status='IC' where id=102");
        http.perform(get("/api/fundos/rura11/carteiras/2026-09")).andExpect(status().isNotFound());
        http.perform(get("/api/fundos/rura11/carteiras"))
                .andExpect(jsonPath("$[*].documento.competencia", contains("2026-06")));
    }

    @Test
    void atualNaoTrocaMesIndisponivelPorMesAntigo() throws Exception {
        documento(103, "2026-10-01", 1, "AC", "2026-11-20 10:00-03");
        http.perform(get("/api/fundos/rura11/carteiras/atual")).andExpect(status().isNotFound());
        http.perform(get("/api/fundos/rura11/carteiras/2026-09")).andExpect(status().isOk());
    }

    @Test
    void omitePosicaoRestritaETemContagemConsistente() throws Exception {
        banco.update("update posicao_cda set dias_confidencialidade=30 where documento_id=101 and ordem=2");
        http.perform(get("/api/fundos/rura11/carteiras/atual"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumo.documento.id").value(101))
                .andExpect(jsonPath("$.resumo.temRestricoes").value(true))
                .andExpect(jsonPath("$.resumo.posicoes").value(1))
                .andExpect(jsonPath("$.posicoes[*].ordem", contains(1)));
    }

    @Test
    void competenciaSemCdaEFormatoErrado() throws Exception {
        http.perform(get("/api/fundos/rura11/carteiras/2025-01")).andExpect(status().isNotFound());
        http.perform(get("/api/fundos/rura11/carteiras/2026-10")).andExpect(status().isNotFound()); // é de outro fundo
        http.perform(get("/api/fundos/rura11/carteiras/set-2026")).andExpect(status().isBadRequest());
    }
}
