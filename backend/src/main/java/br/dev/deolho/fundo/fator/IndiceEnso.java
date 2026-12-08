package br.dev.deolho.fundo.fator;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Lê os arquivos de texto do CPC/NOAA com o índice do ENSO por trimestre móvel: {@code oni.ascii.txt} (colunas
 * {@code SEAS YR TOTAL ANOM}) e {@code RONI.ascii.txt} ({@code SEAS YR ANOM}). Grava a anomalia (ANOM) e a condição do
 * trimestre pelo limiar oficial ({@link Fase}).
 *
 * <p>As colunas são achadas pelo nome no cabeçalho. Os trimestres precisam vir em sequência, um mês de cada vez, sem
 * repetir: um buraco ou uma linha fora de ordem é sinal de que o formato mudou, e o arquivo é recusado inteiro.
 */
public final class IndiceEnso {
    private IndiceEnso() {}

    public static List<Ponto> ler(String texto) {
        var linhas = texto.strip().split("\r?\n");
        var cabecalho = Arrays.asList(linhas[0].strip().split("\\s+"));
        int seas = cabecalho.indexOf("SEAS");
        int ano = cabecalho.indexOf("YR");
        int anom = cabecalho.indexOf("ANOM");
        if (seas < 0 || ano < 0 || anom < 0)
            throw new IllegalArgumentException("Cabeçalho do índice sem SEAS, YR ou ANOM: " + linhas[0].strip());
        var pontos = new ArrayList<Ponto>();
        YearMonth anterior = null;
        for (int i = 1; i < linhas.length; i++) {
            var campos = linhas[i].strip().split("\\s+");
            if (campos.length != cabecalho.size())
                throw new IllegalArgumentException(
                        "Linha " + (i + 1) + " com " + campos.length + " colunas; o cabeçalho tem " + cabecalho.size());
            var codigo = campos[seas];
            var centro = Estacao.centro(codigo, Integer.parseInt(campos[ano]));
            if (anterior != null && !centro.equals(anterior.plusMonths(1)))
                throw new IllegalArgumentException("Trimestre fora de sequência na linha " + (i + 1) + ": " + codigo
                        + " " + campos[ano] + " depois de " + Estacao.codigo(anterior) + " " + anterior.getYear());
            anterior = centro;
            var valor = new BigDecimal(campos[anom]);
            pontos.add(Ponto.publicado(
                    codigo + " " + campos[ano],
                    centro.atDay(1),
                    "",
                    valor,
                    Fase.de(valor).nome()));
        }
        if (pontos.isEmpty()) throw new IllegalArgumentException("Índice sem nenhum trimestre");
        return pontos;
    }
}
