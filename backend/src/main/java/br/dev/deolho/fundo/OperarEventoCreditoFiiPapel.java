package br.dev.deolho.fundo;

import br.dev.deolho.fundo.EventosCreditoFiiPapel.Acao;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Categoria;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Declaracao;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Escopo;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Gravacao;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Natureza;
import br.dev.deolho.fundo.EventosCreditoFiiPapel.Trecho;
import br.dev.deolho.fundo.carteira.CodigoDoTitulo;
import br.dev.deolho.fundo.fundosnet.ClienteFundosNet;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "fundo.operar-radar-evento", havingValue = "true")
class OperarEventoCreditoFiiPapel implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(OperarEventoCreditoFiiPapel.class);
    private static final String PREFIXO = "radar-evento.";
    private final EventosCreditoFiiPapel eventos;
    private final ClienteFundosNet cliente;

    OperarEventoCreditoFiiPapel(EventosCreditoFiiPapel eventos, ClienteFundosNet cliente) {
        this.eventos = eventos;
        this.cliente = cliente;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var acao = exigir(args, "acao");
        Set<String> permitidas =
                switch (acao) {
                    case "registrar" ->
                        Set.of(
                                "codigo",
                                "competencia-identidade",
                                "categoria",
                                "data-evento",
                                "natureza",
                                "escopo",
                                "lastro",
                                "sha256",
                                "pagina",
                                "trecho");
                    case "retificar" ->
                        Set.of(
                                "evento-id",
                                "versao-esperada",
                                "categoria",
                                "data-evento",
                                "natureza",
                                "escopo",
                                "lastro",
                                "sha256",
                                "pagina",
                                "trecho");
                    case "cancelar" -> Set.of("evento-id", "versao-esperada", "sha256", "pagina", "trecho");
                    case "conferir-fonte" -> Set.of();
                    default ->
                        throw new IllegalArgumentException("Use registrar, retificar, cancelar ou conferir-fonte");
                };
        for (String nome : args.getOptionNames()) {
            if (!nome.startsWith(PREFIXO)) continue;
            var opcao = nome.substring(PREFIXO.length());
            if (!opcao.equals("acao") && !opcao.equals("documento-id") && !permitidas.contains(opcao))
                throw new IllegalArgumentException("Opção desconhecida para esta ação: " + nome);
        }
        long documento = positivo(exigir(args, "documento-id"));
        if (acao.equals("conferir-fonte")) {
            var arquivo = cliente.baixar(documento);
            eventos.arquivar(arquivo);
            log.info("Fonte oficial {} conferida, SHA-256 {}", documento, arquivo.sha256());
            return;
        }

        String sha = exigir(args, "sha256");
        if (!sha.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("SHA-256 inválido");
        var trecho = new Trecho(Math.toIntExact(positivo(exigir(args, "pagina"))), exigir(args, "trecho"));
        var declaracao = acao.equals("cancelar") ? null : declaracao(args);
        String codigo = acao.equals("registrar") ? exigir(args, "codigo") : null;
        var competencia = acao.equals("registrar")
                ? YearMonth.parse(exigir(args, "competencia-identidade")).atDay(1)
                : null;
        if (codigo != null && !CodigoDoTitulo.valido(codigo)) throw new IllegalArgumentException("Código inválido");
        long id = acao.equals("registrar") ? 0 : positivo(exigir(args, "evento-id"));
        int versao = acao.equals("registrar") ? 0 : Math.toIntExact(positivo(exigir(args, "versao-esperada")));
        var arquivo = cliente.baixar(documento);
        eventos.arquivar(arquivo);
        if (!sha.equals(arquivo.sha256())) throw new IllegalStateException("SHA-256 oficial difere do informado");
        Gravacao gravacao =
                switch (acao) {
                    case "registrar" -> eventos.registrar(codigo, competencia, declaracao, trecho, arquivo);
                    case "retificar" -> eventos.revisar(id, versao, Acao.RETIFICACAO, declaracao, trecho, arquivo);
                    case "cancelar" -> eventos.revisar(id, versao, Acao.CANCELAMENTO, null, trecho, arquivo);
                    default -> throw new IllegalStateException("Ação não executável");
                };
        log.info(
                "Radar documental: evento {} versão {} nova={}",
                gravacao.eventoId(),
                gravacao.versao(),
                gravacao.nova());
    }

    private static Declaracao declaracao(ApplicationArguments args) {
        return new Declaracao(
                Categoria.valueOf(exigir(args, "categoria").toUpperCase(Locale.ROOT)),
                LocalDate.parse(exigir(args, "data-evento")),
                Natureza.valueOf(exigir(args, "natureza").toUpperCase(Locale.ROOT)),
                Escopo.valueOf(exigir(args, "escopo").toUpperCase(Locale.ROOT)),
                args.containsOption(PREFIXO + "lastro") ? exigir(args, "lastro") : null);
    }

    private static long positivo(String s) {
        long n = Long.parseLong(s);
        if (n < 1) throw new IllegalArgumentException("Identificador ou versão deve ser positivo");
        return n;
    }

    private static String exigir(ApplicationArguments args, String nome) {
        var v = args.getOptionValues(PREFIXO + nome);
        if (v == null || v.size() != 1 || v.getFirst().isBlank())
            throw new IllegalArgumentException("Informe exatamente --" + PREFIXO + nome + "=...");
        return v.getFirst();
    }
}
