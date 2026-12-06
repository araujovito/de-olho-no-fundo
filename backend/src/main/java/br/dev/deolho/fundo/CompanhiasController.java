package br.dev.deolho.fundo;

import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/companhias")
class CompanhiasController {
    private final Companhias companhias;
    private final CompanhiasTrimestrais trimestrais;
    private final FatosRelevantes fatos;

    CompanhiasController(Companhias companhias, CompanhiasTrimestrais trimestrais, FatosRelevantes fatos) {
        this.companhias = companhias;
        this.trimestrais = trimestrais;
        this.fatos = fatos;
    }

    /** O universo pelo critério público, cada companhia com o último exercício da DFP. */
    @GetMapping
    Companhias.ListaUniverso lista() {
        return companhias.lista();
    }

    /** Série anual da DFP, com a proveniência de cada número. Aceita o CNPJ com ou sem pontuação. */
    @GetMapping("/{cnpj}")
    Companhias.Detalhe detalhe(@PathVariable String cnpj) {
        return encontrar(() -> companhias.detalhe(cnpj));
    }

    /** Série trimestral do ITR (três meses e acumulado do exercício), com a proveniência de cada número. */
    @GetMapping("/{cnpj}/trimestres")
    CompanhiasTrimestrais.Trimestres trimestres(@PathVariable String cnpj) {
        return encontrar(() -> trimestrais.trimestres(cnpj));
    }

    /** Fatos relevantes e comunicados mais recentes (IPE), como a CVM lista, sem resumo. */
    @GetMapping("/{cnpj}/fatos-relevantes")
    FatosRelevantes.Fatos fatosRelevantes(
            @PathVariable String cnpj, @RequestParam(defaultValue = "" + FatosRelevantes.LIMITE_PADRAO) int limite) {
        if (limite < 1 || limite > FatosRelevantes.LIMITE_MAXIMO)
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "limite entre 1 e " + FatosRelevantes.LIMITE_MAXIMO);
        return encontrar(() -> fatos.recentes(cnpj, limite));
    }

    /** CNPJ inválido: 400; fora do universo importado: 404. */
    private static <T> T encontrar(Supplier<Optional<T>> consulta) {
        try {
            return consulta.get()
                    .orElseThrow(() ->
                            new ResponseStatusException(HttpStatus.NOT_FOUND, "Companhia fora do universo importado"));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CNPJ inválido");
        }
    }
}
