package br.dev.deolho.fundo.carteira.lookthrough;

import br.dev.deolho.fundo.carteira.lookthrough.ResultadoLookThrough.*;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.*;

/**
 * Abre as cotas de fundos da carteira raiz, nível a nível, e reparte o PL em exposição direta, indireta
 * detalhada e indireta não detalhada.
 *
 * <p><b>Critério de proporção: valor da posição ÷ PL do investido.</b> A cota que a raiz detém vale, na CDA da
 * raiz, um valor V; o investido declara PL P e posições p₁…pₙ. A raiz fica com V × pᵢ ÷ P de cada posição. O
 * outro critério possível, cotas detidas ÷ cotas emitidas, precisa do total de cotas do investido, que a CDA não
 * traz; e, multiplicado pelo PL do investido, daria um valor diferente de V sempre que a raiz avalia a cota de
 * outro jeito (e avalia: ver a diferença de até 4% em {@code docs/conciliacao.md}). Com V ÷ P o que se reparte é
 * exatamente o valor que está no PL da raiz, e a soma fecha.
 *
 * <p><b>Quando o PL do investido não sustenta a divisão</b> (PL ≤ 0; V maior que P; ou posições declaradas que
 * diferem do PL além de {@link Parametros#toleranciaSaldoPl()}), a cota inteira fica "não detalhada", com os
 * números no detalhe. Dividir por um PL que a própria carteira desmente seria inventar a participação.
 *
 * <p><b>Níveis e ciclos.</b> Uma cota dentro do investido é aberta do mesmo jeito, com o valor atribuído no
 * lugar de V no rateio. A validação compara a posição integral declarada pelo detentor com o PL investido, até {@link Parametros#niveisMaximos()}. Um fundo que já está no caminho (o próprio fundo raiz,
 * ou quem detém quem o detém) não é aberto de novo: a parcela fica não detalhada como {@code CICLO}. Abrir um
 * ciclo repetiria a carteira de um fundo que já está sendo repartida. O mesmo fundo por caminhos diferentes (A
 * tem B e C, e os dois têm D) não é ciclo: são valores diferentes, cada um contado uma vez.
 *
 * <p><b>Sem dupla contagem, por construção:</b> cada posição de cada carteira vai para exatamente um lugar
 * (direta, indireta, não detalhada, fora do patrimônio, ou é uma cota aberta, que some em favor do conteúdo), e a
 * sobra de cada abertura (V menos o que foi detalhado) vira uma única linha não detalhada. Por isso a soma das
 * três partes é o PL exatamente, não só dentro do arredondamento.
 */
public final class LookThrough {
    /** Casas decimais de cada valor atribuído (R$ 0,00000001). */
    static final int ESCALA = 8;

    private static final MathContext CONTEXTO = MathContext.DECIMAL128;

    /**
     * @param niveisMaximos       quantos níveis de cotas abrir (1 = só os fundos que a raiz detém)
     * @param defasagemMaximaMeses aceita a CDA do investido até esse número de meses antes da competência da raiz;
     *                            0 exige a mesma competência
     * @param toleranciaSaldoPl   diferença máxima, relativa ao PL, entre o PL do investido e a soma das posições
     *                            que ele declara
     */
    public record Parametros(int niveisMaximos, int defasagemMaximaMeses, BigDecimal toleranciaSaldoPl) {
        /** Ver {@code docs/lookthrough.md}: a tolerância de 2% cai no vão entre 1,05% e 13% dos dados reais. */
        public static final Parametros PADRAO = new Parametros(3, 0, new BigDecimal("0.02"));

        public Parametros {
            if (niveisMaximos < 1) throw new IllegalArgumentException("ao menos um nível: " + niveisMaximos);
            if (defasagemMaximaMeses < 0) throw new IllegalArgumentException("defasagem negativa");
            if (toleranciaSaldoPl.signum() < 0) throw new IllegalArgumentException("tolerância negativa");
        }
    }

    private final Parametros parametros;

    public LookThrough(Parametros parametros) {
        this.parametros = parametros;
    }

    public ResultadoLookThrough abrir(Carteira raiz, Carteiras carteiras) {
        var acumulador = new Acumulador(raiz, carteiras);
        var diretas = new ArrayList<Direta>();
        var restrito = BigDecimal.ZERO;
        for (var item : raiz.itens()) {
            if (item.restrito()) {
                restrito = restrito.add(item.valorPatrimonial());
                continue;
            }
            switch (item.classe()) {
                case COTA_DE_FUNDO ->
                    acumulador.abrirCota(List.of(), raiz, item, item.valorDeclarado(), 1, Set.of(raiz.cnpj()));
                case DERIVATIVO ->
                    acumulador.fora.add(new ForaDoPatrimonio(List.of(), raiz.cnpj(), item, item.valorDeclarado()));
                // na raiz, a posição não classificada é do próprio fundo: direta, com o valor do documento
                default -> diretas.add(new Direta(item, item.valorPatrimonial()));
            }
        }
        acumulador.somarRestrito(List.of(), restrito);
        var diferenca = raiz.patrimonioLiquido().subtract(raiz.saldo());
        return new ResultadoLookThrough(
                raiz.cnpj(),
                raiz.competencia(),
                raiz.geradoEm(),
                raiz.patrimonioLiquido(),
                raiz.documento(),
                parametros,
                diretas,
                diferenca,
                acumulador.indiretas,
                acumulador.naoDetalhadas,
                acumulador.abertos,
                acumulador.fora);
    }

    /**
     * Por que o PL do investido não sustenta a divisão proporcional de {@code valor}, se for o caso: valor não
     * positivo, PL não positivo, valor maior que o PL, ou posições declaradas que diferem do PL além da tolerância.
     */
    public static Optional<String> incoerencia(Carteira c, BigDecimal valor, BigDecimal tolerancia) {
        var pl = c.patrimonioLiquido();
        if (valor.signum() <= 0) return Optional.of("valor atribuído não positivo: " + valor);
        if (pl.signum() <= 0) return Optional.of("PL declarado " + pl);
        if (valor.compareTo(pl) > 0) return Optional.of("valor atribuído " + valor + " maior que o PL declarado " + pl);
        var diferenca = c.saldo().subtract(pl).abs();
        if (diferenca.compareTo(pl.multiply(tolerancia)) > 0)
            return Optional.of("PL declarado " + pl + "; posições declaradas somam " + c.saldo() + " ("
                    + diferenca.multiply(BigDecimal.valueOf(100)).divide(pl, 1, RoundingMode.HALF_UP) + "% do PL)");
        return Optional.empty();
    }

    /** O estado de uma abertura: as listas do resultado, preenchidas em profundidade. */
    private final class Acumulador {
        private final Carteira raiz;
        private final Carteiras carteiras;
        final List<Indireta> indiretas = new ArrayList<>();
        final List<NaoDetalhada> naoDetalhadas = new ArrayList<>();
        final List<FundoAberto> abertos = new ArrayList<>();
        final List<ForaDoPatrimonio> fora = new ArrayList<>();

        Acumulador(Carteira raiz, Carteiras carteiras) {
            this.raiz = raiz;
            this.carteiras = carteiras;
        }

        /**
         * Abre a cota {@code cota} da carteira {@code detentor}, à qual a raiz atribui {@code valor}. Tudo o que
         * esta chamada acrescenta às listas soma exatamente {@code valor}.
         */
        void abrirCota(
                List<Passo> caminhoAteDetentor,
                Carteira detentor,
                Item cota,
                BigDecimal valor,
                int nivel,
                Set<String> noCaminho) {
            var investido = cota.cnpjFundoInvestido();
            var caminho = new ArrayList<>(caminhoAteDetentor);
            caminho.add(new Passo(detentor.cnpj(), cota.caminho(), investido));
            if (noCaminho.contains(investido)) {
                naoDetalhada(caminho, Motivo.CICLO, investido + " já está no caminho " + caminhoAteDetentor, valor);
                return;
            }
            if (nivel > parametros.niveisMaximos()) {
                naoDetalhada(
                        caminho,
                        Motivo.LIMITE_DE_NIVEIS,
                        "nível " + nivel + " de " + parametros.niveisMaximos(),
                        valor);
                return;
            }
            var carteira = selecionar(investido);
            if (carteira.isEmpty()) {
                var falta = carteiras.motivoDaFalta(investido, raiz.competencia());
                naoDetalhada(caminho, falta.motivo(), falta.detalhe(), valor);
                return;
            }
            var c = carteira.get();
            var incoerencia = incoerencia(c, cota.valorDeclarado(), parametros.toleranciaSaldoPl());
            // Uma parcela positiva pode arredondar para zero; não a detalhar nem contar um fundo aberto.
            if (incoerencia.isEmpty() && valor.signum() <= 0)
                incoerencia = Optional.of("parcela atribuída não positiva: " + valor);
            if (incoerencia.isPresent()) {
                naoDetalhada(caminho, Motivo.PL_INCOERENTE, incoerencia.get(), valor);
                return;
            }
            var fator = valor.divide(c.patrimonioLiquido(), CONTEXTO);
            abertos.add(new FundoAberto(
                    caminho,
                    investido,
                    nivel,
                    raiz.competencia(),
                    c.competencia(),
                    c.geradoEm(),
                    c.documento(),
                    valor,
                    c.patrimonioLiquido(),
                    c.saldo(),
                    fator,
                    c.avisos()));
            var detalhado = BigDecimal.ZERO;
            var restrito = BigDecimal.ZERO;
            var dentro = new HashSet<>(noCaminho);
            dentro.add(investido);
            for (var item : c.itens()) {
                var parte = item.valorPatrimonial().multiply(fator, CONTEXTO).setScale(ESCALA, RoundingMode.HALF_EVEN);
                detalhado = detalhado.add(parte);
                if (item.restrito()) {
                    restrito = restrito.add(parte);
                    continue;
                }
                switch (item.classe()) {
                    case COTA_DE_FUNDO -> abrirCota(caminho, c, item, parte, nivel + 1, Set.copyOf(dentro));
                    case DERIVATIVO ->
                        fora.add(new ForaDoPatrimonio(
                                caminho,
                                investido,
                                item,
                                item.valorDeclarado()
                                        .multiply(fator, CONTEXTO)
                                        .setScale(ESCALA, RoundingMode.HALF_EVEN)));
                    case NAO_CLASSIFICADO ->
                        naoDetalhadas.add(new NaoDetalhada(
                                caminho,
                                Motivo.ITEM_NAO_CLASSIFICADO,
                                item.codigo()
                                        + (item.emissor() != null
                                                        && investido.equals(
                                                                item.emissor().cnpj())
                                                ? "; o emissor declarado é o próprio fundo"
                                                : ""),
                                item,
                                parte));
                    default -> indiretas.add(new Indireta(caminho, investido, c.competencia(), item, fator, parte));
                }
            }
            somarRestrito(caminho, restrito);
            var resto = valor.subtract(detalhado);
            if (resto.signum() != 0)
                naoDetalhada(
                        caminho,
                        Motivo.DIFERENCA_SALDO_PL,
                        "PL " + c.patrimonioLiquido() + "; posições " + c.saldo()
                                + "; inclui o arredondamento de cada parcela",
                        resto);
        }

        /** A CDA do investido na competência da raiz ou, se a defasagem permitir, a mais recente antes dela. */
        private Optional<Carteira> selecionar(String cnpj) {
            var limite = raiz.competencia().minusMonths(parametros.defasagemMaximaMeses());
            return carteiras.doFundo(cnpj).stream()
                    .filter(c -> !c.competencia().isAfter(raiz.competencia())
                            && !c.competencia().isBefore(limite))
                    .max(Comparator.comparing(Carteira::competencia)
                            .thenComparing(Carteira::documento, Comparator.nullsFirst(Comparator.naturalOrder())));
        }

        private void somarRestrito(List<Passo> caminho, BigDecimal valor) {
            if (valor.signum() != 0)
                naoDetalhada(caminho, Motivo.POSICOES_RESTRITAS, "Total líquido sem identificar posições", valor);
        }

        private void naoDetalhada(List<Passo> caminho, Motivo motivo, String detalhe, BigDecimal valor) {
            naoDetalhadas.add(new NaoDetalhada(caminho, motivo, detalhe, null, valor));
        }
    }
}
