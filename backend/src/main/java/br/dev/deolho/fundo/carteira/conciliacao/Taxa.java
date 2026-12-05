package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.cda.PosicaoCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda.Remuneracao;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * A remuneração de um título numa unidade comparável entre as duas fontes.
 *
 * <p>O relatório escreve "CDI+ 4,75%" ou "%CDI 106,50%"; a CDA escreve percentual do indexador e cupom
 * ("OUT 100% + 4,75" ou "OUT 106,5% + 0"). As duas viram {@link Forma#SPREAD} 4,75 ou {@link Forma#PERCENTUAL}
 * 106,5. "100% do indexador + 0" é as duas coisas ao mesmo tempo e é tratado como spread zero.
 *
 * <p>O indexador "OUT" da CDA não diz qual é o índice (aparece em CDI+, em USD+ e em percentual do CDI), então
 * a família fica {@link Familia#AMBIGUA} e é compatível com qualquer outra. Nada é deduzido além disso.
 *
 * @param informado como a fonte escreveu, para a redação da evidência
 */
public record Taxa(Forma forma, BigDecimal valor, Familia familia, String informado) {

    public enum Forma { SPREAD, PERCENTUAL }

    public enum Familia { CDI, IPCA, DOLAR, PRE, AMBIGUA }

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    public Taxa {
        if (forma == Forma.PERCENTUAL && valor.compareTo(CEM) == 0) {
            forma = Forma.SPREAD;
            valor = BigDecimal.ZERO;
        }
    }

    /** Mesma forma, mesmo número e famílias compatíveis. */
    public boolean mesma(Taxa outra) {
        return forma == outra.forma && valor.compareTo(outra.valor) == 0
                && (familia == outra.familia || familia == Familia.AMBIGUA || outra.familia == Familia.AMBIGUA);
    }

    /** Chave para agrupar linhas com a mesma taxa (sem a escala do número nem o texto informado). */
    String chave() {
        return forma + " " + valor.stripTrailingZeros().toPlainString() + " " + familia;
    }

    public static Optional<Taxa> doRelatorio(RelatorioGerencial.Linha linha) {
        if (linha.taxa() == null) return Optional.empty();
        var indexador = linha.indexador();
        var informado = indexador + " " + Formato.percentual(linha.taxa());
        return Optional.of(switch (indexador) {
            case "%CDI" -> new Taxa(Forma.PERCENTUAL, linha.taxa(), Familia.CDI, informado);
            case "CDI+" -> new Taxa(Forma.SPREAD, linha.taxa(), Familia.CDI, informado);
            case "IPCA+" -> new Taxa(Forma.SPREAD, linha.taxa(), Familia.IPCA, informado);
            case "USD+" -> new Taxa(Forma.SPREAD, linha.taxa(), Familia.DOLAR, informado);
            case "Pré" -> new Taxa(Forma.SPREAD, linha.taxa(), Familia.PRE, informado);
            default -> new Taxa(Forma.SPREAD, linha.taxa(), Familia.AMBIGUA, informado);
        });
    }

    /** Só títulos de crédito codificados trazem taxa; título com descrição livre e cota de fundo não trazem. */
    public static Optional<Taxa> daCda(PosicaoCda posicao) {
        if (!(posicao instanceof PosicaoCda.CreditoPrivado credito)) return Optional.empty();
        return switch (credito.remuneracao()) {
            case Remuneracao.PreFixada pre ->
                    Optional.of(new Taxa(Forma.SPREAD, pre.taxa(), Familia.PRE, "pré " + Formato.percentual(pre.taxa())));
            case Remuneracao.NaoInformada ignorada -> Optional.empty();
            case Remuneracao.PosFixada pos -> {
                var familia = switch (pos.indexador()) {
                    case "DI1" -> Familia.CDI;
                    case "IAP" -> Familia.IPCA;
                    default -> Familia.AMBIGUA;
                };
                var informado = pos.indexador() + " " + Formato.percentual(pos.percentualIndexador())
                        + (pos.spread() == null ? "" : " + " + Formato.percentual(pos.spread()));
                boolean semSpread = pos.spread() == null || pos.spread().signum() == 0;
                if (pos.percentualIndexador().compareTo(CEM) != 0 && semSpread)
                    yield Optional.of(new Taxa(Forma.PERCENTUAL, pos.percentualIndexador(), familia, informado));
                if (pos.spread() == null) yield Optional.empty(); // 100% do indexador sem cupom: o spread não foi informado
                if (pos.percentualIndexador().compareTo(CEM) != 0) yield Optional.empty(); // percentual + spread: sem par no relatório
                yield Optional.of(new Taxa(Forma.SPREAD, pos.spread(), familia, informado));
            }
        };
    }
}
