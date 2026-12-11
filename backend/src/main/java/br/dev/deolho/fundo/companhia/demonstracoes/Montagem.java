package br.dev.deolho.fundo.companhia.demonstracoes;

import br.dev.deolho.fundo.companhia.EntregaDfp;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Junta o índice do ZIP anual (todas as versões entregues) com as contas dos CSVs (só a versão mais recente de cada
 * documento). As mesmas regras da camada larga ({@code CompanhiasCvm.agrupar}):
 *
 * <ul>
 *   <li>uma versão com duas linhas no índice é recusada: não há como saber qual data e qual link citar;
 *   <li>contas sem linha no índice são recusadas pelo mesmo motivo;
 *   <li>uma versão do índice sem contas continua entregue (o índice é a prova da entrega), só sem conteúdo.
 * </ul>
 */
public final class Montagem {
    private Montagem() {}

    public record Resultado(List<EntregaDfp> entregas, List<DocumentoLido> documentos, List<Recusa> recusas) {}

    private static final Comparator<EntregaDfp.Chave> ORDEM = Comparator.comparing(EntregaDfp.Chave::cnpj)
            .thenComparing(EntregaDfp.Chave::dataReferencia)
            .thenComparingInt(EntregaDfp.Chave::versao);

    public static Resultado montar(List<EntregaDfp> indice, List<ContaLida> contas) {
        var porChave = new HashMap<EntregaDfp.Chave, List<EntregaDfp>>();
        for (var e : indice)
            porChave.computeIfAbsent(e.chave(), k -> new ArrayList<>()).add(e);
        var recusas = new ArrayList<Recusa>();
        var entregas = new ArrayList<EntregaDfp>();
        for (var e : porChave.entrySet()) {
            if (e.getValue().size() == 1) entregas.add(e.getValue().getFirst());
            else
                recusas.add(new Recusa(
                        e.getKey(),
                        "O índice tem " + e.getValue().size() + " linhas para a mesma versão (linhas "
                                + e.getValue().stream()
                                        .map(x -> x.linha())
                                        .sorted()
                                        .toList() + ")."));
        }
        var porDocumento = new LinkedHashMap<EntregaDfp.Chave, List<ContaLida>>();
        for (var c : contas)
            porDocumento.computeIfAbsent(c.documento(), k -> new ArrayList<>()).add(c);
        var documentos = new ArrayList<DocumentoLido>();
        for (var d : porDocumento.entrySet()) {
            var noIndice = porChave.getOrDefault(d.getKey(), List.of());
            if (noIndice.isEmpty()) recusas.add(new Recusa(d.getKey(), "Contas sem linha correspondente no índice."));
            else if (noIndice.size() == 1)
                documentos.add(new DocumentoLido(noIndice.getFirst(), d.getValue(), conteudoSha256(d.getValue())));
        }
        entregas.sort(Comparator.comparing(EntregaDfp::chave, ORDEM));
        documentos.sort(Comparator.comparing(d -> d.entrega().chave(), ORDEM));
        recusas.sort(Comparator.comparing(Recusa::chave, ORDEM));
        return new Resultado(List.copyOf(entregas), List.copyOf(documentos), List.copyOf(recusas));
    }

    /** SHA-256 das linhas do documento sem arquivo nem número de linha, em ordem: não depende da ordem do arquivo. */
    public static String conteudoSha256(List<ContaLida> contas) {
        var linhas = new ArrayList<String>();
        for (var c : contas) linhas.add(c.conteudo());
        linhas.sort(null);
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            for (var l : linhas) {
                digest.update(l.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) '\n');
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
