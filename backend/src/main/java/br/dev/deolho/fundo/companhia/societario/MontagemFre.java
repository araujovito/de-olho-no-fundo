package br.dev.deolho.fundo.companhia.societario;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Junta o índice e as tabelas de conteúdo por {@code idDocumento}. Um documento é recusado inteiro, com o motivo,
 * quando: não tem linha no índice; a companhia, a data de referência ou a versão das linhas não batem com o índice;
 * uma linha foi recusada na leitura; ou há mais de uma linha de distribuição do capital.
 */
public final class MontagemFre {
    private MontagemFre() {}

    public record Recusa(long idDocumento, String motivo) {}

    public record Montagem(List<EntregaFre> entregas, List<DocumentoFre> documentos, List<Recusa> recusas) {}

    public static Montagem montar(List<EntregaFre> entregas, LeitorFre.Leitura leitura) {
        var porId = new HashMap<Long, EntregaFre>();
        for (var e : entregas) porId.put(e.idDocumento(), e);
        var recusas = new ArrayList<Recusa>();
        var recusados = new HashMap<Long, String>(leitura.recusas());
        var chaves = leitura.chaves();
        for (var c : chaves.entrySet()) {
            if (recusados.containsKey(c.getKey())) continue;
            var e = porId.get(c.getKey());
            if (e == null) recusados.put(c.getKey(), "documento sem linha no índice");
            else if (!e.cnpj().equals(c.getValue().cnpj())
                    || !e.dataReferencia().equals(c.getValue().dataReferencia())
                    || e.versao() != c.getValue().versao())
                recusados.put(c.getKey(), "companhia, data de referência ou versão diferentes das do índice");
        }
        var participacoes = agrupar(leitura.participacoes(), ParticipacaoDeclarada::idDocumento);
        var posicoes = agrupar(leitura.posicoes(), PosicaoAcionaria::idDocumento);
        var capitais = agrupar(leitura.capitais(), CapitalSocial::idDocumento);
        var classes = agrupar(leitura.classes(), CapitalSocial.Classe::idDocumento);
        var distribuicoes = agrupar(leitura.distribuicoes(), DistribuicaoCapital::idDocumento);
        var abaixoDePessoaFisica = leitura.linhasAbaixoDePessoaFisica();
        for (var d : distribuicoes.entrySet())
            if (d.getValue().size() > 1)
                recusados.putIfAbsent(d.getKey(), d.getValue().size() + " linhas de distribuição do capital");
        var documentos = new ArrayList<DocumentoFre>();
        for (var id : new TreeSet<>(chaves.keySet())) {
            var motivo = recusados.get(id);
            if (motivo != null) {
                recusas.add(new Recusa(id, motivo));
                continue;
            }
            var d = distribuicoes.getOrDefault(id, List.of());
            documentos.add(new DocumentoFre(
                    porId.get(id),
                    participacoes.getOrDefault(id, List.of()),
                    posicoes.getOrDefault(id, List.of()),
                    capitais.getOrDefault(id, List.of()),
                    classes.getOrDefault(id, List.of()),
                    d.isEmpty() ? null : d.getFirst(),
                    abaixoDePessoaFisica.getOrDefault(id, 0)));
        }
        var ordenadas = new ArrayList<>(entregas);
        ordenadas.sort(Comparator.comparing(EntregaFre::cnpj)
                .thenComparing(EntregaFre::dataReferencia)
                .thenComparingInt(EntregaFre::versao)
                .thenComparingLong(EntregaFre::idDocumento));
        return new Montagem(List.copyOf(ordenadas), List.copyOf(documentos), List.copyOf(recusas));
    }

    private static <T> Map<Long, List<T>> agrupar(List<T> linhas, java.util.function.ToLongFunction<T> id) {
        var mapa = new HashMap<Long, List<T>>();
        for (var l : linhas)
            mapa.computeIfAbsent(id.applyAsLong(l), k -> new ArrayList<>()).add(l);
        return mapa;
    }
}
