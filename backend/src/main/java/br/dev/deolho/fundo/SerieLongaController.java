package br.dev.deolho.fundo;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

@RestController
@RequestMapping("/api/fundos/rura11/serie-longa")
class SerieLongaController {
    private final SerieLonga serie;

    SerieLongaController(SerieLonga serie) { this.serie = serie; }

    /** PL, cota patrimonial e cotistas mês a mês, das duas fontes, com lacunas explícitas. */
    @GetMapping
    SerieLonga.Serie serie() { return serie.serie(); }

    /** Carteira ativo a ativo declarada no informe trimestral FII, na versão vigente. */
    @GetMapping("/carteiras-fii/{dataReferencia}")
    SerieLonga.CarteiraDetalhada carteira(@PathVariable String dataReferencia) {
        LocalDate data;
        try {
            data = LocalDate.parse(dataReferencia);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use AAAA-MM-DD");
        }
        return serie.carteira(data).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Sem informe trimestral importado nessa data"));
    }
}
