package br.dev.deolho.fundo;

import org.springframework.dao.DataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/operacao")
class OperacaoLeituraController {
    private final OperacaoLeitura leitura;

    OperacaoLeituraController(OperacaoLeitura leitura) {
        this.leitura = leitura;
    }

    record Vivo(String estado) {}

    record Prontidao(String estado, boolean leituraDisponivel) {}

    record FalhaQualidade(String estado) {}

    @GetMapping("/vivo")
    ResponseEntity<Vivo> vivo() {
        // Sem banco: não provocar reinícios por ausência ou atraso de dados.
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Vivo("VIVO"));
    }

    @GetMapping("/prontidao")
    ResponseEntity<Prontidao> prontidao() {
        try {
            leitura.verificarProntidao();
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Prontidao("PRONTO", true));
        } catch (DataAccessException | TransactionException e) {
            return ResponseEntity.status(503)
                    .cacheControl(CacheControl.noStore())
                    .body(new Prontidao("INDISPONIVEL", false));
        }
    }

    @GetMapping("/qualidade")
    ResponseEntity<?> qualidade() {
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(leitura.qualidade());
        } catch (DataAccessException | TransactionException e) {
            return ResponseEntity.status(503)
                    .cacheControl(CacheControl.noStore())
                    .body(new FalhaQualidade("INDISPONIVEL"));
        }
    }
}
