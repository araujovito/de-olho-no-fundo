package br.dev.deolho.fundo;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/fundos/papel")
class CatalogoFiiPapelController {
    private final CatalogoFiiPapel catalogo;

    CatalogoFiiPapelController(CatalogoFiiPapel catalogo) {
        this.catalogo = catalogo;
    }

    /** Pilotos e suas últimas declarações importadas. Ausência de informe não exclui um fundo do catálogo. */
    @GetMapping
    List<CatalogoFiiPapel.Resumo> listar() {
        return catalogo.listar();
    }

    /** Últimas declarações e posições do informe trimestral vigente na data importada mais recente. */
    @GetMapping("/{ticker}")
    CatalogoFiiPapel.Ficha ficha(@PathVariable String ticker) {
        return catalogo.ficha(ticker)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "FII fora do catálogo piloto"));
    }
}
