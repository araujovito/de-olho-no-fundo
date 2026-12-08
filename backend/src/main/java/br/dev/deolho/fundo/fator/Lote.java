package br.dev.deolho.fundo.fator;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** O que sai de um arquivo: o documento e os pontos de cada série que ele alimenta. */
public record Lote(Documento documento, List<SerieLida> series) {

    /**
     * Pontos de uma série. Unidade e especificação nulas ficam as do catálogo; a Pink Sheet as preenche com o texto
     * impresso na planilha.
     */
    public record SerieLida(String codigo, String unidade, String especificacao, List<Ponto> pontos) {
        public SerieLida {
            if (!Catalogo.porCodigo().containsKey(codigo))
                throw new IllegalArgumentException("Série fora do catálogo: " + codigo);
            var chaves = new HashSet<String>();
            for (var p : pontos)
                if (!chaves.add(p.referencia() + "|" + p.recorte()))
                    throw new IllegalArgumentException(
                            "Ponto repetido em " + codigo + ": " + p.periodo() + " " + p.recorte());
            pontos = List.copyOf(pontos);
        }

        public static SerieLida doCatalogo(String codigo, List<Ponto> pontos) {
            return new SerieLida(codigo, null, null, pontos);
        }
    }

    public static Lote enso(Documento documento, String serie, String texto) {
        return new Lote(documento, List.of(SerieLida.doCatalogo(serie, IndiceEnso.ler(texto))));
    }

    public static Lote probabilidades(Documento documento, String html) {
        var previsao = ProbabilidadesEnso.ler(html);
        return new Lote(
                documento,
                List.of(
                        SerieLida.doCatalogo("enso-prob-el-nino", previsao.pontos(Fase.EL_NINO)),
                        SerieLida.doCatalogo("enso-prob-neutro", previsao.pontos(Fase.NEUTRO)),
                        SerieLida.doCatalogo("enso-prob-la-nina", previsao.pontos(Fase.LA_NINA))));
    }

    public static Lote pinkSheet(Documento documento, byte[] xlsx) {
        var series = new ArrayList<SerieLida>();
        for (var s : PinkSheet.ler(xlsx).series())
            series.add(new SerieLida(s.produto().serie(), s.unidade(), s.especificacao(), s.pontos()));
        return new Lote(documento, series);
    }

    public static Lote dieselAnp(Documento documento, String csv) {
        return new Lote(documento, List.of(SerieLida.doCatalogo("anp-diesel-s10", PrecosAnp.mediasMensais(csv))));
    }

    public static Lote conab(Documento documento, String texto) {
        var series = new ArrayList<SerieLida>();
        for (Map.Entry<String, List<Ponto>> e : LevantamentoConab.ler(texto).entrySet())
            series.add(SerieLida.doCatalogo(e.getKey(), e.getValue()));
        return new Lote(documento, series);
    }
}
