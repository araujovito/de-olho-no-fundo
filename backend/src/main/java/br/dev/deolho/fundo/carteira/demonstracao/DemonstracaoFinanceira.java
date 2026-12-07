package br.dev.deolho.fundo.carteira.demonstracao;

import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.relatorio.PalavraPdf.Retangulo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * O que a Demonstração Financeira anual de um Fiagro diz de cada título de crédito, como impresso: a tabela de
 * composição da carteira (CRA, CRI e CPR), a nota de cada título pelo número e as provisões para perda.
 *
 * <p>Nada é deduzido. Um valor que a DF imprime como traço fica nulo com o texto "-" ao lado; uma provisão que a nota dá
 * só no agregado continua agregada, com a lista de códigos citados; um percentual só existe quando a nota o imprime.
 *
 * @param cnpjFundo         CNPJ do fundo impresso no cabeçalho, só dígitos
 * @param dataBase          data do balanço ("Em 30 de junho de 2026 e 2025": 30/06/2026)
 * @param exercicioAnterior a coluna comparativa (30/06/2025); nula se a DF não traz comparativo
 * @param paginas           número de páginas do PDF
 */
public record DemonstracaoFinanceira(
        String cnpjFundo,
        LocalDate dataBase,
        LocalDate exercicioAnterior,
        int paginas,
        List<Titulo> titulos,
        List<Provisao> provisoes,
        List<Verificacao> verificacoes) {

    public DemonstracaoFinanceira {
        titulos = List.copyOf(titulos);
        provisoes = List.copyOf(provisoes);
        verificacoes = List.copyOf(verificacoes);
    }

    /** CRA, CRI ou CPR: a coluna "Título" da tabela. */
    public enum TipoTitulo {
        CRA,
        CRI,
        CPR
    }

    /**
     * Como a nota do título fala de garantia. Os estados não se confundem: nota sem detalhe ("conta com garantias") não
     * é nota sem garantia ("não conta com garantias"), e nenhuma das duas é nota não localizada.
     */
    public enum EstadoGarantia {
        /** A nota lista as garantias. */
        DESCRITA,
        /** A nota diz que há garantias e não diz quais. */
        SEM_DETALHE,
        /** A nota diz que a operação não conta com garantias. */
        SEM_GARANTIA_DECLARADA,
        /** Há nota com o número, mas a frase de garantia não segue nenhuma das formas conhecidas: o texto fica. */
        NAO_RECONHECIDA,
        /** Nenhuma nota com o número do título depois da tabela. */
        NOTA_NAO_LOCALIZADA
    }

    /**
     * Uma célula de valor da tabela, em R$ mil.
     *
     * @param exercicio data-base da coluna (2026 = {@code dataBase}; 2025 = {@code exercicioAnterior})
     * @param valorMil  nulo quando a DF imprime traço
     * @param impresso  o texto da célula ("72.218", "-")
     */
    public record Valor(LocalDate exercicio, BigDecimal valorMil, String impresso) {}

    /**
     * A nota do título pelo número (a DF numera as linhas da tabela e as notas abaixo dela da mesma forma).
     *
     * @param texto         o parágrafo inteiro, como impresso
     * @param garantias     as garantias listadas, na ordem; vazia fora de {@link EstadoGarantia#DESCRITA}
     * @param emitidoEm     "O CRA foi emitido em"; nulo se a nota não diz
     * @param taxaAquisicao "adquirido pelo Fundo com a taxa", como impresso ("CDI + 5,50%"); nula se a nota não diz
     */
    public record Nota(
            int numero,
            int pagina,
            String texto,
            EstadoGarantia garantia,
            List<String> garantias,
            LocalDate emitidoEm,
            String taxaAquisicao) {
        public Nota {
            garantias = List.copyOf(garantias);
        }
    }

    /**
     * Uma linha da tabela de composição da carteira.
     *
     * @param secao             a nota e a letra em que a tabela está ("5(d)"); nula se a DF não as imprime antes
     * @param numero            número da linha na tabela, que é também o da nota
     * @param emissor           a securitizadora, como impressa
     * @param devedor           o devedor, como impresso (grafia da DF, sem correção)
     * @param vencimento        nulo se a célula não é uma data
     * @param vencimentoImpresso o texto da célula
     * @param origem            página e retângulo da linha
     * @param nota              nula quando não há nota com o número ({@link EstadoGarantia#NOTA_NAO_LOCALIZADA})
     */
    public record Titulo(
            TipoTitulo tipo,
            String secao,
            int numero,
            String emissor,
            String devedor,
            String codigo,
            LocalDate vencimento,
            String vencimentoImpresso,
            List<Valor> valores,
            Retangulo origem,
            Nota nota) {
        public Titulo {
            valores = List.copyOf(valores);
        }

        public Optional<Valor> valor(LocalDate exercicio) {
            return valores.stream().filter(v -> v.exercicio().equals(exercicio)).findFirst();
        }

        public EstadoGarantia garantia() {
            return nota == null ? EstadoGarantia.NOTA_NAO_LOCALIZADA : nota.garantia();
        }
    }

    /**
     * Um subitem da nota de provisão ("b.2) CRA024002S4 - ...").
     *
     * @param rotulo             "b.2", sem espaço, como a DF numera
     * @param codigo             o código que abre o subitem; nulo se o subitem não começa por um código
     * @param percentual         só quando o texto imprime o percentual da provisão ("provisão de 20%"), em %
     * @param percentualImpresso o trecho de onde o percentual saiu ("provisão de 20%")
     */
    public record Subitem(
            String rotulo, String codigo, String texto, BigDecimal percentual, String percentualImpresso, int pagina) {}

    /**
     * Um item da nota de provisões ("b) ... provisão para perdas ... no montante de R$ (48.160)").
     *
     * @param nota     número da nota explicativa (21)
     * @param item     a letra ("b")
     * @param totalMil o montante impresso, em R$ mil, positivo; nulo se o item não imprime montante
     * @param texto    o caput, como impresso
     * @param codigos  todos os códigos citados no item (caput e subitens), na ordem em que aparecem
     * @param percentual percentual que o caput imprime ("aproximadamente 95,24%"); nulo se não imprime
     */
    public record Provisao(
            int nota,
            String item,
            int pagina,
            BigDecimal totalMil,
            String texto,
            List<String> codigos,
            BigDecimal percentual,
            String percentualImpresso,
            List<Subitem> subitens) {
        public Provisao {
            codigos = List.copyOf(codigos);
            subitens = List.copyOf(subitens);
        }

        public Optional<Subitem> subitem(String codigo) {
            return subitens.stream().filter(s -> codigo.equals(s.codigo())).findFirst();
        }
    }

    public Optional<Titulo> titulo(String codigo) {
        return titulos.stream().filter(t -> t.codigo().equals(codigo)).findFirst();
    }
}
