package br.dev.deolho.fundo;

import br.dev.deolho.fundo.alerta.AlertasGravados;
import br.dev.deolho.fundo.alerta.ListaDeAcompanhamento;
import java.net.URI;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Documentos novos que citam um código vigiado, do entregue mais recentemente para o mais antigo. Só o que a
 * verificação gravou: a rota não chama o Fundos.NET. Não diz se o título foi pago; mostra o trecho e o link.
 */
@RestController
@RequestMapping("/api/alertas")
class AlertasController {
    private static final int LIMITE_MAXIMO = 200;
    private final AlertasGravados gravados;
    private final ListaDeAcompanhamento lista;

    AlertasController(AlertasGravados gravados, ListaDeAcompanhamento lista) {
        this.gravados = gravados;
        this.lista = lista;
    }

    /**
     * @param documentosVerificados documentos em que o código já foi procurado; zero quer dizer "nada verificado
     *                              ainda", que é diferente de "nenhum documento cita o código"
     */
    record Acompanhado(
            String codigo,
            String descricao,
            Set<ListaDeAcompanhamento.Criterio> criterios,
            URI evidencia,
            LocalDate desde,
            List<String> origens,
            int documentosVerificados,
            OffsetDateTime ultimaVerificacao) {}

    record Alertas(String criterio, List<Acompanhado> acompanhados, List<AlertasGravados.Alerta> alertas) {}

    @GetMapping
    Alertas alertas(@RequestParam(required = false) String codigo, @RequestParam(defaultValue = "50") int limite) {
        if (limite < 1 || limite > LIMITE_MAXIMO)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "limite entre 1 e " + LIMITE_MAXIMO);
        var codigos = lista.codigos().stream()
                .filter(c -> codigo == null || c.codigo().equals(codigo))
                .toList();
        if (codigo != null && codigos.isEmpty())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "código fora da lista de acompanhamento");
        var acompanhados = codigos.stream()
                .map(c -> {
                    var cobertura = gravados.cobertura(c.codigo());
                    return new Acompanhado(
                            c.codigo(),
                            c.descricao(),
                            c.criterios(),
                            c.evidencia(),
                            c.desde(),
                            c.origens().stream()
                                    .map(ListaDeAcompanhamento.Origem::nome)
                                    .toList(),
                            cobertura
                                    .map(AlertasGravados.Cobertura::documentosVerificados)
                                    .orElse(0),
                            cobertura
                                    .map(AlertasGravados.Cobertura::ultimaVerificacao)
                                    .orElse(null));
                })
                .toList();
        return new Alertas(lista.criterio(), acompanhados, gravados.alertas(codigo, limite));
    }
}
