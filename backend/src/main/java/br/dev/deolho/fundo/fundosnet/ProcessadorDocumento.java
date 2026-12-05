package br.dev.deolho.fundo.fundosnet;

/**
 * Ponto de extensão: transforma o arquivo cru de um tipo de documento em dados (CDA em posições, relatório
 * gerencial em linhas por devedor). O coletor só guarda o arquivo; quem sabe ler cada tipo é um processador.
 *
 * <p>Um tipo coletado sem processador tem só o arquivo guardado. Quando o extrator de um tipo novo ficar
 * pronto, basta registrá-lo como bean: os documentos já guardados serão processados na próxima importação,
 * sem novo download.
 *
 * <p>Contrato: {@link #processar} grava tudo ou nada (transação única) e é idempotente; um documento recusado
 * não grava dados, mas pode gravar o motivo.
 */
public interface ProcessadorDocumento {

    TipoColetado tipo();

    /** Se os dados deste documento já foram gravados; o coletor não chama {@link #processar} de novo. */
    boolean processado(long documentoId);

    Processamento processar(DocumentoGuardado documento);

    /** @param linhas quantas linhas de dados foram gravadas (posições, por exemplo) */
    record Processamento(boolean aceito, int linhas, String detalhe) {
        public static Processamento aceito(int linhas, String detalhe) {
            return new Processamento(true, linhas, detalhe);
        }

        public static Processamento recusado(String motivo) {
            return new Processamento(false, 0, motivo);
        }
    }
}
