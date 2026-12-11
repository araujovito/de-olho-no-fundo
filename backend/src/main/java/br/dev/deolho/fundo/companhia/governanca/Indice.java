package br.dev.deolho.fundo.companhia.governanca;

import br.dev.deolho.fundo.companhia.Cnpj;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/**
 * O índice anual de um formulário, só das companhias pedidas. O índice lista todas as versões entregues; os CSVs de
 * detalhe trazem, em geral, só a última (no VLMO, às vezes mais de uma).
 *
 * <p>Duas linhas com a mesma companhia, data de referência e versão recusam essa versão: sem saber qual das entregas
 * gerou o detalhe, não há data nem link a citar. Acontece no VLMO de 2026 (fora da camada funda); a recusa vai em
 * {@code recusas} e o resto do índice segue.
 */
public record Indice(List<Documento> documentos, List<Recusa> recusas) {

    public record Recusa(Chave chave, String motivo) {}

    public static Indice ler(Formulario formulario, String arquivo, String texto, Set<String> cnpjs) {
        var porChave = new LinkedHashMap<Chave, List<Documento>>();
        TabelaCsv.percorrer(texto, arquivo, formulario.colunasIndice(), (n, c) -> {
            var cnpj = Cnpj.normalizar(c.get(formulario.cnpj));
            if (cnpj == null || !cnpjs.contains(cnpj)) return;
            var versao = Integer.parseInt(c.get(formulario.versao));
            var link = c.get(formulario.link);
            var id = c.get(formulario.id);
            if (versao < 1) throw new IllegalArgumentException("versão inválida: " + versao);
            if (!link.startsWith("http://") && !link.startsWith("https://"))
                throw new IllegalArgumentException("link inválido: " + link);
            if (id.isEmpty()) throw new IllegalArgumentException("documento sem identificador");
            var chave = new Chave(formulario, cnpj, LocalDate.parse(c.get(formulario.referencia)), versao);
            var documento = new Documento(
                    chave,
                    c.get(formulario.nome),
                    id,
                    LocalDate.parse(c.get(formulario.entrega)),
                    link,
                    formulario.apresentacao == null ? null : c.ouNulo(formulario.apresentacao),
                    arquivo,
                    n);
            porChave.computeIfAbsent(chave, k -> new ArrayList<>()).add(documento);
        });
        var documentos = new ArrayList<Documento>();
        var recusas = new ArrayList<Recusa>();
        for (var e : porChave.entrySet()) {
            if (e.getValue().size() == 1) documentos.add(e.getValue().getFirst());
            else
                recusas.add(new Recusa(
                        e.getKey(),
                        "O índice tem " + e.getValue().size() + " entregas para a mesma versão (linhas "
                                + e.getValue().stream().map(Documento::linha).toList() + ")."));
        }
        return new Indice(List.copyOf(documentos), List.copyOf(recusas));
    }
}
