package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.Demonstracao;
import br.dev.deolho.fundo.companhia.Indicador;
import br.dev.deolho.fundo.companhia.Plano;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava e serve a camada larga trimestral (ITR), com as regras de gravação da DFP ({@link Companhias}): mesma versão
 * com o mesmo conteúdo não é gravada de novo; com conteúdo diferente, a importação falha sem sobrescrever; uma versão
 * nova entra ao lado da antiga e passa a ser a vigente.
 */
@Service
class CompanhiasTrimestrais {
    private final JdbcTemplate banco;
    private final Companhias companhias;

    CompanhiasTrimestrais(JdbcTemplate banco, Companhias companhias) {
        this.banco = banco;
        this.companhias = companhias;
    }

    /** Início e fim de um período da DRE; o fim é sempre a data de referência do ITR. */
    public record Periodo(LocalDate inicio, LocalDate fim) {}

    /**
     * Um trimestre, na versão vigente. {@code numeros} tem os sete números da camada larga, como na DFP: os do balanço
     * na data de referência e receita e lucro dos três meses ({@code periodoTrimestre}). {@code acumulado} tem receita
     * e lucro do início do exercício até a data de referência ({@code periodoAcumulado}).
     */
    public record Trimestre(
            LocalDate dataReferencia,
            int versao,
            LocalDate dataEntrega,
            long idDocumento,
            String linkDocumento,
            String base,
            String motivoBase,
            String plano,
            Periodo periodoTrimestre,
            Periodo periodoAcumulado,
            String fonteUrl,
            String arquivoSha256,
            OffsetDateTime coletadoEm,
            List<Companhias.NumeroServido> numeros,
            List<Companhias.NumeroServido> acumulado,
            List<Companhias.CalculoServido> calculos,
            List<Companhias.VersaoEntregue> versoesEntregues) {}

    public record Trimestres(Companhias.Companhia companhia, List<Trimestre> trimestres) {}

    /** Devolve quantas versões novas foram gravadas. */
    @Transactional
    public int gravarItr(CompanhiasCvm.LoteItr lote) {
        var coleta = lote.coleta().atOffset(ZoneOffset.UTC);
        var fonte = lote.fonte().toString();
        companhias.gravarEntregas("itr_entrega", lote.entregas(), fonte, lote.sha256(), coleta);
        int novas = 0;
        for (var t : lote.camadas()) {
            var c = t.camada();
            var conteudo = CsvCvm.sha256(t.conteudo().getBytes(StandardCharsets.UTF_8));
            var atual = banco.queryForList(
                    "select conteudo_sha256 from itr_camada_larga where cnpj=? and data_referencia=? and versao=?",
                    String.class,
                    c.cnpj(),
                    c.dataReferencia(),
                    c.versao());
            if (!atual.isEmpty()) {
                if (!atual.getFirst().equals(conteudo))
                    throw new IllegalStateException("Versão existente com valores diferentes: " + c.cnpj() + " "
                            + c.dataReferencia() + " v" + c.versao());
                continue;
            }
            banco.update(
                    """
                insert into itr_camada_larga(cnpj,data_referencia,versao,base,motivo_base,plano,inicio_trimestre,
                    inicio_acumulado,conteudo_sha256,fonte_url,arquivo_sha256,coletado_em)
                values (?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    c.cnpj(),
                    c.dataReferencia(),
                    c.versao(),
                    c.base().name(),
                    c.motivoBase(),
                    c.plano().name(),
                    t.periodos().inicioTrimestre(),
                    t.periodos().inicioAcumulado(),
                    conteudo,
                    fonte,
                    lote.sha256(),
                    coleta);
            var linhas = new ArrayList<Object[]>();
            for (var n : c.numeros().entrySet())
                linhas.add(comPeriodo(
                        companhias.linhaNumero(c, n.getKey(), n.getValue()),
                        n.getKey().demonstracao() == Demonstracao.DRE ? "TRIMESTRE" : "SALDO"));
            for (var n : t.acumulado().entrySet())
                linhas.add(comPeriodo(companhias.linhaNumero(c, n.getKey(), n.getValue()), "ACUMULADO"));
            banco.batchUpdate(
                    """
                insert into itr_numero(cnpj,data_referencia,versao,indicador,situacao,codigo_conta,descricao_conta,
                    valor_informado,escala,valor_reais,arquivo_csv,numero_linha,linhas_repetidas,motivo,periodo)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    linhas);
            novas++;
        }
        return novas;
    }

    private static Object[] comPeriodo(Object[] linha, String periodo) {
        var com = Arrays.copyOf(linha, linha.length + 1);
        com[linha.length] = periodo;
        return com;
    }

    /** Os trimestres da companhia, por data de referência, cada um na versão vigente, com as versões entregues. */
    public Optional<Trimestres> trimestres(String cnpjInformado) {
        var companhia = companhias.companhia(cnpjInformado);
        if (companhia.isEmpty()) return Optional.empty();
        var cnpj = companhia.get().cnpj();
        var numeros = new HashMap<String, List<Companhias.NumeroServido>>();
        banco.query(
                "select * from itr_numero where cnpj=? order by data_referencia, versao",
                rs -> {
                    var chave = rs.getObject("data_referencia", LocalDate.class) + "|" + rs.getInt("versao") + "|"
                            + (rs.getString("periodo").equals("ACUMULADO") ? "A" : "T");
                    numeros.computeIfAbsent(chave, k -> new ArrayList<>()).add(Companhias.numero(rs));
                },
                cnpj);
        var entregas = new HashMap<LocalDate, List<Companhias.VersaoEntregue>>();
        banco.query(
                "select * from itr_entrega where cnpj=? order by data_referencia, versao",
                rs -> {
                    entregas.computeIfAbsent(rs.getObject("data_referencia", LocalDate.class), k -> new ArrayList<>())
                            .add(new Companhias.VersaoEntregue(
                                    rs.getInt("versao"),
                                    rs.getObject("data_entrega", LocalDate.class),
                                    rs.getLong("id_documento"),
                                    rs.getString("link_documento")));
                },
                cnpj);
        var trimestres = banco.query(
                """
            select distinct on (data_referencia) * from itr_camada_larga where cnpj=?
            order by data_referencia, versao desc
            """,
                (rs, i) -> {
                    var referencia = rs.getObject("data_referencia", LocalDate.class);
                    var versao = rs.getInt("versao");
                    var versoes = entregas.getOrDefault(referencia, List.of());
                    var vigente = versoes.stream()
                            .filter(v -> v.versao() == versao)
                            .findFirst()
                            .orElseThrow();
                    var doTrimestre = ordenados(numeros.get(referencia + "|" + versao + "|T"));
                    var plano = Plano.valueOf(rs.getString("plano"));
                    return new Trimestre(
                            referencia,
                            versao,
                            vigente.dataEntrega(),
                            vigente.idDocumento(),
                            vigente.linkDocumento(),
                            rs.getString("base"),
                            rs.getString("motivo_base"),
                            plano.name(),
                            periodo(rs.getObject("inicio_trimestre", LocalDate.class), referencia),
                            periodo(rs.getObject("inicio_acumulado", LocalDate.class), referencia),
                            rs.getString("fonte_url"),
                            rs.getString("arquivo_sha256"),
                            rs.getObject("coletado_em", OffsetDateTime.class),
                            doTrimestre,
                            ordenados(numeros.get(referencia + "|" + versao + "|A")),
                            Companhias.calculos(plano, doTrimestre),
                            versoes);
                },
                cnpj);
        return Optional.of(new Trimestres(companhia.get(), trimestres));
    }

    private static Periodo periodo(LocalDate inicio, LocalDate fim) {
        return inicio == null ? null : new Periodo(inicio, fim);
    }

    private static List<Companhias.NumeroServido> ordenados(List<Companhias.NumeroServido> numeros) {
        var lista = new ArrayList<>(numeros == null ? List.<Companhias.NumeroServido>of() : numeros);
        lista.sort(Comparator.comparing(n -> Indicador.valueOf(n.indicador())));
        return List.copyOf(lista);
    }
}
