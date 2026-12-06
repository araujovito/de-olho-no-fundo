package br.dev.deolho.fundo.companhia;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Tira os números da camada larga das demonstrações de um documento DFP.
 *
 * <p>Base: a consolidada quando ela existe com ativo total diferente de zero; senão a individual, com o motivo. Há
 * companhias que entregam o formulário consolidado inteiro zerado (TIM S.A. em 2024 e 2025, por exemplo), e
 * tomar esses zeros como dado seria errado.
 *
 * <p>Uma conta repetida com o mesmo valor em mais de uma linha vale uma vez, com as outras linhas anotadas; repetida
 * com valores diferentes fica "não localizado": escolher uma delas seria palpite.
 */
public final class ExtratorCamadaLarga {
    private ExtratorCamadaLarga() {}

    public static CamadaLarga extrair(
            String cnpj, LocalDate dataReferencia, int versao, List<LinhaDfp> consolidado, List<LinhaDfp> individual) {
        String motivoBase = motivoParaIndividual(consolidado);
        var base = motivoBase == null ? Base.CONSOLIDADO : Base.INDIVIDUAL;
        var linhas = base == Base.CONSOLIDADO ? consolidado : individual;
        var plano = Plano.identificar(linhas);
        var numeros = new EnumMap<Indicador, Numero>(Indicador.class);
        for (var indicador : Indicador.values()) numeros.put(indicador, localizar(indicador, plano, linhas));
        return new CamadaLarga(cnpj, dataReferencia, versao, base, motivoBase, plano, numeros);
    }

    /** Nulo quando a consolidada serve; senão, por que a individual foi usada. */
    static String motivoParaIndividual(List<LinhaDfp> consolidado) {
        return motivoParaIndividual(Formulario.DFP, consolidado);
    }

    static String motivoParaIndividual(Formulario formulario, List<LinhaDfp> consolidado) {
        if (consolidado.isEmpty()) return formulario.comArtigo() + " não tem demonstração consolidada.";
        var ativo = procurar(Indicador.ATIVO_TOTAL, consolidado);
        if (!(ativo instanceof Numero.Informado informado))
            return "Ativo total não localizado na demonstração consolidada.";
        if (informado.origem().valor().signum() == 0)
            return "A demonstração consolidada foi entregue com ativo total zero.";
        return null;
    }

    static Numero localizar(Indicador indicador, Plano plano, List<LinhaDfp> linhas) {
        if (!plano.identificado())
            return new Numero.NaoLocalizado("Plano de contas não identificado pela conta 3.01 da DRE.");
        if (!indicador.aplicaSe(plano))
            return new Numero.NaoSeAplica("O plano de contas de " + plano.nome() + " não tem a conta "
                    + indicador.codigos() + " " + String.join(" / ", indicador.descricoes()) + ".");
        return procurar(indicador, linhas);
    }

    private static Numero procurar(Indicador indicador, List<LinhaDfp> linhas) {
        var achadas = linhas.stream()
                .filter(indicador::reconhece)
                .sorted(Comparator.comparingInt(LinhaDfp::linha))
                .toList();
        if (achadas.isEmpty())
            return new Numero.NaoLocalizado(
                    "Nenhuma conta fixa " + indicador.codigos() + " " + String.join(" / ", indicador.descricoes())
                            + " no " + indicador.demonstracao().nome() + ".");
        var distintas =
                achadas.stream().map(ExtratorCamadaLarga::conteudo).distinct().count();
        if (distintas > 1)
            return new Numero.NaoLocalizado("Contas conflitantes nas linhas "
                    + achadas.stream().map(l -> String.valueOf(l.linha())).collect(Collectors.joining(", "))
                    + " de " + achadas.getFirst().arquivo() + ".");
        return new Numero.Informado(
                achadas.getFirst(),
                achadas.stream().skip(1).map(LinhaDfp::linha).toList());
    }

    private static List<Object> conteudo(LinhaDfp l) {
        return List.of(l.codigoConta(), l.descricaoConta(), plano(l.valor()), l.escala());
    }

    private static String plano(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }
}
