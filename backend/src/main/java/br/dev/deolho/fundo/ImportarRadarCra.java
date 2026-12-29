package br.dev.deolho.fundo;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Importa o lote mensal CRA por solicitação explícita do operador. */
@Component
@ConditionalOnProperty(name = "fundo.importar-radar-cra", havingValue = "true")
class ImportarRadarCra implements ApplicationRunner {
    private final InformesCriGuardados banco;

    ImportarRadarCra(InformesCriGuardados banco) {
        this.banco = banco;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        ImportarRadarCri.importar(args, InformeCriCvm.Tipo.CRA, banco);
    }
}
