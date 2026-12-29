package br.dev.deolho.fundo;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/fundos/papel")
class HistoricoCarteiraFiiPapelController {
    private final HistoricoCarteiraFiiPapel historico;

    HistoricoCarteiraFiiPapelController(HistoricoCarteiraFiiPapel historico) {
        this.historico = historico;
    }

    @GetMapping("/{ticker}/carteira/competencias")
    HistoricoCarteiraFiiPapel.Competencias competencias(
            @PathVariable String ticker,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "50") int tamanho) {
        return historico
                .competencias(ticker, pagina(pagina, tamanho))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "FII fora do catálogo"));
    }

    @GetMapping("/{ticker}/carteira")
    HistoricoCarteiraFiiPapel.Carteira carteira(
            @PathVariable String ticker,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataReferencia,
            @RequestParam(required = false) Integer versao,
            @RequestParam(required = false) String tipo,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "50") int tamanho) {
        if (versao != null && versao < 1)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A versão deve ser positiva");
        if (tipo != null && tipo.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O tipo informado deve conter texto");
        return historico
                .consultar(ticker, dataReferencia, versao, tipo, pagina(pagina, tamanho))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "FII fora do catálogo"));
    }

    @GetMapping("/comparacao-carteira")
    HistoricoCarteiraFiiPapel.Comparacao comparar(
            @RequestParam String tickers,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataReferencia) {
        var selecao = Arrays.stream(tickers.split(",", -1))
                .map(ticker -> ticker.strip().toUpperCase(Locale.ROOT))
                .toList();
        if (selecao.size() < 2
                || selecao.size() > InformesFiiPapel.CLASSES.size()
                || new HashSet<>(selecao).size() != selecao.size()
                || !InformesFiiPapel.CLASSES.keySet().containsAll(selecao))
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Selecione dois ou mais tickers distintos do catálogo, separados por vírgula");
        return historico.comparar(selecao, dataReferencia);
    }

    private static HistoricoCarteiraFiiPapel.Pagina pagina(int pagina, int tamanho) {
        if (pagina < 0 || tamanho < 1 || tamanho > 200)
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Use página não negativa e tamanho entre 1 e 200");
        return new HistoricoCarteiraFiiPapel.Pagina(pagina, tamanho);
    }
}
