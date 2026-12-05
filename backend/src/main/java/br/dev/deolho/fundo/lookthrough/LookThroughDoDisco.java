package br.dev.deolho.fundo.lookthrough;

import br.dev.deolho.fundo.carteira.lookthrough.LookThrough;
import br.dev.deolho.fundo.carteira.lookthrough.Sucessao;
import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela;
import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.YearMonth;
import java.util.*;

/**
 * Calcula o <i>look-through</i> a partir do diretório da coleta ({@link ArquivoLocalFundosNet}), sem ir à rede, e
 * devolve uma {@link LookThroughGravavel} por competência.
 *
 * <p>Antes de ler qualquer carteira, confere o SHA-256 e o tamanho de cada CDA do manifesto contra o arquivo em
 * disco: um arquivo trocado ou corrompido depois da coleta para a importação inteira, em vez de virar número.
 */
public final class LookThroughDoDisco {
    private final ArquivoLocalFundosNet arquivo;
    private final CarteirasEmDisco carteiras;

    private LookThroughDoDisco(ArquivoLocalFundosNet arquivo) {
        this.arquivo = arquivo;
        this.carteiras = new CarteirasEmDisco(arquivo);
    }

    /**
     * Abre o diretório, confere o manifesto e lê as carteiras.
     *
     * @throws IllegalArgumentException se o diretório ou o manifesto não existem
     * @throws IllegalStateException    se algum arquivo não confere com o manifesto
     */
    public static LookThroughDoDisco abrir(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) throw new IllegalArgumentException("diretório da coleta não encontrado: " + dir);
        if (!Files.isRegularFile(dir.resolve(ArquivoLocalFundosNet.MANIFESTO)))
            throw new IllegalArgumentException("diretório sem " + ArquivoLocalFundosNet.MANIFESTO + ": " + dir);
        var arquivo = new ArquivoLocalFundosNet(dir, SEM_REDE);
        var divergentes = new ArrayList<String>();
        for (var r : arquivo.registros()) {
            if (!ArquivoLocalFundosNet.TIPO_CDA.equals(r.tipo())) continue;
            var caminho = arquivo.caminho(r);
            if (!Files.isRegularFile(caminho)) {
                divergentes.add(r.id() + ": " + r.arquivo() + " não existe");
                continue;
            }
            var bytes = Files.readAllBytes(caminho);
            var sha = sha256(bytes);
            if (bytes.length != r.bytes() || !sha.equals(r.sha256()))
                divergentes.add(r.id() + ": " + r.arquivo() + " tem " + bytes.length + " bytes e SHA-256 " + sha
                        + "; o manifesto diz " + r.bytes() + " e " + r.sha256());
        }
        if (!divergentes.isEmpty())
            throw new IllegalStateException("arquivos que não conferem com o manifesto: " + divergentes);
        return new LookThroughDoDisco(arquivo);
    }

    /** Competências com CDA ativa do fundo no manifesto, em ordem. */
    public List<YearMonth> competencias(String cnpj) {
        return arquivo.registros().stream()
                .filter(r -> r.cnpj().equals(cnpj)
                        && ArquivoLocalFundosNet.TIPO_CDA.equals(r.tipo())
                        && "AC".equals(r.status())
                        && r.competencia() != null)
                .map(ArquivoLocalFundosNet.Registro::competencia)
                .distinct()
                .sorted()
                .toList();
    }

    /** O cálculo de uma competência, achatado com a proveniência. */
    public LookThroughGravavel calcular(
            String cnpjRaiz, YearMonth competencia, LookThrough.Parametros parametros, List<Sucessao> sucessoes) {
        var raiz = carteiras
                .carteira(cnpjRaiz, competencia)
                .orElseThrow(() -> new IllegalStateException("sem CDA legível de " + cnpjRaiz + " em " + competencia
                        + ": " + carteiras.motivoDaFalta(cnpjRaiz, competencia).detalhe()));
        var resultado = new LookThrough(parametros).abrir(raiz, carteiras);
        var porId = new HashMap<Long, ArquivoLocalFundosNet.Registro>();
        arquivo.registros().forEach(r -> porId.put(r.id(), r));
        var nomes = new HashMap<String, Optional<String>>();
        return LookThroughGravavel.de(
                resultado,
                raiz,
                carteiras,
                id -> {
                    var r = porId.get(id);
                    if (r == null) return null;
                    return new LookThroughGravavel.Origem(
                            r.id(),
                            r.cnpj(),
                            nomes.computeIfAbsent(r.cnpj(), this::nomeNoCadastro)
                                    .orElse(null),
                            r.versao(),
                            r.dataEntrega(),
                            r.sha256(),
                            Instant.parse(r.coletadoEm()));
                },
                cnpj -> nomes.computeIfAbsent(cnpj, this::nomeNoCadastro).orElse(null),
                sucessoes);
    }

    /** Os devedores dos fundos investidos, pelo mesmo diretório e pelos perfis dados. */
    public DevedoresDosInvestidos devedoresDosInvestidos(Map<String, PerfilTabela> perfis) {
        return new DevedoresDosInvestidos(arquivo, perfis);
    }

    /** O nome do fundo na listagem guardada; vazio se o fundo não foi listado ou a listagem não traz nome. */
    Optional<String> nomeNoCadastro(String cnpj) {
        if (!Files.exists(arquivo.raiz().resolve("listagens").resolve(cnpj + ".tsv"))) return Optional.empty();
        try {
            return arquivo.documentos(cnpj).stream()
                    .map(DocumentoListado::descricaoFundo)
                    .filter(Objects::nonNull)
                    .findFirst();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A importação só lê o diretório; pedir algo ao Fundos.NET aqui é erro. */
    static final ArquivoLocalFundosNet.Fonte SEM_REDE = new ArquivoLocalFundosNet.Fonte() {
        @Override
        public List<DocumentoListado> listar(String cnpj) {
            throw new IllegalStateException("a importação não vai à rede: listagem de " + cnpj + " não guardada");
        }

        @Override
        public ArquivoBaixado baixar(long id) {
            throw new IllegalStateException("a importação não vai à rede: documento " + id + " não guardado");
        }
    };
}
