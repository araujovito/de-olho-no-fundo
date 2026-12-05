package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.cda.PosicaoCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda.Remuneracao;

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
                var indexador = switch (c.remuneracao()) {
                    case Remuneracao.PosFixada pos ->
                            pos.indexador() + " " + pos.percentualIndexador().stripTrailingZeros().toPlainString() + "%";
                    case Remuneracao.PreFixada pre -> "pré";
                    case Remuneracao.NaoInformada n -> "sem remuneração";
                };
                yield Optional.of(new IdentificadorEstavel(
                        "credito|" + c.emissor().cnpj() + "|" + c.vencimento() + "|" + indexador,
                        "título do emissor CNPJ " + c.emissor().cnpj() + ", vencimento " + c.vencimento() + ", " + indexador));
            }
            case PosicaoCda.OutroAtivo o when o.emissor().isPresent() -> {
                // só letras e dígitos ASCII: a CDA de set/2026 trocou cada letra acentuada por espaço
                // ("SECURITIZA  O"), então "SECURITIZAÇÃO" e "SECURITIZA  O" viram o mesmo "SECURITIZAO"
                var descricao = o.descricao() == null ? ""
                        : o.descricao().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
                yield Optional.of(new IdentificadorEstavel(
                        "outro|" + o.emissor().get().cnpj() + "|" + o.tipoAtivo() + "|" + descricao,
                        "título do emissor CNPJ " + o.emissor().get().cnpj() + " (" + o.descricao() + ")"));
            }
            default -> Optional.empty();
        };
    }
}
