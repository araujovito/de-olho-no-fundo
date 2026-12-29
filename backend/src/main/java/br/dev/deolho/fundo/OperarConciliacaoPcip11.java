package br.dev.deolho.fundo;

import br.dev.deolho.fundo.fundosnet.ArquivosFundosNet;
import br.dev.deolho.fundo.fundosnet.ClienteFundosNet;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.YearMonth;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "fundo.operar-conciliacao-pcip", havingValue = "true")
class OperarConciliacaoPcip11 implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(OperarConciliacaoPcip11.class);
    private final ConciliacaoPcip11 conciliacao;
    private final ClienteFundosNet cliente;
    private final ArquivosFundosNet arquivos;

    OperarConciliacaoPcip11(ConciliacaoPcip11 conciliacao, ClienteFundosNet cliente, ArquivosFundosNet arquivos) {
        this.conciliacao = conciliacao;
        this.cliente = cliente;
        this.arquivos = arquivos;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var amostra = ConciliacaoPcipAmostra.exigir(YearMonth.parse(exigir(args, "competencia")));
        var acao = exigir(args, "acao");
        switch (acao) {
            case "importar" -> {
                byte[] resultado;
                try (var entrada = Files.newInputStream(Path.of(exigir(args, "resultado")))) {
                    resultado = ImportarFiisPapel.lerLimitado(entrada, 512 * 1024);
                }
                if (!amostra.shaSnapshot().equals(CsvCvm.sha256(resultado)))
                    throw new IllegalArgumentException("Resultado diferente do auditado para a competência");
                conferirRelatorio(amostra);
                var id = conciliacao.importar(amostra, resultado, Instant.now());
                log.info("PCIP11 {} snapshot={} sha256={}", amostra.competencia(), id, amostra.shaSnapshot());
            }
            case "aprovar" -> {
                var hash = exigir(args, "sha256-snapshot");
                var fii = exigir(args, "sha256-informe");
                var pdf = exigir(args, "sha256-relatorio");
                var cri = exigir(args, "sha256-cri");
                var parecer = exigir(args, "parecer");
                ConciliacaoPcip11.exigirRevisao(amostra, hash, fii, pdf, cri, parecer);
                conferirRelatorio(amostra);
                conciliacao.revisar(amostra, hash, fii, pdf, cri, parecer, Instant.now());
                log.info("PCIP11 {} revisão registrada para {}", amostra.competencia(), hash);
            }
            case "revogar" -> {
                var revogada = conciliacao.revogar(amostra, exigir(args, "sha256-snapshot"), Instant.now());
                log.info("PCIP11 {} revisão revogada={}", amostra.competencia(), revogada);
            }
            case "verificar-fontes" -> conferirRelatorio(amostra);
            case "situacao" -> log.info("PCIP11 {} {}", amostra.competencia(), conciliacao.consultar(amostra));
            default ->
                throw new IllegalArgumentException("Use importar, aprovar, revogar, verificar-fontes ou situacao");
        }
    }

    private void conferirRelatorio(ConciliacaoPcipAmostra amostra) throws Exception {
        var doc = amostra.relatorioVigente(cliente.listar(ConciliacaoPcipAmostra.CNPJ));
        if (doc == null) {
            conciliacao.invalidarRelatorio(amostra, Instant.now());
            throw new IllegalStateException(
                    "Relatório do perfil ausente, inativo ou com versão divergente no Fundos.NET");
        }
        var arquivo = cliente.baixar(doc.id());
        if (!amostra.arquivoCorresponde(arquivo)) {
            conciliacao.invalidarRelatorio(amostra, Instant.now());
            throw new IllegalStateException("Bytes do relatório diferem dos conferidos");
        }
        if (arquivos.guardar(ConciliacaoPcipAmostra.CNPJ, doc, arquivo) == ArquivosFundosNet.Guarda.DIVERGENTE) {
            conciliacao.invalidarRelatorio(amostra, Instant.now());
            throw new IllegalStateException("Bytes do relatório diferem do documento armazenado");
        }
    }

    private static String exigir(ApplicationArguments args, String opcao) {
        var valores = args.getOptionValues("pcip." + opcao);
        if (valores == null || valores.size() != 1 || valores.getFirst().isBlank())
            throw new IllegalArgumentException("Informe exatamente --pcip." + opcao + "=...");
        return valores.getFirst();
    }
}
