package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * A importação inteira com os arquivos reais da CVM, se estiverem em {@code CVM_CIA_DADOS} ({@code cad_cia_aberta.csv}
 * e {@code dfp_cia_aberta_2023.zip} a {@code 2025}, como a CVM publica). Confere o tamanho do universo e a amostra de
 * docs/companhias.md, e grava em {@code target/companhias-oficial/} a camada larga de todas as companhias e a
 * amostra, de onde saem os números da documentação.
 *
 * <p>A amostra segue o critério escrito em docs/companhias.md: as cinco maiores do universo pelo ativo total do
 * exercício mais recente, fora bancos e seguradoras (plano de contas de instituição financeira ou de seguradora, ou
 * setor da CVM de bancos, seguradoras ou intermediação financeira).
 */
@SpringBootTest
@Testcontainers
class CompanhiasDocumentosOficiaisIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    /** Setores do cadastro da CVM que a amostra exclui, além dos planos de banco e seguradora. */
    static final Set<String> SETORES_FINANCEIROS = Set.of(
            "Bancos",
            "Seguradoras e Corretoras",
            "Intermediação Financeira",
            "Emp. Adm. Part. - Intermediação Financeira",
            "Emp. Adm. Part. - Seguradoras e Corretoras");

    @Autowired
    CompanhiasCvm leitor;

    @Autowired
    Companhias companhias;

    @Test
    void universoCamadaLargaEAmostra() throws Exception {
        var dir = System.getenv("CVM_CIA_DADOS");
        assumeTrue(dir != null && Files.isDirectory(Path.of(dir)), "CVM_CIA_DADOS não definido");
        var d = Path.of(dir);
        var cadastro = Files.readAllBytes(d.resolve("cad_cia_aberta.csv"));
        var coleta = Files.getLastModifiedTime(d.resolve("cad_cia_aberta.csv")).toInstant();
        assertThat(companhias.gravarUniverso(leitor.lerCadastro(cadastro, coleta)))
                .isEqualTo(307);
        var universo = companhias.universo();
        var relatorio = new ArrayList<String>();
        for (int ano = 2023; ano <= 2025; ano++) {
            var zip = d.resolve("dfp_cia_aberta_" + ano + ".zip");
            var lote = leitor.lerDfp(
                    Files.readAllBytes(zip),
                    ano,
                    universo,
                    Files.getLastModifiedTime(zip).toInstant());
            int novas = companhias.gravarDfp(lote);
            relatorio.add("DFP " + ano + ": sha256=" + lote.sha256() + " entregas="
                    + lote.entregas().size() + " camadas=" + lote.camadas().size() + " novas=" + novas + " recusas="
                    + lote.recusas());
            assertThat(lote.recusas()).isEmpty();
        }
        var lista = companhias.lista();
        assertThat(lista.total()).isEqualTo(307);
        // 306 com alguma DFP de 2023 a 2025; 305 com a de 2025 (o número do roteiro)
        assertThat(lista.comDfp()).isEqualTo(306);
        assertThat(lista.companhias().stream()
                        .filter(i -> i.ultimoExercicio() != null
                                && i.ultimoExercicio().dataReferencia().getYear() == 2025))
                .hasSize(305);

        var saida = Path.of("target/companhias-oficial");
        Files.createDirectories(saida);
        var semDfp2025 = lista.companhias().stream()
                .filter(i -> i.ultimoExercicio() == null
                        || i.ultimoExercicio().dataReferencia().getYear() != 2025)
                .map(i -> i.companhia().cnpj() + " " + i.companhia().denominacaoSocial() + " "
                        + (i.ultimoExercicio() == null
                                ? "sem DFP"
                                : i.ultimoExercicio().dataReferencia()))
                .toList();
        relatorio.add("Sem DFP 2025: " + semDfp2025);
        var tsv = new ArrayList<String>();
        tsv.add(
                "cnpj\tdenominacao\tsetor\treferencia\tversao\tbase\tplano\tindicador\tsituacao\tvalor_reais\tarquivo\tlinha");
        for (var item : lista.companhias()) {
            if (item.ultimoExercicio() == null) continue;
            var e = item.ultimoExercicio();
            for (var n : e.numeros())
                tsv.add(String.join(
                        "\t",
                        item.companhia().cnpj(),
                        item.companhia().denominacaoSocial(),
                        String.valueOf(item.companhia().setorAtividade()),
                        e.dataReferencia().toString(),
                        String.valueOf(e.versao()),
                        e.base(),
                        e.plano(),
                        n.indicador(),
                        n.situacao(),
                        n.valorReais() == null ? "" : n.valorReais().toPlainString(),
                        String.valueOf(n.arquivo()),
                        String.valueOf(n.linha())));
        }
        Files.write(saida.resolve("camada-larga.tsv"), tsv);

        var amostra = lista.companhias().stream()
                .filter(i -> i.ultimoExercicio() != null)
                .filter(i -> i.ultimoExercicio().plano().equals("EMPRESAS"))
                .filter(i -> !SETORES_FINANCEIROS.contains(i.companhia().setorAtividade()))
                .sorted(Comparator.comparing((Companhias.ItemUniverso i) -> ativo(i))
                        .reversed())
                .limit(5)
                .toList();
        var linhas = new ArrayList<>(relatorio);
        for (var i : amostra) {
            var e = i.ultimoExercicio();
            linhas.add("");
            linhas.add(i.companhia().denominacaoSocial() + " (" + i.companhia().cnpj() + "), "
                    + e.dataReferencia() + " v" + e.versao() + ", " + e.base() + ", entregue em " + e.dataEntrega()
                    + ", " + e.linkDocumento());
            for (var n : e.numeros())
                linhas.add("  " + n.indicador() + " = " + n.valorReais() + " (" + n.codigoConta() + " "
                        + n.descricaoConta() + ", " + n.arquivo() + " linha " + n.linha() + ")");
            for (var c : e.calculos())
                linhas.add("  " + c.indicador() + " = " + c.valorReais() + " (" + c.formula() + ")");
        }
        Files.write(saida.resolve("amostra.txt"), linhas);
        assertThat(amostra)
                .extracting(i -> i.companhia().cnpj())
                .containsExactly(
                        "33000167000101", "33592510000154", "00001180000126", "02916265000160", "60651809000105");
    }

    private static BigDecimal ativo(Companhias.ItemUniverso i) {
        return i.ultimoExercicio().numeros().stream()
                .filter(n -> n.indicador().equals("ATIVO_TOTAL") && n.valorReais() != null)
                .map(Companhias.NumeroServido::valorReais)
                .findFirst()
                .orElse(BigDecimal.ZERO);
    }
}
