package br.dev.deolho.fundo.companhia.societario;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Function;

/**
 * Junta as pessoas físicas da posição acionária de um documento: uma linha por acionista de cima (ou uma para os
 * acionistas diretos), com a quantidade de pessoas, a soma das ações e dos percentuais por classe e quantas são
 * controladoras ou participam de acordo de acionistas.
 *
 * <p>Regras:
 *
 * <ul>
 *   <li>A soma de um número só existe se todas as pessoas o informaram; uma ausente deixa a soma nula (ausente nunca
 *       vira zero, e uma soma parcial pareceria completa).
 *   <li>Uma linha cujo acionista de cima é pessoa física (ou está abaixo de uma) é descartada e contada: é a
 *       composição de uma pessoa, e mostrá-la identificaria a pessoa pelo que ela tem.
 *   <li>Linhas que não são de pessoa física passam como vieram.
 * </ul>
 */
final class AgregacaoPessoasFisicas {
    private AgregacaoPessoasFisicas() {}

    record Resultado(List<PosicaoAcionaria> posicoes, int descartadas) {}

    static Resultado agregar(List<LeitorFre.Bruta> linhas) {
        var porId = new HashMap<Long, LeitorFre.Bruta>();
        for (var l : linhas) porId.put(l.idAcionista(), l);
        var mantidas = new ArrayList<PosicaoAcionaria>();
        var grupos = new LinkedHashMap<Long, List<LeitorFre.Bruta>>();
        var semPai = new ArrayList<LeitorFre.Bruta>();
        int descartadas = 0;
        for (var l : linhas.stream()
                .sorted(Comparator.comparingInt(LeitorFre.Bruta::linha))
                .toList()) {
            if (abaixoDePessoaFisica(l, porId)) {
                descartadas++;
                continue;
            }
            if (l.tipo() == TipoAcionista.PESSOAS_FISICAS) {
                if (l.idPai() == null) semPai.add(l);
                else grupos.computeIfAbsent(l.idPai(), k -> new ArrayList<>()).add(l);
                continue;
            }
            mantidas.add(new PosicaoAcionaria(
                    l.idDocumento(),
                    "A" + l.idAcionista(),
                    l.idAcionista(),
                    l.idPai(),
                    l.tipo(),
                    l.nome(),
                    l.cnpj(),
                    0,
                    l.quantidadeOrdinarias(),
                    l.percentualOrdinarias(),
                    l.quantidadePreferenciais(),
                    l.percentualPreferenciais(),
                    l.quantidadeTotal(),
                    l.percentualTotal(),
                    l.controlador() ? 1 : 0,
                    l.participanteAcordo() ? 1 : 0,
                    l.dataComposicaoCapital(),
                    l.dataUltimaAlteracao(),
                    l.arquivo(),
                    List.of(l.linha())));
        }
        if (!semPai.isEmpty()) mantidas.add(somar(null, semPai));
        for (var g : grupos.entrySet()) mantidas.add(somar(g.getKey(), g.getValue()));
        return new Resultado(List.copyOf(mantidas), descartadas);
    }

    /** Sobe pelos acionistas de cima; um ciclo nos identificadores conta como descarte, não como laço infinito. */
    static boolean abaixoDePessoaFisica(LeitorFre.Bruta linha, java.util.Map<Long, LeitorFre.Bruta> porId) {
        var pai = linha.idPai();
        int passos = 0;
        while (pai != null) {
            if (++passos > porId.size()) return true;
            var p = porId.get(pai);
            if (p == null) return false;
            if (p.tipo() == TipoAcionista.PESSOAS_FISICAS) return true;
            pai = p.idPai();
        }
        return false;
    }

    private static PosicaoAcionaria somar(Long idPai, List<LeitorFre.Bruta> pessoas) {
        var primeira = pessoas.getFirst();
        return new PosicaoAcionaria(
                primeira.idDocumento(),
                "PF:" + (idPai == null ? "diretos" : idPai),
                null,
                idPai,
                TipoAcionista.PESSOAS_FISICAS,
                null,
                null,
                pessoas.size(),
                soma(pessoas, LeitorFre.Bruta::quantidadeOrdinarias),
                soma(pessoas, LeitorFre.Bruta::percentualOrdinarias),
                soma(pessoas, LeitorFre.Bruta::quantidadePreferenciais),
                soma(pessoas, LeitorFre.Bruta::percentualPreferenciais),
                soma(pessoas, LeitorFre.Bruta::quantidadeTotal),
                soma(pessoas, LeitorFre.Bruta::percentualTotal),
                (int) pessoas.stream().filter(LeitorFre.Bruta::controlador).count(),
                (int) pessoas.stream()
                        .filter(LeitorFre.Bruta::participanteAcordo)
                        .count(),
                null,
                null,
                primeira.arquivo(),
                pessoas.stream().map(LeitorFre.Bruta::linha).sorted().toList());
    }

    static BigDecimal soma(List<LeitorFre.Bruta> pessoas, Function<LeitorFre.Bruta, BigDecimal> campo) {
        var total = BigDecimal.ZERO;
        for (var p : pessoas) {
            var v = campo.apply(p);
            if (v == null) return null;
            total = total.add(v);
        }
        return total;
    }
}
