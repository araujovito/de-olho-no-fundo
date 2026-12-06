package br.dev.deolho.fundo.lookthrough;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.cda.CarteiraCda;
import br.dev.deolho.fundo.carteira.cda.LeitorCda;
import br.dev.deolho.fundo.carteira.conciliacao.MotorConciliacao;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.Fonte;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.Ligacoes;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.LinhaDevedor;
import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.Motivo;
import br.dev.deolho.fundo.carteira.relatorio.ExtratorRelatorioGerencial;
import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial;
import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.*;

/**
 * Para cada fundo investido aberto pelo <i>look-through</i>, o que se sabe dos devedores dele, a partir do diretório
 * da coleta (sem rede): a listagem guardada diz se há Relatório Gerencial ativo na competência da CDA usada; o
 * manifesto diz se ele foi coletado; o perfil da gestora, se ele pode ser lido. Lido, passa pela autoverificação
 * (soma das linhas = TOTAL; TOTAL = PL da CDA do investido) e é conciliado com a CDA pelo mesmo motor e com as mesmas
 * tolerâncias do RURA11.
 *
 * <p>Qualquer passo que falhe devolve {@link Fonte.SemDevedor} com o motivo: a indireta do fundo fica só até o
 * emissor. Nunca se inventa devedor: sem relatório lido e conciliado, não há linha de devedor.
 */
public final class DevedoresDosInvestidos {
    public static final String TIPO_RELATORIO = "Relatório Gerencial";

    /**
     * Perfil de leitura do Relatório Gerencial por fundo investido (CNPJ). Um perfil entra aqui só depois de montado
     * e conferido num relatório real da gestora. Vazio: na coleta de 05/12/2026 nenhum dos fundos investidos pelo
     * RURA11 tem Relatório Gerencial no Fundos.NET (docs/lookthrough.md), e não há layout a conferir.
     */
    public static final Map<String, PerfilTabela> PERFIS_REGISTRADOS = Map.of();

    private final ArquivoLocalFundosNet arquivo;
    private final Map<String, PerfilTabela> perfis;
    private final ExtratorRelatorioGerencial extrator = new ExtratorRelatorioGerencial();
    private final LeitorCda leitor = new LeitorCda();
    private final Map<Long, ArquivoLocalFundosNet.Registro> porId = new HashMap<>();

    public DevedoresDosInvestidos(ArquivoLocalFundosNet arquivo, Map<String, PerfilTabela> perfis) {
        this.arquivo = arquivo;
        this.perfis = Map.copyOf(perfis);
        arquivo.registros().forEach(r -> porId.put(r.id(), r));
    }

    /**
     * @param documentoCda a CDA do investido que o look-through usou
     * @throws IllegalStateException se a CDA não está no manifesto ou um arquivo não confere com ele
     */
    public Fonte fonte(String cnpj, long documentoCda) {
        var cdaRegistro = porId.get(documentoCda);
        if (cdaRegistro == null || !cdaRegistro.cnpj().equals(cnpj))
            throw new IllegalStateException("CDA " + documentoCda + " de " + cnpj + " não está no manifesto");
        var competencia = cdaRegistro.competencia();
        List<DocumentoListado> listagem;
        if (!Files.exists(arquivo.raiz().resolve("listagens").resolve(cnpj + ".tsv")))
            return new Fonte.SemDevedor(
                    Motivo.LISTAGEM_NAO_GUARDADA, "sem listagens/" + cnpj + ".tsv no diretório da coleta", null, null);
        try {
            listagem = arquivo.documentos(cnpj);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        var relatorio = listagem.stream()
                .filter(d -> TIPO_RELATORIO.equals(d.tipo())
                        && competencia.equals(d.competencia())
                        && "AC".equals(d.status()))
                .max(Comparator.comparingInt(DocumentoListado::versao).thenComparing(DocumentoListado::dataEntrega));
        if (relatorio.isEmpty()) {
            var outros = listagem.stream()
                    .filter(d -> TIPO_RELATORIO.equals(d.tipo()))
                    .count();
            return new Fonte.SemDevedor(
                    Motivo.SEM_RELATORIO_GERENCIAL,
                    "a listagem guardada (" + listagem.size() + " documentos) não tem Relatório Gerencial ativo de "
                            + competencia
                            + (outros == 0
                                    ? "; nem de outra competência"
                                    : "; tem " + outros + " de outras competências ou inativos"),
                    null,
                    null);
        }
        long id = relatorio.get().id();
        var registro = porId.get(id);
        if (registro == null)
            return new Fonte.SemDevedor(
                    Motivo.RELATORIO_NAO_COLETADO,
                    "o Relatório Gerencial " + id + " está na listagem, mas não no manifesto da coleta",
                    id,
                    null);
        var perfil = perfis.get(cnpj);
        if (perfil == null)
            return new Fonte.SemDevedor(
                    Motivo.LAYOUT_NAO_SUPORTADO,
                    "nenhum perfil de leitura registrado para o relatório deste fundo",
                    id,
                    null);
        var pdf = conferido(registro);
        RelatorioGerencial lido;
        try {
            lido = extrator.extrair(pdf, "Fundos.NET id " + id, perfil);
        } catch (DocumentoRecusado e) {
            return new Fonte.SemDevedor(Motivo.RELATORIO_RECUSADO, e.getMessage(), id, perfil.nome());
        }
        CarteiraCda cda;
        try {
            cda = leitor.ler(conferido(cdaRegistro), "Fundos.NET id " + documentoCda);
        } catch (DocumentoRecusado e) {
            return new Fonte.SemDevedor(Motivo.CDA_RECUSADA_NA_CONCILIACAO, e.getMessage(), id, perfil.nome());
        }
        var falhasCda = falhas(cda.verificar(cnpj), Set.of());
        if (!falhasCda.isEmpty())
            return new Fonte.SemDevedor(
                    Motivo.CDA_RECUSADA_NA_CONCILIACAO, String.join("; ", falhasCda), id, perfil.nome());
        if (!cda.permiteConciliacaoPublica())
            return new Fonte.SemDevedor(
                    Motivo.CDA_RECUSADA_NA_CONCILIACAO, "CDA com posição sob confidencialidade", id, perfil.nome());
        if (lido.linhas().stream().noneMatch(l -> l.devedor().isPresent()))
            return new Fonte.SemDevedor(
                    Motivo.SEM_TABELA_POR_DEVEDOR,
                    "nenhuma das " + lido.linhas().size() + " linhas lidas tem devedor",
                    id,
                    perfil.nome());
        // no investido, o TOTAL contra o PL da CDA também barra: é a única conferência de que a tabela é a carteira
        // inteira do fundo, e não um recorte
        var falhasRelatorio =
                falhas(lido.verificar(Optional.of(cda.patrimonioLiquido())), Set.of("total-contra-pl-da-cda"));
        if (!falhasRelatorio.isEmpty())
            return new Fonte.SemDevedor(
                    Motivo.RELATORIO_RECUSADO, String.join("; ", falhasRelatorio), id, perfil.nome());
        var resultado = new MotorConciliacao().conciliar(cda, lido);
        var pares = new LinkedHashMap<String, List<LinhaDevedor>>();
        for (var p : resultado.pares())
            pares.put(
                    p.posicao().caminho(),
                    p.linhas().stream()
                            .filter(l -> l.devedor().isPresent())
                            .map(l -> new LinhaDevedor(
                                    l.ordem(),
                                    l.devedor().get(),
                                    l.valorMilhoes(),
                                    l.origem().pagina()))
                            .toList());
        pares.values().removeIf(List::isEmpty);
        var sobras = new HashMap<String, String>();
        for (var s : resultado.sobrasCda())
            sobras.put(s.posicao().caminho(), s.motivo().name() + ": " + s.detalhe());
        return new Fonte.Conciliada(new Ligacoes(cnpj, documentoCda, id, perfil.nome(), pares, sobras));
    }

    private static List<String> falhas(List<Verificacao> verificacoes, Set<String> tambemBloqueiam) {
        return verificacoes.stream()
                .filter(v -> !v.aprovada() && (v.bloqueia() || tambemBloqueiam.contains(v.regra())))
                .map(v -> v.regra() + ": " + v.detalhe())
                .toList();
    }

    /** O arquivo, depois de conferir tamanho e SHA-256 contra o manifesto. */
    private byte[] conferido(ArquivoLocalFundosNet.Registro r) {
        try {
            var bytes = Files.readAllBytes(arquivo.caminho(r));
            var sha = LookThroughDoDisco.sha256(bytes);
            if (bytes.length != r.bytes() || !sha.equals(r.sha256()))
                throw new IllegalStateException(r.id() + ": " + r.arquivo() + " não confere com o manifesto (SHA-256 "
                        + sha + ", manifesto " + r.sha256() + ")");
            return bytes;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
