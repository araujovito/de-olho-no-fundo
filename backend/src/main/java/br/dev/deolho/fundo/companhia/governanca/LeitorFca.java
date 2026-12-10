package br.dev.deolho.fundo.companhia.governanca;

import br.dev.deolho.fundo.companhia.Cnpj;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Lê os valores mobiliários do FCA já decodificados, só das companhias pedidas. */
public final class LeitorFca {
    public static final String VALOR_MOBILIARIO = "valor_mobiliario";

    private LeitorFca() {}

    public static List<ValorMobiliario> valoresMobiliarios(String arquivo, String texto, Set<String> cnpjs) {
        var lidos = new ArrayList<ValorMobiliario>();
        TabelaCsv.percorrer(
                texto,
                arquivo,
                List.of(
                        "CNPJ_Companhia",
                        "Data_Referencia",
                        "Versao",
                        "Valor_Mobiliario",
                        "Sigla_Classe_Acao_Preferencial",
                        "Codigo_Negociacao",
                        "Mercado",
                        "Segmento",
                        "Data_Inicio_Negociacao",
                        "Data_Fim_Negociacao"),
                (n, c) -> {
                    var cnpj = Cnpj.normalizar(c.get("CNPJ_Companhia"));
                    if (cnpj == null || !cnpjs.contains(cnpj)) return;
                    lidos.add(new ValorMobiliario(
                            new Chave(
                                    Formulario.FCA,
                                    cnpj,
                                    LocalDate.parse(c.get("Data_Referencia")),
                                    Integer.parseInt(c.get("Versao"))),
                            c.ouNulo("Valor_Mobiliario"),
                            c.ouNulo("Sigla_Classe_Acao_Preferencial"),
                            c.ouNulo("Codigo_Negociacao"),
                            c.ouNulo("Mercado"),
                            c.ouNulo("Segmento"),
                            LeitorFre.data(c.ouNulo("Data_Inicio_Negociacao")),
                            LeitorFre.data(c.ouNulo("Data_Fim_Negociacao")),
                            arquivo,
                            n));
                });
        return List.copyOf(lidos);
    }
}
