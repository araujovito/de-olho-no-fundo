package br.dev.deolho.fundo.carteira.devedor;

import static org.assertj.core.api.Assertions.assertThat;

import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.*;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.*;
import net.jqwik.api.*;

/**
 * Propriedades da exposição consolidada em carteiras geradas: diretas com e sem par, pares de várias linhas (inclusive
 * com valores impressos que não são proporcionais ao da CDA), fundos investidos conciliados ou sem devedor, valores
 * negativos (passivo) e indiretas com 8 casas.
 */
class ExposicaoConsolidadaPropriedadesTest {
    static final String RAIZ = "42479593000160";
    static final String[] NOMES = {"Hohl", "HOHL", "Ubyfol", "Agrogalaxy", "Agrogalaxy Sr", "Minerva", "Coop A"};

    /** Uma posição gerada: valor, quantas linhas no par (0 = sem par) e quais devedores. */
    record Pos(long centavos, int linhas, int devedor, int pesoExtra) {}

    /** Um investido gerado: conciliado ou não, e as posições dele. */
    record Inv(boolean conciliado, List<Pos> posicoes) {}

    @Provide
    Arbitrary<List<Pos>> posicoes() {
        return Combinators.combine(
                        Arbitraries.longs().between(-5_000_000_00L, 50_000_000_00L),
                        Arbitraries.integers().between(0, 3),
                        Arbitraries.integers().between(0, NOMES.length - 1),
                        Arbitraries.integers().between(0, 9))
                .as(Pos::new)
                .list()
                .ofMaxSize(8);
    }

    @Provide
    Arbitrary<List<Inv>> investidos() {
        return Combinators.combine(Arbitraries.of(true, false), posicoes())
                .as(Inv::new)
                .list()
                .ofMaxSize(4);
    }

    record Montagem(Entrada entrada, int posicoesDiretas, int posicoesIndiretas) {}

    static Montagem montar(List<Pos> diretas, List<Inv> investidos, long diferenca, long naoDetalhado) {
        var pares = new HashMap<String, List<LinhaDevedor>>();
        var dir = new ArrayList<PosicaoDireta>();
        var pl = BigDecimal.valueOf(diferenca + naoDetalhado, 2);
        int ordem = 0;
        for (int i = 0; i < diretas.size(); i++) {
            var p = diretas.get(i);
            var no = "LISTA_ATIV/D[" + (i + 1) + "]";
            var valor = BigDecimal.valueOf(p.centavos(), 2);
            dir.add(new PosicaoDireta(no, null, null, valor));
            pl = pl.add(valor);
            if (p.linhas() > 0) pares.put(no, linhas(p, ordem));
            ordem += p.linhas();
        }
        var raiz = new Ligacoes(RAIZ, 1, 2, "raiz", pares, Map.of());
        var ind = new ArrayList<PosicaoIndireta>();
        var fontes = new HashMap<Long, Fonte>();
        for (int f = 0; f < investidos.size(); f++) {
            var inv = investidos.get(f);
            var cnpj = String.format("%012d%02d", 100 + f, f);
            long cda = 10 + f;
            var paresInv = new HashMap<String, List<LinhaDevedor>>();
            for (int i = 0; i < inv.posicoes().size(); i++) {
                var p = inv.posicoes().get(i);
                var no = "LISTA_ATIV/I[" + (i + 1) + "]";
                // 8 casas, como o fator do look-through deixa
                var valor = BigDecimal.valueOf(p.centavos() * 1_000_000L + p.pesoExtra(), 8);
                ind.add(new PosicaoIndireta(
                        cnpj,
                        "F" + f,
                        1,
                        cda,
                        no,
                        "LISTA_ATIV/COTAS[" + (f + 1) + "]",
                        BigDecimal.ONE,
                        null,
                        null,
                        valor));
                pl = pl.add(valor);
                if (p.linhas() > 0) paresInv.put(no, linhas(p, i));
            }
            fontes.put(
                    cda,
                    inv.conciliado()
                            ? new Fonte.Conciliada(new Ligacoes(cnpj, cda, 1000 + f, "p" + f, paresInv, Map.of()))
                            : new Fonte.SemDevedor(Motivo.SEM_RELATORIO_GERENCIAL, "sem", null, null));
        }
        var entrada = new Entrada(
                RAIZ,
                YearMonth.of(2026, 9),
                pl,
                1,
                dir,
                BigDecimal.valueOf(diferenca, 2),
                ind,
                BigDecimal.valueOf(naoDetalhado, 2),
                raiz,
                fontes);
        return new Montagem(entrada, dir.size(), ind.size());
    }

    static List<LinhaDevedor> linhas(Pos p, int ordemBase) {
        var linhas = new ArrayList<LinhaDevedor>();
        for (int k = 0; k < p.linhas(); k++)
            linhas.add(new LinhaDevedor(
                    ordemBase + k + 1,
                    NOMES[(p.devedor() + k) % NOMES.length],
                    BigDecimal.valueOf(p.pesoExtra() + k, 1),
                    1 + k));
        return linhas;
    }

    /** direta por devedor + indireta por devedor + indireta só até o emissor + não detalhada + sobras = PL. */
    @Property
    void asCincoPartesSomamOPlExatamente(
            @ForAll("posicoes") List<Pos> diretas,
            @ForAll("investidos") List<Inv> investidos,
            @ForAll long diferenca,
            @ForAll long naoDetalhado) {
        var m = montar(diretas, investidos, diferenca % 10_000_000L, naoDetalhado % 10_000_000_000L);
        var r = ExposicaoConsolidada.calcular(m.entrada());
        assertThat(r.total()).isEqualByComparingTo(m.entrada().patrimonioLiquido());
        var diretaLookThrough = m.entrada().diferencaSaldoPl();
        for (var d : m.entrada().diretas()) diretaLookThrough = diretaLookThrough.add(d.valor());
        assertThat(r.diretaPorDevedor().add(r.diretaSemDevedor())).isEqualByComparingTo(diretaLookThrough);
    }

    /** Cada posição do look-through se reparte exatamente no seu valor, e vai para um só lugar. */
    @Property
    void cadaPosicaoUmaVezENoSeuValor(
            @ForAll("posicoes") List<Pos> diretas, @ForAll("investidos") List<Inv> investidos) {
        var m = montar(diretas, investidos, 0, 0);
        var r = ExposicaoConsolidada.calcular(m.entrada());
        var porNo = new HashMap<String, BigDecimal>();
        var destinos = new HashMap<String, Set<String>>();
        for (var d : r.devedores())
            for (var p : d.parcelas()) {
                var chave = p.documentoCda() + "|" + p.caminhoXml();
                porNo.merge(chave, p.valor(), BigDecimal::add);
                destinos.computeIfAbsent(chave, k -> new HashSet<>()).add("devedor");
            }
        for (var s : r.semDevedor()) {
            if (s.caminhoXml() == null) continue;
            var chave = s.documentoCda() + "|" + s.caminhoXml();
            porNo.merge(chave, s.valor(), BigDecimal::add);
            destinos.computeIfAbsent(chave, k -> new HashSet<>()).add("sem");
        }
        assertThat(porNo).hasSize(m.posicoesDiretas() + m.posicoesIndiretas());
        assertThat(destinos.values()).allMatch(d -> d.size() == 1);
        for (var d : m.entrada().diretas())
            assertThat(porNo.get("1|" + d.caminhoXml())).isEqualByComparingTo(d.valor());
        for (var i : m.entrada().indiretas())
            assertThat(porNo.get(i.documentoCda() + "|" + i.caminhoXml())).isEqualByComparingTo(i.valor());
    }

    /** Devedores só se juntam por chave igual; e só fundos conciliados têm indireta por devedor. */
    @Property
    void soIgualdadeNormalizadaJuntaEFundoSemRelatorioNaoChegaAoDevedor(
            @ForAll("posicoes") List<Pos> diretas, @ForAll("investidos") List<Inv> investidos) {
        var m = montar(diretas, investidos, 0, 0);
        var r = ExposicaoConsolidada.calcular(m.entrada());
        assertThat(r.devedores()).extracting(Devedor::chave).doesNotHaveDuplicates();
        for (var d : r.devedores())
            for (var p : d.parcelas()) {
                assertThat(ExposicaoPorDevedor.chave(p.devedorImpresso())).isEqualTo(d.chave());
                if (p.tipo() == Tipo.INDIRETA)
                    assertThat(m.entrada().investidos().get(p.documentoCda())).isInstanceOf(Fonte.Conciliada.class);
            }
        for (var a : r.ambiguos()) assertThat(a.cnpjFonteA()).isNotEqualTo(a.cnpjFonteB());
    }

    /** Permutar as posições não muda o que cada devedor recebe. */
    @Property
    void permutarNaoMuda(@ForAll("posicoes") List<Pos> diretas, @ForAll("investidos") List<Inv> investidos) {
        var m = montar(diretas, investidos, 0, 0);
        var e = m.entrada();
        var embaralhadas = new ArrayList<>(e.diretas());
        Collections.reverse(embaralhadas);
        var ind = new ArrayList<>(e.indiretas());
        Collections.reverse(ind);
        var outra = new Entrada(
                e.cnpjRaiz(),
                e.competencia(),
                e.patrimonioLiquido(),
                e.documentoRaiz(),
                embaralhadas,
                e.diferencaSaldoPl(),
                ind,
                e.totalNaoDetalhado(),
                e.raiz(),
                e.investidos());
        var a = ExposicaoConsolidada.calcular(e);
        var b = ExposicaoConsolidada.calcular(outra);
        var totaisA = new TreeMap<String, BigDecimal>();
        a.devedores().forEach(d -> totaisA.put(d.chave(), d.total()));
        var totaisB = new TreeMap<String, BigDecimal>();
        b.devedores().forEach(d -> totaisB.put(d.chave(), d.total()));
        assertThat(totaisB.keySet()).isEqualTo(totaisA.keySet());
        totaisA.forEach((k, v) -> assertThat(totaisB.get(k)).isEqualByComparingTo(v));
    }
}
