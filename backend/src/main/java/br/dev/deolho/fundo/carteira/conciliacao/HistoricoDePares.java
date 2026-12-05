package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.conciliacao.ResultadoConciliacao.ConcordanciaHistorico;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha;
import java.text.Normalizer;
import java.time.YearMonth;
import java.util.*;

/**
 * Pares de trimestres já conciliados, para a conciliação do trimestre seguinte usar como evidência. Imutável e sem
 * banco: quem chama monta o histórico com {@link #com(ResultadoConciliacao)}, na ordem dos trimestres, e o entrega
 * a {@link MotorConciliacao#conciliar}. A ordem é verificada: um resultado só entra depois dos que já estão, e o
 * motor recusa histórico com trimestre igual ou posterior ao que está conciliando.
 *
 * <p>Cada registro liga um devedor do relatório ao {@link IdentificadorEstavel} da posição da CDA. O devedor é
 * comparado pelo nome normalizado (sem acento, sem caixa, só letras e dígitos): é o único nome que existe, e é o
 * relatório da mesma gestora que o escreve a cada trimestre. A CDA entra só pelo identificador, nunca pelo nome.
 *
 * <p>Como evidência, ela só desempata (ver {@link MotorConciliacao}); o valor continua decidindo tudo o que decide.
 */
public final class HistoricoDePares {
    private static final HistoricoDePares VAZIO = new HistoricoDePares(List.of());

    /** Um par de um trimestre anterior. */
    public record Registro(YearMonth competencia, String devedor, IdentificadorEstavel identificador, String caminho) {
        String chaveDevedor() {
            return normalizar(devedor);
        }
    }

    /** O que o histórico diz de um par candidato, e qual registro diz. */
    record Avaliacao(ConcordanciaHistorico concordancia, List<Registro> registros) {
        static final Avaliacao SEM = new Avaliacao(ConcordanciaHistorico.SEM_HISTORICO, List.of());

        int pontos() {
            return switch (concordancia) {
                case CONFIRMA -> 1;
                case SEM_HISTORICO -> 0;
                case CONTRARIA -> -1;
            };
        }
    }

    private final List<Registro> registros;
    /** As linhas do relatório de cada registro (página e retângulo em {@link Linha#origem()}): a proveniência. */
    private final Map<Registro, List<Linha>> linhas;

    private HistoricoDePares(List<Registro> registros) {
        this(registros, Map.of());
    }

    private HistoricoDePares(List<Registro> registros, Map<Registro, List<Linha>> linhas) {
        this.registros = List.copyOf(registros);
        this.linhas = Map.copyOf(linhas);
    }

    public static HistoricoDePares vazio() {
        return VAZIO;
    }

    /** Este histórico mais os pares de {@code resultado}, que precisa ser de trimestre posterior a todos os daqui. */
    public HistoricoDePares com(ResultadoConciliacao resultado) {
        var competencia = resultado.competencia();
        ultimaCompetencia().ifPresent(ultima -> {
            if (!competencia.isAfter(ultima))
                throw new IllegalArgumentException("o histórico vai até " + ultima + "; " + competencia
                        + " precisa ser posterior (os trimestres entram em ordem)");
        });
        var novos = new ArrayList<>(registros);
        var novasLinhas = new HashMap<>(linhas);
        for (var par : resultado.pares()) {
            var id = IdentificadorEstavel.de(par.posicao());
            if (id.isEmpty()) continue;
            for (var linha : par.linhas()) {
                var registro = new Registro(
                        competencia,
                        linha.devedor().orElseThrow(),
                        id.get(),
                        par.posicao().caminho());
                if (!novasLinhas.containsKey(registro)) novos.add(registro);
                novasLinhas.merge(registro, List.of(linha), (a, b) -> {
                    var juntas = new ArrayList<>(a);
                    juntas.addAll(b);
                    return List.copyOf(juntas);
                });
            }
        }
        return new HistoricoDePares(novos, novasLinhas);
    }

    /**
     * As linhas do relatório daquele trimestre que deram origem ao registro, na ordem do documento: a proveniência
     * do lado antigo no livro de divergências. Vazio se o registro não é deste histórico.
     */
    public List<Linha> linhasDe(Registro registro) {
        return linhas.getOrDefault(registro, List.of());
    }

    public List<Registro> registros() {
        return registros;
    }

    public boolean estaVazio() {
        return registros.isEmpty();
    }

    public Optional<YearMonth> ultimaCompetencia() {
        return registros.stream().map(Registro::competencia).max(Comparator.naturalOrder());
    }

    /**
     * O que o histórico anterior a {@code atual} diz do par devedor ↔ identificador.
     *
     * <ol>
     *   <li>CONFIRMA se, no trimestre mais recente em que o devedor aparece, ele estava ligado a este
     *       identificador.</li>
     *   <li>CONTRARIA se, no trimestre mais recente em que o identificador aparece, ele estava ligado só a outros
     *       devedores: a mesma posição, outro nome.</li>
     *   <li>Senão, SEM_HISTORICO. Inclui o devedor que aparece ligado a uma posição nova: o mesmo devedor pode
     *       ganhar outro título (Minerva em set/2026 tem três títulos novos e continua com o antigo), e a posição
     *       antiga pode ter vencido ou sido vendida. Isso é a carteira mudando, não indício de par errado; o par
     *       errado aparece pelo outro lado, quando a posição dele fica com outro devedor (regra 2).</li>
     * </ol>
     */
    Avaliacao avaliar(YearMonth atual, String devedor, Optional<IdentificadorEstavel> identificador) {
        if (registros.isEmpty() || identificador.isEmpty()) return Avaliacao.SEM;
        var chave = normalizar(devedor);
        var id = identificador.get().chave();
        var doDevedor = maisRecente(atual, r -> r.chaveDevedor().equals(chave));
        var mesmos = doDevedor.stream()
                .filter(r -> r.identificador().chave().equals(id))
                .toList();
        if (!mesmos.isEmpty()) return new Avaliacao(ConcordanciaHistorico.CONFIRMA, mesmos);
        var doIdentificador = maisRecente(atual, r -> r.identificador().chave().equals(id));
        if (!doIdentificador.isEmpty()
                && doIdentificador.stream().noneMatch(r -> r.chaveDevedor().equals(chave)))
            return new Avaliacao(ConcordanciaHistorico.CONTRARIA, doIdentificador);
        return Avaliacao.SEM;
    }

    /**
     * Devedores ligados ao identificador no trimestre imediatamente anterior a {@code atual} que está no histórico,
     * se o identificador aparece nele. Vazio se o histórico não tem trimestre anterior ou o identificador não aparece.
     */
    List<Registro> noTrimestreAnterior(YearMonth atual, IdentificadorEstavel identificador) {
        var anterior = registros.stream()
                .map(Registro::competencia)
                .filter(c -> c.isBefore(atual))
                .max(Comparator.naturalOrder());
        if (anterior.isEmpty()) return List.of();
        return registros.stream()
                .filter(r -> r.competencia().equals(anterior.get()))
                .filter(r -> r.identificador().chave().equals(identificador.chave()))
                .toList();
    }

    private List<Registro> maisRecente(YearMonth atual, java.util.function.Predicate<Registro> filtro) {
        var candidatos = registros.stream()
                .filter(r -> r.competencia().isBefore(atual))
                .filter(filtro)
                .toList();
        var ultima = candidatos.stream().map(Registro::competencia).max(Comparator.naturalOrder());
        return ultima.map(u -> candidatos.stream()
                        .filter(r -> r.competencia().equals(u))
                        .toList())
                .orElse(List.of());
    }

    /** "FIAGRO Ponto Rural", "Fiagro  Ponto-Rural" e "fiagro ponto rural" viram "fiagropontorural". */
    static String normalizar(String nome) {
        return Normalizer.normalize(nome, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof HistoricoDePares h && h.registros.equals(registros);
    }

    @Override
    public int hashCode() {
        return registros.hashCode();
    }

    @Override
    public String toString() {
        return "HistoricoDePares"
                + registros.stream().map(Registro::competencia).distinct().toList();
    }
}
