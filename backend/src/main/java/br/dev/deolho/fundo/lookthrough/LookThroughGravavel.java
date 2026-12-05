package br.dev.deolho.fundo.lookthrough;

import br.dev.deolho.fundo.carteira.lookthrough.Carteira;
import br.dev.deolho.fundo.carteira.lookthrough.Carteiras;
import br.dev.deolho.fundo.carteira.lookthrough.Item;
import br.dev.deolho.fundo.carteira.lookthrough.LookThrough;
import br.dev.deolho.fundo.carteira.lookthrough.ResultadoLookThrough;
import br.dev.deolho.fundo.carteira.lookthrough.ResultadoLookThrough.Motivo;
import br.dev.deolho.fundo.carteira.lookthrough.ResultadoLookThrough.Passo;
import br.dev.deolho.fundo.carteira.lookthrough.Sucessao;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * O {@link ResultadoLookThrough} de uma competência em linhas planas, prontas para gravar, cada uma com a
 * proveniência: o id do documento no Fundos.NET e o nó do XML de onde saiu.
 *
 * <p>Fica fora de {@code carteira} porque conhece o Fundos.NET (ids, manifesto, cadastro); não conhece banco nem
 * HTTP: quem grava é a raiz. {@link #conteudoSha256()} resume todas as linhas e é o que decide se reprocessar a
 * competência deu o mesmo resultado (nada a gravar) ou outro (versão nova).
 */
public record LookThroughGravavel(
        String cnpjRaiz,
        YearMonth competencia,
        String regra,
        LookThrough.Parametros parametros,
        long documentoRaiz,
        BigDecimal patrimonioLiquido,
        BigDecimal diferencaSaldoPl,
        BigDecimal totalDireto,
        BigDecimal totalIndiretoDetalhado,
        BigDecimal totalIndiretoNaoDetalhado,
        List<Documento> documentos,
        List<Exposicao> exposicoes,
        List<NaoDetalhada> naoDetalhadas,
        List<FundoAberto> fundosAbertos,
        List<Ligacao> ligacoes) {

    private static final Pattern ID_FUNDOSNET = Pattern.compile("Fundos\\.NET id (\\d+)");

    public LookThroughGravavel {
        documentos = List.copyOf(documentos);
        exposicoes = List.copyOf(exposicoes);
        naoDetalhadas = List.copyOf(naoDetalhadas);
        fundosAbertos = List.copyOf(fundosAbertos);
        ligacoes = List.copyOf(ligacoes);
        if (totalDireto
                        .add(totalIndiretoDetalhado)
                        .add(totalIndiretoNaoDetalhado)
                        .compareTo(patrimonioLiquido)
                != 0)
            throw new IllegalArgumentException("direta + indireta + não detalhada não soma o PL " + patrimonioLiquido);
    }

    public enum Papel {
        RAIZ,
        INVESTIDO
    }

    public enum Tipo {
        DIRETA,
        INDIRETA,
        /** Derivativo: valor proporcional listado para não sumir, fora das somas. */
        FORA_DO_PATRIMONIO
    }

    /**
     * Como o arquivo está no manifesto da coleta: id, versão, entrega, hash e data da coleta, e o nome do fundo
     * no cadastro do Fundos.NET.
     */
    public record Origem(
            long id,
            String cnpj,
            String nomeFundo,
            int versao,
            OffsetDateTime dataEntrega,
            String sha256,
            Instant coletadoEm) {}

    public record Documento(
            long id,
            Papel papel,
            String cnpjFundo,
            String nomeFundo,
            YearMonth competencia,
            int versao,
            LocalDate geradoEm,
            OffsetDateTime dataEntrega,
            String sha256,
            Instant coletadoEm) {}

    /**
     * Uma posição que entra na exposição.
     *
     * @param emissorDeclaradoCnpj quem a CDA declara como emissor; num CRA, a securitizadora, nunca o devedor
     * @param fator               fração do PL do declarante que cabe ao raiz; só na indireta
     */
    public record Exposicao(
            int ordem,
            Tipo tipo,
            List<Passo> caminho,
            String cnpjFundoDeclarante,
            String nomeFundoDeclarante,
            long documentoId,
            String caminhoXml,
            Item.Classe classe,
            String codigo,
            String descricao,
            String emissorDeclaradoCnpj,
            String emissorDeclaradoNome,
            boolean emissorDeclaradoPessoaFisica,
            LocalDate vencimento,
            BigDecimal valorDeclarado,
            BigDecimal fator,
            BigDecimal valor) {
        public Exposicao {
            caminho = List.copyOf(caminho);
        }

        public int nivel() {
            return caminho.size();
        }
    }

    /**
     * @param cnpjFundo          o fundo cuja parcela não foi detalhada (o último do caminho)
     * @param documentoId        a CDA onde está o nó {@code caminhoXml}: a de quem detém a cota ou, numa posição não
     *                           classificada, a do próprio fundo
     * @param documentoInvestido a CDA do fundo investido, quando foi lida e o detalhe vem dela; nula nos demais casos
     */
    public record NaoDetalhada(
            int ordem,
            List<Passo> caminho,
            String cnpjFundo,
            String nomeFundo,
            Motivo motivo,
            String detalhe,
            long documentoId,
            String caminhoXml,
            Long documentoInvestido,
            String codigo,
            BigDecimal valor) {
        public NaoDetalhada {
            caminho = List.copyOf(caminho);
        }

        public int nivel() {
            return caminho.size();
        }
    }

    public record FundoAberto(
            int ordem,
            List<Passo> caminho,
            String cnpjFundo,
            String nomeFundo,
            YearMonth competenciaInvestido,
            int defasagemMeses,
            long documentoId,
            BigDecimal valorAtribuido,
            BigDecimal plInvestido,
            BigDecimal saldoInvestido,
            BigDecimal participacao,
            List<String> avisos) {
        public FundoAberto {
            caminho = List.copyOf(caminho);
            avisos = List.copyOf(avisos);
        }

        public int nivel() {
            return caminho.size();
        }
    }

    /**
     * Um caso de recuperação, como está registrado em {@code Sucessoes}, com o que a CDA do raiz mostra do veículo
     * nesta competência.
     *
     * @param valorVeiculo    soma das cotas do veículo na CDA do raiz (zero se ausente)
     * @param situacaoVeiculo {@code ABERTO}, {@code AUSENTE_NA_CARTEIRA} ou o motivo de não ter sido detalhado
     */
    public record Ligacao(
            String veiculoCnpj,
            String veiculoNome,
            String devedorNoRelatorio,
            String craEmissorDeclaradoCnpj,
            LocalDate craVencimento,
            BigDecimal craSpread,
            YearMonth craUltimaCompetencia,
            String craLigacaoAoDevedor,
            YearMonth primeiraCompetenciaVeiculo,
            BigDecimal valorVeiculo,
            String situacaoVeiculo,
            List<String> lacunas,
            List<Evidencia> evidencias) {
        public Ligacao {
            lacunas = List.copyOf(lacunas);
            evidencias = List.copyOf(evidencias);
        }
    }

    /** @param documentoId id no Fundos.NET; nulo quando a fonte é o cadastro, não um documento */
    public record Evidencia(String fonte, Long documentoId, Integer pagina, String trecho, boolean documental) {}

    /** A regra do cálculo em texto, gravada com cada versão. */
    public static String regra(LookThrough.Parametros p) {
        return "validação pelo valor declarado; posições restritas agregadas; proporção = valor da cota ÷ PL do investido; até "
                + p.niveisMaximos() + " nível(is); defasagem "
                + "máxima de " + p.defasagemMaximaMeses() + " mês(es); diferença máxima entre PL e posições do "
                + "investido de " + p.toleranciaSaldoPl().toPlainString() + " do PL";
    }

    /** O id do Fundos.NET no nome que o leitor dá ao documento ({@code "Fundos.NET id 123"}). */
    static long idFundosNet(String documento) {
        var m = ID_FUNDOSNET.matcher(documento == null ? "" : documento);
        if (!m.matches()) throw new IllegalArgumentException("documento sem id do Fundos.NET: " + documento);
        return Long.parseLong(m.group(1));
    }

    /**
     * Achata o resultado.
     *
     * @param raiz       a carteira do fundo raiz usada no cálculo
     * @param carteiras  as mesmas carteiras do cálculo, para achar a CDA de um fundo que não abriu
     * @param origens    os metadados de cada documento, pelo id; falha se faltar algum usado
     * @param nomes      nome do fundo no cadastro, pelo CNPJ; nulo quando não se sabe
     * @param sucessoes  os casos de recuperação registrados
     */
    public static LookThroughGravavel de(
            ResultadoLookThrough r,
            Carteira raiz,
            Carteiras carteiras,
            Function<Long, Origem> origens,
            Function<String, String> nomes,
            List<Sucessao> sucessoes) {
        if (!raiz.cnpj().equals(r.cnpjRaiz()) || !raiz.competencia().equals(r.competencia()))
            throw new IllegalArgumentException("a carteira raiz não é a do resultado");
        var documentos = new TreeMap<Long, Documento>();
        var docRaiz = idFundosNet(r.documento());
        documentos.put(docRaiz, documento(origens, docRaiz, Papel.RAIZ, raiz.competencia(), r.geradoEm()));
        var docPorCaminho = new HashMap<List<Passo>, Long>();
        docPorCaminho.put(List.of(), docRaiz);

        var abertos = new ArrayList<FundoAberto>();
        for (var a : r.fundosAbertos()) {
            var id = idFundosNet(a.documento());
            docPorCaminho.put(a.caminho(), id);
            documentos.putIfAbsent(id, documento(origens, id, Papel.INVESTIDO, a.competenciaInvestido(), a.geradoEm()));
            abertos.add(new FundoAberto(
                    abertos.size() + 1,
                    a.caminho(),
                    a.cnpj(),
                    nomes.apply(a.cnpj()),
                    a.competenciaInvestido(),
                    a.defasagemMeses(),
                    id,
                    a.valorAtribuido(),
                    a.plInvestido(),
                    a.saldoInvestido(),
                    a.participacao(),
                    a.avisos()));
        }
        Function<List<Passo>, Long> doc = caminho -> {
            var id = docPorCaminho.get(caminho);
            if (id == null) throw new IllegalStateException("nenhum fundo aberto no caminho " + caminho);
            return id;
        };

        var exposicoes = new ArrayList<Exposicao>();
        for (var d : r.diretas())
            exposicoes.add(exposicao(
                    exposicoes.size() + 1,
                    Tipo.DIRETA,
                    List.of(),
                    r.cnpjRaiz(),
                    nomes,
                    docRaiz,
                    d.item(),
                    null,
                    d.valor()));
        for (var i : r.indiretas())
            exposicoes.add(exposicao(
                    exposicoes.size() + 1,
                    Tipo.INDIRETA,
                    i.caminho(),
                    i.fundo(),
                    nomes,
                    doc.apply(i.caminho()),
                    i.item(),
                    i.fator(),
                    i.valor()));
        for (var f : r.foraDoPatrimonio())
            exposicoes.add(exposicao(
                    exposicoes.size() + 1,
                    Tipo.FORA_DO_PATRIMONIO,
                    f.caminho(),
                    f.fundo(),
                    nomes,
                    doc.apply(f.caminho()),
                    f.item(),
                    null,
                    f.valorProporcional()));

        var naoDetalhadas = new ArrayList<NaoDetalhada>();
        for (var n : r.naoDetalhadas()) {
            if (n.motivo() == Motivo.POSICOES_RESTRITAS) {
                var fundo = n.caminho().isEmpty()
                        ? r.cnpjRaiz()
                        : n.caminho().getLast().investido();
                naoDetalhadas.add(new NaoDetalhada(
                        naoDetalhadas.size() + 1,
                        n.caminho(),
                        fundo,
                        nomes.apply(fundo),
                        n.motivo(),
                        n.detalhe(),
                        doc.apply(n.caminho()),
                        "LISTA_ATIV",
                        null,
                        null,
                        n.valor()));
                continue;
            }
            if (n.caminho().isEmpty()) throw new IllegalStateException("parcela não detalhada sem caminho: " + n);
            var ultimo = n.caminho().getLast();
            long documentoId;
            String caminhoXml;
            Long investido = null;
            if (n.item() != null) {
                documentoId = doc.apply(n.caminho());
                caminhoXml = n.item().caminho();
            } else {
                documentoId = doc.apply(n.caminho().subList(0, n.caminho().size() - 1));
                caminhoXml = ultimo.caminhoXml();
                if (n.motivo() == Motivo.PL_INCOERENTE || n.motivo() == Motivo.DIFERENCA_SALDO_PL) {
                    var c = carteiraDoInvestido(carteiras, ultimo.investido(), r.competencia(), r.parametros())
                            .orElseThrow(() ->
                                    new IllegalStateException(n.motivo() + " sem CDA lida de " + ultimo.investido()));
                    investido = idFundosNet(c.documento());
                    documentos.putIfAbsent(
                            investido, documento(origens, investido, Papel.INVESTIDO, c.competencia(), c.geradoEm()));
                }
            }
            naoDetalhadas.add(new NaoDetalhada(
                    naoDetalhadas.size() + 1,
                    n.caminho(),
                    ultimo.investido(),
                    nomes.apply(ultimo.investido()),
                    n.motivo(),
                    n.detalhe(),
                    documentoId,
                    caminhoXml,
                    investido,
                    n.item() == null ? null : n.item().codigo(),
                    n.valor()));
        }

        var ligacoes = sucessoes.stream().map(s -> ligacao(s, raiz, r)).toList();
        return new LookThroughGravavel(
                r.cnpjRaiz(),
                r.competencia(),
                regra(r.parametros()),
                r.parametros(),
                docRaiz,
                r.patrimonioLiquido(),
                r.diferencaSaldoPlRaiz(),
                r.totalDireto(),
                r.totalIndiretoDetalhado(),
                r.totalIndiretoNaoDetalhado(),
                List.copyOf(documentos.values()),
                exposicoes,
                naoDetalhadas,
                abertos,
                ligacoes);
    }

    /** A CDA que o cálculo usaria para o fundo: a mais recente dentro da defasagem, como em {@link LookThrough}. */
    static Optional<Carteira> carteiraDoInvestido(
            Carteiras carteiras, String cnpj, YearMonth competencia, LookThrough.Parametros p) {
        var limite = competencia.minusMonths(p.defasagemMaximaMeses());
        return carteiras.doFundo(cnpj).stream()
                .filter(c -> !c.competencia().isAfter(competencia)
                        && !c.competencia().isBefore(limite))
                .max(Comparator.comparing(Carteira::competencia)
                        .thenComparing(Carteira::documento, Comparator.nullsFirst(Comparator.naturalOrder())));
    }

    private static Documento documento(
            Function<Long, Origem> origens, long id, Papel papel, YearMonth competencia, LocalDate geradoEm) {
        var o = origens.apply(id);
        if (o == null) throw new IllegalStateException("documento " + id + " fora do manifesto");
        return new Documento(
                id,
                papel,
                o.cnpj(),
                o.nomeFundo(),
                competencia,
                o.versao(),
                geradoEm,
                o.dataEntrega(),
                o.sha256(),
                o.coletadoEm());
    }

    private static Exposicao exposicao(
            int ordem,
            Tipo tipo,
            List<Passo> caminho,
            String declarante,
            Function<String, String> nomes,
            long documentoId,
            Item item,
            BigDecimal fator,
            BigDecimal valor) {
        var e = item.emissor();
        return new Exposicao(
                ordem,
                tipo,
                caminho,
                declarante,
                nomes.apply(declarante),
                documentoId,
                item.caminho(),
                item.classe(),
                item.codigo(),
                item.descricao(),
                e == null ? null : e.cnpj(),
                e == null ? null : e.nome(),
                e != null && e.pessoaFisica(),
                item.vencimento(),
                item.valorDeclarado(),
                fator,
                valor);
    }

    private static Ligacao ligacao(Sucessao s, Carteira raiz, ResultadoLookThrough r) {
        var valor = raiz.itens().stream()
                .filter(i -> s.veiculo().equals(i.cnpjFundoInvestido()))
                .map(Item::valorDeclarado)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        String situacao;
        if (raiz.itens().stream().noneMatch(i -> s.veiculo().equals(i.cnpjFundoInvestido())))
            situacao = "AUSENTE_NA_CARTEIRA";
        else if (r.fundosAbertos().stream()
                .anyMatch(a -> a.nivel() == 1 && a.cnpj().equals(s.veiculo()))) situacao = "ABERTO";
        else
            situacao = r.naoDetalhadas().stream()
                    .filter(n -> n.caminho().size() == 1
                            && n.caminho().getFirst().investido().equals(s.veiculo()))
                    .map(n -> n.motivo().name())
                    .distinct()
                    .sorted()
                    .reduce((a, b) -> a + "," + b)
                    .orElse("NAO_DETALHADO");
        return new Ligacao(
                s.veiculo(),
                s.nomeVeiculo(),
                s.devedor(),
                s.original().securitizadora(),
                s.original().vencimento(),
                s.original().spread(),
                s.original().ultimaCompetencia(),
                s.original().ligacaoAoDevedor(),
                s.primeiraCompetenciaDoVeiculo(),
                valor,
                situacao,
                s.lacunas(),
                s.evidencias().stream()
                        .map(e -> new Evidencia(
                                e.fonte(),
                                e.documento() == 0 ? null : e.documento(),
                                e.pagina(),
                                e.trecho(),
                                e.documental()))
                        .toList());
    }

    /**
     * SHA-256 de todas as linhas, na ordem. Dois cálculos com o mesmo hash gravariam exatamente as mesmas linhas;
     * a data da importação não entra.
     */
    public String conteudoSha256() {
        try {
            var hash = MessageDigest.getInstance("SHA-256").digest(toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
