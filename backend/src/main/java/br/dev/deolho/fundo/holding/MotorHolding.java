package br.dev.deolho.fundo.holding;

import br.dev.deolho.fundo.holding.Conciliacao.Causa;
import br.dev.deolho.fundo.holding.Conciliacao.Estado;
import br.dev.deolho.fundo.holding.Conciliacao.Etapa;
import br.dev.deolho.fundo.holding.Insumo.Tipo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * As três conciliações da holding (docs/itausa-motor.md), calculadas a partir dos insumos gravados. Regras:
 *
 * <ul>
 *   <li>A diferença é sempre {@code segunda fonte − primeira fonte}, mostrada como número calculado.
 *   <li>A tolerância vem da precisão impressa, e não de um ajuste: meia unidade da última casa da fonte menos
 *       precisa (participação), meio milhão mais meia unidade da segunda casa do percentual vezes o lucro
 *       (equivalência), meio milhão (proventos, que o RI imprime em R$ milhões).
 *   <li>Fora da tolerância, o estado é "divergente com causa declarada" só se um insumo de causa (trecho conferido
 *       no PDF) existir para aquele tipo e aquela investida; senão, "divergente sem causa". O motor não deduz causa.
 *   <li>Lado ausente não vira zero: a comparação sai como "sem fonte para comparar", com o motivo.
 * </ul>
 */
public final class MotorHolding {
    static final BigDecimal MEIO = new BigDecimal("0.5");
    static final BigDecimal MEIA_UNIDADE_DO_PERCENTUAL = new BigDecimal("0.00005");
    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private MotorHolding() {}

    public static List<Conciliacao> conciliar(List<Insumo> insumos) {
        var todas = new ArrayList<Conciliacao>();
        todas.addAll(participacoes(insumos));
        todas.addAll(equivalencias(insumos));
        todas.addAll(proventos(insumos));
        return List.copyOf(todas);
    }

    static List<Insumo> de(List<Insumo> insumos, Tipo tipo, String investida) {
        return insumos.stream()
                .filter(i -> i.tipo() == tipo)
                .filter(i -> investida == null ? i.investida() == null : investida.equals(i.investida()))
                .sorted(Comparator.comparing(Insumo::data, Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();
    }

    static Optional<Insumo> um(List<Insumo> insumos, Tipo tipo, String investida) {
        var achados = de(insumos, tipo, investida);
        if (achados.size() > 1) throw new IllegalArgumentException("Mais de um insumo " + tipo + " para " + investida);
        return achados.stream().findFirst();
    }

    static List<Causa> causas(List<Insumo> insumos, Tipo tipo, String investida) {
        return de(insumos, tipo, investida).stream()
                .map(i -> new Causa(i.texto(), i.valor().origem()))
                .toList();
    }

    /** Meia unidade da última casa impressa: 13,98 → 0,005; 14,0 → 0,05. */
    static BigDecimal meiaUnidade(BigDecimal impresso) {
        return MEIO.movePointLeft(Math.max(0, impresso.scale()));
    }

    static String data(LocalDate d) {
        return d == null ? "sem data" : d.format(BR);
    }

    // ---------------------------------------------------------------- participação

    static List<Conciliacao> participacoes(List<Insumo> insumos) {
        var lista = new ArrayList<Conciliacao>();
        for (var inv : Investida.DA_ITAUSA) {
            var fre = um(insumos, Tipo.PARTICIPACAO_FRE, inv.chave());
            var nota = um(insumos, Tipo.PARTICIPACAO_NOTA, inv.chave());
            var ri = de(insumos, Tipo.PARTICIPACAO_RI, inv.chave());
            var causas = causas(insumos, Tipo.CAUSA_PARTICIPACAO, inv.chave());
            if (fre.isPresent() && nota.isPresent())
                lista.add(participacao(inv, "fre-x-nota", fre.get(), "FRE", nota.get(), "nota explicativa", causas));
            var base = nota.isPresent() ? nota : fre;
            var nomeBase = nota.isPresent() ? "nota explicativa" : "FRE";
            if (base.isPresent())
                for (var r : ri)
                    lista.add(participacao(
                            inv,
                            (nota.isPresent() ? "nota" : "fre") + "-x-ri-" + r.data(),
                            base.get(),
                            nomeBase,
                            r,
                            "relatório do RI",
                            causas));
        }
        return lista;
    }

    static Conciliacao participacao(
            Investida inv, String comparacao, Insumo a, String nomeA, Insumo b, String nomeB, List<Causa> causas) {
        var etapas = new ArrayList<Etapa>();
        etapas.add(new Etapa(1, "Participação no capital total (" + nomeA + ")", a.data(), a.valor()));
        etapas.add(new Etapa(2, "Participação no capital total (" + nomeB + ")", b.data(), b.valor()));
        var va = a.valor().valor();
        var vb = b.valor().valor();
        var dif = vb.subtract(va);
        var tol = meiaUnidade(va).max(meiaUnidade(vb));
        var diferenca = Valor.calculado(dif, Valor.PONTOS_PERCENTUAIS, nomeB + " − " + nomeA);
        var tolerancia = Valor.calculado(tol, Valor.PONTOS_PERCENTUAIS, "meia unidade da última casa impressa");
        etapas.add(new Etapa(3, "Diferença", null, diferenca));
        Estado estado;
        List<Causa> usadas = List.of();
        if (dif.abs().compareTo(tol) <= 0) estado = Estado.CONCILIADO;
        else if (!causas.isEmpty()) {
            estado = Estado.DIVERGENTE_COM_CAUSA_DECLARADA;
            usadas = causas;
        } else estado = Estado.DIVERGENTE_SEM_CAUSA;
        String obs = null;
        if (a.data() != null && b.data() != null && !a.data().equals(b.data()))
            obs = "As duas fontes têm datas diferentes (" + data(a.data()) + " e " + data(b.data())
                    + "): os dois números são mostrados, cada um com a sua data.";
        return new Conciliacao(
                Conciliacao.Tipo.PARTICIPACAO,
                inv.chave(),
                comparacao,
                estado,
                etapas,
                diferenca,
                tolerancia,
                usadas,
                obs);
    }

    // ---------------------------------------------------------------- equivalência

    static List<Conciliacao> equivalencias(List<Insumo> insumos) {
        var lista = new ArrayList<Conciliacao>();
        for (var inv : Investida.DA_ITAUSA) {
            var metodo = causas(insumos, Tipo.METODO_SEM_EQUIVALENCIA, inv.chave());
            var nota = um(insumos, Tipo.EQUIVALENCIA_NOTA, inv.chave());
            if (!metodo.isEmpty()) {
                lista.add(new Conciliacao(
                        Conciliacao.Tipo.EQUIVALENCIA,
                        inv.chave(),
                        "nota-x-cvm",
                        Estado.NAO_SE_APLICA,
                        List.of(),
                        Valor.naoSeAplica(Valor.MILHOES, "a investida não é avaliada por equivalência", null),
                        Valor.naoSeAplica(Valor.MILHOES, "sem comparação", null),
                        metodo,
                        "O resultado desta investida na holding não é equivalência patrimonial; resultado da investida,"
                                + " valor justo e provento são medidas diferentes e não se somam."));
                continue;
            }
            if (nota.isEmpty()) continue;
            lista.add(equivalencia(inv, nota.get(), insumos));
        }
        return lista;
    }

    static Conciliacao equivalencia(Investida inv, Insumo nota, List<Insumo> insumos) {
        var lucro = um(insumos, Tipo.LUCRO_INVESTIDA, inv.chave())
                .map(Insumo::valor)
                .orElse(Valor.naoLocalizado(Valor.MILHOES, "lucro da investida não lido"));
        var pct = um(insumos, Tipo.PARTICIPACAO_NOTA_DIRETA, inv.chave())
                .map(Insumo::valor)
                .orElse(Valor.naoLocalizado(Valor.PERCENTUAL, "a nota não traz o percentual desta investida"));
        var etapas = new ArrayList<Etapa>();
        etapas.add(new Etapa(
                1, "Resultado de participação societária na nota explicativa (acumulado)", nota.data(), nota.valor()));
        etapas.add(new Etapa(
                2, "Lucro da investida atribuído aos controladores (CSV da CVM, acumulado)", nota.data(), lucro));
        etapas.add(new Etapa(3, "Participação direta na nota explicativa", nota.data(), pct));
        var obs = "O cálculo aplica a participação de " + data(nota.data()) + " ao período todo; se a participação"
                + " mudou no período, o produto não é o que a holding reconheceu mês a mês.";
        if (!lucro.temNumero() || !pct.temNumero()) {
            return new Conciliacao(
                    Conciliacao.Tipo.EQUIVALENCIA,
                    inv.chave(),
                    "nota-x-cvm",
                    Estado.SEM_FONTE_PARA_COMPARAR,
                    etapas,
                    Valor.naoLocalizado(Valor.MILHOES, !lucro.temNumero() ? lucro.motivo() : pct.motivo()),
                    Valor.naoLocalizado(Valor.MILHOES, "sem comparação"),
                    List.of(),
                    null);
        }
        var esperado = lucro.valor().multiply(pct.valor()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_EVEN);
        var calc = Valor.calculado(esperado, Valor.MILHOES, "lucro da investida × participação ÷ 100");
        etapas.add(new Etapa(4, "Lucro × participação", nota.data(), calc));
        var dif = nota.valor().valor().subtract(esperado);
        var tol = MEIO.add(lucro.valor().abs().multiply(MEIA_UNIDADE_DO_PERCENTUAL))
                .setScale(2, RoundingMode.HALF_EVEN);
        var diferenca = Valor.calculado(dif, Valor.MILHOES, "nota − lucro × participação");
        var tolerancia = Valor.calculado(
                tol, Valor.MILHOES, "R$ 0,5 mi (arredondamento da nota) + |lucro| × 0,005 p.p. (segunda casa do %)");
        etapas.add(new Etapa(5, "Diferença", nota.data(), diferenca));
        var causas = causas(insumos, Tipo.CAUSA_EQUIVALENCIA, inv.chave());
        Estado estado;
        List<Causa> usadas = List.of();
        if (dif.abs().compareTo(tol) <= 0) estado = Estado.CONCILIADO;
        else if (!causas.isEmpty()) {
            estado = Estado.DIVERGENTE_COM_CAUSA_DECLARADA;
            usadas = causas;
        } else estado = Estado.DIVERGENTE_SEM_CAUSA;
        return new Conciliacao(
                Conciliacao.Tipo.EQUIVALENCIA,
                inv.chave(),
                "nota-x-cvm",
                estado,
                etapas,
                diferenca,
                tolerancia,
                usadas,
                obs);
    }

    // ---------------------------------------------------------------- proventos

    static List<Conciliacao> proventos(List<Insumo> insumos) {
        var lista = new ArrayList<Conciliacao>();
        provento(
                        insumos,
                        Conciliacao.Tipo.PROVENTOS_RECEBIDOS,
                        Tipo.PROVENTO_RECEBIDO_CVM,
                        Tipo.PROVENTO_RECEBIDO_RI,
                        "Juros sobre capital próprio e dividendos recebidos (DFC individual, 6.02.07)",
                        "Proventos recebidos das investidas no fluxo de caixa do relatório do RI")
                .ifPresent(lista::add);
        provento(
                        insumos,
                        Conciliacao.Tipo.PROVENTOS_PAGOS,
                        Tipo.PROVENTO_PAGO_CVM,
                        Tipo.PROVENTO_PAGO_RI,
                        "Juros sobre capital próprio e dividendos pagos (DFC individual, 6.03.03)",
                        "Proventos pagos aos acionistas no fluxo de caixa do relatório do RI")
                .ifPresent(lista::add);
        return lista;
    }

    static Optional<Conciliacao> provento(
            List<Insumo> insumos, Conciliacao.Tipo tipo, Tipo cvm, Tipo ri, String descricaoCvm, String descricaoRi) {
        var a = um(insumos, cvm, null);
        var b = um(insumos, ri, null);
        if (a.isEmpty() && b.isEmpty()) return Optional.empty();
        var etapas = new ArrayList<Etapa>();
        var va = a.map(Insumo::valor).orElse(Valor.naoLocalizado(Valor.MILHOES, "conta não localizada no CSV"));
        var vb = b.map(Insumo::valor).orElse(Valor.naoLocalizado(Valor.MILHOES, "número não localizado no RI"));
        var data = a.or(() -> b).get().data();
        etapas.add(new Etapa(1, descricaoCvm, data, va));
        etapas.add(new Etapa(2, descricaoRi, data, vb));
        var obs = "Os dois lados são caixa do período. Caixa e competência (proventos declarados) são medidas"
                + " diferentes e nunca se somam.";
        if (!va.temNumero() || !vb.temNumero())
            return Optional.of(new Conciliacao(
                    tipo,
                    null,
                    "cvm-x-ri",
                    Estado.SEM_FONTE_PARA_COMPARAR,
                    etapas,
                    Valor.naoLocalizado(Valor.MILHOES, "um dos lados não foi localizado"),
                    Valor.naoLocalizado(Valor.MILHOES, "sem comparação"),
                    List.of(),
                    obs));
        var dif = vb.valor().subtract(va.valor());
        var diferenca = Valor.calculado(dif, Valor.MILHOES, "RI − CVM");
        var tolerancia = Valor.calculado(MEIO, Valor.MILHOES, "R$ 0,5 mi: o RI imprime em R$ milhões");
        etapas.add(new Etapa(3, "Diferença", data, diferenca));
        var causas = causas(insumos, Tipo.CAUSA_PROVENTOS, null);
        Estado estado;
        List<Causa> usadas = List.of();
        if (dif.abs().compareTo(MEIO) <= 0) estado = Estado.CONCILIADO;
        else if (!causas.isEmpty()) {
            estado = Estado.DIVERGENTE_COM_CAUSA_DECLARADA;
            usadas = causas;
        } else estado = Estado.DIVERGENTE_SEM_CAUSA;
        return Optional.of(new Conciliacao(tipo, null, "cvm-x-ri", estado, etapas, diferenca, tolerancia, usadas, obs));
    }
}
