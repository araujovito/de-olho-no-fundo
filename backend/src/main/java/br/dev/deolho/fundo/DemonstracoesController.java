package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.Base;
import br.dev.deolho.fundo.companhia.demonstracoes.Quadro;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Demonstrações completas da camada funda Itaúsa (fase I2, docs/itausa-demonstracoes.md). Controller próprio, ao
 * lado do {@code CompanhiasController}, porque a camada funda inclui companhias fora do universo de bolsa (Aegea e
 * NTS) e serve todas as contas, não os sete números da camada larga.
 */
@RestController
@RequestMapping("/api/companhias")
class DemonstracoesController {
    private final DemonstracoesCompletas demonstracoes;

    DemonstracoesController(DemonstracoesCompletas demonstracoes) {
        this.demonstracoes = demonstracoes;
    }

    /**
     * Todas as contas de uma demonstração ({@code BPA}, {@code BPP}, {@code DRE}, {@code DRA}, {@code DFC_MD},
     * {@code DFC_MI}, {@code DMPL}, {@code DVA}) num escopo ({@code ind} ou {@code con}) e num período (data de fim,
     * {@code AAAA-MM-DD}; sem ele, o mais recente). Sem {@code corte}, a última versão; com {@code corte}, a versão
     * vigente naquela data, sem nada entregue depois.
     *
     * <p>400: CNPJ, demonstração, escopo ou data inválidos. 404: CNPJ fora da camada funda.
     */
    @GetMapping("/{cnpj}/demonstracoes")
    DemonstracoesCompletas.Resposta demonstracoes(
            @PathVariable String cnpj,
            @RequestParam(required = false) String demonstracao,
            @RequestParam(required = false) String escopo,
            @RequestParam(required = false) String periodo,
            @RequestParam(required = false) String corte) {
        Quadro quadro;
        Base base;
        LocalDate fim;
        LocalDate dataCorte;
        try {
            quadro = Quadro.doParametro(demonstracao);
            base = Quadro.escopo(escopo);
            fim = data(periodo, "periodo");
            dataCorte = data(corte, "corte");
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        try {
            return demonstracoes
                    .consultar(cnpj, quadro, base, fim, dataCorte)
                    .orElseThrow(
                            () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Companhia fora da camada funda"));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CNPJ inválido");
        }
    }

    private static LocalDate data(String informado, String nome) {
        if (informado == null || informado.isBlank()) return null;
        try {
            return LocalDate.parse(informado.strip());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(nome + " não é uma data AAAA-MM-DD: " + informado);
        }
    }
}
