package br.dev.deolho.fundo;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class ConciliacaoMxrf11Controller {
    private final ConciliacaoMxrf11 conciliacao;

    ConciliacaoMxrf11Controller(ConciliacaoMxrf11 conciliacao) {
        this.conciliacao = conciliacao;
    }

    @GetMapping("/api/fundos/papel/{ticker}/conciliacao/{competencia}")
    ConciliacaoMxrf11.Consulta consultar(@PathVariable String ticker, @PathVariable String competencia) {
        exigirTicker(ticker);
        return conciliacao.consultar(amostra(competencia));
    }

    @GetMapping("/api/fundos/papel/{ticker}/carteira/comparacao")
    ConciliacaoMxrf11.Historico comparar(
            @PathVariable String ticker, @RequestParam String de, @RequestParam String ate) {
        exigirTicker(ticker);
        var base = amostra(de);
        var destino = amostra(ate);
        if (!base.competencia().isBefore(destino.competencia()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A competência inicial deve anteceder a final");
        return conciliacao.comparar(base, destino);
    }

    private static void exigirTicker(String ticker) {
        if (!"MXRF11".equalsIgnoreCase(ticker))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticker fora deste contrato");
    }

    private static ConciliacaoMxrfAmostra amostra(String competencia) {
        YearMonth mes;
        try {
            mes = YearMonth.parse(competencia);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Competência deve ser AAAA-MM", e);
        }
        try {
            return ConciliacaoMxrfAmostra.exigir(mes);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage(), e);
        }
    }
}
