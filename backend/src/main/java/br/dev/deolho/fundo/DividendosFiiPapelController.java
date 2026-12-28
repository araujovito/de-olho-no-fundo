package br.dev.deolho.fundo;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class DividendosFiiPapelController {
    private final DividendosFiiPapel dividendos;
    private final ResultadosTrimestraisFii trimestrais;

    DividendosFiiPapelController(DividendosFiiPapel dividendos, ResultadosTrimestraisFii trimestrais) {
        this.dividendos = dividendos;
        this.trimestrais = trimestrais;
    }

    @GetMapping("/api/v1/fundos/papel/comparacao-dividendos")
    DividendosFiiPapel.Comparacao comparar(@RequestParam String tickers, @RequestParam String competencia) {
        var selecao = Arrays.stream(tickers.split(",", -1))
                .map(ticker -> ticker.strip().toUpperCase(Locale.ROOT))
                .toList();
        if (selecao.size() < 2
                || selecao.size() > InformesFiiPapel.CLASSES.size()
                || new HashSet<>(selecao).size() != selecao.size()
                || !InformesFiiPapel.CLASSES.keySet().containsAll(selecao))
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Selecione dois ou mais tickers distintos do catálogo");
        try {
            return dividendos.comparar(selecao, YearMonth.parse(competencia));
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Competência deve ter formato AAAA-MM", e);
        }
    }

    @GetMapping("/api/v1/fundos/papel/{ticker}/dividendos/trimestral")
    ResultadosTrimestraisFii.Serie trimestral(
            @PathVariable String ticker, @RequestParam String de, @RequestParam String ate) {
        ticker = ticker.toUpperCase(Locale.ROOT);
        if (!InformesFiiPapel.CLASSES.containsKey(ticker))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticker fora do catálogo de FIIs de papel");
        try {
            return trimestrais.consultar(ticker, YearMonth.parse(de), YearMonth.parse(ate));
        } catch (DateTimeParseException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use até 12 trimestres no formato AAAA-MM", e);
        }
    }

    @GetMapping("/api/v1/fundos/papel/{ticker}/dividendos")
    DividendosFiiPapel.Serie consultar(
            @PathVariable String ticker,
            @RequestParam(required = false) String de,
            @RequestParam(required = false) String ate) {
        ticker = ticker.toUpperCase(Locale.ROOT);
        if (!InformesFiiPapel.CLASSES.containsKey(ticker))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticker fora do catálogo de FIIs de papel");
        try {
            return dividendos.consultar(
                    ticker, de == null ? null : YearMonth.parse(de), ate == null ? null : YearMonth.parse(ate));
        } catch (DateTimeParseException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecione até 36 meses no formato AAAA-MM", e);
        }
    }
}
