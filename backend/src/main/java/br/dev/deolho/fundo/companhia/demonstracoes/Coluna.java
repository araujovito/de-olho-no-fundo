package br.dev.deolho.fundo.companhia.demonstracoes;

/**
 * {@code ORDEM_EXERC} do CSV. {@code ÚLTIMO} é o período do próprio documento; {@code PENÚLTIMO} é a coluna
 * comparativa, o período anterior publicado de novo, que é onde uma reapresentação aparece.
 */
public enum Coluna {
    ULTIMO("ÚLTIMO"),
    PENULTIMO("PENÚLTIMO");

    private final String informado;

    Coluna(String informado) {
        this.informado = informado;
    }

    /** O valor como a CVM escreve. Um valor desconhecido recusa o arquivo (decodificação errada ou formato novo). */
    public static Coluna de(String informado) {
        for (var c : values()) if (c.informado.equals(informado)) return c;
        throw new IllegalArgumentException("ORDEM_EXERC desconhecida: " + informado);
    }
}
