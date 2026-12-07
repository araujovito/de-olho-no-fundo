package br.dev.deolho.fundo.alerta;

import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Quais documentos da listagem precisam ser verificados, e para quais códigos. É aqui que mora a deduplicação.
 *
 * <p>A chave é <b>id do documento + código</b>. Um par já verificado (com ou sem ocorrência) não é verificado de
 * novo; um código que entra na lista depois é procurado nos documentos já vistos, pelo texto guardado, sem novo
 * download. Regras, na ordem:
 *
 * <ol>
 *   <li>CDA não é verificada: não traz código de ativo e pode ter posições sob sigilo
 *       ({@code docs/sigilo-conciliacao.md}).</li>
 *   <li>Só a versão ativa ({@code status=AC}) é baixada. Uma reapresentação ganha id novo no Fundos.NET e a anterior
 *       passa a {@code IC}; a nova é um documento novo e é verificada. A anterior, se já tinha sido verificada, fica
 *       com o alerta e o status atualizado. Cancelado ({@code CC}) e inativo nunca vistos não são baixados.</li>
 *   <li>O código só é procurado em documentos entregues a partir do {@code desde} dele (data de Brasília).</li>
 * </ol>
 */
public final class SelecaoDeDocumentos {
    static final String TIPO_CDA = "Composição da Carteira (CDA)";
    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");

    private SelecaoDeDocumentos() {}

    /** Um documento a verificar e os códigos que ainda faltam nele, em ordem alfabética. */
    public record Pendencia(DocumentoListado documento, Set<String> codigos) {}

    /**
     * @param verificados por id de documento, os códigos já verificados nele
     * @return do documento mais antigo ao mais novo (id crescente), para que um limite de downloads interrompa a fila
     *     sempre no mesmo ponto e a execução seguinte continue dali
     */
    public static List<Pendencia> pendentes(
            Collection<DocumentoListado> listados,
            Collection<ListaDeAcompanhamento.Codigo> codigos,
            Map<Long, Set<String>> verificados) {
        var pendentes = new ArrayList<Pendencia>();
        for (var d : listados) {
            if (TIPO_CDA.equals(d.tipo())) continue;
            if (!"AC".equals(d.status())) continue;
            var dia = d.dataEntrega().atZoneSameInstant(BRASILIA).toLocalDate();
            var jaVistos = verificados.getOrDefault(d.id(), Set.of());
            var faltam = new TreeSet<String>();
            for (var c : codigos)
                if (!dia.isBefore(c.desde()) && !jaVistos.contains(c.codigo())) faltam.add(c.codigo());
            if (!faltam.isEmpty()) pendentes.add(new Pendencia(d, faltam));
        }
        pendentes.sort(Comparator.comparingLong(p -> p.documento().id()));
        return pendentes;
    }
}
