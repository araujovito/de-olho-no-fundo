package br.dev.deolho.fundo.dossie;

import java.util.Arrays;

/**
 * Tipos de evento de crédito que o dossiê registra. Cada evento vem de um trecho literal de documento; o tipo é a
 * leitura do trecho, feita à mão e registrada em {@code classificacao-trechos.csv} (ou, no Informe Mensal, o valor do
 * campo {@code <Situacao>}). "Em atraso" e "adimplente informado" são o que o Informe declara na data-base, não perda
 * nem quitação.
 */
public enum TipoEvento {
    EM_ATRASO("em_atraso", "Em atraso (Informe Mensal)"),
    NAO_PAGAMENTO("nao_pagamento", "Não pagamento ou pagamento parcial"),
    VENCIMENTO_ANTECIPADO("vencimento_antecipado", "Vencimento antecipado"),
    RESGATE_ANTECIPADO("resgate_antecipado", "Resgate antecipado"),
    RENEGOCIACAO("renegociacao", "Renegociação (cronograma, carência ou incorporação ao saldo)"),
    WAIVER("waiver", "Waiver (não declaração de vencimento antecipado)"),
    RECUPERACAO_JUDICIAL("recuperacao_judicial", "Recuperação judicial"),
    ADIMPLENTE_INFORMADO("adimplente_informado", "Adimplente (Informe Mensal)");

    private final String codigo;
    private final String rotulo;

    TipoEvento(String codigo, String rotulo) {
        this.codigo = codigo;
        this.rotulo = rotulo;
    }

    public String codigo() {
        return codigo;
    }

    public String rotulo() {
        return rotulo;
    }

    public static TipoEvento de(String codigo) {
        return Arrays.stream(values())
                .filter(t -> t.codigo.equals(codigo))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Tipo de evento desconhecido: " + codigo));
    }

    /** O Informe Mensal: {@code <Situacao>} como escrito no XML. Outro valor é recusado, não adivinhado. */
    public static TipoEvento daSituacao(String situacao) {
        return switch (situacao == null ? "" : situacao.strip()) {
            case "Adimplente" -> ADIMPLENTE_INFORMADO;
            case "Em atraso" -> EM_ATRASO;
            default -> throw new IllegalArgumentException("Situação do Informe não prevista: " + situacao);
        };
    }
}
