package br.dev.deolho.fundo.carteira.lookthrough;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Uma posição de uma CDA, como o <i>look-through</i> a usa: classe, valor declarado e, quando houver, o fundo
 * investido (cotas) ou o emissor.
 *
 * @param ordem             posição no documento, a partir de 1
 * @param caminho           nó de origem no XML (ex.: {@code LISTA_ATIV/COTAS[3]})
 * @param classe            o que a posição é; {@link Classe#NAO_CLASSIFICADO} quando o bloco ou o código de
 *                          aplicação não é conhecido
 * @param codigo            bloco e código de aplicação como vieram (ex.: {@code DEMAIS_N_CODIF/200}), para auditoria
 * @param valorDeclarado    {@code MERC_POS_FIM}, com o sinal do documento
 * @param quantidade        {@code QTDE_POS_FIM}, quando houver (em cotas: as cotas detidas)
 * @param cnpjFundoInvestido só em {@link Classe#COTA_DE_FUNDO}
 * @param diasConfidencialidade prazo declarado no XML; não libera detalhes pela passagem do tempo
 * @param emissor           quem a CDA declara como emissor; num CRA é a securitizadora, nunca o devedor
 */
public record Item(
        int ordem,
        String caminho,
        Classe classe,
        String codigo,
        BigDecimal valorDeclarado,
        BigDecimal quantidade,
        String cnpjFundoInvestido,
        Emissor emissor,
        String descricao,
        LocalDate vencimento,
        int diasConfidencialidade) {

    public Item(
            int ordem,
            String caminho,
            Classe classe,
            String codigo,
            BigDecimal valorDeclarado,
            BigDecimal quantidade,
            String cnpjFundoInvestido,
            Emissor emissor,
            String descricao,
            LocalDate vencimento) {
        this(
                ordem,
                caminho,
                classe,
                codigo,
                valorDeclarado,
                quantidade,
                cnpjFundoInvestido,
                emissor,
                descricao,
                vencimento,
                0);
    }

    public boolean restrito() {
        return diasConfidencialidade > 0;
    }

    public Item {
        Objects.requireNonNull(caminho);
        Objects.requireNonNull(classe);
        Objects.requireNonNull(valorDeclarado);
        if (diasConfidencialidade < 0) throw new IllegalArgumentException("prazo de confidencialidade negativo");
        if (diasConfidencialidade > 0) {
            // A posição continua no saldo, mas não carrega atributos da linha que permitam identificá-la.
            codigo = null;
            quantidade = null;
            cnpjFundoInvestido = null;
            emissor = null;
            descricao = null;
            vencimento = null;
        } else if ((classe == Classe.COTA_DE_FUNDO) != (cnpjFundoInvestido != null))
            throw new IllegalArgumentException("CNPJ do fundo investido só em cotas, e sempre nelas: " + caminho);
    }

    /**
     * O que a classe é no patrimônio. Derivativo (futuro) fica fora: o valor declarado de um futuro não é
     * patrimônio, como em {@code CarteiraCda.saldoSemDerivativos}.
     */
    public enum Classe {
        TITULO_PUBLICO(Natureza.ATIVO),
        CREDITO_PRIVADO(Natureza.ATIVO),
        DEPOSITO_E_TITULO_DE_IF(Natureza.ATIVO),
        /** Código 48 ou 152: CRA pré e CRI no RURA11; imóvel rural ("Imovel/MAT") em fundos investidos. */
        ATIVO_COM_DESCRICAO_LIVRE(Natureza.ATIVO),
        DISPONIBILIDADES(Natureza.ATIVO),
        VALOR_A_RECEBER(Natureza.ATIVO),
        COTA_DE_FUNDO(Natureza.ATIVO),
        VALOR_A_PAGAR(Natureza.PASSIVO),
        DERIVATIVO(Natureza.FORA_DO_PATRIMONIO),
        /** Bloco ou código nunca observado: não se sabe se é ativo ou passivo. */
        NAO_CLASSIFICADO(Natureza.DESCONHECIDA);

        public final Natureza natureza;

        Classe(Natureza natureza) {
            this.natureza = natureza;
        }
    }

    public enum Natureza {
        ATIVO,
        PASSIVO,
        FORA_DO_PATRIMONIO,
        DESCONHECIDA
    }

    /**
     * Emissor declarado. Pessoa física (produtor rural numa CPR, por exemplo) não tem documento nem nome
     * guardados: o projeto não precisa deles e não deve gravá-los.
     */
    public record Emissor(String cnpj, String nome, boolean pessoaFisica) {
        public Emissor {
            if (pessoaFisica && (cnpj != null || nome != null))
                throw new IllegalArgumentException("emissor pessoa física sem documento nem nome");
        }

        public static Emissor pessoaFisicaOmitida() {
            return new Emissor(null, null, true);
        }
    }

    /**
     * Quanto a posição soma ao patrimônio: o valor declarado no ativo, o oposto no passivo, zero fora do
     * patrimônio. Não classificado entra com o sinal do documento: é o melhor que se sabe para conferir saldo
     * contra PL, e é por isso que ele nunca vira exposição detalhada.
     */
    public BigDecimal valorPatrimonial() {
        return switch (classe.natureza) {
            case ATIVO, DESCONHECIDA -> valorDeclarado;
            case PASSIVO -> valorDeclarado.negate();
            case FORA_DO_PATRIMONIO -> BigDecimal.ZERO;
        };
    }
}
