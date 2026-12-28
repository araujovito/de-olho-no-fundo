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
            for (String opt : args.getOptionNames())
                if (opt.startsWith("radar-cri.")
                        && !Set.of("radar-cri.competencia", "radar-cri.dir").contains(opt))
                    throw new IllegalArgumentException("Opção CRI desconhecida: " + opt);
            String mes = unico(args, "radar-cri.competencia");
            var competencia = YearMonth.parse(mes).atDay(1);
            // Formato conferido no período piloto; não assume compatibilidade histórica.
            if (competencia.getYear() < 2026 || competencia.isAfter(hoje))
                throw new IllegalArgumentException("Competência CRI fora do período piloto");
            return new Pedido(
                    competencia, args.containsOption("radar-cri.dir") ? Path.of(unico(args, "radar-cri.dir")) : null);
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
        var p = Pedido.ler(args, LocalDate.now(ZoneId.of("America/Sao_Paulo")));
        var fonte = InformeCriCvm.fonte(p.competencia().getYear());
        byte[] zip;
        Instant coleta;
        if (p.dir() != null) {
            var arquivo = p.dir().resolve("inf_mensal_cri_" + p.competencia().getYear() + ".zip");
            if (!Files.isRegularFile(arquivo)) throw new IllegalArgumentException("ZIP CRI local ausente");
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
            zip = ImportarFiisPapel.baixar(http, fonte, Duration.ofSeconds(90), InformeCriCvm.LIMITE_ZIP);
            coleta = Instant.now();
        }
        var lote = new InformeCriCvm().ler(zip, p.competencia(), coleta);
        boolean nova = banco.gravar(lote);
        log.info(
                "Radar CRI {}: {} emissões, {} classes, lote {}",
                p.competencia(),
                lote.emissoes().size(),
                lote.classes().size(),
                nova ? "importado" : "já existente");
    }
}
