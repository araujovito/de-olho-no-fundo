package br.dev.deolho.fundo.companhia.governanca;

import java.math.BigDecimal;

/**
 * Uma linha do VLMO consolidado ({@code vlmo_cia_aberta_con_AAAA.csv}) depois da leitura: o que entra na soma mensal.
 *
 * <p>O VLMO consolidado já vem por tipo de cargo (controlador, conselho de administração, diretoria, conselho fiscal,
 * órgão estatutário), sem nome de pessoa. Mesmo assim, a leitura descarta os campos que não entram na agregação e que
 * são texto livre ou dado de negócio individual: a descrição da movimentação, o intermediário, a data e o preço
 * unitário. A empresa ({@code Empresa}: a própria companhia, controladora ou controlada) passa pela mesma regra de
 * nome de pessoa jurídica das partes relacionadas.
 */
public record MovimentoVlmo(
        Chave chave,
        String tipoEmpresa,
        String empresa,
        String tipoCargo,
        String tipoMovimentacao,
        Operacao operacao,
        String tipoAtivo,
        String caracteristica,
        BigDecimal quantidade,
        BigDecimal volume,
        String arquivo,
        int linha) {

    public static final String SALDO_INICIAL = "Saldo Inicial";

    public enum Operacao {
        CREDITO,
        DEBITO;

        static Operacao daCvm(String texto) {
            return switch (texto) {
                case "Crédito" -> CREDITO;
                case "Débito" -> DEBITO;
                default -> throw new IllegalArgumentException("tipo de operação desconhecido: " + texto);
            };
        }
    }

    public boolean saldoInicial() {
        return SALDO_INICIAL.equals(tipoMovimentacao);
    }
}
