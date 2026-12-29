package br.dev.deolho.fundo;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

final class ComparacaoCarteiraMxrf11 {
    private ComparacaoCarteiraMxrf11() {}

    enum Estado {
        ENTRADA_DE_SALDO,
        SAIDA_DE_SALDO,
        AUMENTO,
        REDUCAO,
        SEM_VARIACAO,
        ENTRADA_NO_CONJUNTO_IDENTIFICADO,
        SAIDA_NO_CONJUNTO_IDENTIFICADO,
        LACUNA_DE_IDENTIFICACAO,
        CHAVE_DIVERGENTE
    }

    record Chave(String cnpjEmissora, int emissao, int serie) {
        static Chave ler(JsonNode no) {
            var chave = no.required("chave");
            return new Chave(
                    chave.required(0).asText(),
                    chave.required(1).intValue(),
                    chave.required(2).intValue());
        }
    }

    record LocalRelatorio(int pagina, int linha) {
        static LocalRelatorio ler(JsonNode no) {
            return new LocalRelatorio(
                    no.required("pagina").intValue(), no.required("linha").intValue());
        }
    }

    record RegistroCri(int registroGeral, int registroClasse, int versao, String certificado) {}

    record Observacao(
            BigDecimal saldoReais,
            Chave chave,
            int registroInforme,
            LocalRelatorio relatorio,
            List<RegistroCri> registrosCri) {}

    record Candidato(Chave chave, int registroInforme, BigDecimal saldoReais, String estadoConciliacao) {}

    record Indicios(List<Candidato> registrosInforme, List<LocalRelatorio> mencoesRelatorio) {
        boolean presente() {
            return !registrosInforme.isEmpty() || !mencoesRelatorio.isEmpty();
        }
    }

    record Linha(
            String codigo,
            Estado estado,
            Observacao de,
            Observacao ate,
            BigDecimal variacaoSaldoReais,
            Indicios indiciosDe,
            Indicios indiciosAte) {}

    record Comparacao(
            String unidadeSaldo,
            BigDecimal variacaoTotalCriCraReais,
            BigDecimal variacaoComparavelReais,
            BigDecimal saldoComparavelDeReais,
            BigDecimal saldoComparavelAteReais,
            int codigosComparaveis,
            Map<Estado, Integer> contagem,
            List<Linha> linhas) {}

    static Comparacao comparar(JsonNode base, JsonNode destino, BigDecimal totalDe, BigDecimal totalAte) {
        var de = observacoes(base);
        var ate = observacoes(destino);
        var codigos = new TreeSet<>(de.keySet());
        codigos.addAll(ate.keySet());
        var linhas = new ArrayList<Linha>();
        var contagem = new EnumMap<Estado, Integer>(Estado.class);
        for (Estado estado : Estado.values()) contagem.put(estado, 0);
        var saldoComparavelDe = BigDecimal.ZERO;
        var saldoComparavelAte = BigDecimal.ZERO;
        int comparaveis = 0;

        for (var codigo : codigos) {
            var anterior = de.get(codigo);
            var posterior = ate.get(codigo);
            var linha = linha(codigo, anterior, posterior, base, destino);
            linhas.add(linha);
            contagem.merge(linha.estado(), 1, Integer::sum);
            if (linha.variacaoSaldoReais() != null) {
                comparaveis++;
                saldoComparavelDe = saldoComparavelDe.add(anterior.saldoReais());
                saldoComparavelAte = saldoComparavelAte.add(posterior.saldoReais());
            }
        }

        return new Comparacao(
                "BRL",
                totalAte.subtract(totalDe),
                comparaveis == 0 ? null : saldoComparavelAte.subtract(saldoComparavelDe),
                comparaveis == 0 ? null : saldoComparavelDe,
                comparaveis == 0 ? null : saldoComparavelAte,
                comparaveis,
                contagem,
                List.copyOf(linhas));
    }

    private static Linha linha(String codigo, Observacao de, Observacao ate, JsonNode base, JsonNode destino) {
        if (de != null && ate != null) {
            if (!de.chave().equals(ate.chave()))
                return new Linha(codigo, Estado.CHAVE_DIVERGENTE, de, ate, null, null, null);
            var variacao = ate.saldoReais().subtract(de.saldoReais());
            return new Linha(
                    codigo, classificar(de.saldoReais(), ate.saldoReais(), variacao), de, ate, variacao, null, null);
        }

        if (de == null) {
            var indicios = indicios(base, codigo, ate.chave());
            var estado = indicios.presente() ? Estado.LACUNA_DE_IDENTIFICACAO : Estado.ENTRADA_NO_CONJUNTO_IDENTIFICADO;
            return new Linha(codigo, estado, null, ate, null, indicios, null);
        }

        var indicios = indicios(destino, codigo, de.chave());
        var estado = indicios.presente() ? Estado.LACUNA_DE_IDENTIFICACAO : Estado.SAIDA_NO_CONJUNTO_IDENTIFICADO;
        return new Linha(codigo, estado, de, null, null, null, indicios);
    }

    private static Estado classificar(BigDecimal de, BigDecimal ate, BigDecimal variacao) {
        if (variacao.signum() == 0) return Estado.SEM_VARIACAO;
        if (de.signum() == 0 && ate.signum() > 0) return Estado.ENTRADA_DE_SALDO;
        if (ate.signum() == 0 && de.signum() > 0) return Estado.SAIDA_DE_SALDO;
        return variacao.signum() < 0 ? Estado.REDUCAO : Estado.AUMENTO;
    }

    private static Map<String, Observacao> observacoes(JsonNode dados) {
        var porCodigo = new LinkedHashMap<String, Observacao>();
        for (var p : dados.required("posicoes")) {
            var codigo = p.required("codigo_associado");
            if (codigo.isNull()) continue;
            var registros = new ArrayList<RegistroCri>();
            for (var prova : p.required("provas_registro"))
                registros.add(new RegistroCri(
                        prova.required("registro_geral").intValue(),
                        prova.required("registro_classe").intValue(),
                        prova.required("versao").intValue(),
                        prova.required("certificado").asText()));
            var relatorio = LocalRelatorio.ler(p.required("linhas_relatorio").required(0));
            var observacao = new Observacao(
                    saldo(p), Chave.ler(p), p.required("registro_fii").intValue(), relatorio, List.copyOf(registros));
            if (porCodigo.putIfAbsent(codigo.asText(), observacao) != null)
                throw new IllegalStateException("Código associado mais de uma vez no snapshot");
        }
        return porCodigo;
    }

    private static Indicios indicios(JsonNode dados, String codigo, Chave chave) {
        var candidatos = new ArrayList<Candidato>();
        for (var p : dados.required("posicoes")) {
            var chaveCandidata = Chave.ler(p);
            if (chave.equals(chaveCandidata) || contemCodigo(p.required("codigos_registro"), codigo))
                candidatos.add(new Candidato(
                        chaveCandidata,
                        p.required("registro_fii").intValue(),
                        saldo(p),
                        p.required("estado").asText()));
        }
        var mencoes = new ArrayList<LocalRelatorio>();
        for (var l : dados.required("linhas_relatorio_sem_ligacao")) {
            if (codigo.equals(l.required("codigo").asText())) mencoes.add(LocalRelatorio.ler(l));
        }
        return new Indicios(List.copyOf(candidatos), List.copyOf(mencoes));
    }

    private static boolean contemCodigo(JsonNode codigos, String codigo) {
        for (var candidato : codigos) {
            if (codigo.equals(candidato.asText())) return true;
        }
        return false;
    }

    private static BigDecimal saldo(JsonNode posicao) {
        return new BigDecimal(posicao.required("valor_fii_reais").asText());
    }
}
