package br.dev.deolho.fundo.companhia;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Lê os CSVs do ZIP anual da DFP ({@code CIA_ABERTA/DOC/DFP}) ou do ITR ({@code CIA_ABERTA/DOC/ITR}) já
 * decodificados, filtrando as companhias pedidas. Os dois formulários têm as mesmas colunas e as mesmas regras.
 *
 * <p>Das demonstrações ficam só as contas até o nível 3 (as que a camada larga usa) do exercício {@code ÚLTIMO}; o
 * {@code PENÚLTIMO} é a coluna comparativa, que pode ter sido reapresentada, e fica para depois (docs/companhias.md).
 * Um valor de {@code ORDEM_EXERC} fora dos dois conhecidos recusa o arquivo: com a decodificação errada, "ÚLTIMO"
 * deixaria de casar e a leitura voltaria vazia sem aviso.
 *
 * <p>No ITR, cada linha do {@code ÚLTIMO} tem de terminar na data de referência ({@code DT_FIM_EXERC = DT_REFER}),
 * e a DRE traz o início do período ({@code DT_INI_EXERC}), porque o mesmo documento tem os três meses do trimestre e
 * o acumulado do exercício. Uma linha fora disso recusa o arquivo: nos ITR de 2023 a 2026 não aconteceu.
 */
public final class LeitorDfp {
    static final List<String> COLUNAS_INDICE = List.of(
            "CNPJ_CIA", "DT_REFER", "VERSAO", "DENOM_CIA", "CD_CVM", "CATEG_DOC", "ID_DOC", "DT_RECEB", "LINK_DOC");
    static final List<String> COLUNAS_DEMONSTRACAO = List.of(
            "CNPJ_CIA",
            "DT_REFER",
            "VERSAO",
            "MOEDA",
            "ESCALA_MOEDA",
            "ORDEM_EXERC",
            "CD_CONTA",
            "DS_CONTA",
            "VL_CONTA",
            "ST_CONTA_FIXA");
    static final List<String> COLUNAS_BALANCO_ITR = com(COLUNAS_DEMONSTRACAO, "DT_FIM_EXERC");
    static final List<String> COLUNAS_DRE_ITR = com(COLUNAS_BALANCO_ITR, "DT_INI_EXERC");
    static final int NIVEL_MAXIMO = 3;

    private LeitorDfp() {}

    private static List<String> com(List<String> colunas, String mais) {
        var todas = new ArrayList<>(colunas);
        todas.add(mais);
        return List.copyOf(todas);
    }

    public static String arquivoIndice(int ano) {
        return Formulario.DFP.arquivoIndice(ano);
    }

    public static List<EntregaDfp> lerIndice(String arquivo, String texto, Set<String> cnpjs) {
        return lerIndice(Formulario.DFP, arquivo, texto, cnpjs);
    }

    public static List<EntregaDfp> lerIndice(Formulario formulario, String arquivo, String texto, Set<String> cnpjs) {
        var entregas = new ArrayList<EntregaDfp>();
        LinhasCsv.percorrer(texto, arquivo, COLUNAS_INDICE, (n, c) -> {
            var cnpj = Cnpj.normalizar(c.get("CNPJ_CIA"));
            if (cnpj == null || !cnpjs.contains(cnpj)) return;
            try {
                if (!formulario.name().equals(c.get("CATEG_DOC")))
                    throw new IllegalArgumentException("CATEG_DOC não é " + formulario);
                var referencia = LocalDate.parse(c.get("DT_REFER"));
                var entrega = LocalDate.parse(c.get("DT_RECEB"));
                var versao = Integer.parseInt(c.get("VERSAO"));
                var link = c.get("LINK_DOC");
                if (versao < 1 || entrega.isBefore(referencia) || !link.startsWith("http"))
                    throw new IllegalArgumentException("versão, data de entrega ou link inválidos");
                entregas.add(new EntregaDfp(
                        cnpj,
                        referencia,
                        versao,
                        c.get("DENOM_CIA"),
                        c.get("CD_CVM"),
                        Long.parseLong(c.get("ID_DOC")),
                        entrega,
                        link,
                        arquivo,
                        n));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Linha " + n + " de " + arquivo + ": " + e.getMessage(), e);
            }
        });
        return List.copyOf(entregas);
    }

    public static List<LinhaDfp> lerDemonstracao(
            String arquivo, String texto, Demonstracao demonstracao, Base base, Set<String> cnpjs) {
        return lerDemonstracao(Formulario.DFP, arquivo, texto, demonstracao, base, cnpjs);
    }

    public static List<LinhaDfp> lerDemonstracao(
            Formulario formulario,
            String arquivo,
            String texto,
            Demonstracao demonstracao,
            Base base,
            Set<String> cnpjs) {
        var itr = formulario == Formulario.ITR;
        var colunas =
                !itr ? COLUNAS_DEMONSTRACAO : demonstracao == Demonstracao.DRE ? COLUNAS_DRE_ITR : COLUNAS_BALANCO_ITR;
        var linhas = new ArrayList<LinhaDfp>();
        LinhasCsv.percorrer(texto, arquivo, colunas, (n, c) -> {
            var ordem = c.get("ORDEM_EXERC");
            if (!ordem.equals("ÚLTIMO") && !ordem.equals("PENÚLTIMO"))
                throw new IllegalArgumentException("ORDEM_EXERC desconhecida na linha " + n + " de " + arquivo);
            var cnpj = Cnpj.normalizar(c.get("CNPJ_CIA"));
            if (cnpj == null || !cnpjs.contains(cnpj) || ordem.equals("PENÚLTIMO")) return;
            var codigo = c.get("CD_CONTA");
            if (LinhaDfp.nivel(codigo) > NIVEL_MAXIMO) return;
            try {
                if (!"REAL".equals(c.get("MOEDA"))) throw new IllegalArgumentException("moeda não é REAL");
                var fixa = c.get("ST_CONTA_FIXA");
                if (!fixa.equals("S") && !fixa.equals("N"))
                    throw new IllegalArgumentException("ST_CONTA_FIXA inválido");
                var versao = Integer.parseInt(c.get("VERSAO"));
                if (versao < 1) throw new IllegalArgumentException("versão inválida");
                var referencia = LocalDate.parse(c.get("DT_REFER"));
                LocalDate inicio = null;
                if (itr) {
                    if (!referencia.equals(LocalDate.parse(c.get("DT_FIM_EXERC"))))
                        throw new IllegalArgumentException("DT_FIM_EXERC diferente de DT_REFER");
                    if (demonstracao == Demonstracao.DRE) {
                        inicio = LocalDate.parse(c.get("DT_INI_EXERC"));
                        if (!inicio.isBefore(referencia))
                            throw new IllegalArgumentException("DT_INI_EXERC não é anterior a DT_REFER");
                    }
                }
                linhas.add(new LinhaDfp(
                        arquivo,
                        n,
                        demonstracao,
                        base,
                        cnpj,
                        referencia,
                        versao,
                        codigo,
                        c.get("DS_CONTA"),
                        new BigDecimal(c.get("VL_CONTA")),
                        Escala.de(c.get("ESCALA_MOEDA")),
                        fixa.equals("S"),
                        inicio));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Linha " + n + " de " + arquivo + ": " + e.getMessage(), e);
            }
        });
        return List.copyOf(linhas);
    }
}
