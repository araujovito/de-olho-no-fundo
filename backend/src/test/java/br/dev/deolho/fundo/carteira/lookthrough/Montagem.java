package br.dev.deolho.fundo.carteira.lookthrough;

import br.dev.deolho.fundo.carteira.lookthrough.Item.Classe;
import br.dev.deolho.fundo.carteira.lookthrough.Item.Emissor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/** Carteiras sintéticas para os testes do look-through. */
final class Montagem {
    static final YearMonth SET = YearMonth.of(2026, 9);

    private final String cnpj;
    private final YearMonth competencia;
    private final BigDecimal pl;
    private final List<Item> itens = new ArrayList<>();
    private final List<String> avisos = new ArrayList<>();
    private String documento;

    private Montagem(String cnpj, YearMonth competencia, BigDecimal pl) {
        this.cnpj = cnpj;
        this.competencia = competencia;
        this.pl = pl;
        this.documento = "doc-" + cnpj + "-" + competencia;
    }

    static Montagem fundo(String cnpj, String pl) {
        return new Montagem(cnpj, SET, new BigDecimal(pl));
    }

    static Montagem fundo(String cnpj, YearMonth competencia, String pl) {
        return new Montagem(cnpj, competencia, new BigDecimal(pl));
    }

    static BigDecimal bd(String valor) {
        return new BigDecimal(valor);
    }

    Montagem documento(String documento) {
        this.documento = documento;
        return this;
    }

    Montagem aviso(String aviso) {
        avisos.add(aviso);
        return this;
    }

    Montagem credito(String emissorCnpj, String valor) {
        return item(
                "TIT_AGRO_CRED_PRIV",
                Classe.CREDITO_PRIVADO,
                valor,
                null,
                emissorCnpj == null ? null : new Emissor(emissorCnpj, "SEC " + emissorCnpj, false));
    }

    Montagem cota(String investido, String valor) {
        return item("COTAS", Classe.COTA_DE_FUNDO, valor, investido, null);
    }

    Montagem pagar(String valor) {
        return item("DEMAIS_N_CODIF", Classe.VALOR_A_PAGAR, valor, null, null);
    }

    Montagem receber(String valor) {
        return item("DEMAIS_N_CODIF", Classe.VALOR_A_RECEBER, valor, null, null);
    }

    Montagem derivativo(String valor) {
        return item("DEMAIS_N_CODIF", Classe.DERIVATIVO, valor, null, null);
    }

    Montagem naoClassificado(String valor, String emissorCnpj) {
        return item(
                "SWAP",
                Classe.NAO_CLASSIFICADO,
                valor,
                null,
                emissorCnpj == null ? null : new Emissor(emissorCnpj, "E " + emissorCnpj, false));
    }

    Montagem item(String bloco, Classe classe, String valor, String investido, Emissor emissor) {
        long n = itens.stream()
                        .filter(i -> i.caminho().startsWith("LISTA_ATIV/" + bloco + "["))
                        .count()
                + 1;
        itens.add(new Item(
                itens.size() + 1,
                "LISTA_ATIV/" + bloco + "[" + n + "]",
                classe,
                bloco,
                new BigDecimal(valor),
                null,
                investido,
                emissor,
                null,
                null));
        return this;
    }

    Carteira carteira() {
        return new Carteira(
                cnpj,
                competencia,
                LocalDate.of(competencia.getYear(), competencia.getMonthValue(), 1)
                        .plusMonths(1),
                pl,
                documento,
                itens,
                avisos);
    }
}
