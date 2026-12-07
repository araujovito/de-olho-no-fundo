package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.cda.PosicaoCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda.Remuneracao;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Optional;

/**
 * O que identifica a mesma posição da CDA de um trimestre para o outro. A ordem no XML e o nome do emissor não
 * servem: a ordem muda a cada documento e o nome perdeu os acentos na CDA de set/2026 ({@code docs/fontes.md}).
 *
 * <ul>
 *   <li>Cota de fundo: o CNPJ do fundo investido.</li>
 *   <li>Título de crédito codificado: CNPJ do emissor + vencimento + indexador e percentual do indexador. O spread
 *       fica fora de propósito: a mesma posição da Copagri (OPEA, vencimento 2026-11-18) aparece com 100% + 6,5 de
 *       dez a jun e 100% + 13 em set/2026; com o spread na chave, o histórico perderia essa posição justamente no
 *       trimestre em que a taxa já diverge.</li>
 *   <li>Título com descrição livre: CNPJ do emissor + código do ativo + descrição (só letras e dígitos ASCII).</li>
 * </ul>
 *
 * <p>No crédito, a chave é inferência, não identidade: a CDA não traz o código do ativo. Por isso o histórico confere
 * também os {@link Atributos} do título (quantidade e taxa) antes de confirmar a continuidade: na Copagri, a
 * quantidade foi de 20.885 para 102.119 e o spread de 6,5 para 13 com a mesma chave ({@link Tolerancias.Continuidade}).
 *
 * <p>Não é chave única dentro de um trimestre: o mesmo fundo aparece em duas linhas de COTAS em set/2026, e dois
 * títulos do mesmo emissor e vencimento podem diferir só no spread. Para o histórico isso só torna a evidência
 * menos específica (as duas posições "concordam" com o mesmo devedor), nunca a inverte.
 *
 * @param chave     o que se compara entre trimestres
 * @param descricao como aparece na redação do livro de divergências
 */
public record IdentificadorEstavel(String chave, String descricao) {

    public static Optional<IdentificadorEstavel> de(PosicaoCda posicao) {
        return switch (posicao) {
            case PosicaoCda.CotaDeFundo c ->
                Optional.of(new IdentificadorEstavel("cota|" + c.cnpjFundo(), "cotas do fundo CNPJ " + c.cnpjFundo()));
            case PosicaoCda.CreditoPrivado c -> {
                var indexador =
                        switch (c.remuneracao()) {
                            case Remuneracao.PosFixada pos ->
                                pos.indexador() + " "
                                        + pos.percentualIndexador()
                                                .stripTrailingZeros()
                                                .toPlainString() + "%";
                            case Remuneracao.PreFixada pre -> "pré";
                            case Remuneracao.NaoInformada n -> "sem remuneração";
                        };
                yield Optional.of(new IdentificadorEstavel(
                        "credito|" + c.emissor().cnpj() + "|" + c.vencimento() + "|" + indexador,
                        "título do emissor CNPJ " + c.emissor().cnpj() + ", vencimento " + c.vencimento() + ", "
                                + indexador));
            }
            case PosicaoCda.OutroAtivo o
            when o.emissor().isPresent() -> {
                // só letras e dígitos ASCII: a CDA de set/2026 trocou cada letra acentuada por espaço
                // ("SECURITIZA  O"), então "SECURITIZAÇÃO" e "SECURITIZA  O" viram o mesmo "SECURITIZAO"
                var descricao = o.descricao() == null
                        ? ""
                        : o.descricao().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
                yield Optional.of(new IdentificadorEstavel(
                        "outro|" + o.emissor().get().cnpj() + "|" + o.tipoAtivo() + "|" + descricao,
                        "título do emissor CNPJ " + o.emissor().get().cnpj() + " (" + o.descricao() + ")"));
            }
            default -> Optional.empty();
        };
    }

    /**
     * O que a CDA declara de um título de crédito além do identificador: quantidade e taxa (spread do pós-fixado ou
     * taxa do pré-fixado). Só para crédito; cota de fundo não tem, porque o CNPJ do fundo já é identidade e a
     * quantidade de cotas muda por subscrição e resgate.
     *
     * @param quantidade quantidade ao fim do mês ({@code QTDE_POS_FIM}), se declarada
     * @param taxa       spread ou taxa, em % a.a., se declarada
     * @param nomeTaxa   "spread" ou "taxa", para a redação
     */
    public record Atributos(Optional<BigDecimal> quantidade, Optional<BigDecimal> taxa, String nomeTaxa) {

        public static Optional<Atributos> de(PosicaoCda posicao) {
            return switch (posicao) {
                case PosicaoCda.CreditoPrivado c -> {
                    var taxa =
                            switch (c.remuneracao()) {
                                case Remuneracao.PosFixada pos -> Optional.ofNullable(pos.spread());
                                case Remuneracao.PreFixada pre -> Optional.ofNullable(pre.taxa());
                                case Remuneracao.NaoInformada n -> Optional.<BigDecimal>empty();
                            };
                    var nome = c.remuneracao() instanceof Remuneracao.PreFixada ? "taxa" : "spread";
                    yield Optional.of(new Atributos(quantidade(c), taxa, nome));
                }
                case PosicaoCda.OutroAtivo o
                when o.emissor().isPresent() -> Optional.of(new Atributos(quantidade(o), Optional.empty(), "taxa"));
                default -> Optional.empty();
            };
        }

        private static Optional<BigDecimal> quantidade(PosicaoCda p) {
            return Optional.ofNullable(p.aplicacao()).map(PosicaoCda.Aplicacao::quantidade);
        }

        /**
         * O que mudou de {@code anterior} para este além da tolerância, na redação do motivo ("quantidade 20.885 →
         * 102.119 (+389,0%; limite 110%); spread 6,5 → 13 (6,5 p.p.; limite 0,005 p.p.)"). Vazio se nada passou do
         * limite, ou se o atributo falta num dos lados (não há o que comparar).
         */
        public Optional<String> mudancaDesde(Atributos anterior, Tolerancias.Continuidade limite) {
            var partes = new ArrayList<String>();
            if (quantidade.isPresent()
                    && anterior.quantidade.isPresent()
                    && anterior.quantidade.get().signum() > 0) {
                var antes = anterior.quantidade.get();
                var agora = quantidade.get();
                var variacao = agora.subtract(antes).divide(antes, 6, RoundingMode.HALF_UP);
                if (variacao.abs().compareTo(limite.quantidadeRelativa()) > 0)
                    partes.add("quantidade " + numero(antes) + " → " + numero(agora) + " ("
                            + (variacao.signum() > 0 ? "+" : "")
                            + Formato.percentual(variacao.movePointRight(2), 1) + "; limite "
                            + Formato.percentual(limite.quantidadeRelativa().movePointRight(2), 0) + ")");
            }
            if (taxa.isPresent() && anterior.taxa.isPresent()) {
                var diferenca = taxa.get().subtract(anterior.taxa.get()).abs();
                if (diferenca.compareTo(limite.taxaAbsoluta()) > 0)
                    partes.add(nomeTaxa + " " + numero(anterior.taxa.get()) + " → " + numero(taxa.get()) + " ("
                            + numero(diferenca) + " p.p.; limite " + numero(limite.taxaAbsoluta()) + " p.p.)");
            }
            return partes.isEmpty() ? Optional.empty() : Optional.of(String.join("; ", partes));
        }

        private static String numero(BigDecimal valor) {
            return Formato.numero(valor, Math.max(0, valor.stripTrailingZeros().scale()));
        }
    }
}
