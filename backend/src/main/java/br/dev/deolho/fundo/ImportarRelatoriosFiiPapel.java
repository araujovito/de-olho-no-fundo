package br.dev.deolho.fundo;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Entrada manual, opt-in; exige ticker KNCR11, KNSC11 ou KNUQ11 e de 1 a 12 datas de fechamento trimestral.
 * Uma opção separada solicita conciliação interna, que exige o informe CVM vigente na mesma data.
 */
@Component
@ConditionalOnProperty(name = "fundo.importar-relatorios-fii-papel", havingValue = "true")
class ImportarRelatoriosFiiPapel implements ApplicationRunner {
    private final ColetarRelatoriosFiiPapel coletor;

    ImportarRelatoriosFiiPapel(ColetarRelatoriosFiiPapel coletor) {
        this.coletor = coletor;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var tickers = args.getOptionValues("fundo.ticker");
        if (tickers == null || tickers.size() != 1)
            throw new IllegalArgumentException("O piloto exige um único --fundo.ticker=KNCR11, KNSC11 ou KNUQ11");
        var fundo = FundoConciliavel.exigir(tickers.getFirst());
        var raw = args.getOptionValues("fundo.data-referencia");
        if (raw == null || raw.isEmpty())
            throw new IllegalArgumentException("Informe --fundo.data-referencia=AAAA-MM-DD para cada trimestre");
        List<LocalDate> datas;
        try {
            datas = raw.stream().map(LocalDate::parse).toList();
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Data de referência inválida; use AAAA-MM-DD", e);
        }
        var conciliar = args.getOptionValues("fundo.conciliar-fii-papel");
        if (conciliar != null
                && !List.of("true").equals(conciliar)
                && !List.of("false").equals(conciliar))
            throw new IllegalArgumentException("Use --fundo.conciliar-fii-papel=true ou false");
        coletor.importar(fundo, datas, List.of("true").equals(conciliar), Instant.now());
    }
}
