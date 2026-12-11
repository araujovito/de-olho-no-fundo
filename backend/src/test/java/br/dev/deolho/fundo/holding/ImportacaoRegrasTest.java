package br.dev.deolho.fundo.holding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.Verificacao;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * As regras auxiliares da importação e a fotografia completa do lote montado sobre o recorte real: qualquer mudança
 * num insumo, numa origem ou numa regra conferida aparece como diferença contra
 * src/test/resources/holding/lote-recorte-itausa-2026-09-30.txt. Para regerar depois de uma mudança intencional:
 * {@code -Dlote.atualizar=true}.
 */
class ImportacaoRegrasTest {
    static final LocalDate JAN = LocalDate.of(2026, 1, 1);

    static LeitorCvm.Conta conta(String cnpj, String codigo, String descricao, LocalDate inicio) {
        return new LeitorCvm.Conta(
                cnpj, Importacao.PERIODO, 2, codigo, descricao, new BigDecimal("1000"), "MIL", inicio, "x.csv", 7);
    }

    @Test
    void contaAcumuladaDoExercicio() {
        var trimestre = conta("1", "3.04.06", "Resultado", LocalDate.of(2026, 7, 1));
        var acumulada = conta("1", "3.04.06", "Resultado", JAN);
        var outra = conta("2", "3.04.06", "Resultado", JAN);
        var outroCodigo = conta("1", "3.04.07", "Resultado", JAN);
        assertThat(Importacao.acumulada(java.util.List.of(trimestre, outra, outroCodigo, acumulada), "1", "3.04.06"))
                .contains(acumulada);
        assertThat(Importacao.acumulada(java.util.List.of(trimestre), "1", "3.04.06"))
                .isEmpty();
        assertThatThrownBy(() -> Importacao.acumulada(java.util.List.of(acumulada, acumulada), "1", "3.04.06"))
                .hasMessageContaining("repetida");
    }

    @Test
    void lucroDosControladoresPelaDescricaoNosDoisPlanos() {
        var empresa = conta("1", "3.11.01", "Atribuído a Sócios da Empresa Controladora", JAN);
        var banco = conta("2", "3.09.01", "atribuído a sócios da empresa controladora", JAN);
        var naoControladores = conta("1", "3.11.02", "Atribuído a Sócios Não Controladores", JAN);
        var nivel4 = conta("1", "3.11.01.01", "Atribuído a Sócios da Empresa Controladora", JAN);
        var trimestre = conta("1", "3.11.01", "Atribuído a Sócios da Empresa Controladora", LocalDate.of(2026, 7, 1));
        var todas = java.util.List.of(naoControladores, nivel4, trimestre, banco, empresa);
        assertThat(Importacao.lucroControladores(todas, "1")).contains(empresa);
        assertThat(Importacao.lucroControladores(todas, "2")).contains(banco);
        assertThat(Importacao.lucroControladores(todas, "3")).isEmpty();
        assertThatThrownBy(() -> Importacao.lucroControladores(java.util.List.of(empresa, empresa), "1"))
                .hasMessageContaining("repetido");
    }

    @Test
    void motivoDoLucroAusente() {
        var entregas = Map.of(
                "08827501000158",
                new LeitorCvm.Entrega(
                        "08827501000158",
                        Importacao.PERIODO,
                        1,
                        "Aegea",
                        "1",
                        LocalDate.of(2026, 11, 1),
                        "u",
                        "i.csv",
                        2));
        assertThat(Importacao.semLucro(Investida.exigir("ith-zux-cayman"), entregas))
                .contains("exterior");
        assertThat(Importacao.semLucro(Investida.exigir("copa-energia"), entregas))
                .contains("sem registro na CVM");
        assertThat(Importacao.semLucro(Investida.exigir("iupar"), entregas)).contains("sem ITR de 30/09/2026");
        assertThat(Importacao.semLucro(Investida.exigir("aegea"), entregas)).contains("não localizada");
    }

    @Test
    void comparacaoDoQuadroComODocumento() {
        var um = new BigDecimal("1.0");
        assertThat(Importacao.igual("r", um, BigDecimal.ONE, true))
                .isEqualTo(Verificacao.bloqueante("r", true, "quadro 1.0 × documento 1"));
        assertThat(Importacao.igual("r", um, BigDecimal.TEN, false))
                .isEqualTo(Verificacao.informativa("r", false, "quadro 1.0 × documento 10"));
        assertThat(Importacao.igual("r", null, um, false).detalhe()).isEqualTo("quadro ausente × documento 1.0");
        assertThat(Importacao.igual("r", um, null, false).detalhe()).isEqualTo("quadro 1.0 × documento ausente");
        assertThat(Importacao.igual("r", null, um, false).aprovada()).isFalse();
        assertThat(Importacao.igual("r", um, null, false).aprovada()).isFalse();
    }

    @Test
    void causasDeclaradas() {
        var texto = "# comentário\n\ntipo;investida;pagina;rotulo;trecho\r\nproventos;;29;RI;um; com ponto e vírgula\n";
        assertThat(Importacao.causas(texto))
                .containsExactly(new Importacao.Causa("proventos", "", 29, "RI", "um; com ponto e vírgula"));
        assertThatThrownBy(() -> Importacao.causas("tipo;investida\n")).hasMessageContaining("Cabeçalho");
        assertThatThrownBy(() -> Importacao.causas("tipo;investida;pagina;rotulo;trecho\na;b;1\n"))
                .hasMessageContaining("incompleta");
    }

    @Test
    void semItrDaItausaNoIndiceARecusa() throws Exception {
        var f = RecorteItausa.fontes();
        var semItausa = f.itrIndice()
                .lines()
                .filter(l -> !l.contains("61.532.644/0001-15"))
                .collect(Collectors.joining("\r\n"));
        var g = new Importacao.Fontes(
                f.zipItr(),
                f.shaItr(),
                semItausa,
                f.itrDreInd(),
                f.itrDreCon(),
                f.itrDfcInd(),
                f.zipFre(),
                f.shaFre(),
                f.freIndice(),
                f.freParticipacao(),
                f.pdfArquivo(),
                f.shaPdf(),
                f.pdf(),
                f.movimentacao(),
                f.reconciliacao(),
                f.somaDasPartes(),
                f.causas());
        assertThatThrownBy(() -> Importacao.montar(g)).isInstanceOf(DocumentoRecusado.class);
    }

    @Test
    void fotografiaDoLoteMontadoSobreORecorte() throws Exception {
        var lote = Importacao.montar(RecorteItausa.fontes());
        var sb = new StringBuilder();
        sb.append(lote.cnpjHolding()).append(' ').append(lote.periodo()).append('\n');
        lote.insumos().forEach(i -> sb.append(i).append('\n'));
        lote.somaDasPartes().forEach(e -> sb.append(e).append('\n'));
        lote.verificacoes().forEach(v -> sb.append(v).append('\n'));
        var atual = sb.toString();
        var arquivo = Path.of("src/test/resources/holding/lote-recorte-itausa-2026-09-30.txt");
        if (Boolean.getBoolean("lote.atualizar")) {
            Files.createDirectories(arquivo.getParent());
            Files.writeString(arquivo, atual, StandardCharsets.UTF_8);
        }
        assertThat(atual).isEqualTo(Files.readString(arquivo, StandardCharsets.UTF_8));
    }
}
