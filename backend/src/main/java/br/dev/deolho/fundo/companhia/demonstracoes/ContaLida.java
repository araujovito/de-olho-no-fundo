package br.dev.deolho.fundo.companhia.demonstracoes;

import br.dev.deolho.fundo.companhia.Base;
import br.dev.deolho.fundo.companhia.EntregaDfp;
import br.dev.deolho.fundo.companhia.Escala;
import br.dev.deolho.fundo.companhia.Formulario;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Uma linha de um CSV de demonstração da DFP ou do ITR, sem filtro de nível nem de coluna: o valor como veio, a
 * escala, o período ({@code inicio} nulo em BPA e BPP), o componente da DMPL ({@code colunaDf}, nulo nas outras) e o
 * arquivo e a linha física de onde saiu.
 */
public record ContaLida(
        String arquivo,
        int linha,
        Formulario formulario,
        Quadro quadro,
        Base base,
        String cnpj,
        LocalDate dataReferencia,
        int versao,
        Coluna coluna,
        LocalDate inicio,
        LocalDate fim,
        String colunaDf,
        String codigo,
        String descricao,
        BigDecimal valor,
        Escala escala,
        boolean contaFixa) {

    public BigDecimal valorEmReais() {
        return escala.emReais(valor);
    }

    /** O documento a que a linha pertence: companhia, data de referência e versão. */
    public EntregaDfp.Chave documento() {
        return new EntregaDfp.Chave(cnpj, dataReferencia, versao);
    }

    /**
     * O conteúdo da linha sem o arquivo nem o número da linha, para comparar duas leituras da mesma versão: o mesmo
     * documento lido de um arquivo reordenado tem o mesmo conteúdo.
     */
    String conteudo() {
        return String.join(
                "|",
                quadro.name(),
                base.name(),
                coluna.name(),
                String.valueOf(inicio),
                fim.toString(),
                String.valueOf(colunaDf),
                codigo,
                descricao,
                contaFixa ? "S" : "N",
                valor.stripTrailingZeros().toPlainString(),
                escala.name());
    }
}
