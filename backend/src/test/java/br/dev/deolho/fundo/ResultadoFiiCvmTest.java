package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ResultadoFiiCvmTest {
    private static final String CNPJ = "97521225000125";
    private static final String CSV = "inf_trimestral_fii_resultado_contabil_financeiro_2026.csv";
    private static final String HEADER =
            """
            CNPJ_Fundo_Classe;Data_Referencia;Versao;Resultado_Trimestral_Liquido_Contabil;Resultado_Trimestral_Liquido_Financeiro;Resultado_Financeiro_Liquido_Acumulado;Parcela_Rendimento_Retido;Rendimentos_Declarados;Rendimentos_Pagos_Antecipadamente;Rendimento_Liquido_Pagar
            """;

    @Test
    void preservaVersoesZerosNulosESinais() throws Exception {
        var dados = zip(
                """
                97.521.225/0001-25;2026-06-30;1;1.1;1.2;1.3;;0;-1.4;2.1
                97.521.225/0001-25;2026-06-30;2;1.1;1.2;1.3;0;0;-1.5;2.1
                """);
        var l = ResultadoFiiCvm.ler(dados, 2026, Instant.EPOCH, Set.of(CNPJ));
        assertThat(l.sha256()).isEqualTo(CsvCvm.sha256(dados));
        assertThat(l.classes().get(CNPJ)).hasSize(2);
        var anterior = l.classes().get(CNPJ).getFirst();
        assertThat(anterior.registro()).isEqualTo(2);
        assertThat(anterior.valores().parcelaRendimentoRetidoReais()).isNull();
        assertThat(anterior.valores().rendimentosDeclaradosReais()).isEqualByComparingTo("0");
        assertThat(anterior.valores().rendimentosPagosAntecipadamenteReais()).isEqualByComparingTo("-1.4");
        assertThat(l.classes().get(CNPJ).getLast().chave().versao()).isEqualTo(2);
    }

    @Test
    void rejeitaDuplicataEDataForaDoFechamento() throws Exception {
        var linha = "97.521.225/0001-25;2026-06-30;1;1.1;1.2;1.3;;0;-1.4;2.1\n";
        assertThatThrownBy(() -> ResultadoFiiCvm.ler(zip(linha + linha), 2026, Instant.EPOCH, Set.of(CNPJ)))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("Chave repetida");
        assertThatThrownBy(() ->
                        ResultadoFiiCvm.ler(zip(linha.replace("06-30", "06-29")), 2026, Instant.EPOCH, Set.of(CNPJ)))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("Competência ou versão inválida");
    }

    private static byte[] zip(String linhas) throws IOException {
        return SerieFiiAmostra.zip(Map.of(CSV, (HEADER + linhas).getBytes(StandardCharsets.UTF_8)));
    }
}
