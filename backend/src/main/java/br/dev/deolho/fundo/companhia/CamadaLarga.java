package br.dev.deolho.fundo.companhia;

import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Os números de um documento DFP (companhia, data de referência e versão). {@code motivoBase} explica por que a
 * base é a individual; é nulo quando a base é a consolidada.
 */
public record CamadaLarga(
        String cnpj,
        LocalDate dataReferencia,
        int versao,
        Base base,
        String motivoBase,
        Plano plano,
        Map<Indicador, Numero> numeros) {

    public CamadaLarga {
        if (numeros.size() != Indicador.values().length)
            throw new IllegalArgumentException("Camada larga sem todos os indicadores");
        numeros = Collections.unmodifiableMap(new EnumMap<>(numeros));
    }

    /**
     * O que decide se uma reimportação da mesma versão é igual ou conflitante: base, plano e, por indicador, a
     * situação, a conta, o valor e a escala. Arquivo e linha ficam de fora: a CVM regera o ZIP e as linhas mudam de
     * lugar sem o dado mudar.
     */
    public String conteudo() {
        return base + "|" + plano + "\n"
                + numeros.entrySet().stream()
                        .map(e -> e.getKey() + "|" + resumo(e.getValue()))
                        .collect(Collectors.joining("\n"));
    }

    private static String resumo(Numero numero) {
        return switch (numero) {
            case Numero.Informado i ->
                "INFORMADO|" + i.origem().codigoConta() + "|" + i.origem().descricaoConta() + "|"
                        + i.origem().valor().stripTrailingZeros().toPlainString() + "|"
                        + i.origem().escala();
            case Numero.NaoSeAplica n -> "NAO_SE_APLICA";
            case Numero.NaoLocalizado n -> "NAO_LOCALIZADO";
        };
    }
}
