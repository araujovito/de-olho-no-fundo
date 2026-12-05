package br.dev.deolho.fundo;

import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Comando manual ({@code --fundo.importar-conciliacao=true}): extrai a tabela de devedores de todos os Relatórios
 * Gerenciais do RURA11 já guardados e concilia cada competência trimestral com a CDA, com o histórico dos trimestres
 * anteriores. Não vai ao Fundos.NET: usa o que {@code importar-carteira} guardou.
 *
 * <p>Rodar de novo é seguro: extração e conciliação iguais às gravadas não gravam nada; diferentes (extrator ou regra
 * novos) substituem a extração e viram versão nova da conciliação, sem apagar a anterior. Relatório recusado fica com
 * o motivo nas verificações e não para os outros; o trimestre dele fica sem conciliação e o comando termina bem. Termina
 * com erro, depois de processar todo o resto, só se um trimestre com CDA ficou sem conciliação sem motivo gravado.
 */
@Component
@ConditionalOnProperty(name = "fundo.importar-conciliacao", havingValue = "true")
class ImportarConciliacao implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarConciliacao.class);
    private final RelatoriosGerenciaisImportados relatorios;
    private final ConciliacoesGravadas conciliacoes;

    ImportarConciliacao(RelatoriosGerenciaisImportados relatorios, ConciliacoesGravadas conciliacoes) {
        this.relatorios = relatorios;
        this.conciliacoes = conciliacoes;
    }

    @Override
    public void run(ApplicationArguments args) {
        exigirMotivoGravado(executar(Instant.now()));
    }

    /**
     * Falha só se algum trimestre ficou sem conciliação sem motivo gravado (relatório não guardado, CDA que o leitor
     * atual não lê mais). Relatório ou CDA recusados na leitura têm o motivo nas verificações do documento: é o
     * resultado esperado da autoverificação, não erro do comando.
     */
    static void exigirMotivoGravado(ConciliacoesGravadas.Execucao execucao) {
        var semMotivo =
                execucao.puladas().stream().filter(p -> !p.motivoGravado()).toList();
        if (!semMotivo.isEmpty())
            throw new IllegalStateException(semMotivo.size() + " trimestre(s) com CDA sem conciliação e sem motivo "
                    + "gravado: "
                    + String.join(
                            "; ",
                            semMotivo.stream()
                                    .map(p -> p.competencia() + " (" + p.motivo() + ")")
                                    .toList()));
    }

    ConciliacoesGravadas.Execucao executar(Instant agora) {
        var contagem = new java.util.EnumMap<RelatoriosGerenciaisImportados.Situacao, Integer>(
                RelatoriosGerenciaisImportados.Situacao.class);
        for (long id : relatorios.guardados(InformeCvm.CNPJ)) {
            var p = relatorios.processar(id, agora);
            contagem.merge(p.situacao(), 1, Integer::sum);
            if (p.situacao() == RelatoriosGerenciaisImportados.Situacao.RECUSADO)
                log.warn("Relatório Gerencial {} ({}) recusado: {}", id, p.competencia(), p.detalhe());
            else
                log.info(
                        "Relatório Gerencial {} ({}): {}, {} linhas; {}",
                        id,
                        p.competencia(),
                        p.situacao(),
                        p.linhas(),
                        p.detalhe());
        }
        log.info("Relatórios Gerenciais do RURA11: {}", contagem);
        var execucao = conciliacoes.conciliar(InformeCvm.CNPJ, agora);
        for (var g : execucao.gravadas()) {
            var c = g.plana();
            log.info(
                    "Conciliação RURA11 {}: versão {} ({}); {}% conciliado (R$ {} de {} mi), {} pares, {} divergências; "
                            + "CDA id {}, relatório id {}",
                    g.competencia(),
                    g.versao(),
                    g.nova() ? "nova" : "já gravada com o mesmo conteúdo",
                    c.fracaoConciliada().movePointRight(2).setScale(2, java.math.RoundingMode.HALF_UP),
                    c.valorConciliadoMilhoes(),
                    c.valorConciliavelMilhoes(),
                    c.pares().size(),
                    c.divergencias().size(),
                    c.documentoCda(),
                    c.documentoRelatorio());
        }
        execucao.puladas().forEach(p -> {
            if (p.motivoGravado())
                log.warn("Conciliação RURA11 {}: não feita, motivo gravado: {}", p.competencia(), p.motivo());
            else log.error("Conciliação RURA11 {}: não feita: {}", p.competencia(), p.motivo());
        });
        return execucao;
    }
}
