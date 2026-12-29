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
record ConciliacaoPcipAmostra(YearMonth competencia, long idRelatorio, String shaRelatorio, String shaSnapshot) {
    static final String CNPJ = "28729197000113";
    static final String SHA_FII = "7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe";
    static final String SHA_CRI = "46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a";
    static final String TIPO_RELATORIO = "Relatório Gerencial";
    private static final DateTimeFormatter DATA_FNET = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final Map<YearMonth, ConciliacaoPcipAmostra> AMOSTRAS = Map.of(
            YearMonth.of(2026, 6),
            new ConciliacaoPcipAmostra(
                    YearMonth.of(2026, 6),
                    1261593L,
                    "407bd082f9035f108afbef306bc45929dd8723d176a1da1cc9535e8fac22115c",
                    "8248108eff10e66556da328c88dbca7bd1308376eb13c14c99e7e7eb6f79d8d1"),
            YearMonth.of(2026, 9),
            new ConciliacaoPcipAmostra(
                    YearMonth.of(2026, 9),
                    1356052L,
                    "318c1db5ad10c6923ee80e270cfdcfc5c5bfdc9de46cb2f437db41c05b121a03",
                    "60f9bd3a93000fdc0404ab2384ba05d61672a7ef68c4baca8baee564d1e223da"));

    static ConciliacaoPcipAmostra exigir(YearMonth competencia) {
        var perfil = AMOSTRAS.get(competencia);
        if (perfil == null) throw new IllegalArgumentException("Competência PCIP11 sem fontes validadas");
        return perfil;
    }

    void exigirRegistrada() {
        if (!equals(exigir(competencia))) throw new IllegalArgumentException("Perfil PCIP11 não registrado");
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
