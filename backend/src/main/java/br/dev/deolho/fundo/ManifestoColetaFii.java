package br.dev.deolho.fundo;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

record ManifestoColetaFii(
        String ticker,
        int ano,
        Instant inicio,
        LocalDate dataAvaliacao,
        Fonte mensal,
        Fonte trimestral,
        ImportarFiisPapel.Recorte recorte) {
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
                this,
                mensalLido ? cobertura(meses, false) : null,
                trimestralLido ? cobertura(trimestres, true) : null,
                lt,
                List.of(),
                lm,
                List.of(),
                List.of());
    }

    private Cobertura cobertura(List<Informe> informes, boolean trimestre) {
        var presentes = informes.stream()
                .map(i -> YearMonth.parse(i.competencia().substring(0, 7)))
                .toList();
        var dataLimite = YearMonth.from(dataAvaliacao).minusMonths(1);
        var esperados = recorte == null
                ? IntStream.rangeClosed(1, 12)
                        .filter(m -> !trimestre || m % 3 == 0)
                        .mapToObj(m -> YearMonth.of(ano, m))
                        .filter(m -> !m.isAfter(dataLimite))
                        .toList()
                : trimestre ? recorte.trimestral() : recorte.mensal();
        var lacunas = esperados.stream()
                .filter(m -> !presentes.contains(m))
                .map(YearMonth::toString)
                .toList();
        return new Cobertura(informes, lacunas);
    }

    record ConflitoTrimestral(
            String dataReferencia,
            int versao,
            String sha256ArquivoAnterior,
            String sha256ConteudoAnterior,
            String sha256ConteudoRecebido,
            String motivo) {}

    record ConflitoMensal(String competencia, int versao, String sha256ArquivoAnterior, String motivo) {}

    record ConflitoResultado(String dataReferencia, int versao, String sha256ArquivoAnterior, String motivo) {}

    record Resultado(
            ManifestoColetaFii coleta,
            Cobertura coberturaMensal,
            Cobertura coberturaTrimestral,
            InformeFiiCvm.LoteTrimestral loteTrimestral,
            List<ConflitoTrimestral> conflitosTrimestrais,
            InformeFiiCvm.LoteMensal loteMensal,
            List<ConflitoMensal> conflitosMensais,
            List<ConflitoResultado> conflitosResultados) {
        Resultado comConflito(GravadorInformeFii.ConflitoTrimestral conflito) {
            var lista = new ArrayList<>(conflitosTrimestrais);
            lista.add(new ConflitoTrimestral(
                    conflito.dataReferencia().toString(), conflito.versao(), null, null, null, "CONFLITO_NA_GRAVACAO"));
            return new Resultado(
                    coleta,
                    coberturaMensal,
                    coberturaTrimestral,
                    loteTrimestral,
                    List.copyOf(lista),
                    loteMensal,
                    conflitosMensais,
                    conflitosResultados);
        }

        Resultado comConflitos(List<GravadorInformeFii.ConflitoObservado> observados) {
            var lista = new ArrayList<>(conflitosTrimestrais);
            for (var c : observados) {
                var data = c.dataReferencia().toString();
                lista.removeIf(x -> x.dataReferencia().equals(data) && x.versao() == c.versao());
                lista.add(new ConflitoTrimestral(
                        data,
                        c.versao(),
                        c.sha256ArquivoAnterior(),
                        c.sha256ConteudoAnterior(),
                        c.sha256ConteudoRecebido(),
                        c.motivo()));
            }
            lista.sort(java.util.Comparator.comparing(ConflitoTrimestral::dataReferencia)
                    .thenComparingInt(ConflitoTrimestral::versao));
            return new Resultado(
                    coleta,
                    coberturaMensal,
                    coberturaTrimestral,
                    loteTrimestral,
                    List.copyOf(lista),
                    loteMensal,
                    conflitosMensais,
                    conflitosResultados);
        }

        Resultado comConflitosMensais(List<GravadorInformeFii.ConflitoMensal> observados) {
            var lista = observados.stream()
                    .map(c -> new ConflitoMensal(
                            c.competencia().toString(), c.versao(), c.sha256ArquivoAnterior(), c.motivo()))
                    .sorted(java.util.Comparator.comparing(ConflitoMensal::competencia)
                            .thenComparingInt(ConflitoMensal::versao))
                    .toList();
            return new Resultado(
                    coleta,
                    coberturaMensal,
                    coberturaTrimestral,
                    loteTrimestral,
                    conflitosTrimestrais,
                    loteMensal,
                    lista,
                    conflitosResultados);
        }

        Resultado comConflitosResultados(List<ConflitoResultado> observados) {
            return new Resultado(
                    coleta,
                    coberturaMensal,
                    coberturaTrimestral,
                    loteTrimestral,
                    conflitosTrimestrais,
                    loteMensal,
                    conflitosMensais,
                    List.copyOf(observados));
        }

        boolean temLacuna() {
            return coberturaMensal != null && !coberturaMensal.lacunas().isEmpty()
                    || coberturaTrimestral != null
                            && !coberturaTrimestral.lacunas().isEmpty();
        }

        String json(String erro, InformesFiiPapel.CargaAno carga) {
            var detalhe = JSON.createObjectNode();
            detalhe.put("versao", 2);
            if (coleta.recorte() != null) {
                var periodos = detalhe.putObject("recorte");
                var mensal = periodos.putArray("mensal");
                var trimestral = periodos.putArray("trimestral");
                coleta.recorte().mensal().forEach(m -> mensal.add(m.toString()));
                coleta.recorte().trimestral().forEach(m -> trimestral.add(m.toString()));
            }
            detalhe.put("dataAvaliacao", coleta.dataAvaliacao().toString());
            detalhe.set("fonteMensal", JSON.valueToTree(coleta.mensal()));
            detalhe.set("fonteTrimestral", JSON.valueToTree(coleta.trimestral()));
            detalhe.set("coberturaMensal", JSON.valueToTree(coberturaMensal));
            detalhe.set("coberturaTrimestral", JSON.valueToTree(coberturaTrimestral));
            detalhe.set("inseridos", JSON.valueToTree(carga));
            detalhe.put("inconsistencia", erro);
            if (!conflitosTrimestrais.isEmpty()) {
                // Mantém o campo singular legado e registra todas as evidências identificadas.
                detalhe.set("conflitoTrimestral", JSON.valueToTree(conflitosTrimestrais.getFirst()));
                detalhe.set("conflitosTrimestrais", JSON.valueToTree(conflitosTrimestrais));
            }
            if (!conflitosMensais.isEmpty()) detalhe.set("conflitosMensais", JSON.valueToTree(conflitosMensais));
            if (!conflitosResultados.isEmpty())
                detalhe.set("conflitosResultados", JSON.valueToTree(conflitosResultados));
            return detalhe.toString();
        }
    }
}
