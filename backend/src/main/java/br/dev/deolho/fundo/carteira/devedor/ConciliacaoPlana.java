package br.dev.deolho.fundo.carteira.devedor;

import br.dev.deolho.fundo.carteira.cda.CarteiraCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda.Remuneracao;
import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao;
import br.dev.deolho.fundo.carteira.conciliacao.Taxa;
import br.dev.deolho.fundo.carteira.conciliacao.Tolerancias;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

/**
 * O {@link ResultadoConciliacao} de uma competência em linhas planas, prontas para gravar: todas as linhas do
 * relatório (com página e retângulo), todas as posições da CDA (com o nó do XML), os pares, as sobras e o livro de
 * divergências. As linhas e as posições são copiadas, não referenciadas: uma versão gravada continua conferível
 * mesmo que o relatório seja extraído de novo por um extrator corrigido.
 *
 * <p>Não conhece banco nem HTTP. {@link #conteudoSha256()} resume tudo (documentos, regra, histórico e resultado) e é
 * o que decide se conciliar de novo deu o mesmo resultado (nada a gravar) ou outro (versão nova).
 *
 * @param historico competências cujos pares entraram como evidência, da mais antiga à mais recente
 */
public record ConciliacaoPlana(
        String cnpjFundo,
        YearMonth competencia,
        String regra,
        Tolerancias tolerancias,
        List<YearMonth> historico,
        long documentoCda,
        long documentoRelatorio,
        BigDecimal patrimonioLiquidoCda,
        BigDecimal totalRelatorioMilhoes,
        BigDecimal valorConciliavelMilhoes,
        BigDecimal valorConciliadoMilhoes,
        BigDecimal fracaoConciliada,
        List<LinhaPlana> linhas,
        List<PosicaoPlana> posicoes,
        List<ParPlano> pares,
        List<DivergenciaPlana> divergencias) {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    public ConciliacaoPlana {
        historico = List.copyOf(historico);
        linhas = List.copyOf(linhas);
        posicoes = List.copyOf(posicoes);
        pares = List.copyOf(pares);
        divergencias = List.copyOf(divergencias);
    }

    /** Onde a linha (ou a posição) ficou: num par, numa sobra ou, só linhas sem devedor, no caixa. */
    public enum Situacao {
        PAR,
        SOBRA,
        CAIXA
    }

    /**
     * Uma linha da tabela de devedores, como impressa, com a área da página de onde saiu.
     *
     * @param par ordem do par em {@link #pares()}, quando {@code situacao} é PAR
     */
    public record LinhaPlana(
            int ordem,
            String devedor,
            String setor,
            String regiao,
            String garantia,
            String tipo,
            String tipoInformado,
            String indexador,
            BigDecimal taxa,
            BigDecimal valorMilhoes,
            BigDecimal percentualPl,
            int pagina,
            float x0,
            float y0,
            float x1,
            float y1,
            Situacao situacao,
            Integer par,
            String motivoSobra,
            String detalheSobra) {}

    /**
     * Uma posição da CDA. {@code emissorCnpj} e {@code emissorNome} são o emissor que a CDA declara: num CRA ou CRI, a
     * securitizadora, nunca o devedor.
     *
     * @param remuneracao   como a CDA declara ("DI1 100% + 4,75%"), ou nulo se ela não traz
     * @param percentualPl valor ÷ PL da CDA, em %, com quatro casas
     */
    public record PosicaoPlana(
            int ordem,
            String caminhoXml,
            String bloco,
            String descricao,
            String emissorCnpj,
            String emissorNome,
            String cnpjFundoInvestido,
            LocalDate vencimento,
            String remuneracao,
            BigDecimal valor,
            BigDecimal percentualPl,
            Situacao situacao,
            Integer par,
            String motivoSobra,
            String detalheSobra) {}

    /**
     * Um par, com a etapa, a confiança e a evidência dos dois lados.
     *
     * @param motivoHistorico por que o histórico não confirmou a continuidade (só em ATRIBUTOS_MUDARAM); nulo nos
     *                        outros casos
     * @param linhas  ordens das linhas do relatório (mais de uma na soma de linhas)
     * @param posicao ordem da posição da CDA
     */
    public record ParPlano(
            int ordem,
            int etapa,
            String etapaDescricao,
            String confianca,
            int candidatos,
            String concordanciaHistorico,
            String motivoHistorico,
            String regra,
            double erroNormalizado,
            BigDecimal valorRelatorioMilhoes,
            BigDecimal valorCdaMilhoes,
            BigDecimal percentualPlRelatorio,
            BigDecimal percentualPlCda,
            String taxaRelatorio,
            String taxaCda,
            List<Integer> linhas,
            int posicao) {
        public ParPlano {
            linhas = List.copyOf(linhas);
        }
    }

    /**
     * Uma entrada do livro de divergências. A redação é a do motor, neutra.
     *
     * @param linhas  ordens das linhas do relatório deste trimestre
     * @param posicao ordem da posição da CDA, quando há uma
     */
    public record DivergenciaPlana(
            int ordem,
            String tipo,
            String relatorioInforma,
            String cdaInforma,
            String redacao,
            List<Integer> linhas,
            Integer posicao) {
        public DivergenciaPlana {
            linhas = List.copyOf(linhas);
        }
    }

    /**
     * @param documentoCda       id no Fundos.NET da CDA conciliada
     * @param documentoRelatorio id no Fundos.NET do Relatório Gerencial conciliado
     * @param historico          competências do histórico entregue ao motor
     */
    public static ConciliacaoPlana de(
            String cnpjFundo,
            long documentoCda,
            long documentoRelatorio,
            CarteiraCda cda,
            RelatorioGerencial relatorio,
            ResultadoConciliacao resultado,
            List<YearMonth> historico) {
        if (!resultado.competencia().equals(cda.competencia()))
            throw new IllegalArgumentException(
                    "resultado de " + resultado.competencia() + " para a CDA de " + cda.competencia());
        var parDaLinha = new HashMap<Integer, Integer>();
        var parDaPosicao = new HashMap<Integer, Integer>();
        var pares = new ArrayList<ParPlano>();
        for (var p : resultado.pares()) {
            int ordem = pares.size() + 1;
            var e = p.evidencia();
            var linhas = p.linhas().stream().map(Linha::ordem).toList();
            linhas.forEach(l -> parDaLinha.put(l, ordem));
            parDaPosicao.put(p.posicao().ordem(), ordem);
            pares.add(new ParPlano(
                    ordem,
                    p.etapa().numero,
                    p.etapa().descricao,
                    p.confianca().name(),
                    p.candidatos(),
                    p.historico().name(),
                    p.motivoHistorico().orElse(null),
                    e.regra(),
                    e.erroNormalizado(),
                    e.valorRelatorioMilhoes(),
                    e.valorCdaMilhoes(),
                    e.percentualPlRelatorio(),
                    e.percentualPlCda(),
                    e.taxaRelatorio().map(Taxa::informado).orElse(null),
                    e.taxaCda().map(Taxa::informado).orElse(null),
                    linhas,
                    p.posicao().ordem()));
        }
        var sobraDaLinha = new HashMap<Integer, ResultadoConciliacao.SobraRelatorio>();
        resultado.sobrasRelatorio().forEach(s -> sobraDaLinha.put(s.linha().ordem(), s));
        var sobraDaPosicao = new HashMap<Integer, ResultadoConciliacao.SobraCda>();
        resultado.sobrasCda().forEach(s -> sobraDaPosicao.put(s.posicao().ordem(), s));

        var linhas = new ArrayList<LinhaPlana>();
        for (var l : relatorio.linhas()) {
            var par = parDaLinha.get(l.ordem());
            var sobra = sobraDaLinha.get(l.ordem());
            Situacao situacao;
            if (par != null) situacao = Situacao.PAR;
            else if (sobra != null) situacao = Situacao.SOBRA;
            else if (l.devedor().isEmpty()) situacao = Situacao.CAIXA;
            else throw new IllegalArgumentException("linha " + l.ordem() + " fora de par, sobra e caixa");
            var o = l.origem();
            linhas.add(new LinhaPlana(
                    l.ordem(),
                    l.devedor().orElse(null),
                    l.setor(),
                    l.regiao(),
                    l.garantia(),
                    l.tipo().orElse(null),
                    l.tipoInformado(),
                    l.indexador(),
                    l.taxa(),
                    l.valorMilhoes(),
                    l.percentualPl(),
                    o.pagina(),
                    o.x0(),
                    o.y0(),
                    o.x1(),
                    o.y1(),
                    situacao,
                    par,
                    sobra == null ? null : sobra.motivo().name(),
                    sobra == null ? null : sobra.detalhe()));
        }

        var posicoes = new ArrayList<PosicaoPlana>();
        for (var p : cda.posicoes()) {
            var par = parDaPosicao.get(p.ordem());
            var sobra = sobraDaPosicao.get(p.ordem());
            if (par == null && sobra == null)
                throw new IllegalArgumentException("posição " + p.caminho() + " fora de par e de sobra");
            posicoes.add(posicao(p, cda.patrimonioLiquido(), par, sobra));
        }

        var divergencias = new ArrayList<DivergenciaPlana>();
        for (var d : resultado.divergencias())
            divergencias.add(new DivergenciaPlana(
                    divergencias.size() + 1,
                    d.tipo().name(),
                    d.relatorioInforma(),
                    d.cdaInforma(),
                    d.redacao(),
                    d.linhas().stream().map(Linha::ordem).toList(),
                    d.posicao().map(PosicaoCda::ordem).orElse(null)));

        var t = resultado.tolerancias();
        var regra = "conciliação em cinco etapas (docs/conciliacao.md); tolerâncias: etapa 2 R$ "
                + numero(t.soValorMilhoes()) + " mi, cotas "
                + numero(t.cotaRelativa().multiply(CEM))
                + "%; continuidade do crédito entre trimestres: quantidade até "
                + numero(Tolerancias.Continuidade.CALIBRADA.quantidadeRelativa().multiply(CEM))
                + "%, taxa até "
                + numero(Tolerancias.Continuidade.CALIBRADA.taxaAbsoluta())
                + " p.p.; histórico: "
                + (historico.isEmpty()
                        ? "nenhum"
                        : String.join(
                                ", ",
                                historico.stream().map(YearMonth::toString).toList()));
        return new ConciliacaoPlana(
                cnpjFundo,
                cda.competencia(),
                regra,
                t,
                historico,
                documentoCda,
                documentoRelatorio,
                cda.patrimonioLiquido(),
                relatorio.totalMilhoes(),
                resultado.valorConciliavelMilhoes(),
                resultado.valorConciliadoMilhoes(),
                resultado.fracaoConciliada(),
                linhas,
                posicoes,
                pares,
                divergencias);
    }

    private static PosicaoPlana posicao(PosicaoCda p, BigDecimal pl, Integer par, ResultadoConciliacao.SobraCda sobra) {
        String descricao = null, emissorCnpj = null, emissorNome = null, fundo = null, remuneracao = null;
        LocalDate vencimento = null;
        switch (p) {
            case PosicaoCda.TituloPublico t -> {
                descricao = "título público " + t.codigoSelic();
                vencimento = t.vencimento();
            }
            case PosicaoCda.CreditoPrivado c -> {
                emissorCnpj = c.emissor().cnpj();
                emissorNome = c.emissor().nome();
                vencimento = c.vencimento();
                remuneracao = remuneracao(c.remuneracao());
            }
            case PosicaoCda.CotaDeFundo c -> fundo = c.cnpjFundo();
            case PosicaoCda.OutroAtivo o -> {
                descricao = o.descricao();
                emissorCnpj = o.emissor().map(PosicaoCda.Parte::cnpj).orElse(null);
                emissorNome = o.emissor().map(PosicaoCda.Parte::nome).orElse(null);
            }
        }
        var caminho = p.caminho();
        var bloco = caminho.substring(caminho.indexOf('/') + 1, caminho.indexOf('['));
        return new PosicaoPlana(
                p.ordem(),
                caminho,
                bloco,
                descricao,
                emissorCnpj,
                emissorNome,
                fundo,
                vencimento,
                remuneracao,
                p.valor(),
                p.valor().multiply(CEM).divide(pl, 4, RoundingMode.HALF_UP),
                par != null ? Situacao.PAR : Situacao.SOBRA,
                par,
                sobra == null ? null : sobra.motivo().name(),
                sobra == null ? null : sobra.detalhe());
    }

    /** Como a CDA declara: "DI1 100% + 4,75%", "pré 12%"; nulo se a CDA não traz. */
    static String remuneracao(Remuneracao r) {
        return switch (r) {
            case Remuneracao.PosFixada f ->
                f.indexador() + " " + numero(f.percentualIndexador()) + "%"
                        + (f.spread() == null ? "" : " + " + numero(f.spread()) + "%");
            case Remuneracao.PreFixada f -> "pré " + numero(f.taxa()) + "%";
            case Remuneracao.NaoInformada n -> null;
        };
    }

    private static String numero(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    /** As linhas do relatório que formam o par de ordem {@code par}. */
    public List<LinhaPlana> linhasDoPar(int par) {
        return linhas.stream().filter(l -> Objects.equals(l.par(), par)).toList();
    }

    public Optional<PosicaoPlana> posicao(int ordem) {
        return posicoes.stream().filter(p -> p.ordem() == ordem).findFirst();
    }

    /** SHA-256 de todo o conteúdo: documentos, regra, histórico, linhas, posições, pares e divergências. */
    public String conteudoSha256() {
        try {
            var hash = MessageDigest.getInstance("SHA-256").digest(toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
