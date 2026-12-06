package br.dev.deolho.fundo.companhia;

/** Demonstração consolidada ({@code _con}) ou individual, da controladora ({@code _ind}). */
public enum Base {
    CONSOLIDADO("con"),
    INDIVIDUAL("ind");

    private final String sufixo;

    Base(String sufixo) {
        this.sufixo = sufixo;
    }

    public String sufixo() {
        return sufixo;
    }
}
