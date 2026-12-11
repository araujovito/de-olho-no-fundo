package br.dev.deolho.fundo.companhia.governanca;

/**
 * Resposta da companhia no Informe do Código de Governança (CGVN) para uma prática recomendada, como a CVM a grava
 * na coluna {@code Pratica_Adotada}: "Sim", "Parcialmente", "Não" ou "Não se Aplica". No CGVN de 2026 há 216 linhas
 * com a coluna vazia (nenhuma da camada funda): ficam {@link #NAO_INFORMADA}, nunca contadas como "não".
 */
public enum Adocao {
    ADOTADA("Sim"),
    PARCIAL("Parcialmente"),
    NAO_ADOTADA("Não"),
    NAO_SE_APLICA("Não se Aplica"),
    NAO_INFORMADA("");

    private final String textoCvm;

    Adocao(String textoCvm) {
        this.textoCvm = textoCvm;
    }

    /** Outro texto recusa o arquivo: um valor novo da CVM precisa de leitura própria, não de um palpite. */
    public static Adocao daCvm(String texto) {
        var t = texto == null ? "" : texto.strip();
        for (var a : values()) if (a.textoCvm.equals(t)) return a;
        throw new IllegalArgumentException("prática adotada desconhecida: " + texto);
    }
}
