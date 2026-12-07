package br.dev.deolho.fundo;

import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Títulos de crédito do RURA11 por código (CRA, CRI e CPR), a partir das Demonstrações Financeiras importadas. Cada
 * campo diz de que fonte vem e como se liga ao código: a DF imprime o código (confirmado); CDA e Relatório Gerencial
 * não imprimem (provável). Ver {@link CreditoServido}.
 */
@RestController
@RequestMapping("/api/credito")
class CreditoController {
    private final CreditoServido credito;

    CreditoController(CreditoServido credito) {
        this.credito = credito;
    }

    /** Os títulos das DFs importadas, com os dados da DF mais recente em que cada código aparece. */
    @GetMapping
    CreditoServido.Lista listar() {
        return credito.lista(InformeCvm.CNPJ);
    }

    /** A ficha do título: DF por data-base, provisões que citam o código, posição provável na CDA e no relatório. */
    @GetMapping("/{codigo}")
    CreditoServido.Ficha ficha(@PathVariable String codigo) {
        var normalizado = codigo.trim().toUpperCase(Locale.ROOT);
        if (!normalizado.matches("[0-9A-Z]{8,14}"))
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Código do ativo: de 8 a 14 letras e dígitos, como CRA022007KK");
        return credito.ficha(InformeCvm.CNPJ, normalizado)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Código fora das tabelas de CRA, CRI e CPR das DFs importadas"));
    }
}
