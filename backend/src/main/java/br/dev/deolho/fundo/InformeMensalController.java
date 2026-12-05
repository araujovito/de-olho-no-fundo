package br.dev.deolho.fundo;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;

@RestController
@RequestMapping("/api/fundos/rura11/informes-mensais")
class InformeMensalController {
    private final InformesMensais informes;

    InformeMensalController(InformesMensais informes) { this.informes = informes; }

    @GetMapping
    List<InformesMensais.Observacao> listar() { return informes.vigentes(); }

    @GetMapping("/{competencia}/versoes")
    List<InformesMensais.Observacao> versoes(@PathVariable String competencia) {
        try {
            var resultado = informes.consultar(YearMonth.parse(competencia).atDay(1), null);
            if (resultado.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Sem informe importado");
            return resultado;
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use AAAA-MM");
        }
    }
}
