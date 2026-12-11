package br.dev.deolho.fundo;

import br.dev.deolho.fundo.FreServido.Documento;
import br.dev.deolho.fundo.FreServido.Numero;
import br.dev.deolho.fundo.companhia.societario.CadeiaSocietaria;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Serve as participações declaradas no FRE (última versão e histórico por versão) e a cadeia direta e indireta, com a
 * participação efetiva calculada pela regra de {@link CadeiaSocietaria}. Ver docs/itausa-fre.md.
 */
@Service
class ParticipacoesServidas {
    static final String CRITERIO_PARTICIPACOES =
            "Participações em sociedades declaradas pela companhia no Formulário de Referência (FRE) da CVM, tabela"
                    + " participacao_sociedade, campo Participacao_Emissor (percentual do capital), como veio. A versão"
                    + " vigente é a mais recente com conteúdo; as versões anteriores ficam no histórico, sem sobrescrever."
                    + " O FRE tem a data de entrega de cada versão: o percentual vale para essa declaração.";
    static final String METODO_CADEIA =
            "Participação direta: o percentual que a companhia declara no FRE dela. Participação indireta: o produto"
                    + " dos percentuais ao longo do caminho (cálculo, exato, sem arredondar). Cada sociedade é seguida"
                    + " pelo FRE vigente dela; uma sociedade sem FRE é seguida pela posição acionária que as investidas"
                    + " informam no FRE delas (acionista direto, percentual do total de ações). Direta e indiretas não"
                    + " são somadas: o percentual declarado pode já incluir a parte indireta. Quando uma sociedade de"
                    + " nível 1 também é alcançada por outro caminho (o Itaú Unibanco, direto e pela IUPAR), os caminhos"
                    + " que descem por ela usam como primeiro elo a posição direta que ela informa no FRE dela, e não o"
                    + " total declarado, para não contar a parte indireta duas vezes. Ciclos, participação da"
                    + " sociedade nela mesma e percentuais fora de 0 a 100 são recusados e listados.";
    static final String FONTE_DECLARADA = "participacao-declarada";
    static final String FONTE_POSICAO = "posicao-acionaria-da-investida";
    static final int PROFUNDIDADE_PADRAO = 3;

    private final JdbcTemplate banco;
    private final FreServido fre;

    ParticipacoesServidas(JdbcTemplate banco, FreServido fre) {
        this.banco = banco;
        this.fre = fre;
    }

    /** Uma sociedade, pelo nome; o CNPJ quando é válido, senão o documento como a CVM o trouxe. */
    public record Sociedade(String nome, String cnpj, String documentoInformado) {}

    public record Participacao(
            Sociedade sociedade,
            String tipoSociedade,
            String paisSede,
            String ufSede,
            String municipioSede,
            String possuiRegistroCvm,
            Numero percentual,
            LocalDate dataValorMercado,
            Numero valorMercado,
            LocalDate dataValorContabil,
            Numero valorContabil) {}

    /** O percentual de uma sociedade numa versão. */
    public record Ponto(FreServido.Versao versao, String nomeDeclarado, Numero percentual) {}

    /** Uma sociedade ao longo das versões com conteúdo; {@code mudou} diz se o percentual não foi sempre o mesmo. */
    public record Historico(Sociedade sociedade, boolean mudou, List<Ponto> pontos) {}

    public record Participacoes(
            FreServido.Companhia companhia,
            String criterio,
            FreServido.Versao vigente,
            List<Participacao> participacoes,
            List<FreServido.Versao> versoes,
            List<Historico> historico) {}

    public Optional<Participacoes> participacoes(String cnpjInformado) {
        var cnpj = FreServido.cnpj(cnpjInformado);
        var companhia = fre.companhia(cnpj);
        if (companhia.isEmpty()) return Optional.empty();
        var documentos = fre.documentos(cnpj);
        var versoes = fre.versoes(cnpj);
        if (documentos.isEmpty())
            return Optional.of(
                    new Participacoes(companhia.get(), CRITERIO_PARTICIPACOES, null, List.of(), versoes, List.of()));
        var porDocumento = new LinkedHashMap<Long, List<Participacao>>();
        for (var d : documentos) porDocumento.put(d.id(), linhas(d));
        var vigente = documentos.getLast();
        var historico = new LinkedHashMap<String, List<Ponto>>();
        var sociedades = new HashMap<String, Sociedade>();
        for (var d : documentos)
            for (var p : porDocumento.get(d.id())) {
                var chave = chave(p.sociedade());
                sociedades.put(chave, p.sociedade());
                historico
                        .computeIfAbsent(chave, k -> new ArrayList<>())
                        .add(new Ponto(d.comoVersao(), p.sociedade().nome(), p.percentual()));
            }
        var series = new ArrayList<Historico>();
        for (var h : historico.entrySet()) {
            var valores = h.getValue().stream()
                    .map(p -> p.percentual().valor() == null
                            ? "ausente"
                            : p.percentual().valor().stripTrailingZeros().toPlainString())
                    .collect(Collectors.toSet());
            series.add(new Historico(sociedades.get(h.getKey()), valores.size() > 1, h.getValue()));
        }
        series.sort(java.util.Comparator.comparing(h -> h.sociedade().nome().toUpperCase()));
        return Optional.of(new Participacoes(
                companhia.get(),
                CRITERIO_PARTICIPACOES,
                vigente.comoVersao(),
                porDocumento.get(vigente.id()),
                versoes,
                series));
    }

    /** CNPJ quando há; sociedade sem CNPJ (no exterior) é reconhecida pelo nome em maiúsculas. */
    private static String chave(Sociedade s) {
        return s.cnpj() != null ? s.cnpj() : "nome:" + s.nome().strip().toUpperCase();
    }

    private List<Participacao> linhas(Documento d) {
        return banco.query(
                "select * from fre_participacao where id_documento=? order by upper(razao_social), id_sociedade",
                (rs, i) -> {
                    var origem = d.origem(rs.getString("arquivo_csv"), rs.getInt("numero_linha"));
                    return new Participacao(
                            new Sociedade(
                                    rs.getString("razao_social"),
                                    rs.getString("cnpj_sociedade"),
                                    rs.getString("documento_informado")),
                            rs.getString("tipo_sociedade"),
                            rs.getString("pais_sede"),
                            rs.getString("uf_sede"),
                            rs.getString("municipio_sede"),
                            rs.getString("possui_registro_cvm"),
                            FreServido.informado(rs.getBigDecimal("percentual"), "%", origem),
                            rs.getObject("data_valor_mercado", LocalDate.class),
                            FreServido.informado(rs.getBigDecimal("valor_mercado"), "R$", origem),
                            rs.getObject("data_valor_contabil", LocalDate.class),
                            FreServido.informado(rs.getBigDecimal("valor_contabil"), "R$", origem));
                },
                d.id());
    }

    // ---- cadeia ----

    /** De onde veio uma participação da cadeia. */
    record Ligacao(String fonte, Sociedade destino, FreServido.Origem origem) {}

    /**
     * Uma sociedade na árvore. {@code relacao}: {@code direta} (nível 1) ou {@code indireta}. {@code percentual} é o
     * declarado na ligação com o nível de cima; {@code efetiva} só existe na indireta (na direta, é o próprio
     * percentual). O caminho completo de cada indireta está em {@link PorSociedade}.
     */
    public record No(
            Sociedade sociedade,
            int nivel,
            String relacao,
            String fonte,
            Numero percentual,
            Numero efetiva,
            boolean temMais,
            List<No> participacoes) {}

    /**
     * Um caminho indireto até a sociedade. {@code primeiroElo}: {@code declarado}, {@code posicao-direta-na-investida}
     * ou {@code declarado-sobreposto} (ver {@link CadeiaSocietaria.Elo}); {@code observacao} explica os dois últimos.
     */
    public record Indireta(List<Sociedade> caminho, Numero efetiva, String primeiroElo, String observacao) {}

    /**
     * Uma sociedade alcançada pela cadeia: a participação direta declarada pela companhia (se houver), a posição
     * direta que a investida informa no FRE dela (se houver), as indiretas, e uma observação quando as fontes não
     * coincidem.
     */
    public record PorSociedade(
            Sociedade sociedade,
            Numero direta,
            Numero diretaNaPosicaoDaInvestida,
            List<Indireta> indiretas,
            Numero conferencia,
            String observacao) {}

    public record Recusa(List<Sociedade> caminho, Sociedade destino, Numero percentual, String motivo) {}

    public record Cadeia(
            FreServido.Companhia companhia,
            String metodo,
            FreServido.Versao vigente,
            int profundidade,
            List<No> participacoes,
            List<PorSociedade> porSociedade,
            List<Recusa> recusas,
            boolean truncada) {}

    public Optional<Cadeia> cadeia(String cnpjInformado, int profundidade) {
        var cnpj = FreServido.cnpj(cnpjInformado);
        var companhia = fre.companhia(cnpj);
        if (companhia.isEmpty()) return Optional.empty();
        var fonte = new FonteBanco();
        var posicoes = new HashMap<String, Numero>();
        var regra = CadeiaSocietaria.montar(cnpj, fonte, profundidade, investida -> {
            var p = posicoes.computeIfAbsent(
                    investida, k -> posicaoDiretaNaInvestida(cnpj, List.of(k)).get(k));
            return p == null ? null : p.valor();
        });
        var raiz = new Sociedade(companhia.get().nome(), cnpj, null);
        fonte.nomes.put(cnpj, raiz);
        var nos = regra.filhos().stream().map(n -> no(n, fonte)).toList();
        var recusas = regra.recusas().stream()
                .map(r -> new Recusa(
                        r.caminho().stream().map(fonte::sociedade).toList(),
                        r.aresta().origem().destino(),
                        FreServido.informado(
                                r.aresta().percentual(),
                                "%",
                                r.aresta().origem().origem()),
                        r.motivo().name()))
                .toList();
        var vigente = fre.vigentes(List.of(cnpj)).get(cnpj);
        return Optional.of(new Cadeia(
                companhia.get(),
                METODO_CADEIA,
                vigente == null ? null : vigente.comoVersao(),
                profundidade,
                nos,
                porSociedade(cnpj, regra, fonte),
                recusas,
                regra.truncada()));
    }

    private No no(CadeiaSocietaria.No<Ligacao> n, FonteBanco fonte) {
        var a = n.aresta();
        var percentual = FreServido.informado(a.percentual(), "%", a.origem().origem());
        Numero efetiva = null;
        if (n.nivel() > 1) efetiva = FreServido.calculado(n.efetiva(), "%", formula(n));
        return new No(
                a.origem().destino(),
                n.nivel(),
                n.nivel() == 1 ? "direta" : "indireta",
                a.origem().fonte(),
                percentual,
                efetiva,
                n.temMais(),
                n.filhos().stream().map(f -> no(f, fonte)).toList());
    }

    private List<PorSociedade> porSociedade(String raiz, CadeiaSocietaria.Cadeia<Ligacao> regra, FonteBanco fonte) {
        var diretas = new LinkedHashMap<String, CadeiaSocietaria.No<Ligacao>>();
        var indiretas = new LinkedHashMap<String, List<CadeiaSocietaria.No<Ligacao>>>();
        var pilha = new ArrayList<>(regra.filhos());
        while (!pilha.isEmpty()) {
            var n = pilha.removeFirst();
            var chave = n.aresta().destino();
            if (n.nivel() == 1) diretas.putIfAbsent(chave, n);
            else indiretas.computeIfAbsent(chave, k -> new ArrayList<>()).add(n);
            pilha.addAll(n.filhos());
        }
        var chaves = new ArrayList<String>(diretas.keySet());
        for (var k : indiretas.keySet()) if (!chaves.contains(k)) chaves.add(k);
        var naInvestida = posicaoDiretaNaInvestida(raiz, chaves);
        var resultado = new ArrayList<PorSociedade>();
        for (var k : chaves) {
            var d = diretas.get(k);
            var direta = d == null
                    ? null
                    : FreServido.informado(
                            d.aresta().percentual(), "%", d.aresta().origem().origem());
            var lista = indiretas.getOrDefault(k, List.of()).stream()
                    .map(n -> new Indireta(
                            n.caminho().stream().map(fonte::sociedade).toList(),
                            FreServido.calculado(n.efetiva(), "%", formula(n)),
                            elo(n.primeiroElo()),
                            observacaoDoElo(n, fonte)))
                    .toList();
            var posicao = naInvestida.get(k);
            Numero conferencia = null;
            String observacao = null;
            if (posicao != null && !lista.isEmpty()) {
                var soma = posicao.valor();
                var formula = new StringBuilder(FreServido.texto(posicao.valor()) + " (direta, na investida)");
                for (var i : lista) {
                    soma = soma == null || i.efetiva().valor() == null
                            ? null
                            : soma.add(i.efetiva().valor());
                    formula.append(" + ").append(FreServido.texto(i.efetiva().valor()));
                }
                conferencia = FreServido.calculado(soma, "%", formula + " (conferência: direta + indiretas)");
            }
            if (direta != null
                    && posicao != null
                    && direta.valor() != null
                    && posicao.valor() != null
                    && direta.valor().compareTo(posicao.valor()) != 0) {
                observacao = "O percentual declarado pela companhia (" + FreServido.texto(direta.valor())
                        + ", FRE entregue em " + data(direta.origem().entregaEm())
                        + ") é diferente da posição direta que a investida informa no FRE dela ("
                        + FreServido.texto(posicao.valor()) + ", FRE entregue em "
                        + data(posicao.origem().entregaEm()) + ")."
                        + (conferencia != null && conferencia.valor() != null
                                ? " A soma da posição direta com as participações indiretas calculadas é "
                                        + FreServido.texto(conferencia.valor()) + " (cálculo)."
                                : "");
            }
            var s = d != null
                    ? d.aresta().origem().destino()
                    : indiretas.get(k).getFirst().aresta().origem().destino();
            resultado.add(new PorSociedade(s, direta, posicao, lista, conferencia, observacao));
        }
        return resultado;
    }

    private static String formula(CadeiaSocietaria.No<Ligacao> n) {
        return n.percentuais().stream().map(FreServido::texto).collect(Collectors.joining(" × "))
                + " (produto dos percentuais do caminho)";
    }

    private static String elo(CadeiaSocietaria.Elo e) {
        return switch (e) {
            case DECLARADO -> "declarado";
            case POSICAO_DIRETA_NA_INVESTIDA -> "posicao-direta-na-investida";
            case DECLARADO_SOBREPOSTO -> "declarado-sobreposto";
        };
    }

    private static String observacaoDoElo(CadeiaSocietaria.No<Ligacao> n, FonteBanco fonte) {
        var primeira = fonte.sociedade(n.caminho().get(1)).nome();
        return switch (n.primeiroElo()) {
            case DECLARADO -> null;
            case POSICAO_DIRETA_NA_INVESTIDA ->
                "O primeiro elo (" + FreServido.texto(n.percentuais().getFirst())
                        + ") é a posição direta que " + primeira
                        + " informa no FRE dela. O percentual declarado pela companhia para " + primeira
                        + " já inclui a parte que passa por outro caminho, que aparece separado.";
            case DECLARADO_SOBREPOSTO ->
                "O primeiro elo é o percentual declarado pela companhia para " + primeira
                        + ", que também é alcançada por outro caminho; a posição direta não foi informada. Esta"
                        + " participação efetiva pode incluir a mesma parte que a dos outros caminhos: as duas não são"
                        + " independentes.";
        };
    }

    private static String data(LocalDate d) {
        return d.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }

    /** A linha da posição acionária vigente de cada investida em que a raiz aparece como acionista direto. */
    private Map<String, Numero> posicaoDiretaNaInvestida(String raiz, List<String> investidas) {
        var cnpjs = investidas.stream().filter(k -> k.matches("[0-9]{14}")).toList();
        var vigentes = fre.vigentes(cnpjs);
        var resultado = new HashMap<String, Numero>();
        for (var d : vigentes.values()) {
            banco.query(
                    """
                select percentual_total, arquivo_csv, linhas from fre_posicao_acionaria
                where id_documento=? and id_acionista_pai is null and tipo='PJ' and cnpj=?
                order by chave
                """,
                    rs -> {
                        var linhas = (Integer[]) rs.getArray("linhas").getArray();
                        resultado.putIfAbsent(
                                d.cnpj(),
                                FreServido.informado(
                                        rs.getBigDecimal("percentual_total"),
                                        "%",
                                        d.origem(rs.getString("arquivo_csv"), List.of(linhas))));
                    },
                    d.id(),
                    raiz);
        }
        return resultado;
    }

    /**
     * As participações de cada sociedade, lidas do banco sob demanda. Sociedade com FRE: as que ela declara no FRE
     * vigente. Sem FRE: as linhas em que ela é acionista direto na posição acionária vigente de outras companhias.
     */
    private final class FonteBanco implements CadeiaSocietaria.Fonte<Ligacao> {
        final Map<String, Sociedade> nomes = new HashMap<>();
        private final Map<String, List<CadeiaSocietaria.Aresta<Ligacao>>> cache = new HashMap<>();

        Sociedade sociedade(String chave) {
            return nomes.getOrDefault(chave, new Sociedade(chave, null, null));
        }

        @Override
        public List<CadeiaSocietaria.Aresta<Ligacao>> de(String chave) {
            return cache.computeIfAbsent(chave, this::buscar);
        }

        private List<CadeiaSocietaria.Aresta<Ligacao>> buscar(String chave) {
            if (!chave.matches("[0-9]{14}")) return List.of();
            var vigente = fre.vigentes(List.of(chave)).get(chave);
            var arestas = new ArrayList<CadeiaSocietaria.Aresta<Ligacao>>();
            if (vigente != null) {
                banco.query(
                        "select * from fre_participacao where id_documento=? order by upper(razao_social), id_sociedade",
                        rs -> {
                            var cnpj = rs.getString("cnpj_sociedade");
                            var s = new Sociedade(
                                    rs.getString("razao_social"), cnpj, rs.getString("documento_informado"));
                            var destino =
                                    cnpj != null ? cnpj : "sem-cnpj:" + vigente.id() + ":" + rs.getLong("id_sociedade");
                            nomes.putIfAbsent(destino, s);
                            arestas.add(new CadeiaSocietaria.Aresta<>(
                                    destino,
                                    rs.getBigDecimal("percentual"),
                                    new Ligacao(
                                            FONTE_DECLARADA,
                                            s,
                                            vigente.origem(rs.getString("arquivo_csv"), rs.getInt("numero_linha")))));
                        },
                        vigente.id());
                return arestas;
            }
            var candidatas = banco.queryForList(
                    """
                select distinct e.cnpj from fre_posicao_acionaria p join fre_entrega e using (id_documento)
                where p.cnpj=? and p.id_acionista_pai is null and p.tipo='PJ'
                """,
                    String.class,
                    chave);
            for (var d : fre.vigentes(candidatas).values()) {
                banco.query(
                        """
                    select percentual_total, arquivo_csv, linhas from fre_posicao_acionaria
                    where id_documento=? and cnpj=? and id_acionista_pai is null and tipo='PJ' order by chave
                    """,
                        rs -> {
                            var s = new Sociedade(d.denominacao(), d.cnpj(), null);
                            nomes.putIfAbsent(d.cnpj(), s);
                            var linhas = (Integer[]) rs.getArray("linhas").getArray();
                            arestas.add(new CadeiaSocietaria.Aresta<>(
                                    d.cnpj(),
                                    rs.getBigDecimal("percentual_total"),
                                    new Ligacao(
                                            FONTE_POSICAO, s, d.origem(rs.getString("arquivo_csv"), List.of(linhas)))));
                        },
                        d.id(),
                        chave);
            }
            arestas.sort(java.util.Comparator.comparing(
                    a -> a.origem().destino().nome().toUpperCase()));
            return arestas;
        }
    }
}
