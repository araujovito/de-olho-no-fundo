package br.dev.deolho.fundo.carteira;

import java.util.List;
import java.util.stream.Collectors;

/** O documento não pôde ser lido com segurança; nada dele deve ser gravado. */
public class DocumentoRecusado extends RuntimeException {
    private final transient List<Verificacao> falhas;

    public DocumentoRecusado(String documento, String motivo) {
        super(documento + ": " + motivo);
        this.falhas = List.of();
    }

    public DocumentoRecusado(String documento, String motivo, Throwable causa) {
        super(documento + ": " + motivo, causa);
        this.falhas = List.of();
    }

    DocumentoRecusado(String documento, List<Verificacao> falhas) {
        super(documento + ": " + falhas.stream().map(v -> v.regra() + " (" + v.detalhe() + ")")
                .collect(Collectors.joining("; ")));
        this.falhas = List.copyOf(falhas);
    }

    public List<Verificacao> falhas() {
        return falhas;
    }
}
