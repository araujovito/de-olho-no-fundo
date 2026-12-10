package br.dev.deolho.fundo.companhia.governanca;

import static br.dev.deolho.fundo.companhia.governanca.RecorteGovernanca.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

class VlmoTest {
    private static final String CON = Formulario.VLMO.arquivo(LeitorVlmo.CONSOLIDADO, 2026);

    private static List<MovimentoVlmo> itausa() {
        return LeitorVlmo.movimentos(CON, texto(CON), Set.of(ITAUSA));
    }

    private static GrupoVlmo grupo(List<GrupoVlmo> grupos, int mes, String empresa, String cargo, String classe) {
        return grupos.stream()
                .filter(g -> g.chave().dataReferencia().equals(LocalDate.of(2026, mes, 1))
                        && g.posicao().empresa().equals(empresa)
                        && g.posicao().tipoCargo().equals(cargo)
                        && "Ações".equals(g.posicao().tipoAtivo())
                        && g.posicao().caracteristica().equals(classe))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void leituraSemDescricaoIntermediarioNemPreco() {
        var movimentos = itausa();
        assertThat(movimentos).hasSize(246);
        var texto = movimentos.toString();
        assertThat(texto).doesNotContain("Itaú Corretora").doesNotContain("Transferência por incorporação");
        assertThat(texto).doesNotContain("13.9800008467");
        var primeiro = movimentos.getFirst();
        assertThat(primeiro.tipoEmpresa()).isEqualTo("Companhia");
        assertThat(primeiro.empresa()).isEqualTo("ITAÚSA S.A.");
        assertThat(primeiro.tipoCargo()).isEqualTo("Controlador ou Vinculado");
        assertThat(primeiro.saldoInicial()).isTrue();
        assertThat(primeiro.operacao()).isEqualTo(MovimentoVlmo.Operacao.CREDITO);
        assertThat(primeiro.caracteristica()).isEqualTo("ON");
        assertThat(primeiro.quantidade()).isEqualByComparingTo("2453270164");
        assertThat(primeiro.volume()).isNull();
    }

    @Test
    void itsa3EItsa4SeparadasNoMesmoCargo() {
        var grupos = AgregadorVlmo.agrupar(itausa());
        var on = grupo(grupos, 1, "ITAÚSA S.A.", "Controlador ou Vinculado", "ON");
        var pn = grupo(grupos, 1, "ITAÚSA S.A.", "Controlador ou Vinculado", "PN");
        assertThat(on.saldoInicial()).isEqualByComparingTo("2453270164");
        assertThat(pn.saldoInicial()).isEqualByComparingTo("1317119832");
        assertThat(on.saldoFinalCalculado()).isEqualByComparingTo(on.saldoInicial());
        assertThat(on.movimentos()).isEmpty();
        assertThat(on.conteudo()).contains("ON").contains("2453270164");
    }

    @Test
    void movimentosSomadosEOSaldoFinalCalculado() {
        var grupos = AgregadorVlmo.agrupar(itausa());
        var on = grupo(grupos, 1, "ITAÚSA S.A.", "Órgão Estatutário ou Vinculado", "ON");
        assertThat(on.saldoInicial()).isEqualByComparingTo("25377865");
        assertThat(on.creditos()).isEqualByComparingTo("15188050");
        assertThat(on.debitos()).isEqualByComparingTo("15188050");
        assertThat(on.saldoFinalCalculado()).isEqualByComparingTo("25377865");
        assertThat(on.movimentos()).hasSize(2);
        var entrada = on.movimentos().getFirst();
        assertThat(entrada.tipoMovimentacao()).isEqualTo("Outras Entradas");
        assertThat(entrada.operacao()).isEqualTo(MovimentoVlmo.Operacao.CREDITO);
        assertThat(entrada.volume()).isEqualByComparingTo("212328951.8597219350");
        assertThat(entrada.linhasSemVolume()).isZero();
        assertThat(entrada.linhas()).hasSize(1);
        var pn = grupo(grupos, 1, "ITAÚSA S.A.", "Órgão Estatutário ou Vinculado", "PN");
        // conferência de ações (7.005.806) e bonificação (140.116), entrando e saindo
        assertThat(pn.creditos()).isEqualByComparingTo("7145922");
        assertThat(pn.debitos()).isEqualByComparingTo("7145922");
        assertThat(pn.saldoFinalCalculado()).isEqualByComparingTo("68835786");
        // a controlada aparece separada da companhia
        var dexco = grupo(grupos, 1, "DEXCO S.A.", "Controlador ou Vinculado", "ON");
        assertThat(dexco.posicao().tipoEmpresa()).isEqualTo("Controlada");
        assertThat(dexco.saldoInicial()).isEqualByComparingTo("30797894");
    }

    @Test
    void continuidadeEntreOsMesesDoRecorte() {
        var grupos = AgregadorVlmo.agrupar(itausa());
        var descontinuidades = AgregadorVlmo.continuidade(grupos);
        // o resultado é dado; o que o teste fixa é que só meses consecutivos e saldos conhecidos entram
        for (var d : descontinuidades) {
            assertThat(d.mesSeguinte()).isEqualTo(d.mes().plusMonths(1));
            assertThat(d.saldoFinalCalculado()).isNotNull();
            if (d.saldoInicialSeguinte() != null) assertThat(d.diferenca()).isNotEqualByComparingTo(BigDecimal.ZERO);
            else assertThat(d.diferenca()).isNull();
        }
    }

    private static MovimentoVlmo m(
            int mes, String tipo, MovimentoVlmo.Operacao op, String quantidade, String volume, int linha) {
        return new MovimentoVlmo(
                new Chave(Formulario.VLMO, ITAUSA, LocalDate.of(2026, mes, 1), 1),
                "Companhia",
                "ITAÚSA S.A.",
                "Diretor ou Vinculado",
                tipo,
                op,
                "Ações",
                "PN",
                new BigDecimal(quantidade),
                volume == null ? null : new BigDecimal(volume),
                "v.csv",
                linha);
    }

    private static final MovimentoVlmo.Operacao C = MovimentoVlmo.Operacao.CREDITO;
    private static final MovimentoVlmo.Operacao D = MovimentoVlmo.Operacao.DEBITO;

    @Test
    void semSaldoInicialOSaldoFinalFicaDesconhecido() {
        var g = AgregadorVlmo.agrupar(List.of(m(3, "Compra à vista", C, "100", "1000", 2)))
                .getFirst();
        assertThat(g.saldoInicial()).isNull();
        assertThat(g.linhasSaldoInicial()).isEmpty();
        assertThat(g.creditos()).isEqualByComparingTo("100");
        assertThat(g.saldoFinalCalculado()).isNull();
        assertThat(AgregadorVlmo.continuidade(List.of(g))).isEmpty();
    }

    @Test
    void volumeAusenteNaoViraZero() {
        var g = AgregadorVlmo.agrupar(List.of(
                        m(3, MovimentoVlmo.SALDO_INICIAL, C, "10", null, 2),
                        m(3, "Venda à vista", D, "4", "40", 3),
                        m(3, "Venda à vista", D, "1", null, 4)))
                .getFirst();
        assertThat(g.saldoFinalCalculado()).isEqualByComparingTo("5");
        var venda = g.movimentos().getFirst();
        assertThat(venda.quantidade()).isEqualByComparingTo("5");
        assertThat(venda.volume()).isNull();
        assertThat(venda.linhasSemVolume()).isEqualTo(1);
        assertThat(venda.linhas()).containsExactly(3, 4);
        assertThat(g.conteudo()).contains("null");
    }

    @Test
    void descontinuidadeEntreMeses() {
        var grupos = AgregadorVlmo.agrupar(List.of(
                m(3, MovimentoVlmo.SALDO_INICIAL, C, "10", null, 2),
                m(3, "Compra à vista", C, "5", "50", 3),
                m(4, MovimentoVlmo.SALDO_INICIAL, C, "14", null, 4),
                // maio sem a linha de saldo inicial: o saldo de abril (14) não reaparece
                m(5, "Compra à vista", C, "2", "20", 8),
                m(6, MovimentoVlmo.SALDO_INICIAL, C, "14", null, 5),
                m(6, "Venda à vista", D, "14", "140", 6),
                m(7, "Compra à vista", C, "1", "10", 7)));
        var d = AgregadorVlmo.continuidade(grupos);
        assertThat(d).hasSize(2);
        assertThat(d.get(0).mes()).isEqualTo(LocalDate.of(2026, 3, 1));
        assertThat(d.get(0).saldoFinalCalculado()).isEqualByComparingTo("15");
        assertThat(d.get(0).saldoInicialSeguinte()).isEqualByComparingTo("14");
        assertThat(d.get(0).diferenca()).isEqualByComparingTo("-1");
        assertThat(d.get(1).mes()).isEqualTo(LocalDate.of(2026, 4, 1));
        assertThat(d.get(1).saldoInicialSeguinte()).isNull();
        assertThat(d.get(1).diferenca()).isNull();
        // maio sem saldo inicial não é comparado com junho; junho zera e julho não tem saldo inicial: não é diferença
        // agosto não foi importado: julho não é comparado
    }

    @Test
    void operacaoDesconhecidaOuSemQuantidadeRecusa() {
        var cabecalho = texto(CON).lines().findFirst().orElseThrow();
        var linha =
                "61.532.644/0001-15;ITAUSA S.A.;2026-01-01;1;Companhia;ITAÚSA S.A.;Diretor ou Vinculado;Compra à vista;;%s;Ações;PN;;2026-01-02;%s;1;1";
        assertThatThrownBy(() -> LeitorVlmo.movimentos(
                        "c.csv", cabecalho + "\r\n" + linha.formatted("Estorno", "1"), Set.of(ITAUSA)))
                .hasMessageContaining("tipo de operação desconhecido");
        assertThatThrownBy(() -> LeitorVlmo.movimentos(
                        "c.csv", cabecalho + "\r\n" + linha.formatted("Crédito", ""), Set.of(ITAUSA)))
                .hasMessageContaining("sem quantidade");
        // empresa sem marca de pessoa jurídica: nome omitido
        var semMarca = linha.formatted("Crédito", "1").replace(";ITAÚSA S.A.;", ";Fulano de Tal;");
        assertThat(LeitorVlmo.movimentos("c.csv", cabecalho + "\r\n" + semMarca, Set.of(ITAUSA))
                        .getFirst()
                        .empresa())
                .isEqualTo(LeitorVlmo.EMPRESA_OMITIDA);
    }

    @Property(tries = 30)
    void ordemDasLinhasNaoMudaAsSomas(@ForAll @IntRange(min = 0, max = 10_000) int semente) {
        var linhas = new ArrayList<>(itausa());
        Collections.shuffle(linhas, new java.util.Random(semente));
        var embaralhado = AgregadorVlmo.agrupar(linhas);
        var original = AgregadorVlmo.agrupar(itausa());
        assertThat(embaralhado).hasSameSizeAs(original);
        for (var g : original) {
            var outro = embaralhado.stream()
                    .filter(x -> x.chave().equals(g.chave()) && x.posicao().equals(g.posicao()))
                    .findFirst()
                    .orElseThrow();
            assertThat(outro.saldoFinalCalculado()).isEqualTo(g.saldoFinalCalculado());
            assertThat(outro.creditos()).isEqualByComparingTo(g.creditos());
            assertThat(outro.debitos()).isEqualByComparingTo(g.debitos());
        }
        assertThat(AgregadorVlmo.continuidade(embaralhado)).hasSameSizeAs(AgregadorVlmo.continuidade(original));
    }
}
