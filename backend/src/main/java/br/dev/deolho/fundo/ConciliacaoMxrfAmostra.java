package br.dev.deolho.fundo;

import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import br.dev.deolho.fundo.fundosnet.Formato;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/** Perfis conferidos com a auditoria Python. Um documento novo exige conferência e um novo perfil. */
record ConciliacaoMxrfAmostra(YearMonth competencia, long idRelatorio, String shaRelatorio, String shaSnapshot) {
    static final String CNPJ = "97521225000125";
    static final String SHA_FII = "7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe";
    static final String SHA_CRI = "46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a";
    static final String TIPO_RELATORIO = "Relatório Gerencial";
    private static final DateTimeFormatter DATA_FNET = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final Map<YearMonth, ConciliacaoMxrfAmostra> AMOSTRAS = Map.of(
            YearMonth.of(2026, 6),
            new ConciliacaoMxrfAmostra(
                    YearMonth.of(2026, 6),
                    1277999L,
                    "29cd9dde08e25931bd8fcf64b2fb17e3538d8a505e71d475354073e31617f63f",
                    "6f4223265170220baf412c1827a9f5b2ffebdf7968f8035885a8f7d89966703f"),
            YearMonth.of(2026, 9),
            new ConciliacaoMxrfAmostra(
                    YearMonth.of(2026, 9),
                    1367646L,
                    "35da3201d08eca98cadca1c158af67d9aba8be2f7e868ee7f7db943f925ce3a4",
                    "bf922ecc832284e772bf241a50eefb908aab1fbc25694927a739fd77bb7e08fe"));

    static ConciliacaoMxrfAmostra exigir(YearMonth competencia) {
        var perfil = AMOSTRAS.get(competencia);
        if (perfil == null) throw new IllegalArgumentException("Competência MXRF11 sem fontes validadas");
        return perfil;
    }

    LocalDate referencia() {
        return competencia.atEndOfMonth();
    }

    String fonteRelatorio() {
        return "https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=" + idRelatorio;
    }

    DocumentoListado relatorioVigente(List<DocumentoListado> documentos) {
        var daCompetencia = documentos.stream()
                .filter(d -> TIPO_RELATORIO.equals(d.tipo()) && competencia.equals(d.competencia()))
                .toList();
        var ativos = daCompetencia.stream().filter(d -> "AC".equals(d.status())).toList();
        if (ativos.size() != 1 || daCompetencia.stream().anyMatch(d -> d.versao() > 1)) return null;
        var doc = ativos.getFirst();
        return doc.id() == idRelatorio
                        && doc.versao() == 1
                        && referencia().format(DATA_FNET).equals(doc.dataReferenciaTexto())
                ? doc
                : null;
    }

    boolean arquivoCorresponde(ArquivoBaixado arquivo) {
        return arquivo.id() == idRelatorio
                && arquivo.formato() == Formato.PDF
                && fonteRelatorio().equals(arquivo.fonte().toString())
                && shaRelatorio.equals(arquivo.sha256())
                && shaRelatorio.equals(CsvCvm.sha256(arquivo.conteudo()));
    }
}
