package br.dev.deolho.fundo.alerta;

import br.dev.deolho.fundo.fundosnet.OrigemFundosNet;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A lista de títulos vigiados, lida de um arquivo versionado ({@code alertas/acompanhamento.json}), não do banco:
 * entrar ou sair da lista é uma mudança revisável no histórico do Git, com o motivo ao lado.
 *
 * <p>O critério de entrada é público e genérico ({@link Criterio}); a lista não guarda carteira de ninguém.
 *
 * @param criterio texto do critério, mostrado junto dos alertas
 * @param codigos  um item por código de ativo, cada um com as origens em que os documentos são procurados
 */
public record ListaDeAcompanhamento(String criterio, List<Codigo> codigos) {
    private static final Pattern CODIGO = Pattern.compile("[A-Z0-9]{6,20}");

    /** Por que um código entra na lista. Só fatos documentados; nenhum critério depende de quem tem o título. */
    public enum Criterio {
        /** Uma fonte revisada afirma inadimplência do título ou do devedor. */
        INADIMPLENCIA_DOCUMENTADA,
        /** O vencimento informado passou e nenhum documento revisado registra a liquidação. */
        VENCIDO_SEM_LIQUIDACAO_CONFIRMADA
    }

    /**
     * @param criterios na ordem do arquivo
     * @param desde     documentos entregues antes desta data (Brasília) não são baixados: é o ponto de partida do
     *                  acompanhamento, não uma busca no histórico inteiro
     * @param evidencia o documento que justifica a entrada na lista
     */
    public record Codigo(
            String codigo,
            String descricao,
            Set<Criterio> criterios,
            URI evidencia,
            LocalDate desde,
            List<Origem> origens) {}

    /** Uma origem de documentos no Fundos.NET; {@code cnpj} é o do fundo ou da emissora, gravado com o alerta. */
    public record Origem(OrigemFundosNet fundosNet, String cnpj, String nome) {}

    public ListaDeAcompanhamento {
        if (criterio == null || criterio.isBlank()) throw new IllegalArgumentException("lista sem critério");
        if (codigos == null || codigos.isEmpty()) throw new IllegalArgumentException("lista sem códigos");
        var vistos = new HashSet<String>();
        for (var c : codigos)
            if (!vistos.add(c.codigo())) throw new IllegalArgumentException("código repetido: " + c.codigo());
        codigos = List.copyOf(codigos);
    }

    /** Códigos procurados em cada origem; uma origem compartilhada por dois códigos é listada uma vez só. */
    public Map<Origem, Set<Codigo>> porOrigem() {
        var mapa = new LinkedHashMap<Origem, Set<Codigo>>();
        for (var c : codigos)
            for (var o : c.origens())
                mapa.computeIfAbsent(o, k -> new LinkedHashSet<>()).add(c);
        return mapa;
    }

    public static ListaDeAcompanhamento ler(InputStream entrada) throws IOException {
        JsonNode raiz;
        try {
            raiz = new ObjectMapper().readTree(entrada);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("lista de acompanhamento não é JSON válido", e);
        }
        if (raiz == null || !raiz.isObject()) throw new IllegalArgumentException("lista de acompanhamento vazia");
        var codigos = new ArrayList<Codigo>();
        for (var no : lista(raiz, "codigos")) codigos.add(codigo(no));
        return new ListaDeAcompanhamento(texto(raiz, "criterio"), codigos);
    }

    private static Codigo codigo(JsonNode no) {
        var codigo = texto(no, "codigo");
        if (!CODIGO.matcher(codigo).matches())
            throw new IllegalArgumentException("código fora do padrão (6 a 20 letras maiúsculas e dígitos): " + codigo);
        var criterios = new LinkedHashSet<Criterio>();
        for (var c : lista(no, "criterios")) {
            try {
                criterios.add(Criterio.valueOf(c.asText()));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(codigo + ": critério desconhecido " + c.asText(), e);
            }
        }
        var evidencia = URI.create(texto(no, "evidencia"));
        if (!"https".equals(evidencia.getScheme()))
            throw new IllegalArgumentException(codigo + ": a evidência precisa ser um endereço https");
        LocalDate desde;
        try {
            desde = LocalDate.parse(texto(no, "desde"));
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(codigo + ": 'desde' fora do formato aaaa-mm-dd", e);
        }
        var origens = new ArrayList<Origem>();
        for (var o : lista(no, "origens")) origens.add(origem(codigo, o));
        // Set.copyOf não guarda a ordem: a API e a página mostrariam os critérios em ordem diferente da do arquivo
        return new Codigo(
                codigo,
                texto(no, "descricao"),
                Collections.unmodifiableSet(criterios),
                evidencia,
                desde,
                List.copyOf(origens));
    }

    private static Origem origem(String codigo, JsonNode no) {
        OrigemFundosNet.Tipo tipo;
        try {
            tipo = OrigemFundosNet.Tipo.valueOf(texto(no, "tipo"));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(codigo + ": tipo de origem desconhecido " + no.get("tipo"), e);
        }
        var cnpj = texto(no, "cnpj");
        new OrigemFundosNet(OrigemFundosNet.Tipo.FUNDO, cnpj); // confere os 14 dígitos
        var identificador = tipo == OrigemFundosNet.Tipo.CERTIFICADO ? texto(no, "idFundosNet") : cnpj;
        return new Origem(new OrigemFundosNet(tipo, identificador), cnpj, texto(no, "nome"));
    }

    private static List<JsonNode> lista(JsonNode no, String nome) {
        var valor = no.get(nome);
        if (valor == null || !valor.isArray() || valor.isEmpty())
            throw new IllegalArgumentException("'" + nome + "' precisa ser uma lista não vazia");
        var itens = new ArrayList<JsonNode>();
        valor.forEach(itens::add);
        return itens;
    }

    private static String texto(JsonNode no, String nome) {
        var valor = no.get(nome);
        if (valor == null || !valor.isTextual() || valor.asText().isBlank())
            throw new IllegalArgumentException("campo '" + nome + "' ausente ou vazio");
        return valor.asText().strip();
    }
}
