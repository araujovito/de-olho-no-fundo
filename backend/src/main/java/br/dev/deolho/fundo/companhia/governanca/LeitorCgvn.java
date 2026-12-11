package br.dev.deolho.fundo.companhia.governanca;

import br.dev.deolho.fundo.companhia.Cnpj;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Lê o CSV de práticas do CGVN ({@code cgvn_cia_aberta_praticas_AAAA.csv}) já decodificado, só das companhias pedidas. */
public final class LeitorCgvn {
    public static final String PRATICAS = "praticas";

    private LeitorCgvn() {}

    public static List<PraticaCgvn> praticas(String arquivo, String texto, Set<String> cnpjs) {
        var lidas = new ArrayList<PraticaCgvn>();
        TabelaCsv.percorrer(
                texto,
                arquivo,
                List.of(
                        "CNPJ_Companhia",
                        "Data_Referencia",
                        "Versao",
                        "ID_Item",
                        "Capitulo",
                        "Principio",
                        "Pratica_Recomendada",
                        "Pratica_Adotada",
                        "Explicacao"),
                (n, c) -> {
                    var cnpj = Cnpj.normalizar(c.get("CNPJ_Companhia"));
                    if (cnpj == null || !cnpjs.contains(cnpj)) return;
                    var item = c.ouNulo("ID_Item");
                    if (item == null) throw new IllegalArgumentException("prática sem item");
                    lidas.add(new PraticaCgvn(
                            new Chave(
                                    Formulario.CGVN,
                                    cnpj,
                                    LocalDate.parse(c.get("Data_Referencia")),
                                    Integer.parseInt(c.get("Versao"))),
                            item,
                            c.ouNulo("Capitulo"),
                            c.ouNulo("Principio"),
                            c.ouNulo("Pratica_Recomendada"),
                            c.ouNulo("Pratica_Adotada"),
                            Adocao.daCvm(c.get("Pratica_Adotada")),
                            c.ouNulo("Explicacao"),
                            arquivo,
                            n));
                });
        return List.copyOf(lidas);
    }
}
