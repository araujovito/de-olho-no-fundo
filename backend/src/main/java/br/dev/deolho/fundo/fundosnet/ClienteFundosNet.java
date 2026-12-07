package br.dev.deolho.fundo.fundosnet;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.*;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Cliente das duas rotas públicas do Fundos.NET usadas pelo projeto: a listagem de documentos de um fundo
 * (JSON) e o download de um documento (XML ou PDF).
 *
 * <p>Nenhuma das rotas é API documentada. Por isso o cliente:
 * <ul>
 *   <li>faz uma chamada por vez (métodos {@code synchronized}) e respeita um intervalo mínimo entre elas;</li>
 *   <li>repete só o que pode ser passageiro (5xx, 429, falha de rede ou tempo esgotado), com espera que
 *       dobra a cada tentativa e um limite de tentativas; um 4xx não melhora com insistência;</li>
 *   <li>corta respostas acima de um tamanho máximo, para que um erro do servidor não encha a memória;</li>
 *   <li>falha alto ({@link FormatoInesperado}) quando a resposta muda de forma, em vez de devolver lista
 *       vazia ou documento pela metade.</li>
 * </ul>
 */
public class ClienteFundosNet {
    /** Identificação genérica: o nome do projeto, sem nome nem e-mail de pessoa ({@code docs/fontes.md}). */
    public static final String USER_AGENT = "DeOlhoNoFundo/0.1 (projeto de estudo; coleta espacada)";

    static final int LIMITE_PAGINAS = 50;
    private static final Logger log = LoggerFactory.getLogger(ClienteFundosNet.class);
    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final Pattern CNPJ = Pattern.compile("\\d{14}");
    private static final Pattern MES_ANO = Pattern.compile("\\d{2}/\\d{4}");
    private static final Pattern DIA = Pattern.compile("\\d{2}/\\d{2}/\\d{4}");
    private static final DateTimeFormatter FORMATO_MES = formato("MM/uuuu");
    private static final DateTimeFormatter FORMATO_DIA = formato("dd/MM/uuuu");
    private static final DateTimeFormatter FORMATO_ENTREGA = formato("dd/MM/uuuu HH:mm");

    private final PropriedadesFundosNet config;
    private final HttpClient http;
    private final Tempo tempo;
    private final ObjectMapper json = new ObjectMapper();
    private Instant fimDaUltimaChamada;

    public ClienteFundosNet(PropriedadesFundosNet config, HttpClient http, Tempo tempo) {
        this.config = config;
        this.http = http;
        this.tempo = tempo;
    }

    /** Endereço público de download de um documento; é também a fonte gravada com o arquivo. */
    public URI enderecoDoDocumento(long id) {
        if (id <= 0) throw new IllegalArgumentException("id inválido: " + id);
        return URI.create(config.base() + "/publico/downloadDocumento?id=" + id);
    }

    /**
     * Todos os documentos do fundo, do mais recente ao mais antigo, percorrendo as páginas.
     *
     * <p>A ordem é por data de entrega, e um documento entregue durante a paginação deslocaria as páginas.
     * Duas proteções cobrem isso: o total precisa ser o mesmo em todas as páginas, e um id repetido interrompe
     * a listagem. Nos dois casos a resposta certa é repetir a coleta mais tarde, não remendar a lista.
     */
    public List<DocumentoListado> listar(String cnpjFundo) throws IOException, InterruptedException {
        if (!CNPJ.matcher(cnpjFundo).matches()) throw new IllegalArgumentException("CNPJ fora do padrão: " + cnpjFundo);
        return listar(OrigemFundosNet.fundo(cnpjFundo));
    }

    /** Como {@link #listar(String)}, para qualquer origem: fundo, securitizadora ou um certificado (CRA). */
    public synchronized List<DocumentoListado> listar(OrigemFundosNet origem) throws IOException, InterruptedException {
        var documentos = new ArrayList<DocumentoListado>();
        var ids = new HashSet<Long>();
        Integer total = null;
        for (int pagina = 0; total == null || documentos.size() < total; pagina++) {
            if (pagina >= LIMITE_PAGINAS)
                throw new FormatoInesperado("a listagem não terminou em " + LIMITE_PAGINAS + " páginas");
            var uri = URI.create(config.base() + "/publico/pesquisarGerenciadorDocumentosDados?d=0&s="
                    + documentos.size() + "&l=" + config.tamanhoPagina()
                    + "&o%5B0%5D%5BdataEntrega%5D=desc&" + origem.parametros());
            var raiz = lerJson(obter(uri, true));
            int totalDaPagina = inteiro(raiz, "recordsTotal", "resposta da listagem");
            if (totalDaPagina < 0) throw new FormatoInesperado("recordsTotal negativo: " + totalDaPagina);
            if (total != null && totalDaPagina != total)
                throw new IOException("a listagem mudou durante a paginação (" + total + " para " + totalDaPagina
                        + " documentos); repita a coleta");
            total = totalDaPagina;
            var itens = raiz.get("data");
            if (itens == null || !itens.isArray())
                throw new FormatoInesperado("resposta da listagem sem a lista 'data'");
            if (itens.isEmpty() && documentos.size() < total)
                throw new FormatoInesperado(
                        "página vazia com " + documentos.size() + " de " + total + " documentos lidos");
            for (var item : itens) {
                var documento = documento(item, documentos.size() + 1);
                if (!ids.add(documento.id()))
                    throw new IOException("documento " + documento.id() + " repetido na paginação; repita a coleta");
                documentos.add(documento);
            }
            if (documentos.size() > total)
                throw new FormatoInesperado(
                        "a listagem trouxe " + documentos.size() + " itens para recordsTotal=" + total);
        }
        return documentos;
    }

    /** Baixa o arquivo de um documento e confere, pelo conteúdo, que é um PDF ou um XML. */
    public synchronized ArquivoBaixado baixar(long id) throws IOException, InterruptedException {
        var uri = enderecoDoDocumento(id);
        var conteudo = obter(uri, false);
        if (conteudo.length == 0) throw new FormatoInesperado("documento " + id + " veio vazio");
        return new ArquivoBaixado(id, uri, conteudo, Formato.detectar(conteudo), sha256(conteudo), tempo.agora());
    }

    // ------------------------------------------------------------------ leitura da listagem

    private JsonNode lerJson(byte[] corpo) throws FormatoInesperado {
        // Corpo vazio com HTTP 200 acontece de verdade (l=400 em 04/12/2026) e não pode virar "nenhum documento"
        if (corpo.length == 0) throw new FormatoInesperado("a listagem respondeu com corpo vazio");
        try {
            var raiz = json.readTree(corpo);
            if (raiz == null || !raiz.isObject()) throw new FormatoInesperado("a listagem não é um objeto JSON");
            return raiz;
        } catch (JsonProcessingException e) {
            throw new FormatoInesperado("a listagem não é JSON válido", e);
        } catch (IOException e) {
            throw new FormatoInesperado("a listagem não pôde ser lida como JSON", e);
        }
    }

    private static DocumentoListado documento(JsonNode item, int posicao) throws FormatoInesperado {
        var onde = "item " + posicao + " da listagem";
        if (!item.isObject()) throw new FormatoInesperado(onde + " não é objeto");
        long id = inteiroLongo(item, "id", onde);
        if (id <= 0) throw new FormatoInesperado(onde + " com id inválido: " + id);
        onde = "documento " + id;
        var categoria = texto(item, "categoriaDocumento", onde).strip();
        if (categoria.isEmpty()) throw new FormatoInesperado(onde + " sem categoria");
        // O tipo pode vir vazio (Fato Relevante, Regulamento), mas o campo precisa existir
        var tipo = texto(item, "tipoDocumento", onde).strip();
        var entregaTexto = texto(item, "dataEntrega", onde).strip();
        OffsetDateTime entrega;
        try {
            entrega = LocalDateTime.parse(entregaTexto, FORMATO_ENTREGA)
                    .atZone(BRASILIA)
                    .toOffsetDateTime();
        } catch (DateTimeParseException e) {
            throw new FormatoInesperado(onde + " com dataEntrega fora do formato dd/MM/aaaa HH:mm: " + entregaTexto, e);
        }
        int versao = inteiro(item, "versao", onde);
        if (versao < 1) throw new FormatoInesperado(onde + " com versão inválida: " + versao);
        var status = texto(item, "status", onde).strip();
        if (status.isEmpty()) throw new FormatoInesperado(onde + " sem status");
        var referencia = textoOpcional(item, "dataReferencia");
        return new DocumentoListado(
                id,
                categoria,
                tipo,
                referencia,
                competencia(referencia),
                entrega,
                versao,
                status,
                textoOpcional(item, "descricaoFundo"));
    }

    /**
     * O mês a que o documento se refere, quando a data de referência indica um período: {@code 09/2026} (CDA)
     * ou {@code 30/09/2026} (relatório gerencial, informe mensal). Uma data com hora ({@code 27/11/2026 09:00})
     * é de um evento, como uma assembleia, e não define competência.
     */
    static YearMonth competencia(String referencia) {
        if (referencia == null) return null;
        try {
            if (MES_ANO.matcher(referencia).matches()) return YearMonth.parse(referencia, FORMATO_MES);
            if (DIA.matcher(referencia).matches()) return YearMonth.from(LocalDate.parse(referencia, FORMATO_DIA));
        } catch (DateTimeParseException e) {
            return null; // data impossível: o texto original fica guardado e a competência, ausente
        }
        return null;
    }

    private static JsonNode campo(JsonNode no, String nome, String onde) throws FormatoInesperado {
        var valor = no.get(nome);
        if (valor == null || valor.isNull())
            throw new FormatoInesperado(onde + " sem o campo obrigatório '" + nome + "'");
        return valor;
    }

    private static String texto(JsonNode no, String nome, String onde) throws FormatoInesperado {
        var valor = campo(no, nome, onde);
        if (!valor.isTextual()) throw new FormatoInesperado(onde + ": '" + nome + "' não é texto");
        return valor.asText();
    }

    private static String textoOpcional(JsonNode no, String nome) {
        var valor = no.get(nome);
        if (valor == null || !valor.isTextual()) return null;
        var texto = valor.asText().strip();
        return texto.isEmpty() ? null : texto;
    }

    private static long inteiroLongo(JsonNode no, String nome, String onde) throws FormatoInesperado {
        var valor = campo(no, nome, onde);
        if (!valor.isIntegralNumber() || !valor.canConvertToLong())
            throw new FormatoInesperado(onde + ": '" + nome + "' não é número inteiro");
        return valor.asLong();
    }

    private static int inteiro(JsonNode no, String nome, String onde) throws FormatoInesperado {
        var valor = campo(no, nome, onde);
        if (!valor.isIntegralNumber() || !valor.canConvertToInt())
            throw new FormatoInesperado(onde + ": '" + nome + "' não é número inteiro");
        return valor.asInt();
    }

    // ------------------------------------------------------------------ transporte

    /** Uma chamada com intervalo mínimo, repetição com espera crescente e limite de tentativas. */
    private byte[] obter(URI uri, boolean listagem) throws IOException, InterruptedException {
        IOException ultimaFalha = null;
        for (int tentativa = 1; tentativa <= config.tentativas(); tentativa++) {
            if (tentativa > 1) {
                var espera = config.esperaInicial().multipliedBy(1L << Math.min(tentativa - 2, 16));
                log.warn(
                        "Fundos.NET: tentativa {} de {} em {} após {}: {}",
                        tentativa,
                        config.tentativas(),
                        uri,
                        espera,
                        ultimaFalha.getMessage());
                tempo.esperar(espera);
            }
            respeitarIntervalo();
            HttpResponse<byte[]> resposta;
            try {
                resposta = enviar(uri, listagem);
            } catch (RespostaAcimaDoLimite e) {
                throw e; // repetir traria o mesmo arquivo grande de novo
            } catch (IOException e) {
                ultimaFalha = e; // rede, conexão derrubada, tempo esgotado
                continue;
            } finally {
                fimDaUltimaChamada = tempo.agora();
            }
            int status = resposta.statusCode();
            if (status == 200) return resposta.body();
            var falha = new IOException("Fundos.NET respondeu HTTP " + status + " em " + uri);
            if (status != 429 && status < 500) throw falha;
            ultimaFalha = falha;
        }
        throw new IOException(
                "Fundos.NET sem resposta válida após " + config.tentativas() + " tentativa(s) em " + uri + ": "
                        + ultimaFalha.getMessage(),
                ultimaFalha);
    }

    private void respeitarIntervalo() throws InterruptedException {
        if (fimDaUltimaChamada == null) return;
        var falta = Duration.between(tempo.agora(), fimDaUltimaChamada.plus(config.intervaloMinimo()));
        if (falta.isPositive()) tempo.esperar(falta);
    }

    private HttpResponse<byte[]> enviar(URI uri, boolean listagem) throws IOException, InterruptedException {
        var pedido = HttpRequest.newBuilder(uri)
                .timeout(config.timeout())
                .header("User-Agent", USER_AGENT)
                .GET();
        if (listagem) pedido.header("X-Requested-With", "XMLHttpRequest").header("Accept", "application/json");
        long limite = config.limiteResposta().toBytes();
        var futuro = http.sendAsync(pedido.build(), info -> new CorpoLimitado(limite));
        try {
            // O timeout do pedido cobre só a chegada do cabeçalho; este cobre também o corpo
            return futuro.get(config.timeout().toMillis() * 2, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            futuro.cancel(true);
            throw new HttpTimeoutException("tempo esgotado em " + uri);
        } catch (InterruptedException e) {
            futuro.cancel(true);
            throw e;
        } catch (ExecutionException e) {
            for (Throwable causa = e.getCause(); causa != null; causa = causa.getCause())
                if (causa instanceof RespostaAcimaDoLimite grande) throw grande;
            if (e.getCause() instanceof IOException io) throw io;
            throw new IOException("falha na chamada a " + uri, e.getCause());
        }
    }

    private static String sha256(byte[] conteudo) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(conteudo));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static DateTimeFormatter formato(String padrao) {
        return DateTimeFormatter.ofPattern(padrao, Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    }

    /** Resposta maior que {@code fundosnet.limite-resposta}; não é repetida. */
    public static final class RespostaAcimaDoLimite extends IOException {
        RespostaAcimaDoLimite(long limite) {
            super("resposta do Fundos.NET acima do limite de " + limite + " bytes");
        }
    }

    /** Lê o corpo em memória e cancela a transferência assim que o limite é ultrapassado. */
    private static final class CorpoLimitado implements HttpResponse.BodySubscriber<byte[]> {
        private final HttpResponse.BodySubscriber<byte[]> corpo = HttpResponse.BodySubscribers.ofByteArray();
        private final long limite;
        private Flow.Subscription inscricao;
        private long bytes;
        private boolean cortado;

        CorpoLimitado(long limite) {
            this.limite = limite;
        }

        @Override
        public CompletionStage<byte[]> getBody() {
            return corpo.getBody();
        }

        @Override
        public void onSubscribe(Flow.Subscription s) {
            inscricao = s;
            corpo.onSubscribe(s);
        }

        @Override
        public void onNext(List<ByteBuffer> blocos) {
            if (cortado) return;
            for (var bloco : blocos) bytes += bloco.remaining();
            if (bytes > limite) {
                cortado = true;
                inscricao.cancel();
                corpo.onError(new RespostaAcimaDoLimite(limite));
            } else corpo.onNext(blocos);
        }

        @Override
        public void onError(Throwable t) {
            if (!cortado) corpo.onError(t);
        }

        @Override
        public void onComplete() {
            if (!cortado) corpo.onComplete();
        }
    }
}
