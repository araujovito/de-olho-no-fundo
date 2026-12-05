package br.dev.deolho.fundo.carteira.lookthrough;

import static org.assertj.core.api.Assertions.assertThat;

import br.dev.deolho.fundo.carteira.lookthrough.Item.Classe;
import br.dev.deolho.fundo.carteira.lookthrough.ResultadoLookThrough.Passo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;
import net.jqwik.api.*;

/**
 * Propriedades do look-through em redes de fundos geradas: cotas entre os fundos (inclusive do próprio fundo raiz,
 * o que forma ciclos), cotas de fundos sem carteira, PL coerente, levemente diferente ou incoerente com as
 * posições, itens não classificados e derivativos.
 */
class LookThroughPropriedadesTest {
    private static final int FUNDOS = 5;

    /** Uma posição gerada: tipo, valor em centavos e, para cota, o índice do fundo investido. */
    record Spec(int tipo, long centavos, int alvo) {}

    /** Um fundo gerado: as posições e como o PL se relaciona com elas. */
    record FundoGerado(List<Spec> posicoes, int modoPl) {}

    @Provide
    Arbitrary<List<FundoGerado>> redes() {
        var spec = Combinators.combine(
                        Arbitraries.integers().between(0, 5),
                        Arbitraries.longs().between(0, 50_000_000_00L),
                        Arbitraries.integers().between(0, FUNDOS + 1))
                .as(Spec::new);
        var fundo = Combinators.combine(
                        spec.list().ofMinSize(1).ofMaxSize(7),
                        Arbitraries.integers().between(0, 4))
                .as(FundoGerado::new);
        return fundo.list().ofMinSize(1).ofMaxSize(FUNDOS);
    }

    static String cnpj(int i) {
        return String.format("%012d%02d", 10 + i, i);
    }

    /** Monta as carteiras: o fundo 0 é a raiz; alvos além da rede apontam para fundos sem carteira. */
    static List<Carteira> montar(List<FundoGerado> rede) {
        var carteiras = new ArrayList<Carteira>();
        for (int f = 0; f < rede.size(); f++) {
            var itens = new ArrayList<Item>();
            var contagem = new HashMap<String, Integer>();
            for (var s : rede.get(f).posicoes()) {
                var valor = BigDecimal.valueOf(s.centavos(), 2);
                Classe classe;
                String investido = null;
                switch (s.tipo()) {
                    case 0 -> classe = Classe.CREDITO_PRIVADO;
                    case 1 -> classe = Classe.VALOR_A_PAGAR;
                    case 2 -> {
                        classe = Classe.COTA_DE_FUNDO;
                        investido = cnpj(s.alvo());
                    }
                    case 3 -> {
                        classe = Classe.NAO_CLASSIFICADO;
                        if (s.alvo() % 2 == 0) valor = valor.negate();
                    }
                    case 4 -> classe = Classe.DERIVATIVO;
                    default -> classe = Classe.VALOR_A_RECEBER;
                }
                var bloco = classe.name();
                var caminho = "LISTA_ATIV/" + bloco + "[" + contagem.merge(bloco, 1, Integer::sum) + "]";
                var emissor = classe == Classe.CREDITO_PRIVADO
                        ? new Item.Emissor(cnpj(90 + s.alvo()), "E" + s.alvo(), false)
                        : null;
                itens.add(new Item(
                        itens.size() + 1, caminho, classe, bloco, valor, null, investido, emissor, null, null));
            }
            var saldo = itens.stream().map(Item::valorPatrimonial).reduce(BigDecimal.ZERO, BigDecimal::add);
            var pl =
                    switch (rede.get(f).modoPl()) {
                        case 0, 1 -> saldo; // a maioria coerente
                        case 2 ->
                            saldo.multiply(new BigDecimal("1.01"))
                                    .setScale(2, RoundingMode.HALF_UP); // dentro da tolerância
                        case 3 -> saldo.multiply(new BigDecimal("1.5")).setScale(2, RoundingMode.HALF_UP); // incoerente
                        default -> saldo.negate();
                    };
            if (f == 0 && pl.signum() <= 0) pl = saldo.abs().add(BigDecimal.ONE); // a raiz tem PL positivo
            carteiras.add(new Carteira(cnpj(f), Montagem.SET, null, pl, "doc" + f, itens, List.of()));
        }
        return carteiras;
    }

    private static ResultadoLookThrough abrir(List<Carteira> carteiras) {
        return new LookThrough(LookThrough.Parametros.PADRAO)
                .abrir(carteiras.getFirst(), Carteiras.emMemoria(carteiras));
    }

    @Property(tries = 400)
    void diretaMaisIndiretaDetalhadaMaisNaoDetalhadaEOPl(@ForAll("redes") List<FundoGerado> rede) {
        var carteiras = montar(rede);
        var r = abrir(carteiras);

        // exatamente, não só dentro do arredondamento: a sobra de cada abertura absorve o arredondamento das parcelas
        assertThat(r.totalDireto().add(r.totalIndiretoDetalhado()).add(r.totalIndiretoNaoDetalhado()))
                .isEqualByComparingTo(carteiras.getFirst().patrimonioLiquido());
        assertThat(r.total()).isEqualByComparingTo(r.patrimonioLiquido());
        // e cada cota da raiz se reparte exatamente no seu valor
        for (var item : carteiras.getFirst().itens())
            if (item.classe() == Classe.COTA_DE_FUNDO) {
                var passo = new Passo(carteiras.getFirst().cnpj(), item.caminho(), item.cnpjFundoInvestido());
                assertThat(r.porCotaDaRaiz().get(passo).total()).isEqualByComparingTo(item.valorDeclarado());
            }
    }

    @Property(tries = 400)
    void nenhumaPosicaoEContadaDuasVezes(@ForAll("redes") List<FundoGerado> rede) {
        var carteiras = montar(rede);
        var porCnpj = carteiras.stream().collect(Collectors.toMap(Carteira::cnpj, c -> c));
        var r = abrir(carteiras);

        assertThat(r.chaves()).doesNotHaveDuplicates();
        // uma cota nunca é exposição: ou é aberta, ou é não detalhada
        assertThat(r.indiretas()).noneMatch(i -> i.item().classe() == Classe.COTA_DE_FUNDO);
        assertThat(r.diretas()).noneMatch(d -> d.item().classe() == Classe.COTA_DE_FUNDO);
        assertThat(r.fundosAbertos()).allMatch(f -> f.nivel() <= LookThrough.Parametros.PADRAO.niveisMaximos());

        // cada posição de cada carteira aberta, em cada caminho, vai para exatamente um lugar
        var destinos = new HashMap<String, Integer>();
        r.indiretas().forEach(i -> destinos.merge(i.caminho() + "|" + i.item().caminho(), 1, Integer::sum));
        r.foraDoPatrimonio()
                .forEach(f -> destinos.merge(f.caminho() + "|" + f.item().caminho(), 1, Integer::sum));
        r.naoDetalhadas().stream()
                .filter(n -> n.item() != null)
                .forEach(n -> destinos.merge(n.caminho() + "|" + n.item().caminho(), 1, Integer::sum));
        r.naoDetalhadas().stream()
                .filter(n -> n.item() == null && n.motivo() != ResultadoLookThrough.Motivo.DIFERENCA_SALDO_PL)
                .forEach(n -> destinos.merge(
                        pai(n.caminho()) + "|" + n.caminho().getLast().caminhoXml(), 1, Integer::sum));
        r.fundosAbertos()
                .forEach(f -> destinos.merge(
                        pai(f.caminho()) + "|" + f.caminho().getLast().caminhoXml(), 1, Integer::sum));
        assertThat(destinos.values()).allMatch(v -> v == 1);
        for (var f : r.fundosAbertos())
            for (var item : porCnpj.get(f.cnpj()).itens())
                assertThat(destinos).containsKey(f.caminho() + "|" + item.caminho());
        // um ciclo nunca é aberto: nenhum fundo aparece duas vezes num mesmo caminho
        for (var f : r.fundosAbertos()) {
            var noCaminho = new ArrayList<String>();
            noCaminho.add(r.cnpjRaiz());
            f.caminho().forEach(p -> noCaminho.add(p.investido()));
            assertThat(noCaminho).doesNotHaveDuplicates();
        }
    }

    @Property(tries = 300)
    void permutarAOrdemDosFundosEDasPosicoesNaoMudaOResultado(
            @ForAll("redes") List<FundoGerado> rede, @ForAll Random random) {
        var carteiras = montar(rede);
        var embaralhadas = new ArrayList<Carteira>();
        for (var c : carteiras) {
            var itens = new ArrayList<>(c.itens());
            Collections.shuffle(itens, random);
            embaralhadas.add(new Carteira(
                    c.cnpj(), c.competencia(), c.geradoEm(), c.patrimonioLiquido(), c.documento(), itens, c.avisos()));
        }
        var raiz = embaralhadas.getFirst();
        var demais = new ArrayList<>(embaralhadas);
        Collections.shuffle(demais, random);

        var original = abrir(carteiras);
        var permutado = new LookThrough(LookThrough.Parametros.PADRAO).abrir(raiz, Carteiras.emMemoria(demais));

        assertThat(canonico(permutado)).isEqualTo(canonico(original));
        assertThat(permutado.totalDireto()).isEqualByComparingTo(original.totalDireto());
        assertThat(permutado.totalIndiretoDetalhado()).isEqualByComparingTo(original.totalIndiretoDetalhado());
        assertThat(permutado.totalIndiretoNaoDetalhado()).isEqualByComparingTo(original.totalIndiretoNaoDetalhado());
        assertThat(permutado.porEmissor()).isEqualTo(original.porEmissor());
    }

    private static String pai(List<Passo> caminho) {
        return caminho.subList(0, caminho.size() - 1).toString();
    }

    /** O resultado como conjunto ordenado de (chave, valor), sem depender da ordem das listas. */
    private static List<String> canonico(ResultadoLookThrough r) {
        var linhas = new ArrayList<String>();
        r.diretas()
                .forEach(d -> linhas.add("D " + d.item().caminho() + " "
                        + d.valor().stripTrailingZeros().toPlainString()));
        r.indiretas()
                .forEach(i -> linhas.add(
                        "I " + i.chave() + " " + i.valor().stripTrailingZeros().toPlainString()));
        r.naoDetalhadas()
                .forEach(n -> linhas.add(
                        "N " + n.chave() + " " + n.valor().stripTrailingZeros().toPlainString()));
        r.fundosAbertos()
                .forEach(f -> linhas.add("F " + f.caminho() + " "
                        + f.valorAtribuido().stripTrailingZeros().toPlainString()));
        r.foraDoPatrimonio()
                .forEach(f -> linhas.add("X " + f.caminho() + f.item().caminho()));
        Collections.sort(linhas);
        return linhas;
    }
}
