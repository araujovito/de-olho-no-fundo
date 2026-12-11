package br.dev.deolho.fundo.companhia.governanca;

import br.dev.deolho.fundo.companhia.Cnpj;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Lê três CSVs do FRE já decodificados: transações com partes relacionadas, remuneração total por órgão e auditor.
 * Só as companhias pedidas. Cada linha leva a chave do documento (companhia, referência, versão), que liga ao índice.
 */
public final class LeitorFre {
    public static final String TRANSACAO = "transacao_parte_relacionada";
    public static final String REMUNERACAO = "remuneracao_total_orgao";
    public static final String AUDITOR = "auditor";

    private static final List<String> CHAVE = List.of("CNPJ_Companhia", "Data_Referencia", "Versao");

    private LeitorFre() {}

    private static Chave chave(TabelaCsv.Campos c, Set<String> cnpjs) {
        var cnpj = Cnpj.normalizar(c.get("CNPJ_Companhia"));
        if (cnpj == null || !cnpjs.contains(cnpj)) return null;
        return new Chave(
                Formulario.FRE, cnpj, LocalDate.parse(c.get("Data_Referencia")), Integer.parseInt(c.get("Versao")));
    }

    private static List<String> colunas(String... outras) {
        var todas = new ArrayList<>(CHAVE);
        todas.addAll(List.of(outras));
        return todas;
    }

    public static List<TransacaoParteRelacionada> transacoes(String arquivo, String texto, Set<String> cnpjs) {
        var lidas = new ArrayList<TransacaoParteRelacionada>();
        TabelaCsv.percorrer(
                texto,
                arquivo,
                colunas(
                        "Parte_Relacionada",
                        "Tipo_Pessoa",
                        "Relacao_Emissor",
                        "Data_Transacao",
                        "Objeto_Contrato",
                        "Montante_Envolvido",
                        "Saldo_Existente",
                        "Montante_Interesse_Parte_Relacionada",
                        "Garantia_Seguro",
                        "Duracao_Transacao",
                        "Emprestimo_Divida",
                        "Rescisao",
                        "Natureza_Razao_Operacao",
                        "Taxa_Juros",
                        "Posicao_Contratual_Emissor",
                        "Especificacao_Posicao_Contratual_Emissor"),
                (n, c) -> {
                    var chave = chave(c, cnpjs);
                    if (chave == null) return;
                    var nome = c.ouNulo("Parte_Relacionada");
                    var visivel = PessoaJuridica.nomeVisivel(nome, c.ouNulo("Tipo_Pessoa"));
                    var saldo = c.ouNulo("Saldo_Existente");
                    var interesse = c.ouNulo("Montante_Interesse_Parte_Relacionada");
                    var data = c.ouNulo("Data_Transacao");
                    lidas.add(new TransacaoParteRelacionada(
                            chave,
                            visivel ? nome : null,
                            !visivel,
                            c.ouNulo("Relacao_Emissor"),
                            data == null ? null : LocalDate.parse(data),
                            visivel ? c.ouNulo("Objeto_Contrato") : null,
                            Valores.numerico(c.get("Montante_Envolvido")),
                            saldo,
                            Valores.deTexto(saldo),
                            interesse,
                            Valores.deTexto(interesse),
                            visivel ? c.ouNulo("Garantia_Seguro") : null,
                            visivel ? c.ouNulo("Duracao_Transacao") : null,
                            visivel ? c.ouNulo("Emprestimo_Divida") : null,
                            visivel ? c.ouNulo("Rescisao") : null,
                            visivel ? c.ouNulo("Natureza_Razao_Operacao") : null,
                            visivel ? c.ouNulo("Taxa_Juros") : null,
                            c.ouNulo("Posicao_Contratual_Emissor"),
                            visivel ? c.ouNulo("Especificacao_Posicao_Contratual_Emissor") : null,
                            arquivo,
                            n));
                });
        return List.copyOf(lidas);
    }

    public static List<RemuneracaoOrgao> remuneracoes(String arquivo, String texto, Set<String> cnpjs) {
        var lidas = new ArrayList<RemuneracaoOrgao>();
        TabelaCsv.percorrer(
                texto,
                arquivo,
                colunas(
                        "Data_Inicio_Exercicio_Social",
                        "Data_Fim_Exercicio_Social",
                        "Total_Remuneracao",
                        "Orgao_Administracao",
                        "Numero_Membros",
                        "Total_Remuneracao_Orgao",
                        "Numero_Membros_Remunerados",
                        "Salario",
                        "Beneficios_Diretos_Indiretos",
                        "Participacoes_Comites",
                        "Outros_Valores_Fixos",
                        "Bonus",
                        "Participacao_Resultados",
                        "Participacao_Reunioes",
                        "Outros_Valores_Variaveis",
                        "Comissoes",
                        "Pos_emprego",
                        "Cessacao_Cargo",
                        "Baseada_Acoes",
                        "Observacao"),
                (n, c) -> {
                    var chave = chave(c, cnpjs);
                    if (chave == null) return;
                    var orgao = c.ouNulo("Orgao_Administracao");
                    if (orgao == null) throw new IllegalArgumentException("remuneração sem órgão");
                    lidas.add(new RemuneracaoOrgao(
                            chave,
                            LocalDate.parse(c.get("Data_Inicio_Exercicio_Social")),
                            LocalDate.parse(c.get("Data_Fim_Exercicio_Social")),
                            orgao,
                            Valores.numerico(c.get("Numero_Membros")),
                            Valores.numerico(c.get("Numero_Membros_Remunerados")),
                            Valores.numerico(c.get("Total_Remuneracao_Orgao")),
                            Valores.numerico(c.get("Total_Remuneracao")),
                            Valores.numerico(c.get("Salario")),
                            Valores.numerico(c.get("Beneficios_Diretos_Indiretos")),
                            Valores.numerico(c.get("Participacoes_Comites")),
                            Valores.numerico(c.get("Outros_Valores_Fixos")),
                            Valores.numerico(c.get("Bonus")),
                            Valores.numerico(c.get("Participacao_Resultados")),
                            Valores.numerico(c.get("Participacao_Reunioes")),
                            Valores.numerico(c.get("Comissoes")),
                            Valores.numerico(c.get("Outros_Valores_Variaveis")),
                            Valores.numerico(c.get("Pos_emprego")),
                            Valores.numerico(c.get("Cessacao_Cargo")),
                            Valores.numerico(c.get("Baseada_Acoes")),
                            c.ouNulo("Observacao"),
                            arquivo,
                            n));
                });
        return List.copyOf(lidas);
    }

    public static List<Auditor> auditores(String arquivo, String texto, Set<String> cnpjs) {
        var lidos = new ArrayList<Auditor>();
        TabelaCsv.percorrer(
                texto,
                arquivo,
                colunas(
                        "Auditor",
                        "CNPJ_Auditor",
                        "Codigo_CVM_Auditor",
                        "Tipo_Origem_Auditor",
                        "Data_Inicio_Contratacao",
                        "Data_Fim_Contratacao",
                        "Data_Inicio_Prestacao_Servico",
                        "Servico_Contratado",
                        "Remuneracao_Auditor",
                        "Justificativa_Substituicao",
                        "Razao_Apresentada"),
                (n, c) -> {
                    var chave = chave(c, cnpjs);
                    if (chave == null) return;
                    // CPF_Auditor não é lido: nada dele chega ao registro
                    var cnpjAuditor = Cnpj.normalizar(c.get("CNPJ_Auditor"));
                    var nome = c.ouNulo("Auditor");
                    var visivel = cnpjAuditor != null && PessoaJuridica.nomeVisivel(nome, null);
                    lidos.add(new Auditor(
                            chave,
                            visivel ? nome : null,
                            !visivel,
                            cnpjAuditor,
                            c.ouNulo("Codigo_CVM_Auditor"),
                            c.ouNulo("Tipo_Origem_Auditor"),
                            data(c.ouNulo("Data_Inicio_Contratacao")),
                            data(c.ouNulo("Data_Fim_Contratacao")),
                            data(c.ouNulo("Data_Inicio_Prestacao_Servico")),
                            c.ouNulo("Servico_Contratado"),
                            c.ouNulo("Remuneracao_Auditor"),
                            c.ouNulo("Justificativa_Substituicao"),
                            c.ouNulo("Razao_Apresentada"),
                            arquivo,
                            n));
                });
        return List.copyOf(lidos);
    }

    static LocalDate data(String s) {
        return s == null ? null : LocalDate.parse(s);
    }
}
