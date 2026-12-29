package br.dev.deolho.fundo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Dados sintéticos mínimos: uma competência por piloto e, opcionalmente, um mês adicional. */
final class FiisPapelAmostra {
    private static final String MG =
            "CNPJ_Fundo_Classe;Data_Referencia;Versao;Data_Entrega;Nome_Fundo_Classe;Codigo_ISIN\n";
    private static final String MC = "CNPJ_Fundo_Classe;Data_Referencia;Versao;Data_Informacao_Numero_Cotistas;"
            + "Total_Numero_Cotistas;Valor_Ativo;Patrimonio_Liquido;Cotas_Emitidas;Valor_Patrimonial_Cotas\n";
    private static final String TG = "CNPJ_Fundo_Classe;Data_Referencia;Versao;Data_Entrega;Nome_Fundo_Classe\n";
    private static final String TA = "CNPJ_Fundo_Classe;Data_Referencia;Versao;Tipo;Emissor;CNPJ_Emissor;Emissao;Serie;"
            + "Codigo_Acao;Nome_Ativo;Data_Vencimento;Quantidade;Valor\n";

    private FiisPapelAmostra() {}

    static byte[] mensal(int ano, List<String> tickers, boolean mesAdicional) throws IOException {
        var geral = new StringBuilder(MG);
        var complemento = new StringBuilder(MC);
        for (String ticker : tickers) {
            String cnpj = InformesFiiPapel.CLASSES.get(ticker);
            for (String mes : mesAdicional ? List.of("03", "04") : List.of("03")) {
                var chave = cnpj + ";" + ano + "-" + mes + "-01;1;";
                geral.append(chave)
                        .append(ano)
                        .append("-")
                        .append(mes)
                        .append("-28;Teste ")
                        .append(ticker)
                        .append(";\n");
                complemento.append(chave).append(ano).append("-").append(mes).append("-20;100;1100;1000;100;10\n");
            }
        }
        return SerieFiiAmostra.zip(Map.of(
                "inf_mensal_fii_geral_" + ano + ".csv", bytes(geral),
                "inf_mensal_fii_complemento_" + ano + ".csv", bytes(complemento)));
    }

    static byte[] trimestral(int ano, List<String> tickers, boolean conflitoKncr) throws IOException {
        return trimestral(ano, tickers, conflitoKncr, 1);
    }

    static byte[] trimestral(int ano, List<String> tickers, boolean conflitoKncr, int versao) throws IOException {
        var geral = new StringBuilder(TG);
        var ativo = new StringBuilder(TA);
        for (String ticker : tickers) {
            String cnpj = InformesFiiPapel.CLASSES.get(ticker);
            String chave = cnpj + ";" + ano + "-03-31;" + versao + ";";
            geral.append(chave)
                    .append(ano)
                    .append("-04-30;Teste ")
                    .append(ticker)
                    .append("\n");
            ativo.append(chave)
                    .append("CRI;Emissor ficticio 26A1234567;;12;1;;;;10;")
                    .append(ticker.equals("KNCR11") && conflitoKncr ? "250" : "200")
                    .append("\n");
        }
        return SerieFiiAmostra.zip(Map.of(
                "inf_trimestral_fii_geral_" + ano + ".csv", bytes(geral),
                "inf_trimestral_fii_ativo_" + ano + ".csv", bytes(ativo)));
    }

    static void gravar(Path dir, int ano, List<String> tickers, boolean conflito) throws IOException {
        Files.write(dir.resolve("inf_mensal_fii_" + ano + ".zip"), mensal(ano, tickers, conflito));
        Files.write(dir.resolve("inf_trimestral_fii_" + ano + ".zip"), trimestral(ano, tickers, conflito));
    }

    private static byte[] bytes(StringBuilder s) {
        return s.toString().getBytes(StandardCharsets.US_ASCII);
    }
}
