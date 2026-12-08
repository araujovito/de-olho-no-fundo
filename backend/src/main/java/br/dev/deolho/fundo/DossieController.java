package br.dev.deolho.fundo;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Dossiê de devedores: identidade por fonte, exposição com a página da carta, eventos de crédito com o trecho literal,
 * a matriz de exposição devedor × fator pelas regras escritas e as divergências entre fontes. Sem leitura de impacto.
 */
@RestController
@RequestMapping("/api/devedores")
class DossieController {
    private final DossieDevedores dossie;

    DossieController(DossieDevedores dossie) {
        this.dossie = dossie;
    }

    /** Os devedores do inventário mais recente, com a situação informada, o último evento e o resumo da matriz. */
    @GetMapping
    DossieDevedores.Lista lista() {
        return dossie.lista();
    }

    /** O dossiê de um devedor, pela chave de /api/devedores (a mesma da linha do tempo). */
    @GetMapping("/{chave}")
    DossieDevedores.Dossie dossie(@PathVariable String chave) {
        if (!chave.matches("[a-z0-9]{1,200}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a chave de /api/devedores");
        return dossie.dossie(chave)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Devedor fora do inventário"));
    }
}
