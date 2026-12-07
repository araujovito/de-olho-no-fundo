package br.dev.deolho.fundo.carteira.relatorio;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

/**
 * Extrai as palavras de um PDF com a posição de cada uma.
 *
 * <p>O texto corrido que um PDF devolve depende da ordem em que o gerador desenhou os caracteres, e numa
 * tabela isso embaralha colunas. Com a posição, a tabela é remontada pela geometria da página.
 *
 * <p>As letras são lidas na ordem em que estão no conteúdo da página, sem reordenar por posição. Quando dois
 * textos se sobrepõem na mesma altura (a nota de rodapé do Relatório Gerencial é impressa por cima de uma
 * linha da tabela), ordenar por posição intercala as letras dos dois: "hedge" e "CDI+" viravam
 * "hedgCeDnI...". Na ordem do conteúdo, cada texto chega inteiro e a geometria é aplicada depois.
 *
 * <p>Público porque a Demonstração Financeira ({@code carteira.demonstracao}) usa a mesma leitura.
 */
public final class LeitorPalavrasPdf {
    private LeitorPalavrasPdf() {}

    public static List<List<PalavraPdf>> porPagina(byte[] pdf) throws IOException {
        try (var documento = Loader.loadPDF(pdf)) {
            var paginas = new ArrayList<List<PalavraPdf>>();
            for (int p = 1; p <= documento.getNumberOfPages(); p++) {
                var coletor = new Coletor(p);
                coletor.setStartPage(p);
                coletor.setEndPage(p);
                coletor.getText(documento);
                paginas.add(List.copyOf(coletor.palavras));
            }
            return paginas;
        }
    }

    private static final class Coletor extends PDFTextStripper {
        private final int pagina;
        private final List<PalavraPdf> palavras = new ArrayList<>();
        /** Última letra lida (espaços incluídos), para saber se a seguinte continua o mesmo trecho. */
        private TextPosition ultima;

        private int trecho = 0;

        Coletor(int pagina) {
            this.pagina = pagina;
            setSortByPosition(false);
        }

        /**
         * Cada chamada traz letras na ordem do conteúdo. Elas são cortadas em palavras nos espaços, nos saltos
         * horizontais maiores que um quinto do tamanho da fonte (nem todo gerador desenha o espaço; um salto
         * para trás é o gerador reposicionando a caneta) e na troca de linha.
         *
         * <p>Além da palavra, cada letra recebe o número do trecho: um texto desenhado de uma vez, em que a
         * caneta só avança. Um salto para trás, uma troca de linha ou um vão maior que o tamanho da fonte
         * abrem trecho novo. É o que permite reconhecer uma nota de rodapé inteira pelo marcador que a abre.
         */
        @Override
        protected void writeString(String texto, List<TextPosition> posicoes) {
            var atual = new ArrayList<TextPosition>();
            TextPosition anterior = null;
            for (var p : posicoes) {
                if (ultima != null && (outraLinha(ultima, p) || vao(ultima, p) < 0 || vao(ultima, p) > tamanho(p))) {
                    fechar(atual);
                    trecho++;
                }
                boolean espaco = p.getUnicode().isBlank();
                boolean salto = anterior != null && Math.abs(vao(anterior, p)) > 0.2f * tamanho(p);
                if (espaco || salto || anterior != null && outraLinha(anterior, p)) fechar(atual);
                if (!espaco) atual.add(p);
                anterior = espaco ? null : p;
                ultima = p;
            }
            fechar(atual);
        }

        private static float vao(TextPosition antes, TextPosition depois) {
            float diferenca = depois.getXDirAdj() - (antes.getXDirAdj() + antes.getWidthDirAdj());
            // pequena sobreposição é ajuste fino entre letras (kerning), não volta da caneta
            return diferenca < 0 && diferenca > -0.2f * tamanho(depois) ? 0 : diferenca;
        }

        private static boolean outraLinha(TextPosition antes, TextPosition depois) {
            return Math.abs(depois.getYDirAdj() - antes.getYDirAdj()) > 0.5f * tamanho(depois);
        }

        private void fechar(List<TextPosition> letras) {
            if (letras.isEmpty()) return;
            var texto = new StringBuilder();
            float x0 = Float.MAX_VALUE,
                    x1 = -Float.MAX_VALUE,
                    topo = Float.MAX_VALUE,
                    base = -Float.MAX_VALUE,
                    fonte = 0;
            for (var l : letras) {
                texto.append(l.getUnicode());
                x0 = Math.min(x0, l.getXDirAdj());
                x1 = Math.max(x1, l.getXDirAdj() + l.getWidthDirAdj());
                base = Math.max(base, l.getYDirAdj());
                topo = Math.min(topo, l.getYDirAdj() - l.getHeightDir());
                fonte = Math.max(fonte, tamanho(l));
            }
            palavras.add(new PalavraPdf(texto.toString(), pagina, trecho, x0, x1, topo, base, fonte));
            letras.clear();
        }

        private static float tamanho(TextPosition p) {
            float emPontos = p.getFontSizeInPt();
            return emPontos > 0 ? emPontos : p.getHeightDir();
        }
    }
}
