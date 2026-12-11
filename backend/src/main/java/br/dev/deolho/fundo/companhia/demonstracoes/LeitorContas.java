package br.dev.deolho.fundo.companhia.demonstracoes;

import br.dev.deolho.fundo.companhia.Base;
import br.dev.deolho.fundo.companhia.Cnpj;
import br.dev.deolho.fundo.companhia.Escala;
import br.dev.deolho.fundo.companhia.Formulario;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lê, linha a linha, um CSV de demonstração da DFP ou do ITR já decodificado, devolvendo só as linhas das companhias
 * pedidas. Lê linha a linha porque o maior arquivo (DMPL individual do ITR de 2021) tem 194 MB.
 *
 * <p>Como em {@code companhia.LinhasCsv}, o separador é só o ponto e vírgula e cada linha física é um registro (os
 * arquivos têm aspas soltas dentro de campos). Toda linha tem de ter o número de colunas do cabeçalho; as outras
 * regras valem para as linhas das companhias pedidas, e qualquer linha fora delas recusa o arquivo inteiro:
 *
 * <ul>
 *   <li>{@code ORDEM_EXERC} é {@code ÚLTIMO} ou {@code PENÚLTIMO} (com a decodificação errada, nenhuma casaria);
 *   <li>{@code MOEDA} é {@code REAL}, a escala é conhecida, {@code ST_CONTA_FIXA} é S ou N, a versão é positiva;
 *   <li>no {@code ÚLTIMO}, {@code DT_FIM_EXERC} é a data de referência do documento; no {@code PENÚLTIMO}, é anterior;
 *   <li>nos fluxos (todas menos BPA e BPP), {@code DT_INI_EXERC} é anterior ao fim;
 *   <li>na DMPL, {@code COLUNA_DF} não é vazia;
 *   <li>o código da conta é numérico com pontos ({@code 3.04.06}).
 * </ul>
 */
public final class LeitorContas {
    private final Formulario formulario;
    private final Quadro quadro;
    private final Base base;
    private final String arquivo;
    private final Set<String> cnpjs;
    private final int colunas;
    private final int cnpj;
    private final int referencia;
    private final int versao;
    private final int moeda;
    private final int escala;
    private final int ordem;
    private final int inicio;
    private final int fim;
    private final int colunaDf;
    private final int codigo;
    private final int descricao;
    private final int valor;
    private final int fixa;

    private LeitorContas(
            Formulario formulario, Quadro quadro, Base base, String arquivo, String cabecalho, Set<String> cnpjs) {
        this.formulario = formulario;
        this.quadro = quadro;
        this.base = base;
        this.arquivo = arquivo;
        this.cnpjs = Set.copyOf(cnpjs);
        if (cabecalho == null || cabecalho.isBlank()) throw new IllegalArgumentException("CSV vazio: " + arquivo);
        var nomes = separar(cabecalho.startsWith("﻿") ? cabecalho.substring(1) : cabecalho);
        var indice = new HashMap<String, Integer>();
        for (int i = 0; i < nomes.size(); i++)
            if (indice.put(nomes.get(i).strip(), i) != null)
                throw new IllegalArgumentException("Coluna repetida em " + arquivo + ": " + nomes.get(i));
        colunas = nomes.size();
        cnpj = coluna(indice, "CNPJ_CIA");
        referencia = coluna(indice, "DT_REFER");
        versao = coluna(indice, "VERSAO");
        moeda = coluna(indice, "MOEDA");
        escala = coluna(indice, "ESCALA_MOEDA");
        ordem = coluna(indice, "ORDEM_EXERC");
        fim = coluna(indice, "DT_FIM_EXERC");
        inicio = quadro.temInicio() ? coluna(indice, "DT_INI_EXERC") : -1;
        colunaDf = quadro.temColunaDf() ? coluna(indice, "COLUNA_DF") : -1;
        codigo = coluna(indice, "CD_CONTA");
        descricao = coluna(indice, "DS_CONTA");
        valor = coluna(indice, "VL_CONTA");
        fixa = coluna(indice, "ST_CONTA_FIXA");
    }

    /** Prepara a leitura a partir do cabeçalho (a linha 1); recusa cabeçalho sem as colunas da demonstração. */
    public static LeitorContas para(
            Formulario formulario, Quadro quadro, Base base, String arquivo, String cabecalho, Set<String> cnpjs) {
        return new LeitorContas(formulario, quadro, base, arquivo, cabecalho, cnpjs);
    }

    private int coluna(Map<String, Integer> indice, String nome) {
        var i = indice.get(nome);
        if (i == null) throw new IllegalArgumentException("Cabeçalho de " + arquivo + " sem a coluna " + nome);
        return i;
    }

    /** A linha física {@code numero} (o cabeçalho é a 1); {@code null} se for de outra companhia ou vazia. */
    public ContaLida ler(int numero, String linha) {
        if (linha.isEmpty()) return null;
        var campos = separar(linha);
        if (campos.size() != colunas)
            throw new IllegalArgumentException("Linha " + numero + " de " + arquivo + " tem " + campos.size()
                    + " colunas; o cabeçalho tem " + colunas);
        var cnpjNormalizado = Cnpj.normalizar(campos.get(cnpj));
        if (cnpjNormalizado == null || !cnpjs.contains(cnpjNormalizado)) return null;
        try {
            var coluna = Coluna.de(campos.get(ordem).strip());
            if (!"REAL".equals(campos.get(moeda).strip())) throw new IllegalArgumentException("moeda não é REAL");
            var conta = campos.get(fixa).strip();
            if (!conta.equals("S") && !conta.equals("N")) throw new IllegalArgumentException("ST_CONTA_FIXA inválido");
            var v = Integer.parseInt(campos.get(versao).strip());
            if (v < 1) throw new IllegalArgumentException("versão inválida");
            var refer = LocalDate.parse(campos.get(referencia).strip());
            var ate = LocalDate.parse(campos.get(fim).strip());
            if (coluna == Coluna.ULTIMO && !ate.equals(refer))
                throw new IllegalArgumentException("DT_FIM_EXERC do ÚLTIMO diferente de DT_REFER");
            if (coluna == Coluna.PENULTIMO && !ate.isBefore(refer))
                throw new IllegalArgumentException("DT_FIM_EXERC do PENÚLTIMO não é anterior a DT_REFER");
            LocalDate desde = null;
            if (quadro.temInicio()) {
                desde = LocalDate.parse(campos.get(inicio).strip());
                if (!desde.isBefore(ate)) throw new IllegalArgumentException("DT_INI_EXERC não é anterior ao fim");
            }
            String componente = null;
            if (quadro.temColunaDf()) {
                componente = campos.get(colunaDf).strip();
                if (componente.isEmpty()) throw new IllegalArgumentException("COLUNA_DF vazia na DMPL");
            }
            var cd = campos.get(codigo).strip();
            if (!cd.matches("[0-9]+(\\.[0-9]+)*")) throw new IllegalArgumentException("CD_CONTA inválido: " + cd);
            return new ContaLida(
                    arquivo,
                    numero,
                    formulario,
                    quadro,
                    base,
                    cnpjNormalizado,
                    refer,
                    v,
                    coluna,
                    desde,
                    ate,
                    componente,
                    cd,
                    campos.get(descricao).strip(),
                    new BigDecimal(campos.get(valor).strip()),
                    Escala.de(campos.get(escala).strip()),
                    conta.equals("S"));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Linha " + numero + " de " + arquivo + ": " + e.getMessage(), e);
        }
    }

    /** Divide por ponto e vírgula, sem aspas: o padrão dos CSVs de companhias da CVM. */
    static List<String> separar(String linha) {
        var campos = new ArrayList<String>();
        int de = 0;
        for (int i = linha.indexOf(';'); i >= 0; i = linha.indexOf(';', de)) {
            campos.add(linha.substring(de, i));
            de = i + 1;
        }
        campos.add(linha.substring(de));
        return campos;
    }
}
