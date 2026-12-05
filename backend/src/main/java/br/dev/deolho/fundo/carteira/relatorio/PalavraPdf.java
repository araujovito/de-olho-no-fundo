package br.dev.deolho.fundo.carteira.relatorio;

/**
 * Uma palavra do PDF com a posição em que foi desenhada. Coordenadas em pontos, origem no canto superior
 * esquerdo da página; {@code linhaBase} é a altura em que as letras se apoiam. {@code trecho} numera, na ordem
 * do conteúdo da página, os textos desenhados de uma vez: palavras do mesmo trecho foram escritas em sequência,
 * com a caneta só avançando.
 */
public record PalavraPdf(String texto, int pagina, int trecho, float x0, float x1, float topo, float linhaBase,
                         float tamanhoFonte) {

    public float centro() {
        return (x0 + x1) / 2;
    }

    public Retangulo retangulo() {
        return new Retangulo(pagina, x0, topo, x1, linhaBase);
    }

    /** Área de uma página, para levar o leitor ao trecho exato do documento. */
    public record Retangulo(int pagina, float x0, float y0, float x1, float y1) {
        public Retangulo unir(Retangulo outro) {
            if (outro.pagina != pagina) throw new IllegalArgumentException("retângulos em páginas diferentes");
            return new Retangulo(pagina, Math.min(x0, outro.x0), Math.min(y0, outro.y0),
                    Math.max(x1, outro.x1), Math.max(y1, outro.y1));
        }
    }
}
