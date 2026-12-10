package br.dev.deolho.fundo.companhia.governanca;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.util.Objects;
import java.util.Set;

/** Os recortes reais da CVM em src/test/resources/itausa/i5-governanca (ver o README de lá), já decodificados. */
final class RecorteGovernanca {
    static final String ITAUSA = "61532644000115";
    static final String DEXCO = "97837181000147";
    /** Fora da camada funda; tem duas entregas com a mesma versão no índice do VLMO de 2026. */
    static final String DUPLICADA = "07857093000114";

    static final Set<String> PEDIDAS = Set.of(ITAUSA, DEXCO);

    private RecorteGovernanca() {}

    static String texto(String nome) {
        try (var in = RecorteGovernanca.class.getResourceAsStream("/itausa/i5-governanca/" + nome)) {
            return new String(Objects.requireNonNull(in, nome).readAllBytes(), Charset.forName("windows-1252"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
