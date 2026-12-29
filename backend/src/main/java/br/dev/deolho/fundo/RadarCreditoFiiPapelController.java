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
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataReferencia,
            @RequestParam(required = false) String codigo,
            @RequestParam(required = false) RadarCreditoFiiPapel.Vinculo vinculo,
            @RequestParam(required = false) RadarCreditoFiiPapel.EstadoClasse estadoClasse,
            @RequestParam(required = false) RadarCreditoFiiPapel.EstadoLastro estadoLastro,
            @RequestParam(required = false) Integer pagina,
            @RequestParam(required = false) Integer tamanhoPagina) {
        RadarCreditoFiiPapel.Filtro filtro;
        try {
            filtro = new RadarCreditoFiiPapel.Filtro(codigo, vinculo, estadoClasse, estadoLastro);
            if (pagina != null || tamanhoPagina != null)
                RadarCreditoFiiPapel.Paginacao.validar(
                        pagina == null ? 1 : pagina,
                        tamanhoPagina == null ? RadarCreditoFiiPapel.Paginacao.TAMANHO_PADRAO : tamanhoPagina);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        }
        return radar.consultar(ticker, dataReferencia)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "FII fora do catálogo"))
                .recortar(filtro, pagina, tamanhoPagina);
    }
}
