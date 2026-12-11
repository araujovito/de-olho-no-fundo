package br.dev.deolho.fundo.holding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.holding.Conciliacao.Estado;
import br.dev.deolho.fundo.holding.Insumo.Tipo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** O motor sobre os documentos reais: recorte dos CSVs da CVM e as páginas do PDF do ITR de 30/09/2026. */
class ImportacaoTest {
    static Importacao.Lote lote;
    static List<Conciliacao> conciliacoes;

    @BeforeAll
    static void importar() throws Exception {
        lote = Importacao.montar(RecorteItausa.fontes());
        conciliacoes = MotorHolding.conciliar(lote.insumos());
    }

    static Verificacao regra(String nome) {
        return lote.verificacoes().stream()
                .filter(v -> v.regra().equals(nome))
                .findFirst()
                .orElseThrow();
    }

    static Insumo insumo(Tipo tipo, String investida) {
        return lote.insumos().stream()
                .filter(i -> i.tipo() == tipo && java.util.Objects.equals(investida, i.investida()))
                .findFirst()
                .orElseThrow();
    }

    static Conciliacao conciliacao(Conciliacao.Tipo tipo, String investida, String comparacao) {
        return conciliacoes.stream()
                .filter(c -> c.tipo() == tipo
                        && java.util.Objects.equals(investida, c.investida())
                        && (comparacao == null || c.comparacao().equals(comparacao)))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void autoverificacaoDaNotaContraA30406() {
        assertThat(regra("soma-contra-3.04.06").aprovada()).isTrue();
        assertThat(regra("soma-contra-3.04.06").detalhe()).contains("= 15039;").contains("conta 3.04.06 = 15039 ");
        assertThat(regra("colunas-fecham").aprovada()).isTrue();
        assertThat(regra("total-por-linha").aprovada()).isTrue();
        assertThat(regra("reconciliacao-percentual").aprovada()).isTrue();
        assertThat(regra("reconciliacao-contra-movimentacao").aprovada()).isTrue();
        var cvm = insumo(Tipo.EQUIVALENCIA_CVM, null).valor();
        assertThat(cvm.valor()).isEqualByComparingTo("15039");
        assertThat(cvm.origem().arquivo()).isEqualTo("itr_cia_aberta_2026.zip/itr_cia_aberta_DRE_ind_2026.csv");
        assertThat(cvm.origem().documento()).isEqualTo("162174");
        assertThat(cvm.origem().entregaEm()).isEqualTo(LocalDate.of(2026, 11, 9));
    }

    @Test
    void tabelaDaNotaNaoTemCamadaDeTextoEEhLidaPelaTranscricao() {
        var v = regra("tabela-12.2-sem-camada-de-texto");
        assertThat(v.aprovada()).as(v.detalhe()).isTrue();
        var aegea = insumo(Tipo.EQUIVALENCIA_NOTA, "aegea").valor();
        assertThat(aegea.valor()).isEqualByComparingTo("190");
        assertThat(aegea.origem().pagina()).isEqualTo(60);
        assertThat(aegea.origem().rotulo()).contains("transcrição");
    }

    @Test
    void transcricaoComUmNumeroErradoEhRecusada() throws Exception {
        var errada =
                RecorteItausa.recurso("nota-12-2-movimentacao.csv").replace(";190;-;316;15.039", ";19;-;316;15.039");
        assertThatThrownBy(() ->
                        Importacao.montar(RecorteItausa.fontes(errada, RecorteItausa.recurso("causas-declaradas.csv"))))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("colunas-fecham")
                .hasMessageContaining("total-por-linha")
                .hasMessageContaining("soma-contra-3.04.06");
    }

    @Test
    void causaQueNaoEstaNoDocumentoEhRecusada() throws Exception {
        var inventada = RecorteItausa.recurso("causas-declaradas.csv")
                + "equivalencia;alpargatas;63;CVM, nota explicativa;A diferença da Alpargatas vem da mais-valia.\n";
        assertThatThrownBy(() -> Importacao.montar(
                        RecorteItausa.fontes(RecorteItausa.recurso("nota-12-2-movimentacao.csv"), inventada)))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("causa-equivalencia-alpargatas-p63");
    }

    @Test
    void numerosTiradosDoTextoDoPdf() {
        assertThat(insumo(Tipo.PARTICIPACAO_NOTA, "aegea").valor().valor()).isEqualByComparingTo("13.98");
        assertThat(insumo(Tipo.PARTICIPACAO_NOTA, "itau-unibanco").valor().valor())
                .isEqualByComparingTo("37.52");
        assertThat(insumo(Tipo.PARTICIPACAO_NOTA, "itau-unibanco")
                        .valor()
                        .origem()
                        .pagina())
                .isEqualTo(65);
        var aegeaRi = lote.insumos().stream()
                .filter(i -> i.tipo() == Tipo.PARTICIPACAO_RI && "aegea".equals(i.investida()))
                .filter(i -> i.data().equals(Importacao.PERIODO))
                .findFirst()
                .orElseThrow()
                .valor();
        assertThat(aegeaRi.valor()).isEqualByComparingTo("14.0");
        assertThat(aegeaRi.origem().rotulo()).isEqualTo("gerencial, RI");
        assertThat(aegeaRi.origem().pagina()).isEqualTo(22);
        assertThat(insumo(Tipo.PROVENTO_RECEBIDO_RI, null).valor().valor()).isEqualByComparingTo("5564");
        assertThat(insumo(Tipo.PROVENTO_PAGO_RI, null).valor().valor()).isEqualByComparingTo("-3330");
        for (var r : List.of(
                "quadro-valor-liquido-contra-texto-p22",
                "quadro-valor-itausa-contra-texto-p22",
                "quadro-itau-contra-nota-p61",
                "quadro-motiva-contra-nota-p60",
                "quadro-alpargatas-contra-nota-p60",
                "quadro-dexco-contra-nota-p60",
                "quadro-copa-contra-saldo-contabil-p60",
                "quadro-aegea-contra-texto-p31"))
            assertThat(regra(r).aprovada()).as(r + ": " + regra(r).detalhe()).isTrue();
    }

    @Test
    void participacaoDaAegeaFreNotaERi() {
        var freNota = conciliacao(Conciliacao.Tipo.PARTICIPACAO, "aegea", "fre-x-nota");
        assertThat(freNota.etapas().get(0).valor().valor()).isEqualByComparingTo("13.27");
        assertThat(freNota.etapas().get(0).data()).isEqualTo(LocalDate.of(2026, 7, 3));
        assertThat(freNota.etapas().get(0).valor().origem().documento()).isEqualTo("159348");
        assertThat(freNota.etapas().get(1).valor().valor()).isEqualByComparingTo("13.98");
        assertThat(freNota.estado()).isEqualTo(Estado.DIVERGENTE_COM_CAUSA_DECLARADA);
        assertThat(freNota.causas())
                .anyMatch(
                        c -> c.texto().contains("agosto de 2026") && c.origem().pagina() == 62);
        assertThat(freNota.observacao()).contains("03/07/2026").contains("30/09/2026");
        var notaRi = conciliacao(Conciliacao.Tipo.PARTICIPACAO, "aegea", "nota-x-ri-2026-09-30");
        assertThat(notaRi.estado()).isEqualTo(Estado.CONCILIADO);
        assertThat(notaRi.diferenca().valor()).isEqualByComparingTo("0.02");
        assertThat(notaRi.tolerancia().valor()).isEqualByComparingTo("0.05");
    }

    @Test
    void equivalenciaPorInvestida() {
        var itau = conciliacao(Conciliacao.Tipo.EQUIVALENCIA, "itau-unibanco", null);
        assertThat(itau.etapas().get(1).valor().valor()).isEqualByComparingTo("35842");
        assertThat(itau.estado()).isEqualTo(Estado.CONCILIADO);
        assertThat(conciliacao(Conciliacao.Tipo.EQUIVALENCIA, "dexco", null).estado())
                .isEqualTo(Estado.CONCILIADO);
        var motiva = conciliacao(Conciliacao.Tipo.EQUIVALENCIA, "motiva", null);
        assertThat(motiva.estado()).isEqualTo(Estado.DIVERGENTE_COM_CAUSA_DECLARADA);
        assertThat(motiva.causas().getFirst().texto()).contains("venda da plataforma de aeroportos");
        var aegea = conciliacao(Conciliacao.Tipo.EQUIVALENCIA, "aegea", null);
        assertThat(aegea.estado()).isEqualTo(Estado.DIVERGENTE_COM_CAUSA_DECLARADA);
        assertThat(aegea.causas()).hasSize(2);
        assertThat(aegea.diferenca().valor()).isEqualByComparingTo("262.82");
        var alpargatas = conciliacao(Conciliacao.Tipo.EQUIVALENCIA, "alpargatas", null);
        assertThat(alpargatas.estado()).isEqualTo(Estado.DIVERGENTE_SEM_CAUSA);
        assertThat(alpargatas.causas()).isEmpty();
        var copa = conciliacao(Conciliacao.Tipo.EQUIVALENCIA, "copa-energia", null);
        assertThat(copa.estado()).isEqualTo(Estado.SEM_FONTE_PARA_COMPARAR);
        assertThat(copa.etapas().get(1).valor().estado()).isEqualTo(Valor.Estado.NAO_LOCALIZADO);
        assertThat(copa.etapas().get(1).valor().valor()).isNull();
        var nts = conciliacao(Conciliacao.Tipo.EQUIVALENCIA, "nts", null);
        assertThat(nts.estado()).isEqualTo(Estado.NAO_SE_APLICA);
        assertThat(nts.causas().getFirst().texto()).contains("ativo financeiro");
    }

    @Test
    void proventosCvmXRi() {
        var recebidos = conciliacao(Conciliacao.Tipo.PROVENTOS_RECEBIDOS, null, null);
        assertThat(recebidos.etapas().get(0).valor().valor()).isEqualByComparingTo("5503");
        assertThat(recebidos.etapas().get(1).valor().valor()).isEqualByComparingTo("5564");
        assertThat(recebidos.diferenca().valor()).isEqualByComparingTo("61");
        assertThat(recebidos.estado()).isEqualTo(Estado.DIVERGENTE_SEM_CAUSA);
        var pagos = conciliacao(Conciliacao.Tipo.PROVENTOS_PAGOS, null, null);
        assertThat(pagos.etapas().get(0).valor().valor()).isEqualByComparingTo("-3330");
        assertThat(pagos.estado()).isEqualTo(Estado.CONCILIADO);
    }

    @Test
    void somaDasPartesDe30DeOutubro() {
        var outubro = lote.somaDasPartes().stream()
                .filter(e -> e.data().equals(LocalDate.of(2026, 10, 30)))
                .toList();
        var vm = SomaDasPartes.unica(outubro, SomaDasPartes.TipoEntrada.VALOR_MERCADO_HOLDING);
        var r = SomaDasPartes.calcular(outubro.stream().filter(e -> e != vm).toList(), vm);
        assertThat(r.valorLiquido().valor()).isEqualByComparingTo("174734");
        assertThat(r.desconto().valor()).isEqualByComparingTo(new BigDecimal("20.15"));
        assertThat(r.valorLiquidoConfere()).isTrue();
        assertThat(r.sensibilidade().getFirst().efeito().valor()).isEqualByComparingTo("-16000.1");
        assertThat(r.sensibilidade().getFirst().efeitoPercentual().valor()).isEqualByComparingTo("-9.16");
        assertThat(r.datasBase()).containsExactly(LocalDate.of(2026, 9, 30), LocalDate.of(2026, 10, 30));
    }
}
