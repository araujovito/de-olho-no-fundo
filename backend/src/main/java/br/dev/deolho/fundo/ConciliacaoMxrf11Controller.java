package br.dev.deolho.fundo;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
        if (!"MXRF11".equalsIgnoreCase(ticker))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticker fora deste contrato");
        YearMonth mes;
        try {
            mes = YearMonth.parse(competencia);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Competência deve ser AAAA-MM", e);
        }
        ConciliacaoMxrfAmostra amostra;
        try {
            amostra = ConciliacaoMxrfAmostra.exigir(mes);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage(), e);
        }
        return conciliacao.consultar(amostra);
    }
}
