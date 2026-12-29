package br.dev.deolho.fundo;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Somente um ZIP local original e uma versão específica; nunca habilitado normalmente. */
@Component
@ConditionalOnProperty(name = "fundo.reparar-precisao-fii", havingValue = "true")
class ExecutarReparoPrecisaoFii implements ApplicationRunner {
    private final InformeFiiCvm parser;
    private final ReparoPrecisaoFii reparo;

    @Value("${fundo.importar-fiis-papel:false}")
    private boolean importacaoAtiva;

    ExecutarReparoPrecisaoFii(InformeFiiCvm parser, ReparoPrecisaoFii reparo) {
        this.parser = parser;
        this.reparo = reparo;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (importacaoAtiva)
            throw new IllegalArgumentException("Importação e reparo devem ser executados separadamente");
        var opcoes = Set.of("reparo-fii.dir", "reparo-fii.ticker", "reparo-fii.referencia", "reparo-fii.versao");
        for (var opcao : args.getOptionNames()) {
            if (opcao.startsWith("reparo-fii.") && !opcoes.contains(opcao)
                    || opcao.startsWith("fiis-papel.")
                    || opcao.equals("fundo.importar-fiis-papel"))
                throw new IllegalArgumentException("Opção incompatível com reparo: " + opcao);
        }
        String ticker = opcao(args, "reparo-fii.ticker").strip().toUpperCase(Locale.ROOT);
        String cnpj = InformesFiiPapel.CLASSES.get(ticker);
        var referencia = LocalDate.parse(opcao(args, "reparo-fii.referencia"));
        int versao = Integer.parseInt(opcao(args, "reparo-fii.versao"));
        Path dir = Path.of(opcao(args, "reparo-fii.dir"));
        if (cnpj == null
                || versao < 1
                || referencia.getYear() < ImportarFiisPapel.PRIMEIRO_ANO
                || !Files.isDirectory(dir))
            throw new IllegalArgumentException("Classe, referência, versão ou diretório inválido");
        var arquivo = new ImportarFiisPapel.FonteCvm().obter(InformeFiiCvm.fonteTrimestral(referencia.getYear()), dir);
        var lote = parser.lerTrimestralFundo(
                arquivo.bytes(),
                referencia.getYear(),
                arquivo.coleta(),
                cnpj,
                List.of(java.time.YearMonth.from(referencia)));
        int n = reparo.reparar(ticker, lote, referencia, versao);
        LoggerFactory.getLogger(getClass())
                .info("Reparo de precisão: {} {} v{}: {} posições ajustadas", ticker, referencia, versao, n);
    }

    private static String opcao(ApplicationArguments args, String nome) {
        var v = args.getOptionValues(nome);
        if (v == null || v.size() != 1 || v.getFirst().isBlank())
            throw new IllegalArgumentException("Informe --" + nome + " explicitamente");
        return v.getFirst();
    }
}
