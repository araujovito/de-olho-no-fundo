package br.dev.deolho.fundo;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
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

    DividendosFiiPapelController(DividendosFiiPapel dividendos) {
        this.dividendos = dividendos;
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
