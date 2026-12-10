package br.dev.deolho.fundo.holding;

import java.time.LocalDate;

/**
 * Um número (ou um trecho) lido de um documento, que entra no motor da holding. É o que se grava: as conciliações são
 * recalculadas a partir dos insumos a cada consulta, pelas mesmas regras puras, e nunca guardadas prontas.
 *
 * @param investida chave da investida ({@link Investida#chave()}); nula nos números da própria holding
 * @param data data a que o número se refere (posição do FRE, data-base da nota, fim do período)
 * @param texto o trecho do documento, nas causas declaradas; nulo nos números
 */
public record Insumo(Tipo tipo, String investida, LocalDate data, Valor valor, String texto) {

    public enum Tipo {
        PARTICIPACAO_FRE,
        PARTICIPACAO_NOTA,
        PARTICIPACAO_NOTA_DIRETA,
        PARTICIPACAO_RI,
        EQUIVALENCIA_NOTA,
        EQUIVALENCIA_CVM,
        LUCRO_INVESTIDA,
        PROVENTO_RECEBIDO_CVM,
        PROVENTO_RECEBIDO_RI,
        PROVENTO_PAGO_CVM,
        PROVENTO_PAGO_RI,
        CAUSA_PARTICIPACAO,
        CAUSA_EQUIVALENCIA,
        CAUSA_PROVENTOS,
        METODO_SEM_EQUIVALENCIA;

        public String codigo() {
            return name().toLowerCase().replace('_', '-');
        }

        public static Tipo deCodigo(String codigo) {
            return valueOf(codigo.toUpperCase().replace('-', '_'));
        }

        public boolean causa() {
            return this == CAUSA_PARTICIPACAO
                    || this == CAUSA_EQUIVALENCIA
                    || this == CAUSA_PROVENTOS
                    || this == METODO_SEM_EQUIVALENCIA;
        }
    }

    public Insumo {
        if (tipo.causa() && (texto == null || texto.isBlank()))
            throw new IllegalArgumentException("Causa declarada sem o trecho do documento");
        if (valor == null) throw new IllegalArgumentException("Insumo sem valor");
    }
}
