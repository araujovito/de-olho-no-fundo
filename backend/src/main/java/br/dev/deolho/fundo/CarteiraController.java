package br.dev.deolho.fundo;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;

/** Carteira do RURA11 como a CDA a declara. Sem devedor: a ligação com o devedor é trabalho da conciliação. */
@RestController
@RequestMapping("/api/fundos/rura11/carteiras")
class CarteiraController {
    private final CarteirasImportadas carteiras;

    CarteiraController(CarteirasImportadas carteiras) { this.carteiras = carteiras; }

    @GetMapping
    List<CarteirasImportadas.Resumo> listar() { return carteiras.vigentes(InformeCvm.CNPJ); }

    @GetMapping("/{competencia}")
    CarteirasImportadas.Carteira consultar(@PathVariable String competencia) {
        YearMonth mes;
        try {
            mes = YearMonth.parse(competencia);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use AAAA-MM");
        }
        return carteiras.vigente(InformeCvm.CNPJ, mes)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sem CDA importada nesta competência"));
    }
}
