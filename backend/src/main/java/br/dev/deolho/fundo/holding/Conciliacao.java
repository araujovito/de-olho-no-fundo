package br.dev.deolho.fundo.holding;

import java.time.LocalDate;
import java.util.List;

/**
 * Uma comparação entre duas fontes sobre o mesmo fato (participação, equivalência, proventos), com cada etapa e a
 * evidência. A diferença é mostrada, nunca corrigida; a causa só aparece se um documento a declarar.
 *
 * @param comparacao quais fontes são comparadas ({@code fre-x-nota}, {@code nota-x-cvm}, {@code cvm-x-ri})
 * @param observacao o que a regra não decide e o leitor precisa saber (datas diferentes, percentual de fim de
 *     período aplicado ao período todo); redação neutra
 */
public record Conciliacao(
        Tipo tipo,
        String investida,
        String comparacao,
        Estado estado,
        List<Etapa> etapas,
        Valor diferenca,
        Valor tolerancia,
        List<Causa> causas,
        String observacao) {

    public enum Tipo {
        PARTICIPACAO,
        EQUIVALENCIA,
        PROVENTOS_RECEBIDOS,
        PROVENTOS_PAGOS;

        public String codigo() {
            return name().toLowerCase().replace('_', '-');
        }
    }

    /**
     * {@code CONCILIADO}, {@code DIVERGENTE_COM_CAUSA_DECLARADA} e {@code DIVERGENTE_SEM_CAUSA} são os três estados do
     * roteiro. {@code SEM_FONTE_PARA_COMPARAR} marca a comparação que não pode ser feita porque um lado não existe em
     * dado aberto (a Copa Energia não tem registro na CVM); {@code NAO_SE_APLICA}, a que não faz sentido pelo que o
     * próprio documento declara (a NTS não é avaliada por equivalência). Nenhum dos dois vira zero.
     */
    public enum Estado {
        CONCILIADO,
        DIVERGENTE_COM_CAUSA_DECLARADA,
        DIVERGENTE_SEM_CAUSA,
        SEM_FONTE_PARA_COMPARAR,
        NAO_SE_APLICA;

        public String codigo() {
            return name().toLowerCase().replace('_', '-');
        }
    }

    /** Uma leitura ou um cálculo, na ordem em que a conciliação os faz. */
    public record Etapa(int ordem, String descricao, LocalDate data, Valor valor) {}

    /** O trecho do documento que declara a causa, com a página. */
    public record Causa(String texto, Origem origem) {}

    public Conciliacao {
        etapas = List.copyOf(etapas);
        causas = List.copyOf(causas);
        if (estado == Estado.DIVERGENTE_COM_CAUSA_DECLARADA && causas.isEmpty())
            throw new IllegalArgumentException("Divergência com causa declarada precisa do trecho");
    }
}
