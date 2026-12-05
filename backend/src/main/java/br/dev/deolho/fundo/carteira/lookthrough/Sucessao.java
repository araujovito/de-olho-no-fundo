package br.dev.deolho.fundo.carteira.lookthrough;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;

/**
 * Um caso de recuperação: o CRA original sai da carteira e um fundo (o veículo) entra no lugar. A ligação só
 * existe com evidência documental; o construtor recusa uma sucessão sem ela, e cada elo da cadeia diz de onde vem.
 *
 * <p>Securitizadora não é devedora: {@link CraOriginal#securitizadora} é quem a CDA declara como emissor; o devedor
 * é o nome que o Relatório Gerencial dá à linha.
 *
 * @param devedor  como o Relatório Gerencial chama o devedor
 * @param original o CRA na CDA, até a última competência em que aparece
 * @param veiculo  CNPJ do fundo sucessor, como cotas na CDA
 * @param nomeVeiculo nome do fundo no cadastro do Fundos.NET (listagem pelo CNPJ)
 * @param evidencias  os documentos que ligam o caso ao veículo, com id e página
 * @param lacunas     o que nenhum documento diz e foi preenchido por outra via (ou ficou em aberto)
 */
public record Sucessao(
        String devedor,
        CraOriginal original,
        String veiculo,
        String nomeVeiculo,
        YearMonth primeiraCompetenciaDoVeiculo,
        List<Evidencia> evidencias,
        List<String> lacunas) {

    public Sucessao {
        Objects.requireNonNull(devedor);
        Objects.requireNonNull(original);
        Objects.requireNonNull(veiculo);
        evidencias = List.copyOf(evidencias);
        lacunas = List.copyOf(lacunas);
        if (evidencias.stream().noneMatch(Evidencia::documental))
            throw new IllegalArgumentException(
                    "sem evidência documental, não há ligação entre " + devedor + " e " + veiculo);
    }

    /**
     * @param ligacaoAoDevedor como a posição da CDA foi ligada ao devedor do relatório (a CDA não tem devedor)
     */
    public record CraOriginal(
            String securitizadora,
            LocalDate vencimento,
            BigDecimal spread,
            YearMonth ultimaCompetencia,
            String ligacaoAoDevedor) {}

    /**
     * @param fonte     tipo do documento (Relatório Gerencial, Demonstração Financeira, cadastro do Fundos.NET)
     * @param documento id no Fundos.NET (0 quando a fonte é o cadastro, não um documento)
     * @param pagina    página do PDF, quando houver
     * @param trecho    o que o documento diz, copiado dele
     * @param documental verdadeiro quando o documento afirma a ligação; falso quando só a apoia
     */
    public record Evidencia(String fonte, long documento, Integer pagina, String trecho, boolean documental) {}
}
