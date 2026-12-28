package br.dev.deolho.fundo;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/fundos/papel")
class RadarCreditoFiiPapelController {
    private final RadarCreditoFiiPapel radar;

    RadarCreditoFiiPapelController(RadarCreditoFiiPapel radar) {
        this.radar = radar;
    }

    @GetMapping("/{ticker}/radar-credito")
    RadarCreditoFiiPapel.Radar ficha(
            @PathVariable String ticker,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataReferencia) {
        return radar.consultar(ticker, dataReferencia)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "FII fora do catálogo"));
    }
}
