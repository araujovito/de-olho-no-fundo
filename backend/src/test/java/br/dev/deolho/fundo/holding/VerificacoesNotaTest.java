package br.dev.deolho.fundo.holding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.carteira.Verificacao;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** As regras que conferem a transcrição, sobre os recursos reais e sobre versões com um número trocado. */
class VerificacoesNotaTest {
    static String recurso(String nome) throws java.io.IOException {
        try (var in = VerificacoesNotaTest.class.getResourceAsStream("/holding/itausa-2026-09-30/" + nome)) {
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    static TabelaTranscrita mov(String texto) {
        return TabelaTranscrita.ler("mov", texto);
    }

    static String movimentacao() throws Exception {
        return recurso("nota-12-2-movimentacao.csv");
    }

    static String reconciliacao() throws Exception {
        return recurso("nota-12-3-reconciliacao.csv");
    }

    static boolean aprovada(List<Verificacao> v, String regra) {
        return v.stream()
                .filter(x -> x.regra().equals(regra))
                .findFirst()
                .orElseThrow()
                .aprovada();
    }

    @Test
    void recursosReaisPassam() throws Exception {
        var m = mov(movimentacao());
        assertThat(m.pagina()).isEqualTo(60);
        assertThat(m.unidade()).isEqualTo("R$ milhões");
        assertThat(m.colunas()).hasSize(11).endsWith("total");
        assertThat(VerificacoesNota.movimentacao(m)).allMatch(Verificacao::aprovada);
        assertThat(VerificacoesNota.contraCvm(m, new BigDecimal("15039")).aprovada())
                .isTrue();
        var r = TabelaTranscrita.ler("rec", reconciliacao());
        assertThat(VerificacoesNota.reconciliacao(r, m)).allMatch(Verificacao::aprovada);
    }

    @Test
    void contraCvmUsaMeioMilhaoPorParcela() throws Exception {
        var m = mov(movimentacao());
        // 8 parcelas sem traço: tolerância de 4
        assertThat(VerificacoesNota.contraCvm(m, new BigDecimal("15043")).aprovada())
                .isTrue();
        assertThat(VerificacoesNota.contraCvm(m, new BigDecimal("15035")).aprovada())
                .isTrue();
        assertThat(VerificacoesNota.contraCvm(m, new BigDecimal("15043.01")).aprovada())
                .isFalse();
        assertThat(VerificacoesNota.contraCvm(m, new BigDecimal("15034.99")).aprovada())
                .isFalse();
        var semConta = VerificacoesNota.contraCvm(m, null);
        assertThat(semConta.aprovada()).isFalse();
        assertThat(semConta.gravidade()).isEqualTo(Verificacao.Gravidade.BLOQUEANTE);
        assertThat(VerificacoesNota.contraCvm(m, new BigDecimal("15039")).detalhe())
                .contains("8 investidas");
    }

    @Test
    void movimentoTrocadoQuebraColunaETotal() throws Exception {
        var m = mov(movimentacao().replace("outros;Outros;46;", "outros;Outros;45;"));
        var v = VerificacoesNota.movimentacao(m);
        assertThat(aprovada(v, "colunas-fecham")).isFalse();
        assertThat(aprovada(v, "total-por-linha")).isFalse();
        assertThat(v).allMatch(x -> x.gravidade() == Verificacao.Gravidade.BLOQUEANTE);
        assertThat(v.getFirst().detalhe()).contains("dexco");
    }

    @Test
    void totalTrocadoSoQuebraOTotal() throws Exception {
        var m = mov(movimentacao().replace(";1.993;98.679", ";1.993;98.678"));
        var v = VerificacoesNota.movimentacao(m);
        assertThat(aprovada(v, "colunas-fecham")).isTrue();
        assertThat(aprovada(v, "total-por-linha")).isFalse();
        var semTotal = mov(movimentacao().replace(";1.993;98.679", ";1.993;"));
        assertThat(aprovada(VerificacoesNota.movimentacao(semTotal), "total-por-linha"))
                .isFalse();
    }

    @Test
    void reconciliacaoPegaPercentualComponenteESaldo() throws Exception {
        var m = mov(movimentacao());
        var pct = TabelaTranscrita.ler("rec", reconciliacao().replace("37,74%", "37,94%"));
        assertThat(aprovada(VerificacoesNota.reconciliacao(pct, m), "reconciliacao-percentual"))
                .isFalse();
        var comp = TabelaTranscrita.ler("rec", reconciliacao().replace("Mais valia;-;-;-;36", "Mais valia;-;-;-;37"));
        var v = VerificacoesNota.reconciliacao(comp, m);
        assertThat(aprovada(v, "reconciliacao-componentes")).isFalse();
        assertThat(aprovada(v, "reconciliacao-contra-movimentacao")).isTrue();
        var saldo = TabelaTranscrita.ler(
                "rec", reconciliacao().replace("controladora;2.568;140", "controladora;2.569;140"));
        var w = VerificacoesNota.reconciliacao(saldo, m);
        assertThat(aprovada(w, "reconciliacao-contra-movimentacao")).isFalse();
        assertThat(aprovada(w, "reconciliacao-componentes")).isFalse();
    }

    @Test
    void percentualNoLimiteDaTolerancia() {
        // PL 1.000 × 50,00% = 500; tolerância 0,5 + 0,25 + 0,05 = 0,8
        var base = "#! pagina=1\n#! unidade=R$ milhões\nlinha;rotulo;a\npl;PL;1.000\npercentual;%;50,00%\n"
                + "participacao;P;PART\nnao-realizados;x;-\noutros;x;-\nmais-valia;x;-\nagio;x;-\nsaldo;S;PART\n";
        var m = mov("#! pagina=1\n#! unidade=R$ milhões\nlinha;rotulo;a;total\nsaldo-final;S;500;500\n");
        assertThat(VerificacoesNota.reconciliacao(TabelaTranscrita.ler("r", base.replace("PART", "500")), m))
                .allMatch(Verificacao::aprovada);
        var limite = mov("#! pagina=1\n#! unidade=R$ milhões\nlinha;rotulo;a;total\nsaldo-final;S;499;499\n");
        assertThat(aprovada(
                        VerificacoesNota.reconciliacao(TabelaTranscrita.ler("r", base.replace("PART", "499")), limite),
                        "reconciliacao-percentual"))
                .isFalse();
    }

    @Test
    void formatoDaTranscricao() {
        assertThatThrownBy(() -> mov("linha;rotulo;a\nx;X;1\n")).hasMessageContaining("metadados");
        assertThatThrownBy(() -> mov("#! pagina=1\n#! unidade=u\nx;rotulo;a\n")).hasMessageContaining("cabeçalho");
        assertThatThrownBy(() -> mov("#! pagina=1\n#! unidade=u\nlinha;rotulo;a\nx;X;1;2\n"))
                .hasMessageContaining("campos");
        assertThatThrownBy(() -> mov("#! pagina=1\n#! unidade=u\nlinha;rotulo;a\nx;X;1\nx;X;2\n"))
                .hasMessageContaining("repetida");
        assertThatThrownBy(() -> mov("#! pagina=1\n#! unidade=u\nlinha;rotulo;a\nx;X;1x\n"))
                .hasMessageContaining("linha 4");
        assertThatThrownBy(() -> mov("#! pagina\n")).hasMessageContaining("metadado");
        assertThatThrownBy(() -> mov("# só comentário\n")).hasMessageContaining("sem cabeçalho");
        var t = mov("#! pagina=7\n#! unidade=u\n\nlinha;rotulo;a\nx;X;1\n");
        assertThat(t.exigir("x").numero()).isEqualTo(5);
        assertThat(t.linha("y")).isEmpty();
        assertThatThrownBy(() -> t.exigir("y")).hasMessageContaining("sem a linha y");
        assertThatThrownBy(() -> t.exigir("x").celula("b")).hasMessageContaining("Coluna desconhecida");
    }
}
