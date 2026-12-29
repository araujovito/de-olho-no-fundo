package br.dev.deolho.fundo;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "fundo.importar-resultados-fii", havingValue = "true")
class ImportarResultadosFii implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarResultadosFii.class);
    private final InformeFiiCvm parser;
    private final ResultadosTrimestraisFii resultados;

    ImportarResultadosFii(InformeFiiCvm parser, ResultadosTrimestraisFii resultados) {
        this.parser = parser;
        this.resultados = resultados;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var pedido = ImportarFiisPapel.Pedido.ler(args, YearMonth.now(ZoneId.of("America/Sao_Paulo")));
        if (!pedido.competencias().isEmpty())
            throw new IllegalArgumentException("Use seleção anual para resultados CVM");
        var cnpjs = pedido.tickers().stream().map(InformesFiiPapel.CLASSES::get).collect(Collectors.toSet());
        var fonte = new ImportarFiisPapel.FonteCvm();
        var falhas = new ArrayList<String>();
        for (int ano : pedido.anos()) {
            var inicio = Instant.now();
            var arquivo = fonte.obter(InformeFiiCvm.fonteTrimestral(ano), pedido.diretorio());
            ResultadoFiiCvm.Lote lote = null;
            String erroResultados = null;
            try {
                lote = ResultadoFiiCvm.ler(arquivo.bytes(), ano, arquivo.coleta(), cnpjs);
            } catch (java.io.IOException | RuntimeException e) {
                // CSV de resultados ilegível não impede documentar um informe geral efetivamente lido.
                erroResultados = e.getMessage();
            }
            for (String ticker : pedido.tickers()) {
                String cnpj = InformesFiiPapel.CLASSES.get(ticker);
                var manifesto = new ManifestoColetaFii(
                        ticker,
                        ano,
                        inicio,
                        inicio.atZone(ZoneId.of("America/Sao_Paulo")).toLocalDate(),
                        ManifestoColetaFii.Fonte.de(InformeFiiCvm.fonteMensal(ano), null, pedido.diretorio() != null),
                        ManifestoColetaFii.Fonte.de(
                                InformeFiiCvm.fonteTrimestral(ano), arquivo, pedido.diretorio() != null),
                        null);
                InformeFiiCvm.LoteTrimestral informe = null;
                boolean trimestralLido = false;
                String estado = "FALHA_LEITURA";
                try {
                    informe = parser.lerTrimestralFundo(arquivo.bytes(), ano, arquivo.coleta(), cnpj);
                    trimestralLido = true;
                    if (lote == null) throw new IllegalStateException("CSV de resultados não lido: " + erroResultados);
                    estado = "FALHA_GRAVACAO";
                    int novos = resultados.gravar(ticker, informe, lote);
                    log.info("Resultados FII {} {}: {} novas versões", ticker, ano, novos);
                } catch (InformeFiiCvm.ClasseAusente e) {
                    if (lote == null || lote.classes().containsKey(cnpj)) {
                        falhas.add(ticker + " " + ano);
                        resultados.registrarFalha(
                                manifesto.comLotes(null, null, false, true),
                                lote,
                                "PAR_INCOMPLETO",
                                "Informe geral ou CSV de resultado ausente");
                    }
                    log.info("Informe geral ausente em {} {}", ticker, ano);
                } catch (java.io.IOException | RuntimeException e) {
                    log.error("Resultados FII {} {}: {}", ticker, ano, e.getMessage());
                    resultados.registrarFalha(
                            manifesto.comLotes(null, informe, false, trimestralLido), lote, estado, e.getMessage());
                    falhas.add(ticker + " " + ano);
                }
            }
        }
        if (!falhas.isEmpty()) throw new IllegalStateException("Resultados de FII incompletos: " + falhas);
    }
}
