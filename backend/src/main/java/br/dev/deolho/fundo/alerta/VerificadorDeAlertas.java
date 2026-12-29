package br.dev.deolho.fundo.alerta;

import br.dev.deolho.fundo.fundosnet.ClienteFundosNet;
import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Lista os documentos de cada origem da lista de acompanhamento, baixa só os que ainda faltam verificar e grava, por
 * documento e código, se o código aparece e onde.
 *
 * <p>O ritmo é o do {@link ClienteFundosNet} (uma chamada por vez, intervalo mínimo, espera crescente nas falhas),
 * mais um teto de downloads por execução. Cada documento é gravado na sua própria transação: um download, uma leitura
 * ou uma gravação que falha conta em {@link Resumo#falhas()}, não desfaz os anteriores, não impede os seguintes e é
 * tentado de novo na execução seguinte. A exceção é o arquivo baixado cujo texto não pôde ser extraído: a falha conta
 * uma vez e fica registrada no documento, que não é baixado de novo (ler o mesmo arquivo dá o mesmo erro).
 *
 * <p>Não interpreta o documento: registra que o código foi citado, com o trecho literal. Se o trecho fala de
 * pagamento, atraso ou liquidação é leitura de quem abre o documento.
 */
@Service
public class VerificadorDeAlertas {
    private static final Logger log = LoggerFactory.getLogger(VerificadorDeAlertas.class);
    private final ClienteFundosNet cliente;
    private final AlertasGravados gravados;
    private final ListaDeAcompanhamento lista;
    private final int limiteDownloads;

    VerificadorDeAlertas(
            ClienteFundosNet cliente,
            AlertasGravados gravados,
            ListaDeAcompanhamento lista,
            ConfiguracaoAlertas.Propriedades propriedades) {
        this.cliente = cliente;
        this.gravados = gravados;
        this.lista = lista;
        this.limiteDownloads = propriedades.limiteDownloads();
    }

    /**
     * @param listados          documentos devolvidos pelas listagens (somando as origens)
     * @param pendentes         documentos com algum código ainda não verificado
     * @param baixados          documentos baixados e verificados nesta execução, todos os códigos gravados
     * @param doCache           documentos verificados a partir do texto já guardado, sem download, todos os códigos
     *                          gravados
     * @param adiados           pendentes deixados para a próxima execução por causa do limite de downloads
     * @param ilegiveis         pendentes pulados porque o texto não pôde ser extraído numa execução anterior
     * @param falhas            listagens ou documentos (download, leitura ou gravação) que falharam; o motivo vai
     *                          para o log
     * @param verificacoes      pares (documento, código) gravados nesta execução
     * @param alertasNovos      desses pares, quantos têm o código citado
     * @param statusAtualizados documentos já guardados cuja versão ou status mudou na listagem
     * @param origensListadas   origens cuja listagem concluiu sem falha
     */
    public record Resumo(
            int origens,
            int listados,
            int pendentes,
            int baixados,
            int doCache,
            int adiados,
            int ilegiveis,
            int falhas,
            int verificacoes,
            int alertasNovos,
            int statusAtualizados,
            int origensListadas) {
        public boolean comFalhas() {
            return falhas > 0;
        }

        /** Pendências conhecidas nas listagens obtidas, não estimativa dos documentos de uma origem que falhou. */
        public int pendenciasConhecidas() {
            return pendentes - baixados - doCache;
        }

        /**
         * Somente sobre a janela e as origens configuradas: não prova ausência de menções em PDFs sem texto,
         * documentos excluídos ou fontes fora do piloto. Um alerta válido pode coexistir com cobertura parcial.
         */
        public boolean coberturaParcial() {
            return origens == 0
                    || origensListadas != origens
                    || comFalhas()
                    || pendenciasConhecidas() > 0
                    || adiados > 0
                    || ilegiveis > 0;
        }
    }

    public Resumo verificar() throws InterruptedException {
        int origens = 0, listados = 0, pendentes = 0, baixados = 0, doCache = 0, adiados = 0, ilegiveis = 0;
        int falhas = 0;
        int verificacoes = 0, alertasNovos = 0, statusAtualizados = 0;
        int downloads = 0, origensListadas = 0;
        for (var entrada : lista.porOrigem().entrySet()) {
            var origem = entrada.getKey();
            origens++;
            List<DocumentoListado> documentos;
            try {
                documentos = cliente.listar(origem.fundosNet());
            } catch (IOException e) {
                // Sem a lista completa não se sabe o que é novo: a origem fica para a próxima execução
                falhas++;
                log.error(
                        "Alertas: listagem de {} falhou: {}", origem.fundosNet().chave(), e.getMessage());
                continue;
            }
            origensListadas++;
            listados += documentos.size();
            log.info(
                    "Alertas: listagem de {} concluída, {} documentos",
                    origem.fundosNet().chave(),
                    documentos.size());
            statusAtualizados += gravados.atualizarStatus(documentos, Instant.now());
            var verificados = gravados.verificados(
                    documentos.stream().map(DocumentoListado::id).toList());
            var fila = SelecaoDeDocumentos.pendentes(documentos, entrada.getValue(), verificados);
            pendentes += fila.size();
            for (var p : fila) {
                var id = p.documento().id();
                // Cada documento falha sozinho e é tentado de novo na próxima execução. Além do download (IOException;
                // arquivo vazio inclusive, recusado pelo ClienteFundosNet), a leitura de um PDF malformado pode lançar
                // RuntimeException de dentro do PDFBox, e a gravação, DataAccessException: nenhuma delas pode parar os
                // documentos seguintes nem impedir o resumo da execução.
                try {
                    if (gravados.ilegivel(id)) {
                        ilegiveis++;
                        log.warn(
                                "Alertas: documento {} ({}, entregue {}) continua ilegível; motivo registrado"
                                        + " em falha_na_leitura, sem verificação",
                                id,
                                origem.fundosNet().chave(),
                                p.documento().dataEntrega());
                        continue;
                    }
                    var texto = gravados.texto(id);
                    boolean doGuardado = texto.isPresent();
                    if (doGuardado) {
                        // contado só no fim, depois de gravar todos os códigos
                    } else if (downloads >= limiteDownloads) {
                        adiados++;
                        log.info(
                                "Alertas: documento {} ({}, entregue {}) adiado pelo limite de downloads",
                                id,
                                origem.fundosNet().chave(),
                                p.documento().dataEntrega());
                        continue;
                    } else {
                        downloads++;
                        var arquivo = cliente.baixar(id);
                        String extraido;
                        try {
                            extraido = TextoDoDocumento.extrair(arquivo.conteudo(), arquivo.formato());
                        } catch (IOException | RuntimeException e) {
                            // O arquivo chegou e a leitura falhou: o mesmo arquivo falha sempre. Fica registrado, conta
                            // como falha desta execução e não é baixado de novo.
                            try {
                                gravados.gravarIlegivel(origem, p.documento(), arquivo, e.toString());
                            } catch (RuntimeException g) {
                                e.addSuppressed(g);
                            }
                            throw e;
                        }
                        gravados.gravarDocumento(origem, p.documento(), arquivo, extraido);
                        texto = Optional.of(extraido);
                    }
                    for (var codigo : p.codigos()) {
                        var ocorrencia = BuscaDeCodigo.procurar(texto.get(), codigo);
                        if (!gravados.gravarVerificacao(id, codigo, ocorrencia, Instant.now())) continue;
                        verificacoes++;
                        if (ocorrencia.isPresent()) {
                            alertasNovos++;
                            log.info(
                                    "Alertas: documento {} ({} {}, entregue {}) cita {} {} vez(es): {}",
                                    id,
                                    p.documento().categoria(),
                                    p.documento().tipo(),
                                    p.documento().dataEntrega(),
                                    codigo,
                                    ocorrencia.get().ocorrencias(),
                                    ocorrencia.get().trecho());
                        }
                    }
                    // Só agora o documento foi tratado por inteiro: um que falha no meio conta como falha, não como
                    // baixado ou lido do texto guardado, para o resumo não somar o mesmo documento duas vezes.
                    if (doGuardado) doCache++;
                    else baixados++;
                } catch (IOException e) {
                    // download: a mensagem basta (código HTTP, arquivo vazio, página HTML)
                    falhas++;
                    log.error(
                            "Alertas: documento {} ({}, {}) não verificado: {}",
                            id,
                            p.documento().categoria(),
                            origem.fundosNet().chave(),
                            e.getMessage());
                } catch (RuntimeException e) {
                    // erro inesperado (PDFBox, banco): com a pilha, que é o que permite achar a causa
                    falhas++;
                    log.error(
                            "Alertas: documento {} ({}, {}) não verificado: {}",
                            id,
                            p.documento().categoria(),
                            origem.fundosNet().chave(),
                            e.toString(),
                            e);
                }
            }
        }
        if (adiados > 0)
            log.warn(
                    "Alertas: {} documento(s) ficaram para a próxima execução (limite de {} downloads)",
                    adiados,
                    limiteDownloads);
        return new Resumo(
                origens,
                listados,
                pendentes,
                baixados,
                doCache,
                adiados,
                ilegiveis,
                falhas,
                verificacoes,
                alertasNovos,
                statusAtualizados,
                origensListadas);
    }
}
