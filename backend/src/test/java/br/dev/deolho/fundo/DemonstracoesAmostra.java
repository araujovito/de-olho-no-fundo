package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.Base;
import br.dev.deolho.fundo.companhia.Formulario;
import br.dev.deolho.fundo.companhia.demonstracoes.Quadro;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * ZIPs da DFP e do ITR montados com o recorte real de {@code src/test/resources/itausa/i2} (ver o README de lá): o
 * índice e os 16 CSVs de demonstração com os nomes do ZIP da CVM, a maioria só com o cabeçalho.
 */
final class DemonstracoesAmostra {
    static final String ITAUSA = "61532644000115";
    static final String AEGEA = "08827501000158";

    private DemonstracoesAmostra() {}

    static byte[] recorte(String nome) throws IOException {
        try (var in = DemonstracoesAmostra.class.getResourceAsStream("/itausa/i2/" + nome)) {
            return Objects.requireNonNull(in, nome).readAllBytes();
        }
    }

    static Map<String, byte[]> arquivos(Formulario formulario, int ano) throws IOException {
        var arquivos = new LinkedHashMap<String, byte[]>();
        arquivos.put(formulario.arquivoIndice(ano), recorte(formulario.arquivoIndice(ano)));
        for (var q : Quadro.values())
            for (var b : Base.values()) {
                var nome = q.arquivo(formulario, b, ano);
                arquivos.put(nome, recorte(nome));
            }
        // CSVs que a leitura não usa, como no ZIP real
        var prefixo = formulario.name().toLowerCase() + "_cia_aberta_";
        arquivos.put(prefixo + "parecer_" + ano + ".csv", "CNPJ_CIA;X\r\n".getBytes());
        arquivos.put(prefixo + "composicao_capital_" + ano + ".csv", "CNPJ_CIA;X\r\n".getBytes());
        return arquivos;
    }

    static byte[] zip(Formulario formulario, int ano) throws IOException {
        return CompanhiasAmostra.zip(arquivos(formulario, ano));
    }
}
