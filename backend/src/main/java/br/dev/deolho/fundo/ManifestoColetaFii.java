package br.dev.deolho.fundo;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.IntStream;

record ManifestoColetaFii(
        String ticker, int ano, Instant inicio, LocalDate dataAvaliacao, Fonte mensal, Fonte trimestral) {
    private static final ObjectMapper JSON = new ObjectMapper();

    record Fonte(String url, String sha256, String coletadoEm, String origem) {
        static Fonte de(URI url, ImportarFiisPapel.Arquivo arquivo, boolean local) {
            return new Fonte(
                    url.toString(),
                    arquivo == null ? null : CsvCvm.sha256(arquivo.bytes()),
                    arquivo == null ? null : arquivo.coleta().toString(),
                    local ? "ZIP_LOCAL" : "HTTP_CVM");
        }
    }

    record Informe(String competencia, int versao, String entrega, Integer linhasAtivos) {}

    record Cobertura(List<Informe> informes, List<String> lacunas) {}

    Resultado comLotes(
            InformeFiiCvm.LoteMensal lm, InformeFiiCvm.LoteTrimestral lt, boolean mensalLido, boolean trimestralLido) {
        var meses = lm == null
                ? List.<Informe>of()
                : lm.meses().stream()
                        .map(m -> new Informe(
                                m.competencia().toString(),
                                m.versao(),
                                m.entrega().toString(),
                                null))
                        .toList();
        var trimestres = lt == null
                ? List.<Informe>of()
                : lt.trimestres().stream()
                        .map(t -> new Informe(
                                t.dataReferencia().toString(),
                                t.versao(),
                                t.entrega().toString(),
                                t.ativos().size()))
                        .toList();
        return new Resultado(
                this, mensalLido ? cobertura(meses, false) : null, trimestralLido ? cobertura(trimestres, true) : null);
    }

    private Cobertura cobertura(List<Informe> informes, boolean trimestre) {
        var presentes = informes.stream()
                .map(i -> YearMonth.parse(i.competencia().substring(0, 7)))
                .toList();
        var dataLimite = YearMonth.from(dataAvaliacao).minusMonths(1);
        var lacunas = IntStream.rangeClosed(1, 12)
                .filter(m -> !trimestre || m % 3 == 0)
                .mapToObj(m -> YearMonth.of(ano, m))
                .filter(m -> !m.isAfter(dataLimite) && !presentes.contains(m))
                .map(YearMonth::toString)
                .toList();
        return new Cobertura(informes, lacunas);
    }

    record Resultado(ManifestoColetaFii coleta, Cobertura coberturaMensal, Cobertura coberturaTrimestral) {
        String json(String erro, InformesFiiPapel.CargaAno carga) {
            var detalhe = JSON.createObjectNode();
            detalhe.put("versao", 1);
            detalhe.put("dataAvaliacao", coleta.dataAvaliacao().toString());
            detalhe.set("fonteMensal", JSON.valueToTree(coleta.mensal()));
            detalhe.set("fonteTrimestral", JSON.valueToTree(coleta.trimestral()));
            detalhe.set("coberturaMensal", JSON.valueToTree(coberturaMensal));
            detalhe.set("coberturaTrimestral", JSON.valueToTree(coberturaTrimestral));
            detalhe.set("inseridos", JSON.valueToTree(carga));
            detalhe.put("inconsistencia", erro);
            return detalhe.toString();
        }
    }
}
