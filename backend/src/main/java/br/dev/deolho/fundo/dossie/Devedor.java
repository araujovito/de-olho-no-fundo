package br.dev.deolho.fundo.dossie;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/**
 * Um devedor do RURA11 como os documentos do fundo o descrevem: o nome impresso na carta, o tipo (e de onde ele sai),
 * as linhas da carteira com a página, e só os atributos que algum documento declara (UF, setor, cultura), cada um com
 * a fonte. Atributo ausente fica ausente: o dossiê diz "não dá para saber", não presume.
 */
public record Devedor(
        String chave,
        String nome,
        String tipo,
        String tipoBase,
        YearMonth competencia,
        List<Linha> linhas,
        List<Atributo> atributos,
        List<Nome> nomes,
        List<String> codigos,
        List<Securitizadora> securitizadoras,
        List<Divergencia> divergencias) {

    public static final List<String> TIPOS = List.of("PJ", "cooperativa", "fundo", "pessoa física", "indeterminado");

    public Devedor {
        if (!chave.matches("[a-z0-9]{1,200}")) throw new IllegalArgumentException("Chave inválida: " + chave);
        if (!TIPOS.contains(tipo)) throw new IllegalArgumentException("Tipo desconhecido em " + chave + ": " + tipo);
        linhas = List.copyOf(linhas);
        atributos = List.copyOf(atributos);
        nomes = List.copyOf(nomes);
        codigos = List.copyOf(codigos);
        securitizadoras = List.copyOf(securitizadoras);
        divergencias = List.copyOf(divergencias);
    }

    /** Uma linha da tabela "Portfólio de investimentos" da carta, como impressa. */
    public record Linha(
            int ordem,
            BigDecimal valorMilhoes,
            String valorImpresso,
            BigDecimal percentualPl,
            String percentualPlImpresso,
            String taxa,
            String instrumento,
            String garantia,
            String setor,
            String regiao,
            Fonte fonte) {}

    public enum TipoAtributo {
        UF,
        REGIAO,
        SETOR,
        CULTURA
    }

    /** {@code valor} normalizado (a UF, o setor, a cultura); {@code impresso} como o documento escreve. */
    public record Atributo(TipoAtributo tipo, String valor, String impresso, Fonte fonte) {}

    /** O nome do devedor numa fonte: a carta, a DF (devedor do título) ou a listagem da emissão no Fundos.NET. */
    public record Nome(String nome, String origem, Fonte fonte) {}

    /** A securitizadora (emissor) segundo uma fonte; DF e CDA divergem em alguns títulos, e as duas ficam. */
    public record Securitizadora(String origem, String codigo, String nome, String cnpj, Fonte fonte) {}

    /** Inconsistência registrada entre fontes, não resolvida. */
    public record Divergencia(String tipo, String texto, List<Fonte> fontes) {
        public Divergencia {
            fontes = List.copyOf(fontes);
        }
    }

    public boolean fundo() {
        return "fundo".equals(tipo);
    }

    public List<Atributo> atributos(TipoAtributo tipo) {
        return atributos.stream().filter(a -> a.tipo() == tipo).toList();
    }

    public List<String> valores(TipoAtributo tipo) {
        return atributos(tipo).stream().map(Atributo::valor).distinct().toList();
    }
}
