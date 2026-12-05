package br.dev.deolho.fundo.lookthrough;

import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import br.dev.deolho.fundo.fundosnet.Formato;
import br.dev.deolho.fundo.fundosnet.FormatoInesperado;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Os documentos do Fundos.NET guardados num diretório local, fora do repositório, para o <i>look-through</i>.
 *
 * <p>O banco local de compose não está disponível nesta fase, e os arquivos oficiais não podem ir para o Git
 * ({@code docs/fontes.md}). O diretório guarda, por fundo, a listagem já lida e os arquivos baixados, e um
 * {@code manifesto.tsv} com id, competência, versão, situação, entrega e SHA-256 de cada arquivo.
 *
 * <p>As condições de uso do Fundos.NET valem aqui também:
 * <ul>
 *   <li>o ritmo (uma chamada por vez, intervalo mínimo, espera crescente) é o do {@code ClienteFundosNet},
 *       que é quem faz as chamadas;</li>
 *   <li>a listagem de um fundo é lida uma vez e guardada; uma nova execução usa a guardada;</li>
 *   <li><b>um id que está no manifesto nunca é baixado de novo</b>, nem quando o arquivo sumiu do disco: nesse
 *       caso a coleta para e pede que o manifesto seja conferido à mão.</li>
 * </ul>
 */
public final class ArquivoLocalFundosNet {
    public static final String TIPO_CDA = "Composição da Carteira (CDA)";
    static final String MANIFESTO = "manifesto.tsv";
    static final String CABECALHO_MANIFESTO =
            "id\tcnpj\ttipo\tdata_referencia\tcompetencia\tversao\tstatus\tdata_entrega\tsha256\tbytes\tcoletado_em\tarquivo";
    private static final String CABECALHO_LISTAGEM =
            "id\tcategoria\ttipo\tdata_referencia\tcompetencia\tdata_entrega\tversao\tstatus\tdescricao_fundo";
    private static final Pattern CNPJ = Pattern.compile("[0-9A-Z]{12}\\d{2}");

    /** De onde vêm a listagem e os arquivos; em produção, o {@code ClienteFundosNet}. */
    public interface Fonte {
        List<DocumentoListado> listar(String cnpj) throws IOException, InterruptedException;

        ArquivoBaixado baixar(long id) throws IOException, InterruptedException;
    }

    /** Uma linha do manifesto: um arquivo guardado. */
    public record Registro(
            long id,
            String cnpj,
            String tipo,
            String dataReferencia,
            YearMonth competencia,
            int versao,
            String status,
            OffsetDateTime dataEntrega,
            String sha256,
            long bytes,
            String coletadoEm,
            String arquivo) {
        String linha() {
            return String.join(
                    "\t",
                    Long.toString(id),
                    cnpj,
                    tipo,
                    texto(dataReferencia),
                    texto(competencia),
                    Integer.toString(versao),
                    status,
                    dataEntrega.toString(),
                    sha256,
                    Long.toString(bytes),
                    coletadoEm,
                    arquivo);
        }

        static Registro daLinha(String linha) {
            var c = linha.split("\t", -1);
            if (c.length != 12)
                throw new IllegalStateException("linha do manifesto com " + c.length + " colunas: " + linha);
            return new Registro(
                    Long.parseLong(c[0]),
                    c[1],
                    c[2],
                    nulo(c[3]),
                    c[4].isEmpty() ? null : YearMonth.parse(c[4]),
                    Integer.parseInt(c[5]),
                    c[6],
                    OffsetDateTime.parse(c[7]),
                    c[8],
                    Long.parseLong(c[9]),
                    c[10],
                    c[11]);
        }
    }

    private final Path raiz;
    private final Fonte fonte;
    private final Map<Long, Registro> manifesto = new LinkedHashMap<>();
    private int downloads;
    private int listagens;

    public ArquivoLocalFundosNet(Path raiz, Fonte fonte) throws IOException {
        this.raiz = raiz;
        this.fonte = fonte;
        Files.createDirectories(raiz);
        var arquivo = raiz.resolve(MANIFESTO);
        if (Files.exists(arquivo)) {
            var linhas = Files.readAllLines(arquivo, StandardCharsets.UTF_8);
            if (linhas.isEmpty() || !linhas.getFirst().equals(CABECALHO_MANIFESTO))
                throw new IllegalStateException("manifesto sem o cabeçalho esperado: " + arquivo);
            for (var linha : linhas.subList(1, linhas.size())) {
                var r = Registro.daLinha(linha);
                if (manifesto.put(r.id(), r) != null)
                    throw new IllegalStateException("id " + r.id() + " repetido no manifesto");
            }
        }
    }

    public Path raiz() {
        return raiz;
    }

    /** Arquivos baixados por esta instância (os já guardados não contam). */
    public int downloads() {
        return downloads;
    }

    /** Listagens pedidas ao Fundos.NET por esta instância (as guardadas não contam). */
    public int listagens() {
        return listagens;
    }

    public Collection<Registro> registros() {
        return Collections.unmodifiableCollection(manifesto.values());
    }

    public Path caminho(Registro registro) {
        return raiz.resolve(registro.arquivo());
    }

    /**
     * A listagem do fundo: a guardada, se houver; senão a do Fundos.NET, que fica guardada. Uma listagem
     * desatualizada se refaz apagando o arquivo {@code listagens/<cnpj>.tsv}.
     */
    public List<DocumentoListado> documentos(String cnpj) throws IOException, InterruptedException {
        if (!CNPJ.matcher(cnpj).matches()) throw new IllegalArgumentException("CNPJ fora do padrão: " + cnpj);
        var arquivo = raiz.resolve("listagens").resolve(cnpj + ".tsv");
        if (Files.exists(arquivo)) return lerListagem(arquivo);
        var documentos = fonte.listar(cnpj);
        listagens++;
        var linhas = new ArrayList<String>();
        linhas.add(CABECALHO_LISTAGEM);
        for (var d : documentos) {
            linhas.add(String.join(
                    "\t",
                    Long.toString(d.id()),
                    limpo(d.categoria()),
                    limpo(d.tipo()),
                    texto(d.dataReferenciaTexto()),
                    texto(d.competencia()),
                    d.dataEntrega().toString(),
                    Integer.toString(d.versao()),
                    limpo(d.status()),
                    texto(d.descricaoFundo())));
        }
        escreverAtomico(arquivo, String.join("\n", linhas) + "\n");
        return documentos;
    }

    /**
     * A CDA do fundo para a competência: entre as que estão ativas ({@code AC}), a de maior versão e, empatando, a
     * de entrega mais recente. Uma versão substituída ({@code IC}) ou cancelada ({@code CC}) não serve: a carteira
     * que vale é a da versão ativa.
     */
    public static Optional<DocumentoListado> cdaAtiva(List<DocumentoListado> documentos, YearMonth competencia) {
        return documentos.stream()
                .filter(d ->
                        TIPO_CDA.equals(d.tipo()) && competencia.equals(d.competencia()) && "AC".equals(d.status()))
                .max(Comparator.comparingInt(DocumentoListado::versao).thenComparing(DocumentoListado::dataEntrega));
    }

    /**
     * O arquivo do documento: o guardado, se o id já está no manifesto; senão, baixado e guardado. O formato
     * esperado é XML para a CDA e PDF para os demais tipos; outro formato recusa o arquivo antes de gravar.
     */
    public Registro guardar(String cnpj, DocumentoListado documento) throws IOException, InterruptedException {
        var existente = manifesto.get(documento.id());
        if (existente != null) {
            if (!Files.exists(caminho(existente)))
                throw new IllegalStateException("id " + documento.id() + " está no manifesto, mas "
                        + existente.arquivo() + " sumiu; o id não é baixado de novo: confira o diretório");
            return existente;
        }
        var esperado = TIPO_CDA.equals(documento.tipo()) ? Formato.XML : Formato.PDF;
        var relativo = cnpj + "/" + documento.id() + "." + esperado.name().toLowerCase(Locale.ROOT);
        var destino = raiz.resolve(relativo);
        if (Files.exists(destino))
            throw new IllegalStateException(
                    relativo + " existe fora do manifesto; confira o diretório antes de coletar");
        var arquivo = fonte.baixar(documento.id());
        downloads++;
        if (arquivo.id() != documento.id())
            throw new FormatoInesperado("pedido o id " + documento.id() + ", veio o " + arquivo.id());
        if (arquivo.formato() != esperado)
            throw new FormatoInesperado(documento.tipo() + " " + documento.id() + " veio em " + arquivo.formato()
                    + ", esperado " + esperado);
        Files.createDirectories(destino.getParent());
        var temporario = destino.resolveSibling(destino.getFileName() + ".parcial");
        Files.write(temporario, arquivo.conteudo());
        Files.move(temporario, destino, StandardCopyOption.ATOMIC_MOVE);
        var registro = new Registro(
                documento.id(),
                cnpj,
                limpo(documento.tipo()),
                documento.dataReferenciaTexto(),
                documento.competencia(),
                documento.versao(),
                limpo(documento.status()),
                documento.dataEntrega(),
                arquivo.sha256(),
                arquivo.conteudo().length,
                arquivo.coletadoEm().toString(),
                relativo);
        anexarAoManifesto(registro);
        manifesto.put(registro.id(), registro);
        return registro;
    }

    private void anexarAoManifesto(Registro registro) throws IOException {
        var arquivo = raiz.resolve(MANIFESTO);
        if (!Files.exists(arquivo))
            Files.writeString(
                    arquivo, CABECALHO_MANIFESTO + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
        Files.writeString(arquivo, registro.linha() + "\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
    }

    private static List<DocumentoListado> lerListagem(Path arquivo) throws IOException {
        var linhas = Files.readAllLines(arquivo, StandardCharsets.UTF_8);
        if (linhas.isEmpty() || !linhas.getFirst().equals(CABECALHO_LISTAGEM))
            throw new IllegalStateException("listagem guardada sem o cabeçalho esperado: " + arquivo);
        var documentos = new ArrayList<DocumentoListado>();
        for (var linha : linhas.subList(1, linhas.size())) {
            var c = linha.split("\t", -1);
            if (c.length != 9)
                throw new IllegalStateException("linha da listagem com " + c.length + " colunas: " + linha);
            documentos.add(new DocumentoListado(
                    Long.parseLong(c[0]),
                    c[1],
                    c[2],
                    nulo(c[3]),
                    c[4].isEmpty() ? null : YearMonth.parse(c[4]),
                    OffsetDateTime.parse(c[5]),
                    Integer.parseInt(c[6]),
                    c[7],
                    nulo(c[8])));
        }
        return documentos;
    }

    private static void escreverAtomico(Path destino, String conteudo) throws IOException {
        Files.createDirectories(destino.getParent());
        var temporario = destino.resolveSibling(destino.getFileName() + ".parcial");
        Files.writeString(temporario, conteudo, StandardCharsets.UTF_8);
        Files.move(temporario, destino, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Tabulação e quebra de linha viram espaço: o TSV não tem aspas. */
    private static String limpo(String valor) {
        return valor == null ? "" : valor.replaceAll("[\\t\\r\\n]", " ");
    }

    private static String texto(Object valor) {
        return valor == null ? "" : limpo(valor.toString());
    }

    private static String nulo(String valor) {
        return valor.isEmpty() ? null : valor;
    }
}
