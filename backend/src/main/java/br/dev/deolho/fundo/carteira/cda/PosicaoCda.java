package br.dev.deolho.fundo.carteira.cda;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Uma posição da CDA, como o administrador a declarou. {@code caminho} aponta o nó de origem no XML
 * (ex.: {@code LISTA_ATIV/TIT_AGRO_CRED_PRIV[12]}), para que qualquer número possa ser conferido no documento.
 */
public sealed interface PosicaoCda {
    int ordem();

    String caminho();

    BigDecimal valor();

    Aplicacao aplicacao();

    /**
     * Quem a CDA declara como emissor. Num CRA ou CRI é a securitizadora, nunca o devedor do lastro; em outros
     * títulos pode ser outra instituição (ex.: uma DTVM). O nome pode faltar.
     */
    record Parte(String cnpj, String nome) {}

    /**
     * Campos comuns da aplicação. {@code tipoAplicacao} é o código {@code COD_TP_APLIC} da CVM e falta em
     * cotas de fundos; {@code quantidade} falta em saldos (ex.: valores a pagar).
     */
    record Aplicacao(Integer tipoAplicacao, BigDecimal quantidade, int diasConfidencialidade, Boolean empresaLigada) {}

    sealed interface Remuneracao {
        /**
         * {@code percentualIndexador}% do indexador + {@code spread}% a.a. (ex.: 100% do DI + 4,5%).
         * {@code spread} é {@code null} quando a CDA não traz o cupom.
         */
        record PosFixada(String indexador, BigDecimal percentualIndexador, BigDecimal spread) implements Remuneracao {}

        /** Taxa contratada ao ano. */
        record PreFixada(BigDecimal taxa) implements Remuneracao {}

        record NaoInformada() implements Remuneracao {}
    }

    record TituloPublico(
            int ordem, String caminho, String codigoSelic, LocalDate vencimento, BigDecimal valor, Aplicacao aplicacao)
            implements PosicaoCda {}

    /** CRA, CRI, CPR e outros títulos de crédito privado codificados ({@code TIT_AGRO_CRED_PRIV}). */
    record CreditoPrivado(
            int ordem,
            String caminho,
            int tipoAtivo,
            Parte emissor,
            LocalDate vencimento,
            Remuneracao remuneracao,
            boolean registradoNaCetip,
            BigDecimal valor,
            Aplicacao aplicacao)
            implements PosicaoCda {}

    /** Cotas de outro fundo, identificado pelo CNPJ. */
    record CotaDeFundo(int ordem, String caminho, String cnpjFundo, BigDecimal valor, Aplicacao aplicacao)
            implements PosicaoCda {}

    /** Bloco {@code DEMAIS_N_CODIF}: título com descrição livre, saldo a pagar ou a receber, derivativo. */
    record OutroAtivo(
            int ordem,
            String caminho,
            int tipoAtivo,
            String descricao,
            Optional<Parte> emissor,
            Natureza natureza,
            BigDecimal valor,
            Aplicacao aplicacao)
            implements PosicaoCda {}

    enum Natureza {
        ATIVO,
        PASSIVO,
        DERIVATIVO;

        /**
         * Classificação pelos códigos observados nos blocos DEMAIS_N_CODIF e DEMAIS_CODIF das CDAs do RURA11, do
         * KNCA11 e do XPAG11 (dez/2025 a set/2026). Não vem de tabela oficial da CVM; por isso um código nunca visto recusa o documento em vez de
         * virar ativo: se fosse um passivo, seria somado em vez de subtraído.
         */
        static Natureza doCodigoAplicacao(Integer codigo) {
            if (codigo == null) throw new IllegalArgumentException("DEMAIS_N_CODIF sem COD_TP_APLIC");
            return switch (codigo) {
                case 48, 152 -> ATIVO; // títulos de crédito com descrição livre (CRA pré, CRI isento)
                case 94, 97 -> ATIVO; // disponibilidades, valores a receber
                case 147 -> ATIVO; // operação compromissada com lastro em CRA (CDA da Kinea, "CRA COMP POS REVERSE")
                case 96 -> PASSIVO; // valores a pagar
                case 102, 103 -> DERIVATIVO; // futuros de dólar e de DI × dólar
                default ->
                    throw new IllegalArgumentException("COD_TP_APLIC " + codigo + " nunca observado em DEMAIS_N_CODIF");
            };
        }
    }
}
