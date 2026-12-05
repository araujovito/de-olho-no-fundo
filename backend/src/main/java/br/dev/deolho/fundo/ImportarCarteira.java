package br.dev.deolho.fundo;

import br.dev.deolho.fundo.fundosnet.ColetorFundosNet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Comando manual ({@code --fundo.importar-carteira=true}): coleta no Fundos.NET as CDAs e os relatórios
 * gerenciais do RURA11 que ainda não estão no banco, guarda o arquivo cru e importa as CDAs.
 *
 * <p>Rodar de novo é seguro: nada é baixado duas vezes e nada é gravado em dobro. Termina com erro se algum
 * documento falhou ou foi recusado, depois de processar todos os outros.
 */
@Component
@ConditionalOnProperty(name = "fundo.importar-carteira", havingValue = "true")
class ImportarCarteira implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarCarteira.class);
    private final ColetorFundosNet coletor;

    ImportarCarteira(ColetorFundosNet coletor) {
        this.coletor = coletor;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var r = coletor.importar(InformeCvm.CNPJ);
        log.info("Carteira RURA11: {} documentos listados, {} de interesse; baixados={}, já guardados={}, "
                        + "divergentes={}, falhas de download={}; CDAs importadas={}, recusadas={}, já importadas={}; "
                        + "só arquivo cru (sem extrator)={}",
                r.listados(), r.doInteresse(), r.baixados(), r.jaGuardados(), r.divergentes(), r.falhasDownload(),
                r.importados(), r.recusados(), r.jaProcessados(), r.semProcessador());
        if (r.comFalhas())
            throw new IllegalStateException("importação da carteira com " + r.falhasDownload() + " falha(s) de download, "
                    + r.recusados() + " recusa(s) e " + r.divergentes() + " divergência(s) de arquivo; ver o log");
    }
}
