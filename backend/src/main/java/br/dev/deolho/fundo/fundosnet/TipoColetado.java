package br.dev.deolho.fundo.fundosnet;

import java.util.Arrays;
import java.util.Optional;

/**
 * Os tipos de documento que o projeto coleta, com o formato em que o Fundos.NET os entrega. Um arquivo que
 * chega em outro formato (uma CDA em PDF, por exemplo) é recusado antes de ser guardado.
 */
public enum TipoColetado {
    CDA("Composição da Carteira (CDA)", Formato.XML),
    RELATORIO_GERENCIAL("Relatório Gerencial", Formato.PDF);

    private final String rotulo;
    private final Formato formato;

    TipoColetado(String rotulo, Formato formato) {
        this.rotulo = rotulo;
        this.formato = formato;
    }

    /** O {@code tipoDocumento} do Fundos.NET, já sem espaços nas pontas. */
    public String rotulo() {
        return rotulo;
    }

    public Formato formato() {
        return formato;
    }

    public static Optional<TipoColetado> doRotulo(String tipo) {
        return Arrays.stream(values()).filter(t -> t.rotulo.equals(tipo)).findFirst();
    }
}
