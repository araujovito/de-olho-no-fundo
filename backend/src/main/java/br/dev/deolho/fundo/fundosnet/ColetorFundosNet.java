package br.dev.deolho.fundo.fundosnet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Coleta os documentos de um fundo no Fundos.NET e entrega cada um ao processador do seu tipo.
 *
 * <p>Duas etapas separadas, de propósito:
 * <ol>
 *   <li><b>coleta</b>: lista os documentos, baixa só os ids que ainda não estão no banco e guarda o arquivo cru
 *       (cada um na sua transação, para que um download que falha não desfaça os anteriores);</li>
 *   <li><b>processamento</b>: percorre o que está guardado, não o que acabou de ser baixado. Assim um
 *       documento recusado ontem, ou de um tipo cujo extrator ficou pronto hoje, é processado de novo a partir
 *       do arquivo guardado, sem voltar ao Fundos.NET.</li>
 * </ol>
 */
@Service
public class ColetorFundosNet {
    private static final Logger log = LoggerFactory.getLogger(ColetorFundosNet.class);
    private final ClienteFundosNet cliente;
    private final ArquivosFundosNet arquivos;
    private final Map<TipoColetado, ProcessadorDocumento> processadores = new EnumMap<>(TipoColetado.class);

    public ColetorFundosNet(ClienteFundosNet cliente, ArquivosFundosNet arquivos, List<ProcessadorDocumento> processadores) {
        this.cliente = cliente;
        this.arquivos = arquivos;
        for (var p : processadores)
            if (this.processadores.put(p.tipo(), p) != null)
                throw new IllegalStateException("dois processadores para " + p.tipo());
    }

    /**
     * @param listados       documentos do fundo na listagem, de qualquer tipo
     * @param doInteresse    documentos dos tipos coletados
     * @param baixados       arquivos baixados e guardados nesta execução
     * @param jaGuardados    ids que já estavam no banco e não foram baixados
     * @param divergentes    ids baixados de novo com conteúdo diferente do guardado
     * @param falhasDownload documentos que não puderam ser baixados ou vieram em formato inesperado
     * @param importados     documentos processados e aceitos nesta execução
     * @param recusados      documentos processados e recusados (motivo gravado nas verificações)
     * @param semProcessador documentos guardados de tipo ainda sem extrator: só o arquivo cru
     */
    public record Resumo(int listados, int doInteresse, int baixados, int jaGuardados, int divergentes,
                         int falhasDownload, int importados, int recusados, int jaProcessados, int semProcessador) {
        public boolean comFalhas() {
            return divergentes > 0 || falhasDownload > 0 || recusados > 0;
        }
    }

    public Resumo importar(String cnpjFundo) throws IOException, InterruptedException {
        // Uma falha na listagem interrompe tudo: sem a lista completa não se sabe o que falta baixar
        var listados = cliente.listar(cnpjFundo);
        var doInteresse = listados.stream().filter(d -> TipoColetado.doRotulo(d.tipo()).isPresent())
                .sorted(Comparator.comparingLong(DocumentoListado::id)).toList();
        var guardados = arquivos.idsGuardados(cnpjFundo);
        int baixados = 0, jaGuardados = 0, divergentes = 0, falhas = 0;
        for (var documento : doInteresse) {
            if (guardados.contains(documento.id())) {
                jaGuardados++;
                continue;
            }
            var tipo = TipoColetado.doRotulo(documento.tipo()).orElseThrow();
            try {
                var arquivo = cliente.baixar(documento.id());
                if (arquivo.formato() != tipo.formato())
                    throw new FormatoInesperado(tipo.rotulo() + " veio em " + arquivo.formato() + ", esperado "
                            + tipo.formato());
                switch (arquivos.guardar(cnpjFundo, documento, arquivo)) {
                    case NOVO -> baixados++;
                    case IDENTICO -> jaGuardados++;
                    case DIVERGENTE -> divergentes++;
                }
                log.info("Fundos.NET: guardado id={} tipo={} referência={} versão={} status={} {} bytes",
                        documento.id(), tipo.rotulo(), documento.dataReferenciaTexto(), documento.versao(),
                        documento.status(), arquivo.conteudo().length);
            } catch (IOException e) {
                // Falha alta, mas por documento: o motivo vai para o log, os demais seguem e a execução termina com erro
                falhas++;
                log.error("Fundos.NET: documento {} ({}) não guardado: {}", documento.id(), tipo.rotulo(), e.getMessage());
            }
        }

        int importados = 0, recusados = 0, jaProcessados = 0, semProcessador = 0;
        for (var tipo : TipoColetado.values()) {
            var processador = processadores.get(tipo);
            for (long id : arquivos.ids(cnpjFundo, tipo)) {
                if (processador == null) {
                    semProcessador++;
                } else if (processador.processado(id)) {
                    jaProcessados++;
                } else {
                    var resultado = processador.processar(arquivos.carregar(id));
                    if (resultado.aceito()) {
                        importados++;
                        log.info("Fundos.NET: documento {} ({}) importado: {} linhas; {}", id, tipo.rotulo(),
                                resultado.linhas(), resultado.detalhe());
                    } else {
                        recusados++;
                        log.error("Fundos.NET: documento {} ({}) recusado: {}", id, tipo.rotulo(), resultado.detalhe());
                    }
                }
            }
        }
        return new Resumo(listados.size(), doInteresse.size(), baixados, jaGuardados, divergentes, falhas,
                importados, recusados, jaProcessados, semProcessador);
    }
}
