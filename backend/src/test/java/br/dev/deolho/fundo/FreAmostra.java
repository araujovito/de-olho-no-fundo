package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.societario.LeitorFre;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Objects;

/**
 * ZIPs anuais do FRE montados com o recorte de src/test/resources/itausa/i1-fre (ver o README de lá: pessoas físicas
 * com nome e CPF fictícios), com os nomes que os CSVs têm no ZIP da CVM.
 */
final class FreAmostra {
    static final String ITAUSA = "61532644000115";
    static final String ITAU = "60872504000123";
    static final String AEGEA = "08827501000158";
    static final String MOTIVA = "02846056000197";
    static final String ALPARGATAS = "61079117000105";
    static final String DEXCO = "97837181000147";
    static final String NTS = "04992714000184";
    static final String B3 = "09346601000125";
    static final String BEMOBI = "09042817000105";
    static final String BANRISUL = "92702067000196";
    static final String IUPAR = "04676564000108";
    static final String AGUAS_DO_RIO = "50875903000194";

    private FreAmostra() {}

    static byte[] recorte(String nome) throws IOException {
        try (var in = FreAmostra.class.getResourceAsStream("/itausa/i1-fre/" + nome)) {
            return Objects.requireNonNull(in, nome).readAllBytes();
        }
    }

    static byte[] fre(int ano) throws IOException {
        var arquivos = new LinkedHashMap<String, byte[]>();
        arquivos.put(LeitorFre.indice(ano), recorte(LeitorFre.indice(ano)));
        for (var t : LeitorFre.TABELAS) arquivos.put(LeitorFre.arquivo(t, ano), recorte(LeitorFre.arquivo(t, ano)));
        // uma tabela que a fase I1 não usa, como as outras 32 do ZIP real
        arquivos.put("fre_cia_aberta_remuneracao_total_orgao_" + ano + ".csv", "CNPJ_Companhia;X\r\n".getBytes());
        return CompanhiasAmostra.zip(arquivos);
    }
}
