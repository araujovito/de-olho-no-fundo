package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.societario.CadeiaSocietaria;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Cadeia societária pelo FRE (fase I1 de docs/ROTEIRO-itausa.md; docs/itausa-fre.md). Fica num controller próprio,
 * ao lado do de companhias, porque cobre também companhias fora do universo de bolsa (a camada funda Itaúsa).
 */
@RestController
@RequestMapping("/api/companhias")
class SocietarioController {
    private final ParticipacoesServidas participacoes;
    private final ControleServido controle;

    SocietarioController(ParticipacoesServidas participacoes, ControleServido controle) {
        this.participacoes = participacoes;
        this.controle = controle;
    }

    /** Participações declaradas: versão vigente e histórico por versão. */
    @GetMapping("/{cnpj}/participacoes")
    ParticipacoesServidas.Participacoes participacoes(@PathVariable String cnpj) {
        return encontrar(() -> participacoes.participacoes(cnpj));
    }

    /** Árvore direta e indireta, com a participação efetiva calculada (produto dos percentuais). */
    @GetMapping("/{cnpj}/cadeia")
    ParticipacoesServidas.Cadeia cadeia(
            @PathVariable String cnpj,
            @RequestParam(defaultValue = "" + ParticipacoesServidas.PROFUNDIDADE_PADRAO) int profundidade) {
        if (profundidade < 1 || profundidade > CadeiaSocietaria.PROFUNDIDADE_MAXIMA)
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "profundidade entre 1 e " + CadeiaSocietaria.PROFUNDIDADE_MAXIMA);
        return encontrar(() -> participacoes.cadeia(cnpj, profundidade));
    }

    /** Posição acionária (PJ pelo nome, PF somada), capital social e distribuição do capital. */
    @GetMapping("/{cnpj}/controle")
    ControleServido.Controle controle(@PathVariable String cnpj) {
        return encontrar(() -> controle.controle(cnpj));
    }

    /** CNPJ inválido: 400; sem FRE importado: 404. */
    private static <T> T encontrar(Supplier<Optional<T>> consulta) {
        try {
            return consulta.get()
                    .orElseThrow(
                            () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Companhia sem FRE importado"));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CNPJ inválido");
        }
    }
}
