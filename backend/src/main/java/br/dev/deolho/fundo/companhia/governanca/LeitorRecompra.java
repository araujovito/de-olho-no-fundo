package br.dev.deolho.fundo.companhia.governanca;

import br.dev.deolho.fundo.companhia.Cnpj;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lê os programas de recompra ({@code cia_aberta_recompra_acoes.csv}) e as quantidades
 * ({@code cia_aberta_recompra_acoes_quantidades.csv}), já decodificados, das companhias pedidas. O arquivo de
 * intermediários não é lido. Programa repetido recusa o arquivo; quantidade de programa que não está no arquivo
 * principal é ignorada só se o programa for de outra companhia (o arquivo de quantidades não tem CNPJ).
 */
public final class LeitorRecompra {
    public static final String ZIP = "cia_aberta_recompra_acoes.zip";
    public static final String PROGRAMAS = "cia_aberta_recompra_acoes.csv";
    public static final String QUANTIDADES = "cia_aberta_recompra_acoes_quantidades.csv";

    private LeitorRecompra() {}

    public static List<ProgramaRecompra> ler(String programas, String quantidades, Set<String> cnpjs) {
        var porPrograma = new HashMap<Integer, List<ProgramaRecompra.Quantidade>>();
        TabelaCsv.percorrer(
                quantidades,
                QUANTIDADES,
                List.of("ID_Programa", "Tipo_Acao", "Classe_Acao", "Quantidade_Circulacao", "Quantidade_Operacao"),
                (n, c) -> porPrograma
                        .computeIfAbsent(Integer.parseInt(c.get("ID_Programa")), k -> new ArrayList<>())
                        .add(new ProgramaRecompra.Quantidade(
                                c.ouNulo("Tipo_Acao"),
                                c.ouNulo("Classe_Acao"),
                                Valores.numerico(c.get("Quantidade_Circulacao")),
                                Valores.numerico(c.get("Quantidade_Operacao")),
                                QUANTIDADES,
                                n)));
        var lidos = new ArrayList<ProgramaRecompra>();
        Map<Integer, Integer> vistos = new HashMap<>();
        TabelaCsv.percorrer(
                programas,
                PROGRAMAS,
                List.of(
                        "ID_Programa",
                        "CNPJ_Companhia",
                        "Data_Deliberacao",
                        "Data_Final_Prazo",
                        "Situacao",
                        "Tipo_Operacao",
                        "Motivo",
                        "Finalidade_Compra",
                        "Quantidade_Acoes_Ordinarias",
                        "Quantidade_Acoes_Preferenciais"),
                (n, c) -> {
                    var id = Integer.parseInt(c.get("ID_Programa"));
                    var anterior = vistos.put(id, n);
                    if (anterior != null) throw new IllegalArgumentException("programa repetido da linha " + anterior);
                    var cnpj = Cnpj.normalizar(c.get("CNPJ_Companhia"));
                    if (cnpj == null || !cnpjs.contains(cnpj)) return;
                    lidos.add(new ProgramaRecompra(
                            id,
                            cnpj,
                            LeitorFre.data(c.ouNulo("Data_Deliberacao")),
                            LeitorFre.data(c.ouNulo("Data_Final_Prazo")),
                            c.ouNulo("Situacao"),
                            c.ouNulo("Tipo_Operacao"),
                            c.ouNulo("Motivo"),
                            c.ouNulo("Finalidade_Compra"),
                            Valores.numerico(c.get("Quantidade_Acoes_Ordinarias")),
                            Valores.numerico(c.get("Quantidade_Acoes_Preferenciais")),
                            List.copyOf(porPrograma.getOrDefault(id, List.of())),
                            PROGRAMAS,
                            n));
                });
        return List.copyOf(lidos);
    }
}
