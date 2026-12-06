package br.dev.deolho.fundo.companhia;

import java.util.ArrayList;
import java.util.List;

/** Lê o cadastro de companhias abertas da CVM ({@code CIA_ABERTA/CAD}) já decodificado. */
public final class LeitorCadastro {
    public static final String ARQUIVO = "cad_cia_aberta.csv";
    static final List<String> COLUNAS =
            List.of("CNPJ_CIA", "DENOM_SOCIAL", "CD_CVM", "SETOR_ATIV", "SIT", "CATEG_REG", "TP_MERC");

    private LeitorCadastro() {}

    public static List<RegistroCadastro> ler(String texto) {
        var registros = new ArrayList<RegistroCadastro>();
        LinhasCsv.percorrer(texto, ARQUIVO, COLUNAS, (n, c) -> {
            var informado = c.get("CNPJ_CIA");
            registros.add(new RegistroCadastro(
                    n,
                    informado,
                    Cnpj.normalizar(informado),
                    c.get("DENOM_SOCIAL"),
                    c.get("CD_CVM"),
                    vazioNulo(c.get("SETOR_ATIV")),
                    c.get("SIT"),
                    c.get("CATEG_REG"),
                    c.get("TP_MERC")));
        });
        return List.copyOf(registros);
    }

    static String vazioNulo(String s) {
        return s.isEmpty() ? null : s;
    }
}
