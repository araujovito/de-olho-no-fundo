package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import br.dev.deolho.fundo.fundosnet.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.DefaultApplicationArguments;

class ConciliacaoPcipGateTest {
    private final ConciliacaoPcipAmostra junho = ConciliacaoPcipAmostra.exigir(YearMonth.of(2026, 6));
    private final ConciliacaoPcipAmostra setembro = ConciliacaoPcipAmostra.exigir(YearMonth.of(2026, 9));

    @Test
    void rejeitaCompetenciaNaoAuditadaEHashDeOutroPerfil() {
        assertThatThrownBy(() -> ConciliacaoPcipAmostra.exigir(YearMonth.of(2026, 8)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConciliacaoPcip11.exigirRevisao(
                        junho,
                        setembro.shaSnapshot(),
                        ConciliacaoPcipAmostra.SHA_FII,
                        junho.shaRelatorio(),
                        ConciliacaoPcipAmostra.SHA_CRI,
                        "Parecer explicitamente sintético para teste"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConciliacaoPcip11.exigirRevisao(
                        junho,
                        junho.shaSnapshot(),
                        ConciliacaoPcipAmostra.SHA_FII,
                        junho.shaRelatorio(),
                        ConciliacaoPcipAmostra.SHA_CRI,
                        "curto"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void perfilFabricadoNaoPassaPeloServicoNemMesmoComHashCompativel() {
        var jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);
        var gate = new ConciliacaoPcip11(jdbc, new com.fasterxml.jackson.databind.ObjectMapper());
        byte[] bytes = "{}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var fabricado = new ConciliacaoPcipAmostra(
                junho.competencia(), junho.idRelatorio(), junho.shaRelatorio(), CsvCvm.sha256(bytes));
        assertThatThrownBy(() -> gate.importar(fabricado, bytes, Instant.EPOCH))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("não registrado");
        verifyNoInteractions(jdbc);
    }

    @Test
    void cliRecusaJsonNaoAuditadoAntesDeContatoOuGravacao(@TempDir Path dir) throws Exception {
        var banco = mock(ConciliacaoPcip11.class);
        var fnet = mock(ClienteFundosNet.class);
        var arquivos = mock(ArquivosFundosNet.class);
        var comando = new OperarConciliacaoPcip11(banco, fnet, arquivos);
        var falso = dir.resolve("resultado.json");
        Files.writeString(falso, "{}");
        assertThatThrownBy(() -> comando.run(new DefaultApplicationArguments(
                        "--pcip.competencia=2026-06", "--pcip.acao=importar", "--pcip.resultado=" + falso)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(banco, fnet, arquivos);
    }

    @Test
    void cliRecusaRetificacaoMesmoSeRelatorioAntigoContinuaAtivo() throws Exception {
        var banco = mock(ConciliacaoPcip11.class);
        var fnet = mock(ClienteFundosNet.class);
        var arquivos = mock(ArquivosFundosNet.class);
        var comando = new OperarConciliacaoPcip11(banco, fnet, arquivos);
        var antigo = ColetarRelatoriosFiiPapelTest.documento(
                junho.idRelatorio(), 1, "AC", "30/06/2026", junho.competencia(), "PATRIA");
        var novo = ColetarRelatoriosFiiPapelTest.documento(
                junho.idRelatorio() + 1, 2, "IC", "30/06/2026", junho.competencia(), "PATRIA");
        when(fnet.listar(ConciliacaoPcipAmostra.CNPJ)).thenReturn(List.of(antigo, novo));
        assertThatThrownBy(() -> comando.run(
                        new DefaultApplicationArguments("--pcip.competencia=2026-06", "--pcip.acao=verificar-fontes")))
                .isInstanceOf(IllegalStateException.class);
        verify(banco).invalidarRelatorio(eq(junho), any(Instant.class));
        verifyNoInteractions(arquivos);
        verify(fnet, never()).baixar(anyLong());
    }
}
