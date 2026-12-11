package br.dev.deolho.fundo.companhia.demonstracoes;

import br.dev.deolho.fundo.companhia.Cnpj;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A lista da camada funda Itaúsa ({@code itausa/camada-funda.json}): a holding e cada sociedade em que ela declara
 * participação no FRE, com o percentual declarado. Quem tem registro ativo na CVM tem as demonstrações completas
 * importadas; quem não tem fica como lacuna declarada, com o motivo, e nunca com número estimado.
 *
 * <p>O arquivo é versionado no repositório, e não lido do FRE a cada importação, porque a escolha da camada é uma
 * decisão editorial registrada (ROTEIRO-itausa.md, seção 0); um teste o confere contra o recorte do FRE.
 */
public record CamadaFunda(Fre fre, List<Entidade> entidades) {
    public enum Papel {
        HOLDING,
        INVESTIDA
    }

    /** O documento do FRE de onde saíram as participações. */
    public record Fre(long documento, int versao, LocalDate dataReferencia, LocalDate entregaEm, String url) {}

    /**
     * Uma sociedade da camada. {@code cnpj} é nulo só para sociedade sem CNPJ (no exterior). {@code participacaoFre}
     * é o percentual do FRE (nulo na holding). {@code lacuna} é o motivo de não haver demonstrações; nulo quando há.
     */
    public record Entidade(
            String cnpj,
            String nome,
            Papel papel,
            BigDecimal participacaoFre,
            String codigoCvm,
            String registroCvm,
            String lacuna) {
        public boolean temDemonstracoes() {
            return lacuna == null;
        }
    }

    public CamadaFunda {
        entidades = List.copyOf(entidades);
        var holdings =
                entidades.stream().filter(e -> e.papel() == Papel.HOLDING).count();
        if (holdings != 1) throw new IllegalArgumentException("a camada funda precisa de exatamente uma holding");
        var vistos = new LinkedHashSet<String>();
        for (var e : entidades) {
            if (e.cnpj() != null && !vistos.add(e.cnpj()))
                throw new IllegalArgumentException("CNPJ repetido na camada funda: " + e.cnpj());
            if (e.temDemonstracoes() && (e.cnpj() == null || e.codigoCvm() == null || e.registroCvm() == null))
                throw new IllegalArgumentException(
                        "sociedade com demonstrações precisa de CNPJ e registro: " + e.nome());
            if ((e.papel() == Papel.HOLDING) != (e.participacaoFre() == null))
                throw new IllegalArgumentException("só a holding fica sem percentual do FRE: " + e.nome());
            if (e.participacaoFre() != null
                    && (e.participacaoFre().signum() <= 0
                            || e.participacaoFre().compareTo(BigDecimal.valueOf(100)) > 0))
                throw new IllegalArgumentException("percentual fora de (0, 100]: " + e.nome());
            if (e.papel() == Papel.HOLDING && !e.temDemonstracoes())
                throw new IllegalArgumentException("a holding não pode ser lacuna");
        }
    }

    public Entidade holding() {
        return entidades.stream()
                .filter(e -> e.papel() == Papel.HOLDING)
                .findFirst()
                .orElseThrow();
    }

    /** Os CNPJs com demonstrações a importar. */
    public Set<String> cnpjsComDemonstracoes() {
        var cnpjs = new LinkedHashSet<String>();
        for (var e : entidades) if (e.temDemonstracoes()) cnpjs.add(e.cnpj());
        return Set.copyOf(cnpjs);
    }

    /** A sociedade pelo CNPJ (com ou sem pontuação). CNPJ inválido: exceção. */
    public Optional<Entidade> entidade(String informado) {
        var cnpj = Cnpj.normalizar(informado);
        if (cnpj == null) throw new IllegalArgumentException("CNPJ inválido");
        return entidades.stream().filter(e -> cnpj.equals(e.cnpj())).findFirst();
    }

    public static CamadaFunda ler(String json) {
        try {
            var raiz = new ObjectMapper().readTree(json);
            var f = obrigatorio(raiz, "fre");
            var fre = new Fre(
                    obrigatorio(f, "documento").asLong(),
                    obrigatorio(f, "versao").asInt(),
                    LocalDate.parse(texto(f, "dataReferencia")),
                    LocalDate.parse(texto(f, "entregaEm")),
                    texto(f, "url"));
            var entidades = new ArrayList<Entidade>();
            for (var e : obrigatorio(raiz, "entidades")) {
                var cnpjInformado = texto(e, "cnpj");
                var cnpj = cnpjInformado == null ? null : Cnpj.normalizar(cnpjInformado);
                if (cnpjInformado != null && !cnpjInformado.equals(cnpj))
                    throw new IllegalArgumentException("CNPJ inválido ou com pontuação: " + cnpjInformado);
                var participacao = texto(e, "participacaoFre");
                entidades.add(new Entidade(
                        cnpj,
                        texto(e, "nome"),
                        Papel.valueOf(texto(e, "papel")),
                        participacao == null ? null : new BigDecimal(participacao),
                        texto(e, "codigoCvm"),
                        texto(e, "registroCvm"),
                        texto(e, "lacuna")));
            }
            return new CamadaFunda(fre, entidades);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("camada funda ilegível: " + e.getOriginalMessage(), e);
        }
    }

    private static JsonNode obrigatorio(JsonNode no, String campo) {
        var v = no.get(campo);
        if (v == null || v.isNull()) throw new IllegalArgumentException("campo obrigatório ausente: " + campo);
        return v;
    }

    private static String texto(JsonNode no, String campo) {
        var v = no.get(campo);
        return v == null || v.isNull() ? null : v.asText();
    }
}
