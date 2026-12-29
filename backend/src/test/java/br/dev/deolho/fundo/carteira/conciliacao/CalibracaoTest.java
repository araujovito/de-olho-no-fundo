package br.dev.deolho.fundo.carteira.conciliacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import br.dev.deolho.fundo.carteira.conciliacao.DocumentosOficiais.Trimestre;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * O protocolo fora da amostra, executável (regra 6 da empresa: regra calibrada num mês é testada em outro).
 *
 * <p>Os dois parâmetros livres ({@link Tolerancias}) são escolhidos olhando <b>só</b> o trimestre de calibração,
 * por uma regra declarada antes:
 * <ol>
 *   <li>varre uma grade de valores e acha o <b>menor</b> que concilia o máximo de valor no trimestre;</li>
 *   <li>multiplica por 1,5 (margem) e arredonda para cima até o passo da grade.</li>
 * </ol>
 * Os dois parâmetros são independentes: o da etapa 2 só age em crédito, o das etapas 3 e 4 só em cotas, e
 * nenhuma etapa liga crédito a cota. Por isso cada um é varrido com o outro fixo.
 *
 * <p>O teste falha se o protocolo não reproduzir {@link Tolerancias#CALIBRADAS}: mudar uma tolerância à mão
 * exige mudar o protocolo, e isso aparece na revisão. Os números da varredura vão para
 * {@code target/calibracao.md}.
 */
class CalibracaoTest {
    static final String TRIMESTRE_DE_CALIBRACAO = "2026-09";
    private static final BigDecimal MARGEM = new BigDecimal("1.5");
    private static final List<BigDecimal> GRADE_SO_VALOR = grade("0.05", "1.00", "0.01");
    private static final List<BigDecimal> GRADE_COTA = grade("0.000", "0.150", "0.001");

    private final MotorConciliacao motor = new MotorConciliacao();

    @Test
    void oProtocoloReproduzAsToleranciasCalibradas() throws IOException {
        var dir = DocumentosOficiais.diretorio();
        assumeTrue(dir.isPresent(), "Documentos oficiais locais são opcionais");
        var todos = DocumentosOficiais.todos(dir.get());
        var relatorio = new StringBuilder("# Calibração\n\n");

        var escolhidas = calibrar(todos.get(TRIMESTRE_DE_CALIBRACAO), relatorio);

        relatorio
                .append("\n## Fora da amostra com as tolerâncias de ")
                .append(TRIMESTRE_DE_CALIBRACAO)
                .append("\n\n");
        resumo(todos, escolhidas, TRIMESTRE_DE_CALIBRACAO, relatorio);

        // Contrafactual: o mesmo protocolo calibrado no trimestre mais antigo
        relatorio.append("\n## Contrafactual: o mesmo protocolo calibrado em 2025-12\n\n");
        var antigas = calibrar(todos.get("2025-12"), relatorio);
        resumo(todos, antigas, "2025-12", relatorio);

        Files.createDirectories(Path.of("target"));
        Files.writeString(Path.of("target", "calibracao.md"), relatorio);
        assertThat(escolhidas.soValorMilhoes()).isEqualByComparingTo(Tolerancias.CALIBRADAS.soValorMilhoes());
        assertThat(escolhidas.cotaRelativa()).isEqualByComparingTo(Tolerancias.CALIBRADAS.cotaRelativa());
    }

    private Tolerancias calibrar(Trimestre t, StringBuilder relatorio) {
        var soValor =
                escolher(t, GRADE_SO_VALOR, v -> new Tolerancias(v, BigDecimal.ZERO), "etapa 2 (R$ mi)", relatorio);
        var cota =
                escolher(t, GRADE_COTA, v -> new Tolerancias(soValor, v), "etapas 3 e 4, cotas (relativa)", relatorio);
        return new Tolerancias(soValor, cota);
    }

    private BigDecimal escolher(
            Trimestre t,
            List<BigDecimal> grade,
            Function<BigDecimal, Tolerancias> tolerancia,
            String nome,
            StringBuilder relatorio) {
        var valores = new ArrayList<BigDecimal>();
        var assinaturas = new ArrayList<Set<String>>();
        for (var v : grade) {
            var r = motor.conciliar(t.cda(), t.relatorio(), tolerancia.apply(v));
            valores.add(r.valorConciliadoMilhoes());
            assinaturas.add(assinatura(r));
        }
        var maximo = valores.stream().max(Comparator.naturalOrder()).orElseThrow();
        int menor = valores.indexOf(maximo);
        int fimDoPlato = menor;
        while (fimDoPlato + 1 < grade.size() && assinaturas.get(fimDoPlato + 1).equals(assinaturas.get(menor)))
            fimDoPlato++;
        var passo = grade.get(1).subtract(grade.get(0));
        var escolhido = grade.get(menor)
                .multiply(MARGEM)
                .divide(passo, 0, RoundingMode.CEILING)
                .multiply(passo)
                .setScale(passo.scale(), RoundingMode.UNNECESSARY);
        relatorio
                .append("- ")
                .append(t.mes())
                .append(", ")
                .append(nome)
                .append(": menor valor que concilia o máximo (R$ ")
                .append(maximo)
                .append(" mi) = ")
                .append(grade.get(menor))
                .append("; os mesmos pares se mantêm até ")
                .append(grade.get(fimDoPlato))
                .append(fimDoPlato == grade.size() - 1 ? " (fim da grade)" : "")
                .append("; escolhido ×1,5 = ")
                .append(escolhido)
                .append('\n');
        return escolhido;
    }

    private void resumo(Map<String, Trimestre> todos, Tolerancias t, String calibracao, StringBuilder relatorio) {
        relatorio
                .append("Tolerâncias: etapa 2 = R$ ")
                .append(t.soValorMilhoes())
                .append(" mi; cotas = ")
                .append(t.cotaRelativa())
                .append("\n\n| Trimestre | Conciliado | Linhas sem par | R$ sem par |\n|---|---|---|---|\n");
        for (var tr : todos.values()) {
            var r = motor.conciliar(tr.cda(), tr.relatorio(), t);
            relatorio
                    .append("| ")
                    .append(tr.mes())
                    .append(tr.mes().equals(calibracao) ? " (calibração)" : "")
                    .append(" | ")
                    .append(r.fracaoConciliada()
                            .multiply(BigDecimal.valueOf(100))
                            .setScale(1, RoundingMode.HALF_UP))
                    .append("% | ")
                    .append(r.sobrasRelatorio().size())
                    .append(" | ")
                    .append(r.valorConciliavelMilhoes().subtract(r.valorConciliadoMilhoes()))
                    .append(" |\n");
        }
    }

    private static Set<String> assinatura(ResultadoConciliacao r) {
        return r.pares().stream()
                .map(p -> p.etapa().numero + ":"
                        + p.linhas().stream()
                                .map(l -> String.valueOf(l.ordem()))
                                .collect(Collectors.joining(",")) + "→"
                        + p.posicao().ordem())
                .collect(Collectors.toSet());
    }

    private static List<BigDecimal> grade(String de, String ate, String passo) {
        var lista = new ArrayList<BigDecimal>();
        for (var v = new BigDecimal(de); v.compareTo(new BigDecimal(ate)) <= 0; v = v.add(new BigDecimal(passo)))
            lista.add(v);
        return lista;
    }
}
