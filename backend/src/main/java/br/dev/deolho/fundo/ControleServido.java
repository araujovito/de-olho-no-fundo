package br.dev.deolho.fundo;

import br.dev.deolho.fundo.FreServido.Documento;
import br.dev.deolho.fundo.FreServido.Numero;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Serve a posição acionária, o capital social e a distribuição do capital do FRE vigente, com o histórico dos
 * acionistas diretos por versão. Pessoa jurídica aparece pelo nome; pessoa física, só somada por nível (quantidade de
 * pessoas e somas por classe), sem nome nem CPF, que nem chegam ao banco.
 */
@Service
class ControleServido {
    static final String CRITERIO =
            "Posição acionária, capital social e distribuição do capital declarados no Formulário de Referência (FRE)"
                    + " da CVM, versão vigente (a mais recente com conteúdo). Pessoas jurídicas pelo nome; pessoas"
                    + " físicas somadas por acionista de cima, com a quantidade de pessoas e a soma das ações e dos"
                    + " percentuais de cada classe (ordinárias, preferenciais e total), sem nome nem CPF. A composição"
                    + " de um acionista pessoa física não é mostrada. Os percentuais de uma composição são do capital"
                    + " do acionista de cima, como a CVM pede.";
    static final String PESSOAS_FISICAS = "Pessoas físicas (somadas)";

    private final JdbcTemplate banco;
    private final FreServido fre;

    ControleServido(JdbcTemplate banco, FreServido fre) {
        this.banco = banco;
        this.fre = fre;
    }

    public record Acoes(Numero quantidade, Numero percentual) {}

    /**
     * Um acionista. {@code tipo}: {@code pj}, {@code pessoas-fisicas}, {@code outros} ou {@code tesouraria}. Em
     * {@code pessoas-fisicas}, {@code nome} é um rótulo fixo, {@code pessoas} é quantas foram somadas e
     * {@code controladores} e {@code participantesAcordo} contam pessoas; nos outros tipos valem 0 ou 1.
     */
    public record Acionista(
            String tipo,
            String nome,
            String cnpj,
            int pessoas,
            Acoes ordinarias,
            Acoes preferenciais,
            Acoes total,
            int controladores,
            int participantesAcordo,
            LocalDate dataUltimaAlteracao,
            FreServido.Origem origem,
            List<Acionista> composicao) {}

    public record Classe(String classe, Numero quantidade) {}

    public record Capital(
            String tipo,
            LocalDate dataAutorizacao,
            Numero valor,
            String prazoIntegralizacao,
            Numero ordinarias,
            Numero preferenciais,
            Numero total,
            List<Classe> classesPreferenciais) {}

    public record Distribuicao(
            Numero acionistasPessoaFisica,
            Numero acionistasPessoaJuridica,
            Numero investidoresInstitucionais,
            Acoes ordinariasEmCirculacao,
            Acoes preferenciaisEmCirculacao,
            Acoes totalEmCirculacao,
            LocalDate dataUltimaAssembleia) {}

    /** Os acionistas diretos numa versão (sem a composição de cada um). */
    public record Retrato(FreServido.Versao versao, List<Acionista> acionistasDiretos) {}

    public record Controle(
            FreServido.Companhia companhia,
            String criterio,
            FreServido.Versao vigente,
            List<Acionista> acionistas,
            int linhasAbaixoDePessoaFisicaNaoMostradas,
            List<Capital> capitalSocial,
            Distribuicao distribuicao,
            List<FreServido.Versao> versoes,
            List<Retrato> historico) {}

    public Optional<Controle> controle(String cnpjInformado) {
        var cnpj = FreServido.cnpj(cnpjInformado);
        var companhia = fre.companhia(cnpj);
        if (companhia.isEmpty()) return Optional.empty();
        var documentos = fre.documentos(cnpj);
        var versoes = fre.versoes(cnpj);
        if (documentos.isEmpty())
            return Optional.of(
                    new Controle(companhia.get(), CRITERIO, null, List.of(), 0, List.of(), null, versoes, List.of()));
        var vigente = documentos.getLast();
        var historico = new ArrayList<Retrato>();
        for (var d : documentos) {
            var diretos = acionistas(d).stream()
                    .map(a -> new Acionista(
                            a.tipo(),
                            a.nome(),
                            a.cnpj(),
                            a.pessoas(),
                            a.ordinarias(),
                            a.preferenciais(),
                            a.total(),
                            a.controladores(),
                            a.participantesAcordo(),
                            a.dataUltimaAlteracao(),
                            a.origem(),
                            List.of()))
                    .toList();
            historico.add(new Retrato(d.comoVersao(), diretos));
        }
        var abaixo = banco.queryForObject(
                "select linhas_abaixo_de_pessoa_fisica from fre_documento where id_documento=?",
                Integer.class,
                vigente.id());
        return Optional.of(new Controle(
                companhia.get(),
                CRITERIO,
                vigente.comoVersao(),
                acionistas(vigente),
                abaixo,
                capital(vigente),
                distribuicao(vigente),
                versoes,
                historico));
    }

    private record Linha(Long id, Long pai, Acionista acionista) {}

    /** A árvore da posição acionária do documento: acionistas diretos, cada um com a sua composição. */
    private List<Acionista> acionistas(Documento d) {
        var linhas = banco.query(
                """
            select * from fre_posicao_acionaria where id_documento=?
            order by linhas[1]
            """,
                (rs, i) -> {
                    var tipo = rs.getString("tipo");
                    var linhasCsv = List.of((Integer[]) rs.getArray("linhas").getArray());
                    var origem = d.origem(rs.getString("arquivo_csv"), linhasCsv);
                    var pf = tipo.equals("PESSOAS_FISICAS");
                    // a linha de pessoas físicas soma várias linhas do FRE: é cálculo, com as linhas na origem
                    var pessoas = rs.getInt("pessoas");
                    var soma = pf && linhasCsv.size() > 1
                            ? "soma de " + linhasCsv.size()
                                    + " linhas de pessoas físicas do FRE (os números das linhas estão na origem)"
                            : null;
                    return new Linha(
                            (Long) rs.getObject("id_acionista"),
                            (Long) rs.getObject("id_acionista_pai"),
                            new Acionista(
                                    tipo.toLowerCase().replace('_', '-'),
                                    pf ? PESSOAS_FISICAS : rs.getString("nome"),
                                    rs.getString("cnpj"),
                                    pessoas,
                                    acoes(
                                            rs.getBigDecimal("quantidade_ordinarias"),
                                            rs.getBigDecimal("percentual_ordinarias"),
                                            origem,
                                            soma),
                                    acoes(
                                            rs.getBigDecimal("quantidade_preferenciais"),
                                            rs.getBigDecimal("percentual_preferenciais"),
                                            origem,
                                            soma),
                                    acoes(
                                            rs.getBigDecimal("quantidade_total"),
                                            rs.getBigDecimal("percentual_total"),
                                            origem,
                                            soma),
                                    rs.getInt("controladores"),
                                    rs.getInt("participantes_acordo"),
                                    rs.getObject("data_ultima_alteracao", LocalDate.class),
                                    origem,
                                    List.of()));
                },
                d.id());
        var filhos = new HashMap<Long, List<Linha>>();
        var raiz = new ArrayList<Linha>();
        var ids = new HashMap<Long, Linha>();
        for (var l : linhas) if (l.id() != null) ids.put(l.id(), l);
        for (var l : linhas) {
            if (l.pai() == null || !ids.containsKey(l.pai())) raiz.add(l);
            else filhos.computeIfAbsent(l.pai(), k -> new ArrayList<>()).add(l);
        }
        return raiz.stream().map(l -> arvore(l, filhos, 0)).toList();
    }

    private static Acionista arvore(Linha l, Map<Long, List<Linha>> filhos, int profundidade) {
        var a = l.acionista();
        if (l.id() == null || profundidade > 50) return a;
        var composicao = filhos.getOrDefault(l.id(), List.of()).stream()
                .map(f -> arvore(f, filhos, profundidade + 1))
                .toList();
        return new Acionista(
                a.tipo(),
                a.nome(),
                a.cnpj(),
                a.pessoas(),
                a.ordinarias(),
                a.preferenciais(),
                a.total(),
                a.controladores(),
                a.participantesAcordo(),
                a.dataUltimaAlteracao(),
                a.origem(),
                composicao);
    }

    private static Acoes acoes(java.math.BigDecimal quantidade, java.math.BigDecimal percentual, FreServido.Origem o) {
        return acoes(quantidade, percentual, o, null);
    }

    /** Com {@code soma} (fórmula), os dois números são cálculo e mantêm as linhas somadas na origem. */
    private static Acoes acoes(
            java.math.BigDecimal quantidade, java.math.BigDecimal percentual, FreServido.Origem o, String soma) {
        if (soma == null)
            return new Acoes(FreServido.informado(quantidade, "ações", o), FreServido.informado(percentual, "%", o));
        return new Acoes(
                FreServido.calculado(quantidade, "ações", soma, o), FreServido.calculado(percentual, "%", soma, o));
    }

    private List<Capital> capital(Documento d) {
        var classes = new HashMap<Long, List<Classe>>();
        banco.query(
                "select * from fre_capital_social_classe where id_documento=? order by numero_linha",
                rs -> {
                    classes.computeIfAbsent(rs.getLong("id_capital_social"), k -> new ArrayList<>())
                            .add(new Classe(
                                    rs.getString("classe"),
                                    FreServido.informado(
                                            rs.getBigDecimal("quantidade"),
                                            "ações",
                                            d.origem(rs.getString("arquivo_csv"), rs.getInt("numero_linha")))));
                },
                d.id());
        return banco.query(
                "select * from fre_capital_social where id_documento=? order by numero_linha",
                (rs, i) -> {
                    var o = d.origem(rs.getString("arquivo_csv"), rs.getInt("numero_linha"));
                    return new Capital(
                            rs.getString("tipo_capital"),
                            rs.getObject("data_autorizacao", LocalDate.class),
                            FreServido.informado(rs.getBigDecimal("valor"), "R$", o),
                            rs.getString("prazo_integralizacao"),
                            FreServido.informado(rs.getBigDecimal("quantidade_ordinarias"), "ações", o),
                            FreServido.informado(rs.getBigDecimal("quantidade_preferenciais"), "ações", o),
                            FreServido.informado(rs.getBigDecimal("quantidade_total"), "ações", o),
                            classes.getOrDefault(rs.getLong("id_capital_social"), List.of()));
                },
                d.id());
    }

    private Distribuicao distribuicao(Documento d) {
        return banco
                .query(
                        "select * from fre_distribuicao_capital where id_documento=?",
                        (rs, i) -> {
                            var o = d.origem(rs.getString("arquivo_csv"), rs.getInt("numero_linha"));
                            return new Distribuicao(
                                    FreServido.informado(rs.getBigDecimal("acionistas_pessoa_fisica"), "acionistas", o),
                                    FreServido.informado(
                                            rs.getBigDecimal("acionistas_pessoa_juridica"), "acionistas", o),
                                    FreServido.informado(
                                            rs.getBigDecimal("investidores_institucionais"), "acionistas", o),
                                    acoes(
                                            rs.getBigDecimal("ordinarias_circulacao"),
                                            rs.getBigDecimal("percentual_ordinarias_circulacao"),
                                            o),
                                    acoes(
                                            rs.getBigDecimal("preferenciais_circulacao"),
                                            rs.getBigDecimal("percentual_preferenciais_circulacao"),
                                            o),
                                    acoes(
                                            rs.getBigDecimal("total_circulacao"),
                                            rs.getBigDecimal("percentual_total_circulacao"),
                                            o),
                                    rs.getObject("data_ultima_assembleia", LocalDate.class));
                        },
                        d.id())
                .stream()
                .findFirst()
                .orElse(null);
    }
}
