package br.dev.deolho.fundo;

import br.dev.deolho.fundo.carteira.rastreabilidade.FundoComparado;
import br.dev.deolho.fundo.fundosnet.ColetorFundosNet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Comando manual ({@code --fundo.importar-comparador=true}): para cada fundo do comparador, coleta no Fundos.NET as
 * CDAs e os relatórios gerenciais que ainda não estão no banco (o mesmo coletor do RURA11, com o mesmo ritmo, um
 * fundo depois do outro) e recalcula a rastreabilidade de cada trimestre com CDA.
 *
 * <p>Rodar de novo é seguro: nada é baixado duas vezes e o cálculo substitui o anterior. Termina com erro se algum
 * documento falhou, depois de calcular o que foi possível.
 */
@Component
@ConditionalOnProperty(name = "fundo.importar-comparador", havingValue = "true")
class ImportarComparador implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarComparador.class);
    private final ColetorFundosNet coletor;
    private final RastreabilidadeTrimestral rastreabilidade;

    ImportarComparador(ColetorFundosNet coletor, RastreabilidadeTrimestral rastreabilidade) {
        this.coletor = coletor;
        this.rastreabilidade = rastreabilidade;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        int comFalhas = 0;
        for (var fundo : FundoComparado.TODOS) {
            var r = coletor.importar(fundo.cnpj());
            if (r.comFalhas()) comFalhas++;
            log.info(
                    "Comparador {}: {} documentos listados, {} de interesse; baixados={}, já guardados={}, falhas={}, "
                            + "CDAs recusadas={}",
                    fundo.ticker(),
                    r.listados(),
                    r.doInteresse(),
                    r.baixados(),
                    r.jaGuardados(),
                    r.falhasDownload(),
                    r.recusados());
            for (var registro : rastreabilidade.calcular(fundo)) {
                var m = registro.medida();
                log.info(
                        "Comparador {} {}: {} {}% do PL{}",
                        fundo.ticker(),
                        m.competencia(),
                        m.situacao(),
                        m.percentualDoPl().map(Object::toString).orElse("-"),
                        m.motivo() == null || m.motivo().isBlank() ? "" : " (" + m.motivo() + ")");
            }
        }
        if (comFalhas > 0)
            throw new IllegalStateException(comFalhas + " fundo(s) com falha de coleta ou recusa de CDA; ver o log");
    }
}
