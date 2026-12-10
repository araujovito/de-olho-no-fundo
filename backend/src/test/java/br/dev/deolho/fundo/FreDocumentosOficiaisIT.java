package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.dev.deolho.fundo.companhia.societario.LeitorFre;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipInputStream;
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
 * A importação inteira do FRE de 2023 a 2026 com os arquivos reais da CVM, se estiverem em {@code CVM_CIA_DADOS}
 * ({@code cad_cia_aberta.csv} e {@code fre_cia_aberta_AAAA.zip}, como a CVM publica). Confere os critérios de aceite
 * da fase I1 nos dados completos e varre o banco e a API da camada funda atrás de qualquer CPF que esteja nos
 * arquivos originais. Grava em {@code target/fre-oficial/} o relatório de onde saem os números de docs/itausa-fre.md.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class FreDocumentosOficiaisIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    static final Pattern CPF_FORMATADO = Pattern.compile("[0-9]{3}\\.[0-9]{3}\\.[0-9]{3}-[0-9]{2}");
    static final Pattern ONZE_DIGITOS = Pattern.compile("(?<![0-9])[0-9]{11}(?![0-9])");

    @Autowired
    CompanhiasCvm companhiasCvm;

    @Autowired
    Companhias companhias;

    @Autowired
    FreCvm leitor;

    @Autowired
    FreSocietario fre;

    @Autowired
    JdbcTemplate banco;

    @Autowired
    MockMvc mvc;

    @Test
    void freDe2023a2026() throws Exception {
        var dir = System.getenv("CVM_CIA_DADOS");
        assumeTrue(dir != null && Files.isDirectory(Path.of(dir)), "CVM_CIA_DADOS não definido");
        var d = Path.of(dir);
        var cadastro = d.resolve("cad_cia_aberta.csv");
        companhias.gravarUniverso(companhiasCvm.lerCadastro(
                Files.readAllBytes(cadastro),
                Files.getLastModifiedTime(cadastro).toInstant()));
        var universo = companhias.universo();
        var relatorio = new ArrayList<String>();
        var cpfs = new HashSet<String>();
        for (int ano = 2023; ano <= 2026; ano++) {
            var zip = d.resolve("fre_cia_aberta_" + ano + ".zip");
            var bytes = Files.readAllBytes(zip);
            cpfs.addAll(cpfsDoArquivo(bytes, LeitorFre.arquivo("posicao_acionaria", ano)));
            var lote = leitor.ler(
                    bytes, ano, universo, Files.getLastModifiedTime(zip).toInstant());
            var g = fre.gravar(lote);
            relatorio.add("FRE " + ano + ": sha256=" + lote.sha256() + " entregas="
                    + lote.entregas().size()
                    + " documentos=" + lote.documentos().size() + " novos=" + g.documentosNovos() + " camadaFunda="
                    + lote.camadaFunda().size() + " recusas=" + lote.recusas());
        }
        relatorio.add(
                "universo=" + universo.size() + " CPFs distintos nos arquivos de posição acionária=" + cpfs.size());
        for (var consulta : List.of(
                "select count(*) from fre_entrega",
                "select count(*) from fre_documento",
                "select camada || '=' || count(*) from fre_documento group by camada order by camada",
                "select count(*) from fre_participacao",
                "select tipo || '=' || count(*) || ' linhas, ' || sum(pessoas) || ' pessoas'"
                        + " from fre_posicao_acionaria group by tipo order by tipo",
                "select sum(linhas_abaixo_de_pessoa_fisica) from fre_documento",
                "select count(*) from fre_capital_social",
                "select count(*) from fre_capital_social_classe",
                "select count(*) from fre_distribuicao_capital"))
            relatorio.add(consulta + " -> " + banco.queryForList(consulta, String.class));

        // a camada funda: a Itaúsa e as sociedades com CNPJ que ela declara, com FRE ou não
        var json = new ObjectMapper();
        var itausa = json.readTree(corpo("/api/companhias/61532644000115/participacoes"));
        assertThat(itausa.at("/vigente/documento").asLong()).isEqualTo(159348);
        assertThat(itausa.at("/vigente/entregaEm").asText()).isEqualTo("2026-07-03");
        assertThat(itausa.get("participacoes")).hasSize(11);
        for (var p : itausa.get("participacoes"))
            relatorio.add("Itaúsa v2: " + p.at("/sociedade/nome").asText() + " "
                    + p.at("/sociedade/cnpj").asText() + " "
                    + p.at("/percentual/valor").asText());
        for (var h : itausa.get("historico")) {
            var linha = new StringBuilder("Histórico " + h.at("/sociedade/nome").asText() + ":");
            for (var p : h.get("pontos"))
                linha.append(" ")
                        .append(p.at("/versao/dataReferencia").asText())
                        .append(" v")
                        .append(p.at("/versao/versao").asText())
                        .append("=")
                        .append(p.at("/percentual/valor").asText());
            relatorio.add(linha.toString());
        }
        var cadeia = json.readTree(corpo("/api/companhias/61532644000115/cadeia"));
        for (var s : cadeia.get("porSociedade"))
            if (!s.get("observacao").isNull())
                relatorio.add("Observação: " + s.get("observacao").asText());
        relatorio.add("Recusas na cadeia da Itaúsa: " + cadeia.get("recusas"));

        // nenhum CPF dos arquivos originais no banco
        for (var t : List.of(
                "fre_entrega",
                "fre_documento",
                "fre_participacao",
                "fre_posicao_acionaria",
                "fre_capital_social",
                "fre_capital_social_classe",
                "fre_distribuicao_capital")) {
            var achados = new ArrayList<String>();
            banco.query("select t::text from " + t + " t", rs -> {
                var l = rs.getString(1);
                if (CPF_FORMATADO.matcher(l).find()) achados.add(l);
            });
            assertThat(achados).as(t).isEmpty();
        }
        // e nenhum na API, para cada companhia da camada funda com FRE
        var camada = banco.queryForList(
                """
            select distinct e.cnpj from fre_documento d join fre_entrega e using (id_documento)
            where d.camada <> 'UNIVERSO' order by 1
            """,
                String.class);
        relatorio.add("Camada funda com FRE: " + camada);
        for (var cnpj : camada)
            for (var rota : List.of("participacoes", "cadeia?profundidade=3", "controle")) {
                var corpo = corpo("/api/companhias/" + cnpj + "/" + rota);
                assertThat(CPF_FORMATADO.matcher(corpo).find())
                        .as(cnpj + " " + rota)
                        .isFalse();
                // o CPF sem pontuação: 11 dígitos isolados que sejam de algum CPF dos arquivos
                var m = ONZE_DIGITOS.matcher(corpo);
                while (m.find()) assertThat(cpfs).as(cnpj + " " + rota).doesNotContain(m.group());
            }
        var saida = Path.of("target/fre-oficial");
        Files.createDirectories(saida);
        Files.write(saida.resolve("relatorio.txt"), relatorio);
        Files.writeString(saida.resolve("itausa-cadeia.json"), cadeia.toPrettyString());
    }

    private String corpo(String rota) throws Exception {
        return mvc.perform(get(rota))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    private static Set<String> cpfsDoArquivo(byte[] zip, String nome) throws Exception {
        var cpfs = new HashSet<String>();
        try (var entrada = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (var e = entrada.getNextEntry(); e != null; e = entrada.getNextEntry()) {
                if (!e.getName().equals(nome)) continue;
                var m = CPF_FORMATADO.matcher(new String(entrada.readAllBytes(), StandardCharsets.ISO_8859_1));
                while (m.find()) cpfs.add(m.group().replaceAll("[^0-9]", ""));
            }
        }
        return cpfs;
    }
}
