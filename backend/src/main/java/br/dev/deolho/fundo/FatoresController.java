package br.dev.deolho.fundo;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Fatores externos: o catálogo e os pontos de cada série, com a fonte e a licença. Sem leitura de impacto. */
@RestController
@RequestMapping("/api/fatores")
class FatoresController {
    private final FatoresExternos fatores;

    FatoresController(FatoresExternos fatores) {
        this.fatores = fatores;
    }

    /** Todas as séries do catálogo (importadas ou não), com a última data, e as lacunas com o motivo. */
    @GetMapping
    FatoresExternos.CatalogoResposta catalogo() {
        return fatores.catalogo();
    }

    /**
     * Pontos de uma série, a última versão de cada um. {@code desde} aceita AAAA-MM ou AAAA-MM-DD e compara com a data
     * de referência; {@code recorte} filtra pelo recorte exato (a UF no diesel, por exemplo).
     */
    @GetMapping("/{serie}")
    FatoresExternos.PontosResposta pontos(
            @PathVariable String serie,
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String recorte) {
        return fatores.pontos(serie, data(desde), recorte)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Série fora do catálogo"));
    }

    static LocalDate data(String desde) {
        if (desde == null || desde.isBlank()) return null;
        try {
            if (desde.length() == 7) return YearMonth.parse(desde).atDay(1);
            return LocalDate.parse(desde);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "desde no formato AAAA-MM ou AAAA-MM-DD");
        }
    }
}
