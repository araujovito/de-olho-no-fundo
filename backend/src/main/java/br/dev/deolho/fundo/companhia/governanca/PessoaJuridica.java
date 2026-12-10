package br.dev.deolho.fundo.companhia.governanca;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Decide se um nome que a companhia escreveu (parte relacionada, auditor, empresa do VLMO) pode aparecer no site.
 *
 * <p>O site nunca mostra pessoa física pelo nome (docs/ROTEIRO-itausa.md, seção 1). Os arquivos não ajudam: no FRE de
 * 2024 a 2026 o campo {@code Tipo_Pessoa} vem vazio em todas as transações da camada funda, o documento da parte vem
 * vazio, e no FRE de 2023 uma linha da Dexco com dois nomes de pessoas veio marcada "PJ". Por isso a regra é a
 * conservadora: o nome aparece só se tiver uma marca de pessoa jurídica (S.A., Ltda., Fundação, Banco, Fundo e as
 * outras da lista abaixo) e não vier marcado "PF". O resto aparece como "nome omitido". O custo é esconder algumas
 * empresas sem marca no nome (por exemplo, pares "VLT x Invepar" da Motiva); o contrário mostraria uma pessoa.
 */
public final class PessoaJuridica {
    /** Marcas de pessoa jurídica, comparadas como palavra inteira, sem acento e em minúsculas. */
    private static final Pattern MARCA = Pattern.compile("(^|[^\\p{L}\\p{N}])("
            + "s\\.\\s?a\\.?|s/a|ltda\\.?|eireli|cia\\.?|companhia|comp\\.?|fundacao|instituto|fundo|fic|fip|fidc|fii"
            + "|banco|bank|associacao|holding|participacoes|corretora|consorcio|concessionaria|comercio|industria"
            + "|servicos|energia|celulose|madeiras|florestal|saneamento|rodovia|rodovias|aguas|agua|coworking"
            + "|investimentos|previdencia|seguros|seguradora|distribuidora|administradora|empreendimentos"
            + "|engenharia|incorporadora|transportadora|limited|ltd|inc|llc|corp|corporation|gmbh|plc|spe"
            + "|cooperativa|sociedade|clube|hospital|universidade|prefeitura|municipio|municipios|bndes|agropecuaria"
            + "|mineracao|logistica|tecnologia|telecomunicacoes|auditores|auditoria|contadores)(?=$|[^\\p{L}\\p{N}])");

    private PessoaJuridica() {}

    /** {@code true} quando o nome pode aparecer. {@code tipoPessoa} é o campo do FRE, que pode vir vazio. */
    public static boolean nomeVisivel(String nome, String tipoPessoa) {
        if (nome == null || nome.isBlank()) return false;
        if (tipoPessoa != null && tipoPessoa.strip().equalsIgnoreCase("PF")) return false;
        return MARCA.matcher(normalizar(nome)).find();
    }

    static String normalizar(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
