package br.dev.deolho.fundo;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/**
 * Comando manual ({@code --fundo.importar-df=true}): guarda as Demonstrações Financeiras do RURA11 que estão no
 * diretório da coleta e lê de cada uma os títulos de crédito, as notas e as provisões ({@link
 * DemonstracoesFinanceirasImportadas}).
 *
 * <p>O diretório vem de {@code fundo.df.dados} (no Compose, a variável {@code FUNDO_DF_DADOS} montada só para
 * leitura): o mesmo da coleta do look-through, com {@code manifesto.tsv} e {@code 42479593000160/<id>.pdf}. Sem ele,
 * relê só as DFs já guardadas no banco. Não vai ao Fundos.NET.
 *
 * <p>Rodar de novo é seguro: nada é gravado em dobro. Termina com erro, depois de processar todas, se alguma DF foi
 * recusada: a recusa quer dizer que a leitura não fecha com o próprio documento, e alguém precisa olhar. Uma
 * restrição do banco violada ao gravar uma DF também vira recusa registrada dela, e as seguintes são processadas; um
 * erro transitório do banco interrompe o comando sem tocar no que já estava gravado.
 */
@Component
@ConditionalOnProperty(name = "fundo.importar-df", havingValue = "true")
class ImportarDemonstracaoFinanceira implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ImportarDemonstracaoFinanceira.class);
    private final DemonstracoesFinanceirasImportadas dfs;
    private final String dados;

    ImportarDemonstracaoFinanceira(DemonstracoesFinanceirasImportadas dfs, @Value("${fundo.df.dados:}") String dados) {
        this.dfs = dfs;
        this.dados = dados;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (!dados.isBlank())
            for (var g : dfs.guardarDoDiretorio(Path.of(dados), InformeCvm.CNPJ))
                log.info("DF {} ({}): arquivo {}", g.documentoId(), g.dataReferencia(), g.situacao());
        var recusadas = new ArrayList<String>();
        var agora = Instant.now();
        for (long id : dfs.guardadas(InformeCvm.CNPJ)) {
            DemonstracoesFinanceirasImportadas.Processamento p;
            try {
                p = dfs.processar(id, agora);
            } catch (DataIntegrityViolationException e) {
                // Uma DF que o banco recusa não pode parar as outras: a recusa fica gravada e a importação segue. Só
                // violação de restrição: é a DF que não cabe no banco, e tentar de novo dá o mesmo erro. Erro
                // transitório (lock, deadlock, timeout, conexão) sobe e para o comando: a DF já importada fica como
                // está, porque registrar a recusa apagaria as linhas dela por um problema que não é do documento.
                log.error("DF {}: o banco recusou a gravação", id, e);
                p = dfs.recusarPorFalhaNoBanco(id, agora, e);
            }
            if (p.situacao() == DemonstracoesFinanceirasImportadas.Situacao.RECUSADO) {
                log.error("DF {} recusada: {}", id, p.detalhe());
                recusadas.add(id + " (" + p.detalhe() + ")");
            } else
                log.info(
                        "DF {} ({}): {}, {} títulos, {} itens de provisão; {}",
                        id,
                        p.dataBase(),
                        p.situacao(),
                        p.titulos(),
                        p.provisoes(),
                        p.detalhe());
        }
        if (!recusadas.isEmpty()) throw new IllegalStateException("DF recusada: " + String.join("; ", recusadas));
    }
}
