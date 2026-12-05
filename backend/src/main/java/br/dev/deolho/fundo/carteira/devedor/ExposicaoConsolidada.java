package br.dev.deolho.fundo.carteira.devedor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Stream;

/**
 * Exposição por devedor do fundo raiz somando a direta e a indireta (<i>look-through</i>), com o que não chega a um
 * devedor separado e com o motivo. Não conhece banco, disco nem HTTP: recebe as posições do look-through já
 * calculado e, de cada fundo, o que a conciliação CDA × Relatório Gerencial disse sobre cada nó da CDA.
 *
 * <p>Cada posição do look-through vai para exatamente um lugar:
 * <ul>
 *   <li><b>direta por devedor</b>: posição da CDA do raiz que a conciliação do raiz ligou a uma linha do relatório
 *       dele;</li>
 *   <li><b>direta sem devedor</b>: o resto da direta (caixa, título público, posição sem par, passivo) e a diferença
 *       entre o PL e as posições da CDA do raiz;</li>
 *   <li><b>indireta por devedor</b>: posição de um fundo aberto, na proporção do raiz, que a conciliação do próprio
 *       fundo investido ligou a uma linha do relatório dele;</li>
 *   <li><b>indireta só até o emissor</b>: o resto da indireta detalhada, com o motivo (sem relatório, layout não
 *       suportado, relatório recusado, posição sem par);</li>
 *   <li><b>não detalhada</b>: a do look-through, sem mudança.</li>
 * </ul>
 * Por isso a soma das cinco partes é o PL exatamente. Uma posição ligada a várias linhas (séries de um CRA que o
 * relatório lista em separado) é repartida na proporção do valor impresso de cada linha; a última leva o
 * arredondamento.
 *
 * <p>Devedores de gestoras diferentes só são o mesmo devedor quando o nome normalizado ({@link
 * ExposicaoPorDevedor#chave}) é igual. Nomes cuja chave contém a de outro devedor de outra gestora ("Agrogalaxy" e
 * "Agrogalaxy Sr") não são somados: ficam listados em {@link Resultado#ambiguos()}.
 */
public final class ExposicaoConsolidada {
    static final int ESCALA = 8;

    /**
     * Chaves mais curtas que isso ("bb", "jbs") estão contidas em muitos nomes sem relação; não entram na lista de
     * ambíguos, que é para leitura humana. Não muda nenhuma soma: ambíguo nunca é somado.
     */
    static final int MINIMO_PARA_AMBIGUIDADE = 4;

    private ExposicaoConsolidada() {}

    // ------------------------------------------------------------------ entradas

    /** Uma linha do relatório de uma gestora ligada pela conciliação a um nó da CDA. */
    public record LinhaDevedor(int ordem, String devedor, BigDecimal valorMilhoes, int pagina) {
        public LinhaDevedor {
            Objects.requireNonNull(devedor);
            Objects.requireNonNull(valorMilhoes);
            if (ExposicaoPorDevedor.chave(devedor).isEmpty())
                throw new IllegalArgumentException("linha " + ordem + " sem devedor reconhecível: " + devedor);
        }
    }

    /**
     * O que a conciliação CDA × Relatório Gerencial de um fundo disse sobre cada nó da CDA.
     *
     * @param pares  nó da CDA → linhas do relatório que formam o par
     * @param sobras nó da CDA → por que ficou sem par (motivo e detalhe da conciliação)
     */
    public record Ligacoes(
            String cnpjFundo,
            long documentoCda,
            long documentoRelatorio,
            String perfil,
            Map<String, List<LinhaDevedor>> pares,
            Map<String, String> sobras) {
        public Ligacoes {
            Objects.requireNonNull(cnpjFundo);
            var copia = new LinkedHashMap<String, List<LinhaDevedor>>();
            pares.forEach((no, linhas) -> {
                if (linhas.isEmpty()) throw new IllegalArgumentException("par sem linha no nó " + no);
                copia.put(no, List.copyOf(linhas));
            });
            pares = Collections.unmodifiableMap(copia);
            sobras = Map.copyOf(sobras);
        }
    }

    /** Por que uma posição não chega a um devedor. */
    public enum Motivo {
        SEM_PAR_NO_RELATORIO("a conciliação não ligou a posição da CDA a uma linha do Relatório Gerencial"),
        DIFERENCA_SALDO_PL("PL declarado menos a soma das posições da CDA do próprio fundo"),
        SEM_RELATORIO_GERENCIAL("o fundo investido não tem Relatório Gerencial ativo da competência no Fundos.NET"),
        LISTAGEM_NAO_GUARDADA("a listagem do fundo investido não foi guardada; não se sabe se há relatório"),
        RELATORIO_NAO_COLETADO("o Relatório Gerencial existe no Fundos.NET, mas não foi coletado"),
        LAYOUT_NAO_SUPORTADO("não há perfil de leitura para o Relatório Gerencial da gestora do fundo investido"),
        RELATORIO_RECUSADO("o Relatório Gerencial do fundo investido não passou na autoverificação da leitura"),
        SEM_TABELA_POR_DEVEDOR("o Relatório Gerencial do fundo investido não tem tabela por devedor"),
        CDA_RECUSADA_NA_CONCILIACAO("a CDA do fundo investido não passa na leitura estrita que a conciliação usa"),
        RATEIO_SEM_BASE("as linhas do par somam zero ou menos no relatório; não há como repartir");

        public final String descricao;

        Motivo(String descricao) {
            this.descricao = descricao;
        }
    }

    /** O que se sabe dos devedores de um fundo investido aberto. */
    public sealed interface Fonte permits Fonte.Conciliada, Fonte.SemDevedor {
        /** A conciliação do fundo investido com o relatório dele. */
        record Conciliada(Ligacoes ligacoes) implements Fonte {}

        /**
         * O fundo não chega ao devedor; a indireta dele fica só até o emissor.
         *
         * @param documentoRelatorio o relatório que foi tentado, quando havia um
         */
        record SemDevedor(Motivo motivo, String detalhe, Long documentoRelatorio, String perfil) implements Fonte {
            public SemDevedor {
                Objects.requireNonNull(motivo);
                Objects.requireNonNull(detalhe);
            }
        }
    }

    /** Uma posição direta do look-through (nó da CDA do raiz). */
    public record PosicaoDireta(String caminhoXml, String emissorCnpj, String emissorNome, BigDecimal valor) {}

    /**
     * Uma posição indireta detalhada do look-through.
     *
     * @param documentoCda a CDA do fundo que declara a posição
     * @param cotaNaRaiz   o nó da cota na CDA do raiz por onde se chega a ela (o primeiro passo do caminho)
     * @param fator        fração do PL do fundo declarante que cabe ao raiz
     */
    public record PosicaoIndireta(
            String cnpjFundo,
            String nomeFundo,
            int nivel,
            long documentoCda,
            String caminhoXml,
            String cotaNaRaiz,
            BigDecimal fator,
            String emissorCnpj,
            String emissorNome,
            BigDecimal valor) {}

    /**
     * Tudo o que o cálculo usa de uma competência.
     *
     * @param totalNaoDetalhado a indireta não detalhada do look-through, que passa sem mudança
     * @param investidos        documento da CDA de cada fundo aberto → o que se sabe dos devedores dele
     */
    public record Entrada(
            String cnpjRaiz,
            YearMonth competencia,
            BigDecimal patrimonioLiquido,
            long documentoRaiz,
            List<PosicaoDireta> diretas,
            BigDecimal diferencaSaldoPl,
            List<PosicaoIndireta> indiretas,
            BigDecimal totalNaoDetalhado,
            Ligacoes raiz,
            Map<Long, Fonte> investidos) {
        public Entrada {
            diretas = List.copyOf(diretas);
            indiretas = List.copyOf(indiretas);
            investidos = Map.copyOf(investidos);
        }
    }

    // ------------------------------------------------------------------ saídas

    public enum Tipo {
        DIRETA,
        INDIRETA
    }

    /**
     * Uma parcela de exposição a um devedor: a posição (ou a parte dela que coube a uma linha do relatório).
     *
     * @param nivel          0 na direta; na indireta, o nível do fundo declarante
     * @param cotaNaRaiz     nulo na direta
     * @param fator          nulo na direta
     * @param linhaRelatorio ordem da linha no relatório
     */
    public record Parcela(
            Tipo tipo,
            String devedorImpresso,
            String cnpjFundo,
            String nomeFundo,
            int nivel,
            long documentoCda,
            String caminhoXml,
            String cotaNaRaiz,
            BigDecimal fator,
            long documentoRelatorio,
            String perfil,
            int linhaRelatorio,
            int pagina,
            BigDecimal valor) {}

    /** Um devedor e as parcelas dele, direta e indireta. */
    public record Devedor(String chave, String nome, List<String> grafias, List<Parcela> parcelas) {
        public Devedor {
            grafias = List.copyOf(grafias);
            parcelas = List.copyOf(parcelas);
        }

        public BigDecimal direta() {
            return soma(parcelas.stream().filter(p -> p.tipo() == Tipo.DIRETA).map(Parcela::valor));
        }

        public BigDecimal indireta() {
            return soma(parcelas.stream().filter(p -> p.tipo() == Tipo.INDIRETA).map(Parcela::valor));
        }

        public BigDecimal total() {
            return direta().add(indireta());
        }
    }

    /** De onde é a parte que não chega a devedor. */
    public enum Categoria {
        DIRETA_SEM_DEVEDOR,
        INDIRETA_ATE_EMISSOR
    }

    /**
     * Uma posição (ou a diferença entre PL e posições) que não chega a devedor.
     *
     * @param caminhoXml nulo na diferença entre PL e posições
     */
    public record SemDevedor(
            Categoria categoria,
            Motivo motivo,
            String detalhe,
            String cnpjFundo,
            String nomeFundo,
            int nivel,
            long documentoCda,
            String caminhoXml,
            Long documentoRelatorio,
            String emissorCnpj,
            String emissorNome,
            BigDecimal valor) {}

    /** Dois devedores de gestoras diferentes que talvez sejam o mesmo, e por isso não foram somados. */
    public record Ambiguo(
            String chaveA, String nomeA, String cnpjFonteA, String chaveB, String nomeB, String cnpjFonteB) {
        public String motivo() {
            return "a chave \"" + chaveB + "\" contém a chave \"" + chaveA + "\"; sem igualdade, não foram somados";
        }
    }

    /** A situação de cada fundo investido aberto, para a resposta dizer por que a indireta dele parou onde parou. */
    public record Investido(
            String cnpjFundo,
            String nomeFundo,
            long documentoCda,
            boolean conciliado,
            Motivo motivo,
            String detalhe,
            Long documentoRelatorio,
            String perfil) {}

    public record Resultado(
            String cnpjRaiz,
            YearMonth competencia,
            BigDecimal patrimonioLiquido,
            long documentoRaiz,
            long documentoRelatorioRaiz,
            List<Devedor> devedores,
            List<SemDevedor> semDevedor,
            BigDecimal totalNaoDetalhado,
            List<Investido> investidos,
            List<Ambiguo> ambiguos) {
        public Resultado {
            devedores = List.copyOf(devedores);
            semDevedor = List.copyOf(semDevedor);
            investidos = List.copyOf(investidos);
            ambiguos = List.copyOf(ambiguos);
        }

        public BigDecimal diretaPorDevedor() {
            return soma(devedores.stream().map(Devedor::direta));
        }

        public BigDecimal indiretaPorDevedor() {
            return soma(devedores.stream().map(Devedor::indireta));
        }

        public BigDecimal diretaSemDevedor() {
            return semDevedor(Categoria.DIRETA_SEM_DEVEDOR);
        }

        public BigDecimal indiretaAteEmissor() {
            return semDevedor(Categoria.INDIRETA_ATE_EMISSOR);
        }

        private BigDecimal semDevedor(Categoria categoria) {
            return soma(
                    semDevedor.stream().filter(s -> s.categoria() == categoria).map(SemDevedor::valor));
        }

        /** As cinco partes somadas; igual ao PL quando a entrada veio de um look-through que fecha. */
        public BigDecimal total() {
            return diretaPorDevedor()
                    .add(indiretaPorDevedor())
                    .add(diretaSemDevedor())
                    .add(indiretaAteEmissor())
                    .add(totalNaoDetalhado);
        }
    }

    // ------------------------------------------------------------------ cálculo

    /**
     * @throws IllegalArgumentException se a conciliação do raiz é de outra CDA, se um fundo aberto não tem fonte de
     *                                  devedores, ou se a conciliação de um investido é de outra CDA
     */
    public static Resultado calcular(Entrada e) {
        if (e.raiz().documentoCda() != e.documentoRaiz())
            throw new IllegalArgumentException("a conciliação do raiz é da CDA "
                    + e.raiz().documentoCda() + " e o look-through, da " + e.documentoRaiz());
        if (!e.raiz().cnpjFundo().equals(e.cnpjRaiz()))
            throw new IllegalArgumentException(
                    "conciliação de " + e.raiz().cnpjFundo() + " para o raiz " + e.cnpjRaiz());
        var parcelas = new ArrayList<Parcela>();
        var sem = new ArrayList<SemDevedor>();
        var nos = new HashSet<String>();
        for (var d : e.diretas()) {
            if (!nos.add(d.caminhoXml())) throw new IllegalArgumentException("nó direto repetido: " + d.caminhoXml());
            var r = e.raiz();
            var linhas = r.pares().get(d.caminhoXml());
            if (linhas == null) {
                sem.add(new SemDevedor(
                        Categoria.DIRETA_SEM_DEVEDOR,
                        Motivo.SEM_PAR_NO_RELATORIO,
                        r.sobras().getOrDefault(d.caminhoXml(), "posição fora da conciliação"),
                        e.cnpjRaiz(),
                        null,
                        0,
                        e.documentoRaiz(),
                        d.caminhoXml(),
                        r.documentoRelatorio(),
                        d.emissorCnpj(),
                        d.emissorNome(),
                        d.valor()));
                continue;
            }
            var partes = ratear(d.valor(), linhas);
            if (partes == null) {
                sem.add(new SemDevedor(
                        Categoria.DIRETA_SEM_DEVEDOR,
                        Motivo.RATEIO_SEM_BASE,
                        "linhas " + ordens(linhas),
                        e.cnpjRaiz(),
                        null,
                        0,
                        e.documentoRaiz(),
                        d.caminhoXml(),
                        r.documentoRelatorio(),
                        d.emissorCnpj(),
                        d.emissorNome(),
                        d.valor()));
                continue;
            }
            for (int i = 0; i < linhas.size(); i++) {
                var l = linhas.get(i);
                parcelas.add(new Parcela(
                        Tipo.DIRETA,
                        l.devedor(),
                        e.cnpjRaiz(),
                        null,
                        0,
                        e.documentoRaiz(),
                        d.caminhoXml(),
                        null,
                        null,
                        r.documentoRelatorio(),
                        r.perfil(),
                        l.ordem(),
                        l.pagina(),
                        partes.get(i)));
            }
        }
        if (e.diferencaSaldoPl().signum() != 0)
            sem.add(new SemDevedor(
                    Categoria.DIRETA_SEM_DEVEDOR,
                    Motivo.DIFERENCA_SALDO_PL,
                    "PL " + e.patrimonioLiquido().toPlainString() + " menos as posições da CDA",
                    e.cnpjRaiz(),
                    null,
                    0,
                    e.documentoRaiz(),
                    null,
                    null,
                    null,
                    null,
                    e.diferencaSaldoPl()));

        var investidos = new TreeMap<Long, Investido>();
        for (var i : e.indiretas()) {
            var fonte = e.investidos().get(i.documentoCda());
            if (fonte == null)
                throw new IllegalArgumentException(
                        "fundo aberto sem fonte de devedores: " + i.cnpjFundo() + ", CDA " + i.documentoCda());
            investidos.computeIfAbsent(i.documentoCda(), doc -> investido(i, fonte));
            switch (fonte) {
                case Fonte.SemDevedor s -> sem.add(ateEmissor(i, s.motivo(), s.detalhe(), s.documentoRelatorio()));
                case Fonte.Conciliada c -> {
                    var l = c.ligacoes();
                    if (l.documentoCda() != i.documentoCda() || !l.cnpjFundo().equals(i.cnpjFundo()))
                        throw new IllegalArgumentException("conciliação de " + l.cnpjFundo() + " (CDA "
                                + l.documentoCda() + ") para a posição de " + i.cnpjFundo() + " (CDA "
                                + i.documentoCda() + ")");
                    var linhas = l.pares().get(i.caminhoXml());
                    if (linhas == null) {
                        sem.add(ateEmissor(
                                i,
                                Motivo.SEM_PAR_NO_RELATORIO,
                                l.sobras().getOrDefault(i.caminhoXml(), "posição fora da conciliação"),
                                l.documentoRelatorio()));
                        continue;
                    }
                    var partes = ratear(i.valor(), linhas);
                    if (partes == null) {
                        sem.add(ateEmissor(
                                i, Motivo.RATEIO_SEM_BASE, "linhas " + ordens(linhas), l.documentoRelatorio()));
                        continue;
                    }
                    for (int k = 0; k < linhas.size(); k++) {
                        var linha = linhas.get(k);
                        parcelas.add(new Parcela(
                                Tipo.INDIRETA,
                                linha.devedor(),
                                i.cnpjFundo(),
                                i.nomeFundo(),
                                i.nivel(),
                                i.documentoCda(),
                                i.caminhoXml(),
                                i.cotaNaRaiz(),
                                i.fator(),
                                l.documentoRelatorio(),
                                l.perfil(),
                                linha.ordem(),
                                linha.pagina(),
                                partes.get(k)));
                    }
                }
            }
        }
        var devedores = agrupar(parcelas);
        return new Resultado(
                e.cnpjRaiz(),
                e.competencia(),
                e.patrimonioLiquido(),
                e.documentoRaiz(),
                e.raiz().documentoRelatorio(),
                devedores,
                sem,
                e.totalNaoDetalhado(),
                List.copyOf(investidos.values()),
                ambiguos(parcelas));
    }

    private static Investido investido(PosicaoIndireta i, Fonte fonte) {
        return switch (fonte) {
            case Fonte.Conciliada c ->
                new Investido(
                        i.cnpjFundo(),
                        i.nomeFundo(),
                        i.documentoCda(),
                        true,
                        null,
                        null,
                        c.ligacoes().documentoRelatorio(),
                        c.ligacoes().perfil());
            case Fonte.SemDevedor s ->
                new Investido(
                        i.cnpjFundo(),
                        i.nomeFundo(),
                        i.documentoCda(),
                        false,
                        s.motivo(),
                        s.detalhe(),
                        s.documentoRelatorio(),
                        s.perfil());
        };
    }

    private static SemDevedor ateEmissor(PosicaoIndireta i, Motivo motivo, String detalhe, Long relatorio) {
        return new SemDevedor(
                Categoria.INDIRETA_ATE_EMISSOR,
                motivo,
                detalhe,
                i.cnpjFundo(),
                i.nomeFundo(),
                i.nivel(),
                i.documentoCda(),
                i.caminhoXml(),
                relatorio,
                i.emissorCnpj(),
                i.emissorNome(),
                i.valor());
    }

    /**
     * Reparte {@code valor} entre as linhas na proporção do valor impresso; a última leva o arredondamento, para que
     * as partes somem {@code valor} exatamente. Nulo se as linhas somam zero ou menos.
     */
    static List<BigDecimal> ratear(BigDecimal valor, List<LinhaDevedor> linhas) {
        if (linhas.size() == 1) return List.of(valor);
        var base = soma(linhas.stream().map(LinhaDevedor::valorMilhoes));
        if (base.signum() <= 0) return null;
        var partes = new ArrayList<BigDecimal>();
        var acumulado = BigDecimal.ZERO;
        for (int i = 0; i < linhas.size() - 1; i++) {
            var parte = valor.multiply(linhas.get(i).valorMilhoes()).divide(base, ESCALA, RoundingMode.HALF_EVEN);
            partes.add(parte);
            acumulado = acumulado.add(parte);
        }
        partes.add(valor.subtract(acumulado));
        return partes;
    }

    private static String ordens(List<LinhaDevedor> linhas) {
        return String.join(
                ", ", linhas.stream().map(l -> Integer.toString(l.ordem())).toList());
    }

    /** Por chave normalizada; do maior total para o menor e, no empate, pela chave. */
    private static List<Devedor> agrupar(List<Parcela> parcelas) {
        var porChave = new LinkedHashMap<String, List<Parcela>>();
        for (var p : parcelas)
            porChave.computeIfAbsent(ExposicaoPorDevedor.chave(p.devedorImpresso()), k -> new ArrayList<>())
                    .add(p);
        var devedores = new ArrayList<Devedor>();
        porChave.forEach((chave, doDevedor) -> {
            var grafias = doDevedor.stream()
                    .map(Parcela::devedorImpresso)
                    .distinct()
                    .sorted()
                    .toList();
            // o nome mostrado: o da direta, se houver (é a gestora do próprio fundo); senão o menor, para não
            // depender da ordem dos fundos
            var nome = doDevedor.stream()
                    .filter(p -> p.tipo() == Tipo.DIRETA)
                    .map(Parcela::devedorImpresso)
                    .findFirst()
                    .orElse(grafias.getFirst());
            devedores.add(new Devedor(chave, nome, grafias, doDevedor));
        });
        devedores.sort(Comparator.comparing(Devedor::total).reversed().thenComparing(Devedor::chave));
        return devedores;
    }

    /**
     * Pares de devedores vistos em relatórios de fundos diferentes em que a chave de um contém a do outro (com ao
     * menos {@link #MINIMO_PARA_AMBIGUIDADE} caracteres). Dentro
     * do mesmo relatório o nome é da mesma gestora, e a {@link ExposicaoPorDevedor} já os trata como devedores
     * distintos.
     */
    static List<Ambiguo> ambiguos(List<Parcela> parcelas) {
        // chave → (fundo do relatório → nome)
        var vistos = new TreeMap<String, TreeMap<String, String>>();
        for (var p : parcelas)
            vistos.computeIfAbsent(ExposicaoPorDevedor.chave(p.devedorImpresso()), k -> new TreeMap<>())
                    .putIfAbsent(p.cnpjFundo(), p.devedorImpresso());
        var ambiguos = new ArrayList<Ambiguo>();
        for (var a : vistos.entrySet())
            for (var b : vistos.entrySet()) {
                if (a.getKey().length() < MINIMO_PARA_AMBIGUIDADE
                        || a.getKey().equals(b.getKey())
                        || !b.getKey().contains(a.getKey())) continue;
                for (var fa : a.getValue().entrySet())
                    for (var fb : b.getValue().entrySet())
                        if (!fa.getKey().equals(fb.getKey()))
                            ambiguos.add(new Ambiguo(
                                    a.getKey(), fa.getValue(), fa.getKey(), b.getKey(), fb.getValue(), fb.getKey()));
            }
        return ambiguos;
    }

    private static BigDecimal soma(Stream<BigDecimal> valores) {
        return valores.reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
