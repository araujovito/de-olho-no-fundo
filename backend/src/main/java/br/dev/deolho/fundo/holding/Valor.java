package br.dev.deolho.fundo.holding;

import java.math.BigDecimal;

/**
 * Um número do motor da holding, no padrão da camada larga: valor, unidade, estado e origem. Ausente nunca vira zero:
 * {@link Estado#NAO_LOCALIZADO} e {@link Estado#NAO_SE_APLICA} não têm valor, e sim o motivo. Um número
 * {@link Estado#CALCULADO} não tem origem própria; o motivo guarda a fórmula, e as entradas estão nas etapas.
 */
public record Valor(BigDecimal valor, String unidade, Estado estado, String motivo, Origem origem) {

    public enum Estado {
        INFORMADO,
        CALCULADO,
        NAO_SE_APLICA,
        NAO_LOCALIZADO;

        /** Como a API escreve: {@code informado}, {@code calculado}, {@code nao-se-aplica}, {@code nao-localizado}. */
        public String codigo() {
            return name().toLowerCase().replace('_', '-');
        }

        public static Estado deCodigo(String codigo) {
            return valueOf(codigo.toUpperCase().replace('-', '_'));
        }
    }

    public static final String MILHOES = "R$ milhões";
    public static final String PERCENTUAL = "%";
    public static final String PONTOS_PERCENTUAIS = "p.p.";

    public Valor {
        if (unidade == null || unidade.isBlank()) throw new IllegalArgumentException("Valor sem unidade");
        switch (estado) {
            case INFORMADO -> {
                if (valor == null || origem == null)
                    throw new IllegalArgumentException("Valor informado precisa de número e origem");
            }
            case CALCULADO -> {
                if (valor == null || motivo == null || motivo.isBlank())
                    throw new IllegalArgumentException("Valor calculado precisa de número e fórmula");
            }
            case NAO_SE_APLICA, NAO_LOCALIZADO -> {
                if (valor != null) throw new IllegalArgumentException("Valor ausente não tem número: " + estado);
                if (motivo == null || motivo.isBlank())
                    throw new IllegalArgumentException("Valor ausente precisa do motivo");
            }
        }
    }

    public static Valor informado(BigDecimal valor, String unidade, Origem origem) {
        return new Valor(valor, unidade, Estado.INFORMADO, null, origem);
    }

    public static Valor calculado(BigDecimal valor, String unidade, String formula) {
        return new Valor(valor, unidade, Estado.CALCULADO, formula, null);
    }

    public static Valor naoLocalizado(String unidade, String motivo) {
        return new Valor(null, unidade, Estado.NAO_LOCALIZADO, motivo, null);
    }

    public static Valor naoSeAplica(String unidade, String motivo, Origem origem) {
        return new Valor(null, unidade, Estado.NAO_SE_APLICA, motivo, origem);
    }

    public boolean temNumero() {
        return valor != null;
    }
}
