package br.dev.deolho.fundo;

import br.dev.deolho.fundo.carteira.lookthrough.LookThrough;
import br.dev.deolho.fundo.carteira.lookthrough.Sucessoes;
import br.dev.deolho.fundo.lookthrough.DevedoresDosInvestidos;
import br.dev.deolho.fundo.lookthrough.LookThroughDoDisco;
import java.nio.file.Path;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Comando manual ({@code --fundo.importar-lookthrough=true}): calcula o <i>look-through</i> do RURA11 a partir do
 * diretório da coleta ({@code docs/lookthrough.md}) e grava uma versão por competência. Em seguida, se a conciliação
 * do RURA11 da competência já estiver gravada, calcula e grava a exposição por devedor (direta + indireta).
 *
 * <p>O diretório vem de {@code fundo.lookthrough.dados} (no Compose, a variável {@code FUNDO_LOOKTHROUGH_DADOS}
 * montada como volume só de leitura); não há caminho padrão no código. Sem {@code --fundo.competencia}, importa
 * todas as competências com CDA do RURA11 no manifesto. Rodar de novo é seguro: a mesma competência com o mesmo
 * resultado não grava nada; resultado diferente vira versão nova, sem apagar a anterior.
 */
@Component
@ConditionalOnProperty(name = "fundo.importar-lookthrough", havingValue = "true")
class ImportarLookThrough implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarLookThrough.class);
    private final LookThroughGravado gravado;
    private final LookThroughPorDevedor porDevedor;
    private final String dados;

    ImportarLookThrough(
            LookThroughGravado gravado,
            LookThroughPorDevedor porDevedor,
            @Value("${fundo.lookthrough.dados:}") String dados) {
        this.gravado = gravado;
        this.porDevedor = porDevedor;
        this.dados = dados;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (dados.isBlank())
            throw new IllegalStateException("defina fundo.lookthrough.dados (FUNDO_LOOKTHROUGH_DADOS): o diretório da "
                    + "coleta do look-through, com manifesto.tsv");
        var disco = LookThroughDoDisco.abrir(Path.of(dados));
        var pedidas = args.getOptionValues("fundo.competencia");
        List<YearMonth> competencias = pedidas == null
                ? disco.competencias(LookThroughGravado.CNPJ)
                : pedidas.stream().map(YearMonth::parse).toList();
        if (competencias.isEmpty()) throw new IllegalStateException("nenhuma CDA do RURA11 no manifesto de " + dados);
        var investidos = disco.devedoresDosInvestidos(DevedoresDosInvestidos.PERFIS_REGISTRADOS);
        for (var competencia : competencias) {
            var calculo = disco.calcular(
                    LookThroughGravado.CNPJ, competencia, LookThrough.Parametros.PADRAO, Sucessoes.REGISTRADAS);
            var g = gravado.gravar(calculo, Instant.now());
            log.info(
                    "Look-through RURA11 {}: versão {} ({}); PL {}, direta {}, indireta detalhada {}, não detalhada {}; "
                            + "{} documentos",
                    competencia,
                    g.versao(),
                    g.nova() ? "nova" : "já gravada com o mesmo conteúdo",
                    calculo.patrimonioLiquido(),
                    calculo.totalDireto(),
                    calculo.totalIndiretoDetalhado(),
                    calculo.totalIndiretoNaoDetalhado(),
                    calculo.documentos().size());
            var d = porDevedor.gravar(competencia, investidos::fonte, Instant.now());
            if (d.pulada() != null) log.warn("Exposição por devedor {}: não calculada ({})", competencia, d.pulada());
            else
                log.info(
                        "Exposição por devedor {}: versão {} ({}); direta por devedor {}, indireta por devedor {}, "
                                + "direta sem devedor {}, indireta só até o emissor {}, não detalhada {}",
                        competencia,
                        d.versao(),
                        d.nova() ? "nova" : "já gravada com o mesmo conteúdo",
                        d.resultado().diretaPorDevedor(),
                        d.resultado().indiretaPorDevedor(),
                        d.resultado().diretaSemDevedor(),
                        d.resultado().indiretaAteEmissor(),
                        d.resultado().totalNaoDetalhado());
        }
    }
}
