package br.dev.deolho.fundo;

import java.time.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Comando separado da coleta. Aprovação humana explícita por identidade e três hashes; não realiza deploy. */
@Component
@ConditionalOnProperty(name = "fundo.revisar-resumo-fii-papel", havingValue = "true")
class RevisarResumoFiiPapel implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(RevisarResumoFiiPapel.class);
    private final ResumoConciliacaoFiiPapel resumos;

    RevisarResumoFiiPapel(ResumoConciliacaoFiiPapel resumos) {
        this.resumos = resumos;
    }

    @Override
    public void run(ApplicationArguments args) {
        var acao = exigir(args, "fundo.acao-revisao");
        var fundo = FundoConciliavel.exigir(exigir(args, "fundo.ticker"));
        var data = LocalDate.parse(exigir(args, "fundo.data-referencia"));
        var snapshot = exigir(args, "fundo.sha256-snapshot");
        if ("aprovar".equals(acao)) {
            var r = resumos.revisar(
                    fundo,
                    data,
                    snapshot,
                    exigir(args, "fundo.sha256-informe"),
                    exigir(args, "fundo.sha256-relatorio"),
                    exigir(args, "fundo.parecer-revisao"),
                    Instant.now());
            log.info("Revisão de resumo {} {} snapshot={} nova={}", fundo.name(), data, r.snapshotId(), r.nova());
        } else if ("revogar".equals(acao)) {
            log.info(
                    "Revogação {} {} alterada={}",
                    fundo.name(),
                    data,
                    resumos.revogar(fundo, data, snapshot, Instant.now()));
        } else throw new IllegalArgumentException("Use --fundo.acao-revisao=aprovar ou revogar");
    }

    private static String exigir(ApplicationArguments args, String chave) {
        var valores = args.getOptionValues(chave);
        if (valores == null || valores.size() != 1 || valores.getFirst().isBlank())
            throw new IllegalArgumentException("Informe exatamente --" + chave + "=...");
        return valores.getFirst();
    }
}
