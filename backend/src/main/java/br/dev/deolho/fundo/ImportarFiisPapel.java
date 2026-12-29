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
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Carga explícita dos pilotos; não consulta a rede nem grava ao iniciar a API normalmente. */
@Component
@ConditionalOnProperty(name = "fundo.importar-fiis-papel", havingValue = "true")
class ImportarFiisPapel implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarFiisPapel.class);
    static final int PRIMEIRO_ANO = 2016;
    private static final Duration PAUSA = Duration.ofMillis(1500);
    private static final Duration TEMPO_MAXIMO = Duration.ofSeconds(90);
    private final InformeFiiCvm parser;
    private final InformesFiiPapel banco;
    private final Fonte fonte;
    private final Clock relogio;

    @Value("${fundo.reparar-precisao-fii:false}")
    private boolean reparoAtivo;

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

    enum Periodicidade {
        MENSAL,
        TRIMESTRAL,
        AMBAS
    }

    record Recorte(List<YearMonth> mensal, List<YearMonth> trimestral) {
        static boolean fimDeTrimestre(YearMonth mes) {
            return mes.getMonthValue() % 3 == 0;
        }
    }

    record Pedido(
            List<Integer> anos,
            List<String> tickers,
            Path diretorio,
            List<YearMonth> competencias,
            Periodicidade periodicidade) {
        Recorte recorte(int ano) {
            if (competencias.isEmpty()) return null;
            var meses = competencias.stream().filter(m -> m.getYear() == ano).toList();
            return new Recorte(
                    periodicidade == Periodicidade.TRIMESTRAL ? List.of() : meses,
                    periodicidade == Periodicidade.MENSAL
                            ? List.of()
                            : meses.stream().filter(Recorte::fimDeTrimestre).toList());
        }

        static Pedido ler(ApplicationArguments args, YearMonth atual) {
            Set<String> opcoes = Set.of(
                    "fiis-papel.ano",
                    "fiis-papel.ticker",
                    "fiis-papel.dir",
                    "fiis-papel.competencia",
                    "fiis-papel.periodicidade");
            for (String opcao : args.getOptionNames()) {
                if (opcao.startsWith("fiis-papel.") && !opcoes.contains(opcao)) {
                    throw new IllegalArgumentException("Opção de FIIs de papel desconhecida: " + opcao);
                }
            }
            var anos = new TreeSet<Integer>();
            var competencias = new TreeSet<YearMonth>();
            var periodicidade = Periodicidade.AMBAS;
            if (args.containsOption("fiis-papel.competencia")) {
                if (args.containsOption("fiis-papel.ano"))
                    throw new IllegalArgumentException("Use ano ou competência na mesma execução");
                if (args.containsOption("fiis-papel.periodicidade")) {
                    var opcoesPeriodicidade = obrigatorio(args, "fiis-papel.periodicidade");
                    if (opcoesPeriodicidade.size() != 1)
                        throw new IllegalArgumentException("Informe uma só periodicidade");
                    periodicidade =
                            Periodicidade.valueOf(opcoesPeriodicidade.getFirst().toUpperCase(Locale.ROOT));
                }
                for (String entrada : obrigatorio(args, "fiis-papel.competencia")) {
                    if (!entrada.matches("[0-9]{4}-(0[1-9]|1[0-2])"))
                        throw new IllegalArgumentException("Use --fiis-papel.competencia=AAAA-MM");
                    var mes = YearMonth.parse(entrada);
                    if (mes.getYear() < PRIMEIRO_ANO || mes.isAfter(atual))
                        throw new IllegalArgumentException("Competência fora da faixa: " + mes);
                    if (periodicidade == Periodicidade.TRIMESTRAL && !Recorte.fimDeTrimestre(mes))
                        throw new IllegalArgumentException(
                                "Trimestre deve terminar em março, junho, setembro ou dezembro");
                    competencias.add(mes);
                    anos.add(mes.getYear());
                }
            } else {
                if (args.containsOption("fiis-papel.periodicidade"))
                    throw new IllegalArgumentException("Periodicidade exige seleção por competência");
                for (String entrada : obrigatorio(args, "fiis-papel.ano")) {
                    if (!entrada.matches("[0-9]{4}"))
                        throw new IllegalArgumentException("Use --fiis-papel.ano=AAAA, repetível");
                    int ano = Integer.parseInt(entrada);
                    if (ano < PRIMEIRO_ANO || ano > atual.getYear())
                        throw new IllegalArgumentException(
                                "Ano fora do piloto: de " + PRIMEIRO_ANO + " a " + atual.getYear());
                    anos.add(ano);
                }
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
            return new Pedido(
                    List.copyOf(anos), List.copyOf(tickers), diretorio, List.copyOf(competencias), periodicidade);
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
        if (reparoAtivo || args.containsOption("fundo.reparar-precisao-fii"))
            throw new IllegalArgumentException("Importação e reparo devem ser executados separadamente");
        // Todas as opções são validadas antes de baixar, abrir arquivos ou tocar no gravador.
        var pedido = Pedido.ler(args, YearMonth.now(relogio));
        if (pedido.diretorio() != null && !Files.isDirectory(pedido.diretorio()))
            throw new IllegalArgumentException("Diretório de ZIPs CVM não encontrado");
        var falhas = new ArrayList<String>();
        try {
            for (int ano : pedido.anos()) {
                var inicio = relogio.instant();
                var recorte = pedido.recorte(ano);
                var urlMensal = InformeFiiCvm.fonteMensal(ano);
                var urlTrimestral = InformeFiiCvm.fonteTrimestral(ano);
                Arquivo mensal = null;
                Arquivo trimestral = null;
                var errosColeta = new ArrayList<String>();
                if (recorte == null || !recorte.mensal().isEmpty()) {
                    try {
                        mensal = fonte.obter(urlMensal, pedido.diretorio());
                    } catch (IOException e) {
                        errosColeta.add(e.getMessage());
                    }
                }
                if (recorte == null || !recorte.trimestral().isEmpty()) {
                    try {
                        trimestral = fonte.obter(urlTrimestral, pedido.diretorio());
                    } catch (IOException e) {
                        errosColeta.add(e.getMessage());
                    }
                }
                if (!errosColeta.isEmpty()) {
                    log.error("FIIs de papel {}: par de ZIPs não obtido: {}", ano, String.join("; ", errosColeta));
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
                            fonteTrimestral,
                            recorte);
                    if (!importarClasse(manifesto, mensal, trimestral, errosColeta) && errosColeta.isEmpty()) {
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

    private boolean importarClasse(
            ManifestoColetaFii manifesto, Arquivo mensal, Arquivo trimestral, List<String> errosColeta) {
        String ticker = manifesto.ticker();
        int ano = manifesto.ano();
        String cnpj = InformesFiiPapel.CLASSES.get(ticker);
        InformeFiiCvm.LoteMensal lm = null;
        InformeFiiCvm.LoteTrimestral lt = null;
        boolean mensalLido = false;
        boolean trimestralLido = false;
        var recorte = manifesto.recorte();
        if (errosColeta.isEmpty() && recorte == null && banco.reutilizarColetaAnual(manifesto)) {
            log.info("FII {} {}: ZIPs idênticos aos da carga anterior", ticker, ano);
            return true;
        }
        var errosLeitura = new ArrayList<String>();
        if (mensal != null) {
            try {
                lm = recorte == null
                        ? parser.lerMensalFundo(mensal.bytes(), ano, mensal.coleta(), cnpj)
                        : parser.lerMensalFundo(mensal.bytes(), ano, mensal.coleta(), cnpj, recorte.mensal());
                mensalLido = true;
            } catch (InformeFiiCvm.ClasseAusente e) {
                log.info("FII {} {}: informe mensal ausente no recorte", ticker, ano);
                mensalLido = true;
            } catch (IOException | RuntimeException e) {
                errosLeitura.add(e.getMessage());
            }
        }
        if (trimestral != null) {
            try {
                lt = recorte == null
                        ? parser.lerTrimestralFundo(trimestral.bytes(), ano, trimestral.coleta(), cnpj)
                        : parser.lerTrimestralFundo(
                                trimestral.bytes(), ano, trimestral.coleta(), cnpj, recorte.trimestral());
                trimestralLido = true;
            } catch (InformeFiiCvm.ClasseAusente e) {
                log.info("FII {} {}: informe trimestral ausente no recorte", ticker, ano);
                trimestralLido = true;
            } catch (IOException | RuntimeException e) {
                errosLeitura.add(e.getMessage());
            }
        }
        var resultado = manifesto.comLotes(lm, lt, mensalLido, trimestralLido);
        if (!errosColeta.isEmpty() || !errosLeitura.isEmpty()) {
            var erros = new ArrayList<>(errosColeta);
            erros.addAll(errosLeitura);
            var motivo = String.join("; ", erros);
            var estado = errosColeta.isEmpty() ? "FALHA_LEITURA" : "FALHA_COLETA";
            log.error("FII {} {} não aplicado: {}", ticker, ano, motivo);
            banco.registrarColeta(resultado, estado, motivo, null);
            return false;
        }
        boolean parcial2016 = recorte == null
                && mensalLido
                && lm == null
                && lt != null
                && InformesFiiPapel.permiteAnoSemMensal(ticker, ano);
        if (recorte == null) {
            if (lm == null && lt == null) {
                banco.registrarColeta(resultado, "CLASSE_AUSENTE", null, null);
                return true;
            }
            if (!parcial2016 && (lm == null || lt == null)) {
                banco.registrarColeta(
                        resultado,
                        "PAR_INCOMPLETO",
                        "Classe ausente no " + (lm == null ? "mensal" : "trimestral"),
                        null);
                return false;
            }
        } else if (resultado.temLacuna()) {
            banco.registrarColeta(
                    resultado,
                    "PAR_INCOMPLETO",
                    "Competência selecionada ausente na fonte, consulte a cobertura",
                    null);
            return false;
        }
        try {
            InformesFiiPapel.CargaAno carga;
            if (parcial2016) {
                carga = banco.gravarAnoSemMensal(ticker, lt, resultado);
            } else if (recorte == null) {
                carga = banco.gravarAno(ticker, ano, lm, lt, resultado);
            } else {
                carga = banco.gravarRecorte(ticker, ano, lm, lt, resultado);
            }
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
        if (erro instanceof GravadorInformeFii.ConflitoTrimestral conflito) resultado = resultado.comConflito(conflito);
        banco.registrarColeta(resultado, estado, erro.getMessage(), null);
    }

    static final class FonteCvm implements Fonte {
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
            return new Arquivo(
                    baixarComRetentativas(http, oficial, TEMPO_MAXIMO, InformeFiiCvm.LIMITE_ZIP, Duration.ofSeconds(2)),
                    Instant.now());
        }
    }

    static byte[] lerLimitado(InputStream in, int limite) throws IOException {
        byte[] bytes = in.readNBytes(limite + 1);
        if (bytes.length > limite) throw new IOException("ZIP acima do limite");
        return bytes;
    }

    static byte[] baixarComRetentativas(HttpClient http, URI url, Duration timeout, int limite, Duration esperaInicial)
            throws IOException, InterruptedException {
        Duration espera = esperaInicial;
        for (int tentativa = 1; ; tentativa++) {
            try {
                return baixar(http, url, timeout, limite);
            } catch (IOException e) {
                if (tentativa == 3
                        || e instanceof LimiteDownload
                        || e instanceof javax.net.ssl.SSLHandshakeException
                        || e instanceof RespostaHttp status && !status.transitoria()) throw e;
                var atraso = espera;
                if (e instanceof RespostaHttp status && status.aguardar.compareTo(atraso) > 0) atraso = status.aguardar;
                if (atraso.compareTo(Duration.ofSeconds(30)) > 0) throw e;
                log.warn("CVM: tentativa {} de 3 falhou em {}; repetindo após {}", tentativa, url, atraso);
                Thread.sleep(atraso);
                espera = espera.multipliedBy(2);
            }
        }
    }

    private static final class LimiteDownload extends IOException {
        LimiteDownload() {
            super("ZIP acima do limite");
        }
    }

    private static final class RespostaHttp extends IOException {
        private final int codigo;
        private final Duration aguardar;

        RespostaHttp(int codigo, URI url, String retryAfter) {
            super("CVM HTTP " + codigo + " em " + url);
            this.codigo = codigo;
            this.aguardar = intervaloServidor(retryAfter);
        }

        boolean transitoria() {
            return codigo == 408 || codigo == 429 || codigo == 500 || codigo == 502 || codigo == 503 || codigo == 504;
        }

        private static Duration intervaloServidor(String cabecalho) {
            if (cabecalho == null) return Duration.ZERO;
            try {
                return Duration.ofSeconds(Math.max(0, Long.parseLong(cabecalho.strip())));
            } catch (NumberFormatException e) {
                try {
                    var absoluto = ZonedDateTime.parse(cabecalho, DateTimeFormatter.RFC_1123_DATE_TIME)
                            .toInstant();
                    var intervalo = Duration.between(Instant.now(), absoluto);
                    return intervalo.isNegative() ? Duration.ZERO : intervalo;
                } catch (DateTimeParseException invalido) {
                    return Duration.ZERO;
                }
            }
        }
    }

    /** O futuro termina com o corpo completo, não só o cabeçalho. O limite vale inclusive para respostas sem tamanho. */
    static byte[] baixar(HttpClient http, URI url, Duration tempoMaximo, int limite)
            throws IOException, InterruptedException {
        var req = HttpRequest.newBuilder(url)
                .timeout(tempoMaximo)
                .header("User-Agent", "de-olho-no-fundo")
                .GET()
                .build();
        // Classificar o status pelo cabeçalho antes de ler o corpo de erro: uma página 429/503
        // longa ou lenta não é um ZIP enorme, nem torna o Retry-After dispensável.
        var futuro = http.sendAsync(
                req,
                info -> info.statusCode() == 200
                        ? new CorpoLimitado(limite)
                        : new CorpoRecusado(new RespostaHttp(
                                info.statusCode(),
                                url,
                                info.headers().firstValue("Retry-After").orElse(null))));
        try {
            var resp = futuro.get(tempoMaximo.toMillis(), TimeUnit.MILLISECONDS);
            if (resp.statusCode() != 200)
                throw new RespostaHttp(
                        resp.statusCode(),
                        url,
                        resp.headers().firstValue("Retry-After").orElse(null));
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

    private static final class CorpoRecusado implements HttpResponse.BodySubscriber<byte[]> {
        private final CompletableFuture<byte[]> corpo;

        CorpoRecusado(RespostaHttp resposta) {
            corpo = CompletableFuture.failedFuture(resposta);
        }

        @Override
        public CompletionStage<byte[]> getBody() {
            return corpo;
        }

        @Override
        public void onSubscribe(Flow.Subscription assinatura) {
            assinatura.cancel();
        }

        @Override
        public void onNext(List<ByteBuffer> blocos) {}

        @Override
        public void onError(Throwable erro) {}

        @Override
        public void onComplete() {}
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
                    onError(new LimiteDownload());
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
