package br.dev.deolho.fundo;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.Year;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Carga explícita dos pilotos; não consulta a rede nem grava ao iniciar a API normalmente. */
@Component
@ConditionalOnProperty(name = "fundo.importar-fiis-papel", havingValue = "true")
class ImportarFiisPapel implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarFiisPapel.class);
    static final int PRIMEIRO_ANO = 2021;
    private static final Duration PAUSA = Duration.ofMillis(1500);
    private static final Duration TEMPO_MAXIMO = Duration.ofSeconds(90);
    private final InformeFiiCvm parser;
    private final InformesFiiPapel banco;
    private final Fonte fonte;
    private final Clock relogio;

    @Autowired
    ImportarFiisPapel(InformeFiiCvm parser, InformesFiiPapel banco) {
        this(parser, banco, new FonteCvm(), Clock.system(ZoneId.of("America/Sao_Paulo")));
    }

    ImportarFiisPapel(InformeFiiCvm parser, InformesFiiPapel banco, Fonte fonte, Clock relogio) {
        this.parser = parser;
        this.banco = banco;
        this.fonte = fonte;
        this.relogio = relogio;
    }

    record Pedido(List<Integer> anos, List<String> tickers, Path diretorio) {
        static Pedido ler(ApplicationArguments args, int anoCorrente) {
            Set<String> opcoes = Set.of("fiis-papel.ano", "fiis-papel.ticker", "fiis-papel.dir");
            for (String opcao : args.getOptionNames()) {
                if (opcao.startsWith("fiis-papel.") && !opcoes.contains(opcao)) {
                    throw new IllegalArgumentException("Opção de FIIs de papel desconhecida: " + opcao);
                }
            }
            var anos = new TreeSet<Integer>();
            for (String entrada : obrigatorio(args, "fiis-papel.ano")) {
                if (entrada == null || !entrada.matches("[0-9]{4}")) {
                    throw new IllegalArgumentException("Use --fiis-papel.ano=AAAA, repetível");
                }
                int ano = Integer.parseInt(entrada);
                if (ano < PRIMEIRO_ANO || ano > anoCorrente)
                    throw new IllegalArgumentException("Ano fora do piloto: de " + PRIMEIRO_ANO + " a " + anoCorrente);
                anos.add(ano);
            }

            var tickers = new TreeSet<String>();
            for (String entrada : obrigatorio(args, "fiis-papel.ticker")) {
                if (entrada == null) throw new IllegalArgumentException("Ticker ausente");
                for (String palavra : entrada.split(",", -1)) {
                    String ticker = palavra.strip().toUpperCase(Locale.ROOT);
                    if (!InformesFiiPapel.CLASSES.containsKey(ticker)) {
                        throw new IllegalArgumentException("Ticker fora do catálogo: " + palavra + " (use "
                                + String.join(
                                        ", ",
                                        InformesFiiPapel.CLASSES.keySet().stream()
                                                .sorted()
                                                .toList()) + ")");
                    }
                    tickers.add(ticker);
                }
            }

            Path diretorio = null;
            if (args.containsOption("fiis-papel.dir")) {
                var dirs = obrigatorio(args, "fiis-papel.dir");
                if (dirs.size() != 1) throw new IllegalArgumentException("Informe um só --fiis-papel.dir");
                diretorio = Path.of(dirs.getFirst());
            }
            return new Pedido(List.copyOf(anos), List.copyOf(tickers), diretorio);
        }

        private static List<String> obrigatorio(ApplicationArguments args, String opcao) {
            var valores = args.getOptionValues(opcao);
            if (valores == null || valores.isEmpty() || valores.stream().anyMatch(v -> v == null || v.isBlank()))
                throw new IllegalArgumentException("Informe --" + opcao + " explicitamente");
            return valores;
        }
    }

    record Arquivo(byte[] bytes, Instant coleta) {}

    @FunctionalInterface
    interface Fonte {
        Arquivo obter(URI oficial, Path diretorio) throws IOException, InterruptedException;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        // Todas as opções são validadas antes de baixar, abrir arquivos ou tocar no gravador.
        var pedido = Pedido.ler(args, Year.now(relogio).getValue());
        if (pedido.diretorio() != null && !Files.isDirectory(pedido.diretorio()))
            throw new IllegalArgumentException("Diretório de ZIPs CVM não encontrado");
        var falhas = new ArrayList<String>();
        try {
            for (int ano : pedido.anos()) {
                var inicio = relogio.instant();
                var urlMensal = InformeFiiCvm.fonteMensal(ano);
                var urlTrimestral = InformeFiiCvm.fonteTrimestral(ano);
                Arquivo mensal = null;
                Arquivo trimestral = null;
                IOException erroColeta = null;
                try {
                    mensal = fonte.obter(urlMensal, pedido.diretorio());
                    trimestral = fonte.obter(urlTrimestral, pedido.diretorio());
                } catch (IOException e) {
                    erroColeta = e;
                    log.error("FIIs de papel {}: par de ZIPs não obtido: {}", ano, e.getMessage());
                    falhas.add("ZIPs " + ano);
                }
                boolean local = pedido.diretorio() != null;
                var fonteMensal = ManifestoColetaFii.Fonte.de(urlMensal, mensal, local);
                var fonteTrimestral = ManifestoColetaFii.Fonte.de(urlTrimestral, trimestral, local);
                for (String ticker : pedido.tickers()) {
                    var manifesto = new ManifestoColetaFii(
                            ticker,
                            ano,
                            inicio,
                            inicio.atZone(relogio.getZone()).toLocalDate(),
                            fonteMensal,
                            fonteTrimestral);
                    if (erroColeta != null) {
                        banco.registrarColeta(
                                manifesto.comLotes(null, null, false, false),
                                "FALHA_COLETA",
                                erroColeta.getMessage(),
                                null);
                    } else if (!importarClasse(manifesto, mensal, trimestral)) {
                        falhas.add(ticker + " " + ano);
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        }
        if (!falhas.isEmpty())
            throw new IllegalStateException("Carga incompleta de FIIs de papel: " + String.join("; ", falhas));
    }

    private boolean importarClasse(ManifestoColetaFii manifesto, Arquivo mensal, Arquivo trimestral) {
        String ticker = manifesto.ticker();
        int ano = manifesto.ano();
        String cnpj = InformesFiiPapel.CLASSES.get(ticker);
        InformeFiiCvm.LoteMensal lm = null;
        InformeFiiCvm.LoteTrimestral lt = null;
        boolean mensalLido = false;
        try {
            try {
                lm = parser.lerMensalFundo(mensal.bytes(), ano, mensal.coleta(), cnpj);
            } catch (InformeFiiCvm.ClasseAusente e) {
                log.info("FII {} {}: classe ausente no mensal", ticker, ano);
            }
            mensalLido = true;
            try {
                lt = parser.lerTrimestralFundo(trimestral.bytes(), ano, trimestral.coleta(), cnpj);
            } catch (InformeFiiCvm.ClasseAusente e) {
                log.info("FII {} {}: classe ausente no trimestral", ticker, ano);
            }
        } catch (IOException | RuntimeException e) {
            registrarFalha(manifesto.comLotes(lm, null, mensalLido, false), "FALHA_LEITURA", e);
            return false;
        }
        var resultado = manifesto.comLotes(lm, lt, true, true);
        if (lm == null && lt == null) {
            banco.registrarColeta(resultado, "CLASSE_AUSENTE", null, null);
            return true;
        }
        if (lm == null || lt == null) {
            banco.registrarColeta(
                    resultado, "PAR_INCOMPLETO", "Classe ausente no " + (lm == null ? "mensal" : "trimestral"), null);
            return false;
        }
        try {
            var carga = banco.gravarAno(ticker, ano, lm, lt, resultado);
            log.info(
                    "FII {} {}: {} novas versões mensais, {} trimestrais",
                    ticker,
                    ano,
                    carga.mensais(),
                    carga.trimestrais());
            return true;
        } catch (RuntimeException e) {
            registrarFalha(resultado, "FALHA_GRAVACAO", e);
            return false;
        }
    }

    private void registrarFalha(ManifestoColetaFii.Resultado resultado, String estado, Exception erro) {
        log.error(
                "FII {} {} não aplicado: {}",
                resultado.coleta().ticker(),
                resultado.coleta().ano(),
                erro.getMessage());
        banco.registrarColeta(resultado, estado, erro.getMessage(), null);
    }

    private static final class FonteCvm implements Fonte {
        private final HttpClient http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(12))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

        @Override
        public Arquivo obter(URI oficial, Path diretorio) throws IOException, InterruptedException {
            if (diretorio != null) {
                String nome = oficial.getPath().substring(oficial.getPath().lastIndexOf('/') + 1);
                Path arquivo = diretorio.resolve(nome);
                if (!Files.isRegularFile(arquivo)) throw new IOException("ZIP local não encontrado: " + nome);
                var modificado = Files.getLastModifiedTime(arquivo);
                try (var in = Files.newInputStream(arquivo)) {
                    byte[] bytes = lerLimitado(in, InformeFiiCvm.LIMITE_ZIP);
                    if (!modificado.equals(Files.getLastModifiedTime(arquivo)))
                        throw new IOException("ZIP local mudou durante a leitura: " + nome);
                    return new Arquivo(bytes, modificado.toInstant());
                }
            }
            Thread.sleep(PAUSA);
            return new Arquivo(baixar(http, oficial, TEMPO_MAXIMO, InformeFiiCvm.LIMITE_ZIP), Instant.now());
        }
    }

    static byte[] lerLimitado(InputStream in, int limite) throws IOException {
        byte[] bytes = in.readNBytes(limite + 1);
        if (bytes.length > limite) throw new IOException("ZIP acima do limite");
        return bytes;
    }

    /** O futuro termina com o corpo completo, não só o cabeçalho. O limite vale inclusive para respostas sem tamanho. */
    static byte[] baixar(HttpClient http, URI url, Duration tempoMaximo, int limite)
            throws IOException, InterruptedException {
        var req = HttpRequest.newBuilder(url)
                .timeout(tempoMaximo)
                .header("User-Agent", "de-olho-no-fundo")
                .GET()
                .build();
        var futuro = http.sendAsync(req, info -> new CorpoLimitado(limite));
        try {
            var resp = futuro.get(tempoMaximo.toMillis(), TimeUnit.MILLISECONDS);
            if (resp.statusCode() != 200) throw new IOException("CVM HTTP " + resp.statusCode() + " em " + url);
            return resp.body();
        } catch (TimeoutException e) {
            futuro.cancel(true);
            throw new IOException("Tempo máximo de download CVM excedido", e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IOException io) throw io;
            throw new IOException("Não foi possível concluir download CVM", e.getCause());
        } catch (InterruptedException e) {
            futuro.cancel(true);
            throw e;
        }
    }

    private static final class CorpoLimitado implements HttpResponse.BodySubscriber<byte[]> {
        private final int limite;
        private final HttpResponse.BodySubscriber<byte[]> destino = HttpResponse.BodySubscribers.ofByteArray();
        private Flow.Subscription assinatura;
        private int recebidos;
        private boolean terminou;

        CorpoLimitado(int limite) {
            this.limite = limite;
        }

        @Override
        public CompletionStage<byte[]> getBody() {
            return destino.getBody();
        }

        @Override
        public void onSubscribe(Flow.Subscription assinatura) {
            this.assinatura = assinatura;
            destino.onSubscribe(assinatura);
        }

        @Override
        public void onNext(List<ByteBuffer> blocos) {
            if (terminou) return;
            for (var bloco : blocos) {
                if (bloco.remaining() > limite - recebidos) {
                    assinatura.cancel();
                    onError(new IOException("ZIP acima do limite"));
                    return;
                }
                recebidos += bloco.remaining();
            }
            destino.onNext(blocos);
        }

        @Override
        public void onError(Throwable erro) {
            if (terminou) return;
            terminou = true;
            destino.onError(erro);
        }

        @Override
        public void onComplete() {
            if (terminou) return;
            terminou = true;
            destino.onComplete();
        }
    }
}
