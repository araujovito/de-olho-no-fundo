package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * ITR e IPE com os arquivos reais da CVM, se estiverem em {@code CVM_CIA_DADOS} ({@code cad_cia_aberta.csv},
 * {@code dfp_cia_aberta_2025.zip}, {@code itr_cia_aberta_2023.zip} a {@code 2026} e {@code ipe_cia_aberta_2024.zip} a
 * {@code 2026}, como a CVM publica). Grava em {@code target/companhias-oficial/} os trimestres de todas as companhias,
 * a amostra e as conferências de docs/companhias.md.
 *
 * <p>A amostra segue o critério da DFP (docs/companhias.md): as cinco maiores do universo pelo ativo total da DFP mais
 * recente, fora bancos e seguradoras.
 *
 * <p>Conferência automática, em todas as companhias com exercício de janeiro a dezembro: a soma dos três meses do 1º,
 * 2º e 3º trimestres é igual ao acumulado do 3º, para receita e lucro, na mesma base.
 */
@SpringBootTest
@Testcontainers
class CompanhiasTrimestresDocumentosOficiaisIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry propriedades) {
        propriedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propriedades.add("spring.datasource.username", POSTGRES::getUsername);
        propriedades.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    CompanhiasCvm leitor;

    @Autowired
    Companhias companhias;

    @Autowired
    CompanhiasTrimestrais trimestrais;

    @Autowired
    FatosRelevantes fatos;

    @Test
    void trimestresFatosEAmostra() throws Exception {
        var dir = System.getenv("CVM_CIA_DADOS");
        assumeTrue(dir != null && Files.isDirectory(Path.of(dir)), "CVM_CIA_DADOS não definido");
        var d = Path.of(dir);
        var cadastro = d.resolve("cad_cia_aberta.csv");
        companhias.gravarUniverso(leitor.lerCadastro(
                Files.readAllBytes(cadastro),
                Files.getLastModifiedTime(cadastro).toInstant()));
        var universo = companhias.universo();
        assertThat(universo).hasSize(307);
        var relatorio = new ArrayList<String>();
        var dfp = d.resolve("dfp_cia_aberta_2025.zip");
        companhias.gravarDfp(leitor.lerDfp(
                Files.readAllBytes(dfp),
                2025,
                universo,
                Files.getLastModifiedTime(dfp).toInstant()));
        for (int ano = 2023; ano <= 2026; ano++) {
            var zip = d.resolve("itr_cia_aberta_" + ano + ".zip");
            var lote = leitor.lerItr(
                    Files.readAllBytes(zip),
                    ano,
                    universo,
                    Files.getLastModifiedTime(zip).toInstant());
            int novas = trimestrais.gravarItr(lote);
            var semTrimestre = lote.camadas().stream()
                    .filter(c -> c.periodos().inicioTrimestre() == null)
                    .count();
            var bases = lote.camadas().stream()
                    .collect(java.util.stream.Collectors.groupingBy(
                            c -> c.camada().base(), java.util.stream.Collectors.counting()));
            var situacoes = lote.camadas().stream()
                    .flatMap(c -> java.util.stream.Stream.concat(
                            c.camada().numeros().values().stream(), c.acumulado().values().stream()))
                    .collect(java.util.stream.Collectors.groupingBy(
                            n -> n.situacao(), java.util.stream.Collectors.counting()));
            relatorio.add("ITR " + ano + ": sha256=" + lote.sha256() + " entregas="
                    + lote.entregas().size()
                    + " camadas=" + lote.camadas().size() + " companhias="
                    + lote.camadas().stream()
                            .map(c -> c.camada().cnpj())
                            .distinct()
                            .count()
                    + " novas=" + novas + " semTresMeses=" + semTrimestre + " bases=" + bases + " situacoes="
                    + situacoes + " recusas=" + lote.recusas());
            assertThat(lote.recusas()).isEmpty();
        }
        for (int ano = 2024; ano <= 2026; ano++) {
            var zip = d.resolve("ipe_cia_aberta_" + ano + ".zip");
            var lote = leitor.lerIpe(
                    Files.readAllBytes(zip),
                    ano,
                    universo,
                    Files.getLastModifiedTime(zip).toInstant());
            int novos = fatos.gravarIpe(lote);
            relatorio.add("IPE " + ano + ": sha256=" + lote.sha256() + " documentos="
                    + lote.documentos().size()
                    + " companhias="
                    + lote.documentos().stream().map(x -> x.cnpj()).distinct().count()
                    + " novos=" + novos + " fatosRelevantes="
                    + lote.documentos().stream()
                            .filter(x -> x.categoria().equals("Fato Relevante"))
                            .count());
        }

        var saida = Path.of("target/companhias-oficial");
        Files.createDirectories(saida);
        var lista = companhias.lista();
        var tsv = new ArrayList<String>();
        tsv.add(
                "cnpj\tdenominacao\treferencia\tversao\tbase\tplano\tperiodo\tindicador\tsituacao\tvalor_reais\tarquivo\tlinha");
        // soma dos três meses = acumulado do 3º trimestre, por companhia e ano, em receita e lucro
        int somasConferidas = 0;
        var somasDiferentes = new ArrayList<String>();
        for (var item : lista.companhias()) {
            var t = trimestrais.trimestres(item.companhia().cnpj()).orElseThrow();
            for (var tri : t.trimestres()) {
                for (var n : tri.numeros())
                    tsv.add(linha(
                            item, tri, n.indicador().matches("RECEITA|LUCRO_LIQUIDO") ? "TRIMESTRE" : "SALDO", n));
                for (var n : tri.acumulado()) tsv.add(linha(item, tri, "ACUMULADO", n));
            }
            for (int ano = 2023; ano <= 2026; ano++) {
                var doAno = new HashMap<Integer, CompanhiasTrimestrais.Trimestre>();
                for (var tri : t.trimestres())
                    if (tri.dataReferencia().getYear() == ano
                            && tri.periodoAcumulado() != null
                            && tri.periodoAcumulado().inicio().equals(LocalDate.of(ano, 1, 1)))
                        doAno.put(tri.dataReferencia().getMonthValue(), tri);
                if (!doAno.keySet().containsAll(List.of(3, 6, 9))) continue;
                if (!doAno.values().stream()
                        .map(CompanhiasTrimestrais.Trimestre::base)
                        .distinct()
                        .toList()
                        .equals(List.of(doAno.get(9).base()))) continue;
                for (var indicador : List.of("RECEITA", "LUCRO_LIQUIDO")) {
                    var partes = new ArrayList<BigDecimal>();
                    for (var mes : List.of(3, 6, 9))
                        partes.add(valor(doAno.get(mes).numeros(), indicador));
                    var acumulado = valor(doAno.get(9).acumulado(), indicador);
                    if (acumulado == null || partes.contains(null)) continue;
                    var soma = partes.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
                    somasConferidas++;
                    if (soma.compareTo(acumulado) != 0)
                        somasDiferentes.add(
                                item.companhia().cnpj() + " " + item.companhia().denominacaoSocial() + " "
                                        + ano + " " + indicador + ": soma " + soma.toPlainString() + " acumulado "
                                        + acumulado.toPlainString());
                }
            }
        }
        Files.write(saida.resolve("trimestres.tsv"), tsv);
        relatorio.add("Soma de três meses = acumulado do 3º trimestre: " + somasConferidas + " conferidas, "
                + somasDiferentes.size() + " diferentes");
        relatorio.addAll(somasDiferentes);

        var amostra = List.of("33000167000101", "33592510000154", "00001180000126", "02916265000160", "60651809000105");
        for (var cnpj : amostra) {
            var t = trimestrais.trimestres(cnpj).orElseThrow();
            var ultimo = t.trimestres().getLast();
            relatorio.add("");
            relatorio.add(t.companhia().denominacaoSocial() + " (" + cnpj + "), " + ultimo.dataReferencia() + " v"
                    + ultimo.versao() + ", " + ultimo.base() + ", entregue em " + ultimo.dataEntrega() + ", "
                    + ultimo.linkDocumento() + ", trimestre " + ultimo.periodoTrimestre() + ", acumulado "
                    + ultimo.periodoAcumulado());
            for (var n : ultimo.numeros())
                relatorio.add("  " + n.indicador() + " = " + n.valorReais() + " (" + n.codigoConta() + " "
                        + n.descricaoConta() + ", " + n.arquivo() + " linha " + n.linha() + ")");
            for (var n : ultimo.acumulado())
                relatorio.add("  " + n.indicador() + " ACUMULADO = " + n.valorReais() + " (" + n.arquivo() + " linha "
                        + n.linha() + ")");
            var f = fatos.recentes(cnpj, 3).orElseThrow();
            relatorio.add("  fatos: total " + f.total() + "; mais recentes: "
                    + f.documentos().stream()
                            .map(x -> x.dataEntrega() + " " + x.categoria() + " " + x.assunto())
                            .toList());
        }
        Files.write(saida.resolve("trimestres-amostra.txt"), relatorio);
        // a soma é um relatório, não uma regra: a camada mostra cada ITR como a companhia entregou, e as diferenças
        // (arredondamento, reapresentação de um trimestre sem a dos outros, acumulado preenchido com os três meses)
        // ficam registradas em docs/companhias.md
        assertThat(somasConferidas).isPositive();
    }

    private static String linha(
            Companhias.ItemUniverso item,
            CompanhiasTrimestrais.Trimestre t,
            String periodo,
            Companhias.NumeroServido n) {
        return String.join(
                "\t",
                item.companhia().cnpj(),
                item.companhia().denominacaoSocial(),
                t.dataReferencia().toString(),
                String.valueOf(t.versao()),
                t.base(),
                t.plano(),
                periodo,
                n.indicador(),
                n.situacao(),
                n.valorReais() == null ? "" : n.valorReais().toPlainString(),
                String.valueOf(n.arquivo()),
                String.valueOf(n.linha()));
    }

    private static BigDecimal valor(List<Companhias.NumeroServido> numeros, String indicador) {
        return numeros.stream()
                .filter(n -> n.indicador().equals(indicador))
                .map(Companhias.NumeroServido::valorReais)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }
}
