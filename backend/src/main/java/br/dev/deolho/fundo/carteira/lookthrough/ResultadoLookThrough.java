package br.dev.deolho.fundo.carteira.lookthrough;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * O patrimônio do fundo raiz repartido em três partes que somam o PL declarado:
 * <ul>
 *   <li><b>direta</b>: as posições do próprio fundo que não são cotas de fundos, mais a diferença entre o PL e o
 *       que a CDA declara ({@link #diferencaSaldoPlRaiz});</li>
 *   <li><b>indireta detalhada</b>: cada posição de um fundo investido, na proporção que cabe à raiz;</li>
 *   <li><b>indireta não detalhada</b>: as posições restritas (sem identificação), o valor das cotas que não puderam ser abertas, ou a parte que a
 *       carteira do investido não explica, sempre com o motivo.</li>
 * </ul>
 * Uma cota aberta não aparece como exposição: aparece o que há dentro dela. Assim nada é contado duas vezes.
 */
public record ResultadoLookThrough(
        String cnpjRaiz,
        YearMonth competencia,
        LocalDate geradoEm,
        BigDecimal patrimonioLiquido,
        String documento,
        LookThrough.Parametros parametros,
        List<Direta> diretas,
        BigDecimal diferencaSaldoPlRaiz,
        List<Indireta> indiretas,
        List<NaoDetalhada> naoDetalhadas,
        List<FundoAberto> fundosAbertos,
        List<ForaDoPatrimonio> foraDoPatrimonio) {

    public ResultadoLookThrough {
        diretas = List.copyOf(diretas);
        indiretas = List.copyOf(indiretas);
        naoDetalhadas = List.copyOf(naoDetalhadas);
        fundosAbertos = List.copyOf(fundosAbertos);
        foraDoPatrimonio = List.copyOf(foraDoPatrimonio);
    }

    /**
     * Por que uma parcela ficou não detalhada. Os de {@code disponibilidade} vêm de {@link Carteiras}; os demais,
     * do cálculo.
     */
    public enum Motivo {
        CARTEIRA_NAO_DIVULGADA(true, "o fundo investido não tem CDA ativa na competência"),
        NAO_COLETADO(true, "a CDA do fundo investido não foi coletada"),
        CDA_ILEGIVEL(true, "a CDA do fundo investido existe, mas não pôde ser lida"),
        POSICOES_RESTRITAS(false, "posições com restrição na CDA, agregadas sem identificação"),
        PL_INCOERENTE(false, "o PL declarado pelo investido não sustenta a divisão proporcional"),
        CICLO(false, "o fundo investido já está no caminho (detém, direta ou indiretamente, quem o detém)"),
        LIMITE_DE_NIVEIS(false, "abaixo do último nível aberto"),
        ITEM_NAO_CLASSIFICADO(false, "posição de bloco ou código de aplicação que o leitor não classifica"),
        DIFERENCA_SALDO_PL(false, "parte do PL do investido que as posições declaradas não explicam");

        public final boolean disponibilidade;
        public final String descricao;

        Motivo(boolean disponibilidade, String descricao) {
            this.disponibilidade = disponibilidade;
            this.descricao = descricao;
        }
    }

    /**
     * Um passo do caminho da raiz até uma posição: a cota {@code caminhoXml} na carteira de {@code detentor}, que é
     * do fundo {@code investido}.
     */
    public record Passo(String detentor, String caminhoXml, String investido) {
        @Override
        public String toString() {
            return detentor + ":" + caminhoXml + "→" + investido;
        }
    }

    public record Direta(Item item, BigDecimal valor) {}

    /**
     * @param caminho do fundo raiz até o fundo que tem a posição; o último passo leva a {@code fundo}
     * @param fundo   o fundo que declara a posição
     * @param fator   fração do PL de {@code fundo} que cabe à raiz
     * @param valor   valor patrimonial da posição × fator
     */
    public record Indireta(
            List<Passo> caminho,
            String fundo,
            YearMonth competenciaFundo,
            Item item,
            BigDecimal fator,
            BigDecimal valor) {
        public Indireta {
            caminho = List.copyOf(caminho);
        }

        /** Identifica a posição de forma única no resultado: o caminho e o nó do XML. */
        public String chave() {
            return caminho + "|" + item.caminho();
        }
    }

    /**
     * @param caminho até a cota (ou o fundo) que não foi detalhada
     * @param item    a posição de origem, quando a parcela é uma posição não classificada; nulo nos demais casos
     */
    public record NaoDetalhada(List<Passo> caminho, Motivo motivo, String detalhe, Item item, BigDecimal valor) {
        public NaoDetalhada {
            caminho = List.copyOf(caminho);
        }

        public String chave() {
            return caminho + "|" + motivo + "|" + (item == null ? "" : item.caminho());
        }
    }

    /**
     * Um fundo investido cuja carteira foi aberta.
     *
     * @param competenciaInvestido competência da CDA usada; difere de {@link #competenciaRaiz} só quando a
     *                             defasagem permitida é maior que zero, e então {@link #defasagemMeses} mostra quanto
     * @param valorAtribuido       quanto do patrimônio da raiz está neste fundo por este caminho
     * @param participacao         valorAtribuido ÷ PL do investido
     */
    public record FundoAberto(
            List<Passo> caminho,
            String cnpj,
            int nivel,
            YearMonth competenciaRaiz,
            YearMonth competenciaInvestido,
            LocalDate geradoEm,
            String documento,
            BigDecimal valorAtribuido,
            BigDecimal plInvestido,
            BigDecimal saldoInvestido,
            BigDecimal participacao,
            List<String> avisos) {
        public FundoAberto {
            caminho = List.copyOf(caminho);
            avisos = List.copyOf(avisos);
        }

        public int defasagemMeses() {
            return (int) competenciaInvestido.until(competenciaRaiz, java.time.temporal.ChronoUnit.MONTHS);
        }
    }

    /** Derivativo (futuro): valor declarado, na proporção da raiz, listado para não sumir, fora das somas. */
    public record ForaDoPatrimonio(List<Passo> caminho, String fundo, Item item, BigDecimal valorProporcional) {
        public ForaDoPatrimonio {
            caminho = List.copyOf(caminho);
        }
    }

    // ------------------------------------------------------------------ totais

    /** Posições diretas mais a diferença entre o PL e o que a CDA da raiz declara. */
    public BigDecimal totalDireto() {
        return soma(diretas.stream().map(Direta::valor)).add(diferencaSaldoPlRaiz);
    }

    public BigDecimal totalIndiretoDetalhado() {
        return soma(indiretas.stream().map(Indireta::valor));
    }

    public BigDecimal totalIndiretoNaoDetalhado() {
        return soma(naoDetalhadas.stream().map(NaoDetalhada::valor));
    }

    /** Direta + indireta detalhada + indireta não detalhada; igual ao PL por construção. */
    public BigDecimal total() {
        return totalDireto().add(totalIndiretoDetalhado()).add(totalIndiretoNaoDetalhado());
    }

    public Map<Motivo, BigDecimal> naoDetalhadoPorMotivo() {
        var mapa = new EnumMap<Motivo, BigDecimal>(Motivo.class);
        naoDetalhadas.forEach(n -> mapa.merge(n.motivo(), n.valor(), BigDecimal::add));
        return mapa;
    }

    /**
     * Por cota detida diretamente pela raiz (o primeiro passo): quanto foi detalhado e quanto não, por motivo.
     * A chave é o nó da cota na CDA da raiz, porque o mesmo fundo pode aparecer em duas linhas de COTAS.
     */
    public Map<Passo, Abertura> porCotaDaRaiz() {
        var mapa = new LinkedHashMap<Passo, Abertura>();
        for (var i : indiretas)
            mapa.computeIfAbsent(i.caminho().getFirst(), Abertura::nova)
                    .detalhado
                    .add(i.valor());
        for (var n : naoDetalhadas)
            if (!n.caminho().isEmpty())
                mapa.computeIfAbsent(n.caminho().getFirst(), Abertura::nova)
                        .naoDetalhado
                        .merge(n.motivo(), n.valor(), BigDecimal::add);
        return mapa;
    }

    /** Acumulador por cota da raiz. */
    public static final class Abertura {
        private final Passo passo;
        private final List<BigDecimal> detalhado = new ArrayList<>();
        private final Map<Motivo, BigDecimal> naoDetalhado = new EnumMap<>(Motivo.class);

        private Abertura(Passo passo) {
            this.passo = passo;
        }

        static Abertura nova(Passo passo) {
            return new Abertura(passo);
        }

        public Passo passo() {
            return passo;
        }

        public BigDecimal detalhado() {
            return soma(detalhado.stream());
        }

        public Map<Motivo, BigDecimal> naoDetalhado() {
            return Collections.unmodifiableMap(naoDetalhado);
        }

        public BigDecimal total() {
            return detalhado().add(soma(naoDetalhado.values().stream()));
        }
    }

    /** Exposição a um emissor declarado (CNPJ): a direta e a indireta detalhada, separadas. */
    public record PorEmissor(String cnpj, String nome, BigDecimal direta, BigDecimal indireta) {
        public BigDecimal total() {
            return direta.add(indireta);
        }
    }

    /**
     * Exposição por emissor declarado, do maior total para o menor (empate pelo CNPJ). Emissor de CRA é a
     * securitizadora, não o devedor: isto não é exposição por devedor. Entram só posições do ativo com emissor PJ:
     * um valor a pagar a um banco não é exposição ao banco.
     */
    public List<PorEmissor> porEmissor() {
        var direta = new HashMap<String, BigDecimal>();
        var indireta = new HashMap<String, BigDecimal>();
        var nomes = new HashMap<String, String>();
        for (var d : diretas) acumular(direta, nomes, d.item(), d.valor());
        for (var i : indiretas) acumular(indireta, nomes, i.item(), i.valor());
        var cnpjs = new TreeSet<String>(direta.keySet());
        cnpjs.addAll(indireta.keySet());
        return cnpjs.stream()
                .map(c -> new PorEmissor(
                        c,
                        nomes.get(c),
                        direta.getOrDefault(c, BigDecimal.ZERO),
                        indireta.getOrDefault(c, BigDecimal.ZERO)))
                .sorted(Comparator.comparing(PorEmissor::total).reversed().thenComparing(PorEmissor::cnpj))
                .toList();
    }

    private static void acumular(Map<String, BigDecimal> mapa, Map<String, String> nomes, Item item, BigDecimal valor) {
        if (item.classe().natureza != Item.Natureza.ATIVO
                || item.emissor() == null
                || item.emissor().cnpj() == null) return;
        mapa.merge(item.emissor().cnpj(), valor, BigDecimal::add);
        // o primeiro nome visto em ordem de CNPJ do declarante não é estável; fica o menor, para não depender da ordem
        if (item.emissor().nome() != null)
            nomes.merge(item.emissor().cnpj(), item.emissor().nome(), (a, b) -> a.compareTo(b) <= 0 ? a : b);
    }

    /** Todas as chaves de posições contadas (diretas, indiretas e não detalhadas), para conferir unicidade. */
    public List<String> chaves() {
        return Stream.of(
                        diretas.stream().map(d -> "direta|" + d.item().caminho()),
                        indiretas.stream().map(Indireta::chave),
                        naoDetalhadas.stream().map(NaoDetalhada::chave))
                .flatMap(s -> s)
                .collect(Collectors.toList());
    }

    private static BigDecimal soma(Stream<BigDecimal> valores) {
        return valores.reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
