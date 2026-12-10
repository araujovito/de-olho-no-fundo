package br.dev.deolho.fundo.companhia.governanca;

import br.dev.deolho.fundo.companhia.Cnpj;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Lê o VLMO consolidado já decodificado, só das companhias pedidas, descartando o que não entra na soma mensal. */
public final class LeitorVlmo {
    public static final String CONSOLIDADO = "con";
    /** Nome que substitui uma empresa sem marca de pessoa jurídica no nome. */
    public static final String EMPRESA_OMITIDA = "(nome omitido)";

    private LeitorVlmo() {}

    public static List<MovimentoVlmo> movimentos(String arquivo, String texto, Set<String> cnpjs) {
        var lidos = new ArrayList<MovimentoVlmo>();
        TabelaCsv.percorrer(
                texto,
                arquivo,
                List.of(
                        "CNPJ_Companhia",
                        "Data_Referencia",
                        "Versao",
                        "Tipo_Empresa",
                        "Empresa",
                        "Tipo_Cargo",
                        "Tipo_Movimentacao",
                        "Tipo_Operacao",
                        "Tipo_Ativo",
                        "Caracteristica_Valor_Mobiliario",
                        "Quantidade",
                        "Volume"),
                (n, c) -> {
                    var cnpj = Cnpj.normalizar(c.get("CNPJ_Companhia"));
                    if (cnpj == null || !cnpjs.contains(cnpj)) return;
                    var quantidade = Valores.numerico(c.get("Quantidade"));
                    if (quantidade == null) throw new IllegalArgumentException("movimento sem quantidade");
                    var empresa = c.ouNulo("Empresa");
                    lidos.add(new MovimentoVlmo(
                            new Chave(
                                    Formulario.VLMO,
                                    cnpj,
                                    LocalDate.parse(c.get("Data_Referencia")),
                                    Integer.parseInt(c.get("Versao"))),
                            c.ouNulo("Tipo_Empresa"),
                            PessoaJuridica.nomeVisivel(empresa, null) ? empresa : EMPRESA_OMITIDA,
                            c.ouNulo("Tipo_Cargo"),
                            c.get("Tipo_Movimentacao"),
                            MovimentoVlmo.Operacao.daCvm(c.get("Tipo_Operacao")),
                            c.ouNulo("Tipo_Ativo"),
                            c.ouNulo("Caracteristica_Valor_Mobiliario"),
                            quantidade,
                            Valores.numerico(c.get("Volume")),
                            arquivo,
                            n));
                });
        return List.copyOf(lidos);
    }
}
