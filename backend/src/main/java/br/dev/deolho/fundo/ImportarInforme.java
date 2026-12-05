package br.dev.deolho.fundo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.http.*;
import java.time.*;
import java.util.ArrayList;
import java.util.List;

@Component
@ConditionalOnProperty(name = "fundo.importar-informe", havingValue = "true")
class ImportarInforme implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarInforme.class);
    private final InformeCvm parser;
    private final InformesMensais banco;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(12)).build();

    ImportarInforme(InformeCvm parser, InformesMensais banco) {
        this.parser = parser;
        this.banco = banco;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var raw = args.getOptionValues("fundo.competencia");
        var agora = YearMonth.now(ZoneId.of("America/Sao_Paulo"));
        boolean janela = args.containsOption("fundo.janela");
        if (janela == (raw != null)) throw new IllegalArgumentException("Escolha --fundo.competencia=AAAA-MM ou --fundo.janela");
        List<YearMonth> meses = new ArrayList<>();
        if (janela) {
            for (int i = 12; i >= 1; i--) meses.add(agora.minusMonths(i));
        } else {
            for (String entrada : raw) meses.add(YearMonth.parse(entrada));
        }
        int falhas = 0;
        for (var mes : meses) {
            try {
                var req = HttpRequest.newBuilder(InformeCvm.fonte(mes)).timeout(Duration.ofSeconds(40)).GET().build();
                var resp = http.sendAsync(req, info -> new CorpoLimitado())
                        .orTimeout(45, java.util.concurrent.TimeUnit.SECONDS).get();
                if (resp.statusCode() == 404 && janela && mes.equals(agora.minusMonths(1))) {
                    log.info("CVM ainda não disponibilizou a competência {}", mes);
                    continue;
                }
                if (resp.statusCode() != 200) throw new IOException("CVM HTTP " + resp.statusCode());
                if (resp.body().length > InformeCvm.LIMITE) throw new IOException("Arquivo acima do limite");
                int gravadas = banco.gravar(parser.ler(resp.body(), mes, Instant.now()));
                log.info("Informe RURA11: competência={}, novas versões={}", mes, gravadas);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw e;
            } catch (Exception e) {
                log.error("Informe RURA11 {} não aplicado: {}", mes, e.getMessage());
                falhas++;
            }
        }
        if (falhas > 0) throw new IllegalStateException(falhas + " competência(s) falharam");
    }
    private static class CorpoLimitado implements HttpResponse.BodySubscriber<byte[]> {
        private final HttpResponse.BodySubscriber<byte[]> corpo = HttpResponse.BodySubscribers.ofByteArray();
        private java.util.concurrent.Flow.Subscription inscricao;
        private long bytes;
        public java.util.concurrent.CompletionStage<byte[]> getBody() { return corpo.getBody(); }
        public void onSubscribe(java.util.concurrent.Flow.Subscription s) { inscricao = s; corpo.onSubscribe(s); }
        public void onNext(List<java.nio.ByteBuffer> blocos) {
            for (var bloco : blocos) bytes += bloco.remaining();
            if (bytes > InformeCvm.LIMITE) {
                inscricao.cancel();
                corpo.onError(new IOException("Resposta HTTP acima do limite"));
            } else corpo.onNext(blocos);
        }
        public void onError(Throwable t) { corpo.onError(t); }
        public void onComplete() { corpo.onComplete(); }
    }
}
