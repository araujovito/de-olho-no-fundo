package br.dev.deolho.fundo;

import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/fundos/papel")
class ConciliacaoFiiPapelController {
    private final ResumoConciliacaoFiiPapel resumos;

    ConciliacaoFiiPapelController(ResumoConciliacaoFiiPapel resumos) {
        this.resumos = resumos;
    }

    @GetMapping("/{ticker}/conciliacao")
    ResumoConciliacaoFiiPapel.Consulta consultar(@PathVariable String ticker) {
        var fundo = FundoConciliavel.peloTicker(ticker.toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "FII fora da conciliação piloto"));
        return resumos.consultar(fundo);
    }
}
