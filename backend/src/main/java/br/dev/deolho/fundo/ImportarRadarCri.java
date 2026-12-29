package br.dev.deolho.fundo;

import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Carga sob demanda; iniciar a API não baixa nem importa documentos CRI. */
@Component
@ConditionalOnProperty(name = "fundo.importar-radar-cri", havingValue = "true")
class ImportarRadarCri implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarRadarCri.class);
    private final InformesCriGuardados banco;

    ImportarRadarCri(InformesCriGuardados banco) {
        this.banco = banco;
    }

    record Pedido(LocalDate competencia, Path dir) {
        static Pedido ler(ApplicationArguments args, LocalDate hoje) {
            return ler(args, hoje, InformeCriCvm.Tipo.CRI);
        }

        static Pedido ler(ApplicationArguments args, LocalDate hoje, InformeCriCvm.Tipo tipo) {
            String prefixo = "radar-" + tipo.sigla + ".";
            String opCompetencia = prefixo + "competencia";
            String opDir = prefixo + "dir";
            for (String opt : args.getOptionNames())
                if (opt.startsWith(prefixo) && !Set.of(opCompetencia, opDir).contains(opt))
                    throw new IllegalArgumentException("Opção " + tipo + " desconhecida: " + opt);
            var competencia = YearMonth.parse(unico(args, opCompetencia)).atDay(1);
            // Formato conferido no período piloto.
            if (competencia.getYear() < 2026 || competencia.isAfter(hoje))
                throw new IllegalArgumentException("Competência " + tipo + " fora do período piloto");
            return new Pedido(competencia, args.containsOption(opDir) ? Path.of(unico(args, opDir)) : null);
        }

        private static String unico(ApplicationArguments args, String nome) {
            List<String> v = args.getOptionValues(nome);
            if (v == null
                    || v.size() != 1
                    || v.getFirst() == null
                    || v.getFirst().isBlank())
                throw new IllegalArgumentException("Informe --" + nome + " explicitamente e uma vez");
            return v.getFirst();
        }
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        importar(args, InformeCriCvm.Tipo.CRI, banco);
    }

    static void importar(ApplicationArguments args, InformeCriCvm.Tipo tipo, InformesCriGuardados banco)
            throws Exception {
        var p = Pedido.ler(args, LocalDate.now(ZoneId.of("America/Sao_Paulo")), tipo);
        var fonte = tipo.fonte(p.competencia().getYear());
        byte[] zip;
        Instant coleta;
        if (p.dir() != null) {
            var arquivo = p.dir()
                    .resolve("inf_mensal_" + tipo.sigla + "_" + p.competencia().getYear() + ".zip");
            if (!Files.isRegularFile(arquivo)) throw new IllegalArgumentException("ZIP " + tipo + " local ausente");
            coleta = Files.getLastModifiedTime(arquivo).toInstant();
            try (var in = Files.newInputStream(arquivo)) {
                zip = ImportarFiisPapel.lerLimitado(in, InformeCriCvm.LIMITE_ZIP);
            }
            if (!coleta.equals(Files.getLastModifiedTime(arquivo).toInstant()))
                throw new IllegalStateException("ZIP mudou durante leitura");
        } else {
            var http = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(12))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();
            zip = ImportarFiisPapel.baixarComRetentativas(
                    http, fonte, Duration.ofSeconds(90), InformeCriCvm.LIMITE_ZIP, Duration.ofSeconds(2));
            coleta = Instant.now();
        }
        InformeCriCvm.Lote lote;
        try {
            lote = new InformeCriCvm().ler(tipo, zip, p.competencia(), coleta);
        } catch (java.io.IOException | IllegalArgumentException e) {
            banco.observarFalha(tipo, p.competencia(), fonte, CsvCvm.sha256(zip), coleta);
            throw e;
        }
        boolean nova = banco.gravar(lote);
        log.info(
                "Radar {} {}: {} emissões, {} classes, lote {}",
                tipo,
                p.competencia(),
                lote.emissoes().size(),
                lote.classes().size(),
                nova ? "importado" : "já existente");
    }
}
