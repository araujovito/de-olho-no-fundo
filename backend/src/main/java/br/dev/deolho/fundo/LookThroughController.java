package br.dev.deolho.fundo;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * O <i>look-through</i> do RURA11 por competência, como foi gravado pela importação. Cada resposta leva a
 * competência, a versão do cálculo e, em cada número, os documentos do Fundos.NET de onde saiu e a data da coleta.
 * Sem {@code versao}, a mais recente.
 */
@RestController
@RequestMapping("/api/fundos/rura11/lookthrough")
class LookThroughController {
    private static final int LIMITE_MAXIMO = 100;
    private final LookThroughGravado gravado;
    private final LookThroughPorDevedor porDevedor;

    LookThroughController(LookThroughGravado gravado, LookThroughPorDevedor porDevedor) {
        this.gravado = gravado;
        this.porDevedor = porDevedor;
    }

    /** Competências com look-through gravado, com as versões de cada uma. */
    @GetMapping
    List<LookThroughGravado.Competencia> competencias() {
        return gravado.competencias();
    }

    /** Direta, indireta detalhada e não detalhada, que somam o PL, e o não detalhado por motivo. */
    @GetMapping("/{competencia}")
    LookThroughGravado.Resumo resumo(@PathVariable String competencia, @RequestParam(required = false) Integer versao) {
        return existe(gravado.resumo(mes(competencia), versao));
    }

    /** Maiores exposições por emissor declarado (não por devedor), com direta e indireta separadas. */
    @GetMapping("/{competencia}/emissores")
    LookThroughGravado.Emissores emissores(
            @PathVariable String competencia,
            @RequestParam(required = false) Integer versao,
            @RequestParam(defaultValue = "total") String ordem,
            @RequestParam(defaultValue = "10") int limite) {
        if (limite < 1 || limite > LIMITE_MAXIMO)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "limite entre 1 e " + LIMITE_MAXIMO);
        LookThroughGravado.Ordem o;
        try {
            o = LookThroughGravado.Ordem.valueOf(ordem.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ordem: total, direta ou indireta");
        }
        return existe(gravado.emissores(mes(competencia), versao, o, limite));
    }

    /**
     * Exposição por devedor somando direta e indireta, com as parcelas sem devedor (direta sem par, indireta só até o
     * emissor, não detalhada) e o motivo de cada uma. Sem {@code limite}, todos os devedores.
     */
    @GetMapping("/{competencia}/devedores")
    LookThroughPorDevedor.Resposta devedores(
            @PathVariable String competencia,
            @RequestParam(required = false) Integer versao,
            @RequestParam(required = false) Integer limite) {
        if (limite != null && (limite < 1 || limite > LIMITE_MAXIMO))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "limite entre 1 e " + LIMITE_MAXIMO);
        return existe(porDevedor.consultar(mes(competencia), versao, limite));
    }

    /** Cada parcela não detalhada, com o motivo e o nó do documento de onde saiu. */
    @GetMapping("/{competencia}/nao-detalhado")
    LookThroughGravado.NaoDetalhado naoDetalhado(
            @PathVariable String competencia, @RequestParam(required = false) Integer versao) {
        return existe(gravado.naoDetalhado(mes(competencia), versao));
    }

    /** Casos de recuperação: CRA original → fundo veículo, com as evidências (id do documento e página). */
    @GetMapping("/{competencia}/ligacoes-de-recuperacao")
    LookThroughGravado.Ligacoes ligacoes(
            @PathVariable String competencia, @RequestParam(required = false) Integer versao) {
        return existe(gravado.ligacoes(mes(competencia), versao));
    }

    private static YearMonth mes(String competencia) {
        try {
            return YearMonth.parse(competencia);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use AAAA-MM");
        }
    }

    private static <T> T existe(Optional<T> resposta) {
        return resposta.orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Sem look-through gravado nessa competência (ou nessa versão)"));
    }
}
