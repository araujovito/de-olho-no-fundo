package br.dev.deolho.fundo;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.holding.Importacao;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Importa o motor da holding da Itaúsa, 30/09/2026 (docs/itausa-motor.md), a partir de arquivos já baixados:
 *
 * <ul>
 *   <li>{@code --holding.cvm=DIR}: pasta com {@code itr_cia_aberta_2026.zip} e {@code fre_cia_aberta_2026.zip} da
 *       CVM;
 *   <li>{@code --holding.itr=ARQUIVO}: o pacote do ITR baixado do RAD (ZIP com o PDF) ou o próprio PDF.
 * </ul>
 *
 * Uma regra bloqueante reprovada recusa tudo e encerra com erro; rodar de novo com os mesmos arquivos não grava nada.
 */
@Component
@ConditionalOnProperty(name = "fundo.importar-holding", havingValue = "true")
class ImportarMotorHolding implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarMotorHolding.class);
    private final HoldingsCvm leitor;
    private final HoldingsGravadas gravadas;

    ImportarMotorHolding(HoldingsCvm leitor, HoldingsGravadas gravadas) {
        this.leitor = leitor;
        this.gravadas = gravadas;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var cvm = Path.of(unico(args, "holding.cvm"));
        var itr = Path.of(unico(args, "holding.itr"));
        int ano = Importacao.PERIODO.getYear();
        var fontes = leitor.fontes(
                Files.readAllBytes(cvm.resolve("itr_cia_aberta_" + ano + ".zip")),
                Files.readAllBytes(cvm.resolve("fre_cia_aberta_" + ano + ".zip")),
                Files.readAllBytes(itr),
                itr.getFileName().toString());
        try {
            var lote = Importacao.montar(fontes);
            var nova = gravadas.gravar(lote, Instant.now());
            long informativas =
                    lote.verificacoes().stream().filter(v -> !v.aprovada()).count();
            log.info(
                    "Motor da holding {} {}: {} insumos, {} linhas de soma das partes, {} verificações ({} informativas"
                            + " reprovadas); {}",
                    lote.cnpjHolding(),
                    lote.periodo(),
                    lote.insumos().size(),
                    lote.somaDasPartes().size(),
                    lote.verificacoes().size(),
                    informativas,
                    nova ? "gravado" : "já estava gravado");
        } catch (DocumentoRecusado e) {
            log.error("Importação recusada: {}", e.getMessage());
            throw e;
        }
    }

    private static String unico(ApplicationArguments args, String nome) {
        var valores = args.getOptionValues(nome);
        if (valores == null || valores.size() != 1) throw new IllegalArgumentException("Informe --" + nome + "=...");
        return valores.getFirst();
    }
}
