package br.dev.deolho.fundo.lookthrough;

import static br.dev.deolho.fundo.lookthrough.ColetorLookThroughTest.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import br.dev.deolho.fundo.carteira.lookthrough.LeitorCarteiraInvestida;
import br.dev.deolho.fundo.carteira.lookthrough.LookThrough;
import br.dev.deolho.fundo.carteira.lookthrough.ResultadoLookThrough.Motivo;
import br.dev.deolho.fundo.lookthrough.LookThroughGravavel.Papel;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LookThroughDoDiscoTest {
    @TempDir
    Path dir;

    private void coletar() throws Exception {
        new ColetorLookThrough(new ArquivoLocalFundosNet(dir, rede().shaReal()), new LeitorCarteiraInvestida(), s -> {})
                .coletar(R, List.of(JUN, SET), 3, BigDecimal.ZERO, TOLERANCIA);
    }

    @Test
    void calculaPelaColetaSemIrARedeComOsDadosDoManifesto() throws Exception {
        coletar();
        var disco = LookThroughDoDisco.abrir(dir);

        assertThat(disco.competencias(R)).containsExactly(JUN, SET);
        assertThat(disco.competencias(A)).containsExactly(JUN, SET);
        assertThat(disco.competencias(B)).isEmpty();

        var g = disco.calcular(R, SET, LookThrough.Parametros.PADRAO, List.of());
        assertThat(g.patrimonioLiquido()).isEqualByComparingTo("1000");
        assertThat(g.totalDireto()).isEqualByComparingTo("600");
        assertThat(g.documentoRaiz()).isEqualTo(1);
        assertThat(g.documentos())
                .extracting(LookThroughGravavel.Documento::id, LookThroughGravavel.Documento::papel)
                .containsExactly(
                        tuple(1L, Papel.RAIZ),
                        tuple(3L, Papel.INVESTIDO),
                        tuple(5L, Papel.INVESTIDO),
                        tuple(6L, Papel.INVESTIDO));
        var raiz = g.documentos().getFirst();
        assertThat(raiz.cnpjFundo()).isEqualTo(R);
        assertThat(raiz.nomeFundo()).isEqualTo("FUNDO COM TAB");
        assertThat(raiz.sha256()).isEqualTo(LookThroughDoDisco.sha256(Files.readAllBytes(dir.resolve(R + "/1.xml"))));
        assertThat(raiz.coletadoEm()).isEqualTo(Instant.parse("2026-12-05T12:00:00Z"));
        assertThat(raiz.versao()).isEqualTo(1);
        assertThat(raiz.dataEntrega()).hasToString("2026-10-14T12:00-03:00");
        assertThat(g.naoDetalhadas())
                .extracting(LookThroughGravavel.NaoDetalhada::motivo, LookThroughGravavel.NaoDetalhada::cnpjFundo)
                .contains(tuple(Motivo.CICLO, R), tuple(Motivo.CARTEIRA_NAO_DIVULGADA, B));
        assertThat(g.naoDetalhadas())
                .filteredOn(n -> n.cnpjFundo().equals(B))
                .singleElement()
                .satisfies(n -> assertThat(n.nomeFundo()).isNull());

        assertThat(disco.calcular(R, JUN, LookThrough.Parametros.PADRAO, List.of())
                        .documentos())
                .extracting(LookThroughGravavel.Documento::id)
                .containsExactly(2L, 4L);
    }

    @Test
    void competenciaSemCdaDoRaizFalhaComOMotivo() throws Exception {
        coletar();
        var disco = LookThroughDoDisco.abrir(dir);
        assertThatThrownBy(() -> disco.calcular(R, YearMonth.of(2026, 3), LookThrough.Parametros.PADRAO, List.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("sem CDA legível de " + R + " em 2026-03: a listagem guardada de " + R
                        + " não tem CDA ativa de 2026-03");
    }

    @Test
    void arquivoQueNaoConfereComOManifestoParaTudo() throws Exception {
        coletar();
        var arquivo = dir.resolve(A + "/3.xml");
        var original = Files.readString(arquivo);
        Files.writeString(arquivo, original.replace("420", "421"));
        assertThatThrownBy(() -> LookThroughDoDisco.abrir(dir))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("arquivos que não conferem com o manifesto: [3: " + A + "/3.xml tem ")
                .hasMessageContaining("; o manifesto diz " + original.length() + " e ");

        // mesmo tamanho, outro conteúdo: o hash pega
        Files.writeString(arquivo, original.replace("420", "421").replace("600", "60 "));
        assertThatThrownBy(() -> LookThroughDoDisco.abrir(dir)).hasMessageContaining("3: " + A + "/3.xml");

        Files.writeString(arquivo, original);
        Files.delete(dir.resolve(C + "/5.xml"));
        assertThatThrownBy(() -> LookThroughDoDisco.abrir(dir))
                .hasMessage("arquivos que não conferem com o manifesto: [5: " + C + "/5.xml não existe]");
    }

    @Test
    void soAsCdasSaoConferidas() throws Exception {
        var fonte = new FonteFalsa()
                .shaReal()
                .fundo(R, FonteFalsa.relatorio(9, SET))
                .arquivo(9, "%PDF-1.4 relatório");
        var arquivo = new ArquivoLocalFundosNet(dir, fonte);
        arquivo.guardar(R, arquivo.documentos(R).getFirst());
        Files.writeString(dir.resolve(R + "/9.pdf"), "%PDF-1.4 trocado");

        var disco = LookThroughDoDisco.abrir(dir);
        assertThat(disco.competencias(R)).isEmpty();
    }

    @Test
    void diretorioOuManifestoAusente() throws Exception {
        assertThatThrownBy(() -> LookThroughDoDisco.abrir(dir.resolve("nao-existe")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("diretório da coleta não encontrado: ");
        assertThatThrownBy(() -> LookThroughDoDisco.abrir(dir))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("diretório sem manifesto.tsv: ");
        assertThat(Files.list(dir)).isEmpty();
    }

    @Test
    void nomeNoCadastroSoDaListagemGuardada() throws Exception {
        coletar();
        var disco = LookThroughDoDisco.abrir(dir);
        assertThat(disco.nomeNoCadastro(A)).contains("FUNDO COM TAB");
        assertThat(disco.nomeNoCadastro(B)).isEmpty();
        assertThat(disco.nomeNoCadastro("11111111000111")).isEmpty();
    }

    @Test
    void semRedeRecusaListarEBaixar() {
        assertThatThrownBy(() -> LookThroughDoDisco.SEM_REDE.listar(R))
                .hasMessage("a importação não vai à rede: listagem de " + R + " não guardada");
        assertThatThrownBy(() -> LookThroughDoDisco.SEM_REDE.baixar(7))
                .hasMessage("a importação não vai à rede: documento 7 não guardado");
    }

    @Test
    void sha256ConhecidoDeUmaEntradaVazia() {
        assertThat(LookThroughDoDisco.sha256(new byte[0]))
                .isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
    }
}
