package br.dev.deolho.fundo;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.*;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "fundo.operar-revisao-radar", havingValue = "true")
class OperarRevisaoSecuritizacao implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(OperarRevisaoSecuritizacao.class);
    private static final String PREFIXO = "radar-revisao.";

    @FunctionalInterface
    interface Fonte {
        byte[] baixar(URI origem) throws Exception;
    }

    private final RevisaoFonteSecuritizacao revisao;
    private final Fonte fonte;

    @Autowired
    OperarRevisaoSecuritizacao(RevisaoFonteSecuritizacao revisao) {
        this(revisao, origem -> {
            var http = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(12))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();
            return ImportarFiisPapel.baixarComRetentativas(
                    http, origem, Duration.ofSeconds(90), InformeCriCvm.LIMITE_ZIP, Duration.ofSeconds(2));
        });
    }

    OperarRevisaoSecuritizacao(RevisaoFonteSecuritizacao revisao, Fonte fonte) {
        this.revisao = revisao;
        this.fonte = fonte;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var acao = exigir(args, "acao");
        var tipo = InformeCriCvm.Tipo.valueOf(exigir(args, "tipo"));
        var mes = YearMonth.parse(exigir(args, "competencia")).atDay(1);
        if (mes.getYear() < 2026 || mes.isAfter(LocalDate.now(ZoneId.of("America/Sao_Paulo"))))
            throw new IllegalArgumentException("Competência fora do período piloto");
        var permitidos =
                switch (acao) {
                    case "situacao" -> Set.of("acao", "tipo", "competencia");
                    case "revalidar", "substituir" ->
                        Set.of(
                                "acao",
                                "tipo",
                                "competencia",
                                "observacao-id",
                                "sha256-anterior",
                                "sha256-novo",
                                "parecer");
                    default -> throw new IllegalArgumentException("Use situacao, revalidar ou substituir");
                };
        for (var opt : args.getOptionNames())
            if (opt.startsWith(PREFIXO) && !permitidos.contains(opt.substring(PREFIXO.length())))
                throw new IllegalArgumentException("Opção de revisão desconhecida: " + opt);
        if (acao.equals("situacao")) {
            log.info(
                    "Radar {} {} situação: {}; última observação histórica: {}",
                    tipo,
                    mes,
                    revisao.situacao(tipo, mes),
                    revisao.ultima(tipo, mes));
            return;
        }
        var pedido = new RevisaoFonteSecuritizacao.Pedido(
                RevisaoFonteSecuritizacao.Acao.valueOf(acao.toUpperCase(java.util.Locale.ROOT)),
                tipo,
                mes,
                Long.parseLong(exigir(args, "observacao-id")),
                exigir(args, "sha256-anterior"),
                exigir(args, "sha256-novo"),
                exigir(args, "parecer"));
        // A versão deve estar disponível na URL oficial no instante da operação.
        // Não permitir diretório local ou fornecer uma URL arbitrária para esta revisão.
        var bytes = fonte.baixar(tipo.fonte(mes.getYear()));
        var id = revisao.aplicar(pedido, bytes, Instant.now());
        log.info("Radar {} {} revisão {} ação {} hash {}", tipo, mes, id, pedido.acao(), pedido.shaNovo());
    }

    private static String exigir(ApplicationArguments args, String nome) {
        var v = args.getOptionValues(PREFIXO + nome);
        if (v == null || v.size() != 1 || v.getFirst().isBlank())
            throw new IllegalArgumentException("Informe exatamente --" + PREFIXO + nome + "=...");
        return v.getFirst();
    }
}
