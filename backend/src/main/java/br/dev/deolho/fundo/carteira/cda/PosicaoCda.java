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

    /** Quem emitiu o título. Num CRA é a securitizadora, nunca o devedor do lastro. O nome pode faltar. */
    record Parte(String cnpj, String nome) {}

    /**
     * Campos comuns da aplicação. {@code tipoAplicacao} é o código {@code COD_TP_APLIC} da CVM e falta em
     * cotas de fundos; {@code quantidade} falta em saldos (ex.: valores a pagar).
     */
    record Aplicacao(Integer tipoAplicacao, BigDecimal quantidade, int diasConfidencialidade, Boolean empresaLigada) {}

    sealed interface Remuneracao {
        /** {@code percentualIndexador}% do indexador + {@code spread}% a.a. (ex.: 100% do DI + 4,5%). */
        record PosFixada(String indexador, BigDecimal percentualIndexador, BigDecimal spread) implements Remuneracao {}

        /** Taxa contratada ao ano. */
        record PreFixada(BigDecimal taxa) implements Remuneracao {}

        record NaoInformada() implements Remuneracao {}
    }

    record TituloPublico(int ordem, String caminho, String codigoSelic, LocalDate vencimento, BigDecimal valor,
                         Aplicacao aplicacao) implements PosicaoCda {}

    /** CRA, CRI, CPR e outros títulos de crédito privado codificados ({@code TIT_AGRO_CRED_PRIV}). */
    record CreditoPrivado(int ordem, String caminho, int tipoAtivo, Parte emissor, LocalDate vencimento,
                          Remuneracao remuneracao, boolean registradoNaCetip, BigDecimal valor,
                          Aplicacao aplicacao) implements PosicaoCda {}

    /** Cotas de outro fundo, identificado pelo CNPJ. */
    record CotaDeFundo(int ordem, String caminho, String cnpjFundo, BigDecimal valor, Aplicacao aplicacao)
            implements PosicaoCda {}

    /** Bloco {@code DEMAIS_N_CODIF}: título com descrição livre, saldo a pagar ou a receber, derivativo. */
    record OutroAtivo(int ordem, String caminho, int tipoAtivo, String descricao, Optional<Parte> emissor,
                      Natureza natureza, BigDecimal valor, Aplicacao aplicacao) implements PosicaoCda {}

    enum Natureza {
        ATIVO, PASSIVO, DERIVATIVO;

        /**
         * Classificação pelos códigos observados nas CDAs do RURA11 (dez/2025 a set/2026): 96 aparece só em
         * "VALORES A PAGAR"; 102 e 103 só em contratos futuros. Não vem de tabela oficial da CVM.
         */
        static Natureza doCodigoAplicacao(Integer codigo) {
            if (codigo == null) return ATIVO;
            return switch (codigo) {
                case 96 -> PASSIVO;
                case 102, 103 -> DERIVATIVO;
                default -> ATIVO;
            };
        }
    }
}
