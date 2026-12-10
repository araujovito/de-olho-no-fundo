package br.dev.deolho.fundo;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Governança e controle da camada funda da Itaúsa (fase I5): partes relacionadas, remuneração por órgão, auditor,
 * CGVN, VLMO agregado e recompras. Controller próprio, separado do das companhias do universo: o escopo é outro (a
 * lista da camada funda, com Aegea e NTS, que não estão no universo de bolsa).
 */
@RestController
class GovernancaController {
    private final GovernancaServida servida;

    GovernancaController(GovernancaServida servida) {
        this.servida = servida;
    }

    /**
     * CNPJ com ou sem pontuação. {@code meses}: quantos meses do VLMO, do mais recente para trás (padrão 3, de 1 a 24).
     * CNPJ inválido ou meses fora da faixa: 400; fora da camada funda: 404.
     */
    @GetMapping("/api/companhias/{cnpj}/governanca")
    GovernancaServida.Resposta governanca(
            @PathVariable String cnpj,
            @RequestParam(defaultValue = "" + GovernancaServida.MESES_VLMO_PADRAO) int meses) {
        if (meses < 1 || meses > GovernancaServida.MESES_VLMO_MAXIMO)
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "meses entre 1 e " + GovernancaServida.MESES_VLMO_MAXIMO);
        try {
            return servida.governanca(cnpj, meses)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND, "Companhia fora da camada funda da Itaúsa"));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CNPJ inválido");
        }
    }
}
