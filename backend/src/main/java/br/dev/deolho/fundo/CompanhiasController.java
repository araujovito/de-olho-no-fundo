package br.dev.deolho.fundo;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/companhias")
class CompanhiasController {
    private final Companhias companhias;

    CompanhiasController(Companhias companhias) {
        this.companhias = companhias;
    }

    /** O universo pelo critério público, cada companhia com o último exercício da DFP. */
    @GetMapping
    Companhias.ListaUniverso lista() {
        return companhias.lista();
    }

    /** Série anual da DFP, com a proveniência de cada número. Aceita o CNPJ com ou sem pontuação. */
    @GetMapping("/{cnpj}")
    Companhias.Detalhe detalhe(@PathVariable String cnpj) {
        try {
            return companhias
                    .detalhe(cnpj)
                    .orElseThrow(() ->
                            new ResponseStatusException(HttpStatus.NOT_FOUND, "Companhia fora do universo importado"));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CNPJ inválido");
        }
    }
}
