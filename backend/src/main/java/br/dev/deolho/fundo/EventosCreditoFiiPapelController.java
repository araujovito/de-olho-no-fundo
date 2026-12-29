package br.dev.deolho.fundo;

import br.dev.deolho.fundo.EventosCreditoFiiPapel.Categoria;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Consulta;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Evento;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Filtro;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/fundos/papel")
class EventosCreditoFiiPapelController {
    private final EventosCreditoFiiPapel eventos;

    EventosCreditoFiiPapelController(EventosCreditoFiiPapel eventos) {
        this.eventos = eventos;
    }

    @GetMapping("/{ticker}/radar-credito/eventos")
    Consulta fundo(
            @PathVariable String ticker,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataReferencia,
            @RequestParam(required = false) String codigo,
            @RequestParam(required = false) Categoria categoria,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(defaultValue = "1") int pagina,
            @RequestParam(defaultValue = "50") int tamanhoPagina) {
        return eventos.consultarFundo(ticker, dataReferencia, filtro(codigo, categoria, de, ate, pagina, tamanhoPagina))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "FII fora do catálogo"));
    }

    @GetMapping("/radar-credito/ativos/{codigo}/eventos")
    Consulta ativo(
            @PathVariable String codigo,
            @RequestParam(required = false) Categoria categoria,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(defaultValue = "1") int pagina,
            @RequestParam(defaultValue = "50") int tamanhoPagina) {
        return eventos.consultarAtivo(filtro(codigo, categoria, de, ate, pagina, tamanhoPagina));
    }

    @GetMapping("/radar-credito/eventos/{id}/historico")
    List<Evento> historico(@PathVariable long id) {
        var resultado = eventos.historico(id);
        if (resultado.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Evento não cadastrado");
        return resultado;
    }

    private static Filtro filtro(
            String codigo, Categoria categoria, LocalDate de, LocalDate ate, int pagina, int tamanho) {
        try {
            return new Filtro(codigo, categoria, de, ate, pagina, tamanho);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        }
    }
}
