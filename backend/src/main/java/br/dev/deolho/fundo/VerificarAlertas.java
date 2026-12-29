package br.dev.deolho.fundo;

import br.dev.deolho.fundo.alerta.VerificadorDeAlertas;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Comando manual ({@code --fundo.verificar-alertas=true}): procura os códigos da lista de acompanhamento nos
 * documentos novos do Fundos.NET e grava um alerta para cada documento que cita um deles.
 *
 * <p>Rodar de novo é seguro: um documento já verificado não é baixado nem alertado outra vez. Termina com erro se
 * alguma listagem ou download falhou, depois de verificar todo o resto.
 */
@Component
@ConditionalOnProperty(name = "fundo.verificar-alertas", havingValue = "true")
class VerificarAlertas implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(VerificarAlertas.class);
    private final VerificadorDeAlertas verificador;

    VerificarAlertas(VerificadorDeAlertas verificador) {
        this.verificador = verificador;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var r = verificador.verificar();
        log.info(
                "Alertas: {} de {} origem(ns) listadas, {} documentos listados, {} pendentes; baixados={}, do texto guardado={}, "
                        + "adiados pelo limite={}, ilegíveis de antes={}, falhas={}; verificações gravadas={}, "
                        + "alertas novos={}, "
                        + "status atualizados={}",
                r.origensListadas(),
                r.origens(),
                r.listados(),
                r.pendentes(),
                r.baixados(),
                r.doCache(),
                r.adiados(),
                r.ilegiveis(),
                r.falhas(),
                r.verificacoes(),
                r.alertasNovos(),
                r.statusAtualizados());
        if (r.coberturaParcial()) {
            log.warn(
                    "Alertas: cobertura PARCIAL na janela configurada; origens não listadas={},"
                            + " pendências conhecidas={}. Alertas encontrados não eliminam as lacunas.",
                    r.origens() - r.origensListadas(),
                    r.pendenciasConhecidas());
        } else {
            log.info("Alertas: sem pendências conhecidas na janela e origens configuradas;"
                    + " isso não prova ausência de menções fora da cobertura nem pagamento.");
        }
        if (r.comFalhas())
            throw new IllegalStateException("verificação de alertas com " + r.falhas() + " falha(s); ver o log");
    }
}
