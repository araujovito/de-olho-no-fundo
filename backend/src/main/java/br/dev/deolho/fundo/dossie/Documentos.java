package br.dev.deolho.fundo.dossie;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lê {@code documentos.json} (o levantamento dos documentos de cada emissão no Fundos.NET) e liga cada entrada a um
 * devedor do inventário pelo código do título (CRA/CRI), nunca pelo nome. Entrada cujo código não está no inventário
 * fica de fora e é listada; código que liga a dois devedores recusa o arquivo.
 *
 * <p>Os eventos saem de duas fontes: o Informe Mensal (o campo {@code <Situacao>} de cada série, conferido no XML
 * quando o arquivo está disponível) e os trechos destacados, cada um classificado em {@link Classificacao}. Trecho
 * sem classificação, recorte que não está no trecho ou classificação sem trecho recusam a leitura: nada é
 * classificado por palavra-chave.
 */
public final class Documentos {
    private Documentos() {}

    private static final DateTimeFormatter ENTREGA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public enum SituacaoFundosNet {
        LOCALIZADO("localizado"),
        NAO_LOCALIZADO("não localizado"),
        NAO_PESQUISADO("não pesquisado"),
        FORA_DO_ESCOPO("fora do escopo");

        private final String rotulo;

        SituacaoFundosNet(String rotulo) {
            this.rotulo = rotulo;
        }

        public String rotulo() {
            return rotulo;
        }

        public static SituacaoFundosNet de(String rotulo) {
            for (var s : values()) if (s.rotulo.equals(rotulo)) return s;
            throw new IllegalArgumentException("Situação desconhecida: " + rotulo);
        }
    }

    /** A busca no Fundos.NET para um devedor: o resultado e a nota do levantamento. */
    public record Busca(SituacaoFundosNet situacao, String nota) {}

    /** Uma emissão do devedor como listada no Fundos.NET. */
    public record Emissao(String chave, long idFundo, String descricao) {}

    public record Leitura(
            Map<String, Busca> buscas,
            List<Emissao> emissoes,
            List<Evento> eventos,
            List<Evento.Citado> citados,
            List<String> foraDoInventario) {}

    private record Trecho(long id, String rotulo, String link, String texto, LocalDate data) {}

    /**
     * @param codigos os códigos de título de cada devedor do inventário
     * @param informes o XML de cada Informe Mensal, pelo id do documento; o que faltar é lido do JSON, com a nota
     */
    public static Leitura ler(
            byte[] json, Map<String, List<String>> codigos, Map<Long, byte[]> informes, List<Classificacao> regras) {
        JsonNode raiz;
        try {
            raiz = new ObjectMapper().readTree(json);
        } catch (IOException e) {
            throw new UncheckedIOException("documentos.json ilegível", e);
        }
        if (raiz == null || !raiz.path("devedores").isArray())
            throw new IllegalArgumentException("documentos.json sem a lista de devedores");
        var porCodigo = new HashMap<String, String>();
        codigos.forEach((chave, lista) -> lista.forEach(c -> {
            var outro = porCodigo.put(c, chave);
            if (outro != null && !outro.equals(chave))
                throw new IllegalArgumentException("Código " + c + " em dois devedores: " + outro + " e " + chave);
        }));
        var porTrecho = new LinkedHashMap<String, List<Classificacao>>();
        for (var r : regras)
            porTrecho
                    .computeIfAbsent(r.chave() + "|" + r.documentoId() + "|" + r.ordem(), k -> new ArrayList<>())
                    .add(r);
        var usadas = new HashSet<String>();
        var semClassificacao = new ArrayList<String>();

        var buscas = new LinkedHashMap<String, Busca>();
        var emissoes = new ArrayList<Emissao>();
        var eventos = new ArrayList<Evento>();
        var citados = new ArrayList<Evento.Citado>();
        var fora = new ArrayList<String>();
        for (var d : raiz.get("devedores")) {
            var nome = d.path("nome").asText();
            var chaves = new HashSet<String>();
            var codigosDaEntrada = new ArrayList<String>();
            for (var c : Inventario.lista(d, "codigos")) {
                codigosDaEntrada.add(c.asText());
                if (porCodigo.containsKey(c.asText())) chaves.add(porCodigo.get(c.asText()));
            }
            if (chaves.isEmpty()) {
                fora.add(nome + " (" + String.join(", ", codigosDaEntrada) + ")");
                continue;
            }
            if (chaves.size() > 1) throw new IllegalArgumentException("Códigos de " + nome + " ligam a " + chaves);
            var chave = chaves.iterator().next();
            if (buscas.containsKey(chave)) throw new IllegalArgumentException("Duas entradas para o devedor " + chave);
            boolean achado = !d.path("informes").isEmpty()
                    || !d.path("emissoes_fundosnet").isEmpty();
            buscas.put(
                    chave,
                    new Busca(
                            achado ? SituacaoFundosNet.LOCALIZADO : SituacaoFundosNet.NAO_LOCALIZADO,
                            Fonte.texto(d, "situacao")));
            for (var e : Inventario.lista(d, "emissoes_fundosnet"))
                emissoes.add(new Emissao(
                        chave, e.path("idFundo").asLong(), e.path("descricao").asText()));

            var datas = new HashMap<Long, LocalDate>();
            for (var doc : Inventario.lista(d, "documentos"))
                datas.put(doc.path("id").asLong(), entrega(doc));
            for (var i : Inventario.lista(d, "informes")) eventos.add(informe(chave, i, informes));

            var vistos = new HashMap<Long, Integer>();
            for (var t : Inventario.lista(d, "destaques")) {
                long id = t.path("id").asLong();
                int ordem = vistos.merge(id, 1, Integer::sum);
                var trecho = new Trecho(
                        id,
                        t.path("rotulo").asText(),
                        Fonte.texto(t, "link"),
                        t.path("trecho").asText(),
                        datas.get(id));
                var chaveTrecho = chave + "|" + id + "|" + ordem;
                var lidas = porTrecho.get(chaveTrecho);
                if (lidas == null) {
                    semClassificacao.add(chaveTrecho);
                    continue;
                }
                usadas.add(chaveTrecho);
                aplicar(trecho, lidas, eventos, citados);
            }
        }

        // linhas da classificação que apontam trechos dos documentos do próprio fundo (cartas, DF)
        var doFundo = new HashMap<Long, JsonNode>();
        for (var f : Inventario.lista(raiz, "documentos_do_fundo"))
            doFundo.put(f.path("id").asLong(), f);
        for (var e : porTrecho.entrySet()) {
            if (usadas.contains(e.getKey())) continue;
            var r = e.getValue().getFirst();
            var f = doFundo.get(r.documentoId());
            var destaques = f == null ? null : f.get("destaques");
            if (destaques == null || destaques.size() < r.ordem())
                throw new IllegalArgumentException("Classificação sem trecho correspondente: " + e.getKey());
            if (!buscas.containsKey(r.chave()) && !codigos.containsKey(r.chave()))
                throw new IllegalArgumentException("Classificação para devedor fora do inventário: " + r.chave());
            var trecho = new Trecho(
                    r.documentoId(),
                    f.path("tipo").asText(),
                    Fonte.texto(f, "link"),
                    destaques.get(r.ordem() - 1).asText(),
                    null);
            aplicar(trecho, e.getValue(), eventos, citados);
        }
        if (!semClassificacao.isEmpty())
            throw new IllegalArgumentException(
                    "Trechos sem classificação (chave|documento|ordem): " + semClassificacao);
        return new Leitura(buscas, emissoes, eventos, citados, fora);
    }

    private static void aplicar(
            Trecho t, List<Classificacao> lidas, List<Evento> eventos, List<Evento.Citado> citados) {
        for (var r : lidas) {
            var texto = t.texto();
            if (r.recorte() != null) {
                if (!t.texto().contains(r.recorte()))
                    throw new IllegalArgumentException(
                            "Recorte não está no trecho de " + r.chave() + " " + t.id() + ": " + r.recorte());
                texto = r.recorte();
            }
            if (r.semEvento()) {
                citados.add(
                        new Evento.Citado(r.chave(), t.id(), t.rotulo(), t.data(), t.link(), texto, r.observacao()));
                continue;
            }
            var base = r.dataBase() != null ? r.dataBase() : r.dataFato() != null ? r.dataFato() : t.data();
            if (base == null)
                throw new IllegalArgumentException(
                        "Documento " + t.id() + " sem data de entrega: a classificação precisa da data-base");
            eventos.add(new Evento(
                    r.chave(),
                    null,
                    r.tipo(),
                    r.dataFato(),
                    t.data(),
                    base,
                    t.id(),
                    t.rotulo(),
                    t.link(),
                    texto,
                    r.observacao(),
                    null));
        }
    }

    static Evento informe(String chave, JsonNode i, Map<Long, byte[]> xmls) {
        long id = i.path("id").asLong();
        var codigo = i.path("codigo").asText();
        var situacaoJson = Fonte.texto(i, "Situacao");
        var xml = xmls.get(id);
        LocalDate competencia;
        String situacao;
        String trecho;
        String nota;
        LocalDate vencimento;
        List<String> series;
        BigDecimal vencidos;
        BigDecimal atraso;
        if (xml != null) {
            var informe = InformeMensal.ler(xml);
            var serie = informe.serie(codigo);
            situacao = serie.situacao();
            if (situacaoJson != null && !situacaoJson.equals(situacao))
                throw new IllegalArgumentException("Situação do Informe " + id + " diverge entre o XML (" + situacao
                        + ") e o levantamento (" + situacaoJson + ")");
            competencia = informe.competencia();
            trecho = informe.trecho(codigo);
            nota = informe.notaSeries();
            vencimento = serie.vencimento();
            series = informe.series().stream().map(InformeMensal.Serie::codigo).toList();
            vencidos = informe.direitosCreditoriosVencidosNaoPagos();
            atraso = informe.valorParcelasEmAtraso();
        } else {
            situacao = situacaoJson;
            competencia = LocalDate.parse(i.path("competencia").asText());
            trecho = "<CodigoNegociacaoMercadoSec>" + codigo + "</CodigoNegociacaoMercadoSec> … <Situacao>" + situacao
                    + "</Situacao>";
            nota = "XML do Informe não lido nesta importação; séries da emissão não conferidas.";
            var v = Fonte.texto(i, "DataVencimento");
            vencimento = v == null ? null : LocalDate.parse(v);
            series = List.of(codigo);
            vencidos = decimal(i, "DirCredVencidosNaoPagos");
            atraso = decimal(i, "VlrTotalParcelasAtraso");
        }
        return new Evento(
                chave,
                codigo,
                TipoEvento.daSituacao(situacao),
                null,
                entrega(i),
                competencia,
                id,
                "Informe Mensal",
                Fonte.texto(i, "link"),
                trecho,
                null,
                new Evento.DetalheInforme(situacao, competencia, vencimento, series, vencidos, atraso, nota));
    }

    private static BigDecimal decimal(JsonNode no, String campo) {
        var v = Fonte.texto(no, campo);
        return v == null ? null : new BigDecimal(v);
    }

    static LocalDate entrega(JsonNode doc) {
        var v = Fonte.texto(doc, "dataEntrega");
        return v == null ? null : LocalDate.parse(v.substring(0, 10), ENTREGA);
    }

    /** Códigos de cada devedor do inventário, para a ligação por código. */
    public static Map<String, List<String>> codigos(List<Devedor> devedores) {
        var mapa = new LinkedHashMap<String, List<String>>();
        for (var d : devedores) mapa.put(d.chave(), d.codigos());
        return mapa;
    }

    /** Chaves do inventário que não têm entrada no levantamento: o motivo depende do tipo. */
    public static Busca semEntrada(Devedor d) {
        return switch (d.tipo()) {
            case "pessoa física" ->
                new Busca(
                        SituacaoFundosNet.FORA_DO_ESCOPO,
                        "Pessoa física: o dossiê só usa os documentos do próprio fundo (carta, CDA, DF).");
            case "fundo" ->
                new Busca(
                        SituacaoFundosNet.FORA_DO_ESCOPO,
                        "Fundo investido: os devedores finais do veículo não estão nos documentos lidos.");
            default ->
                new Busca(
                        SituacaoFundosNet.NAO_PESQUISADO,
                        d.codigos().isEmpty()
                                ? "Sem código de título nos documentos do fundo; a busca no Fundos.NET é pelo código."
                                : "Código sem entrada no levantamento de documentos.");
        };
    }
}
