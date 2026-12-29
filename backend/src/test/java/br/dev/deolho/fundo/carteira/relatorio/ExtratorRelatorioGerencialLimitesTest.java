package br.dev.deolho.fundo.carteira.relatorio;

import static br.dev.deolho.fundo.carteira.relatorio.ExtratorRelatorioGerencialTest.CAB1;
import static br.dev.deolho.fundo.carteira.relatorio.PerfilTabela.ITAU_ASSET_RURAL;
import static org.assertj.core.api.Assertions.*;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import org.junit.jupiter.api.Test;

/**
 * Fronteiras do extrator que o teste de mutação (PITest) mostrou sem teste. Cada caso derruba ao menos um mutante
 * que sobrevivia; os que ficaram vivos de propósito estão em docs/qualidade.md.
 */
class ExtratorRelatorioGerencialLimitesTest {
    private final ExtratorRelatorioGerencial extrator = new ExtratorRelatorioGerencial();

    /** Uma linha de devedor completa, na fonte de 7 pt das linhas, nas colunas de {@link ExtratorRelatorioGerencialTest#CAB1}. */
    private static Object[] devedor(String nome, String valor, String pct) {
        return new Object[] {
            17, nome, 116, "Grãos", 253, "MT", 323, "Clean", 400, "CRA", 426, "CDI+", 453, "2,00%", 487, valor, 510, pct
        };
    }

    private static PdfDeTeste comCabecalho() {
        return new PdfDeTeste().linha(100, 8, CAB1);
    }

    private RelatorioGerencial extrair(PdfDeTeste pdf) {
        return extrator.extrair(pdf.bytes(), "sintetico", ITAU_ASSET_RURAL);
    }

    @Test
    void pdfAcimaDoLimiteNemEhLido() {
        assertThatThrownBy(() ->
                        extrator.extrair(new byte[ExtratorRelatorioGerencial.LIMITE_BYTES + 1], "x", ITAU_ASSET_RURAL))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("PDF acima do limite");
    }

    @Test
    void pdfNoLimiteExatoAindaEhLido() {
        assertThatThrownBy(() ->
                        extrator.extrair(new byte[ExtratorRelatorioGerencial.LIMITE_BYTES], "x", ITAU_ASSET_RURAL))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("PDF ilegível");
    }

    @Test
    void paginaSemTabelaEPalavraSoltaIgualAoCabecalhoNaoAbremTabela() {
        var pdf = new PdfDeTeste()
                .em(40, 60, 12, "Capa")
                .novaPagina()
                .em(17, 60, 8, "Devedor") // uma palavra só, igual à primeira do cabeçalho
                .linha(100, 8, CAB1)
                // desenhadas fora de ordem: a tabela sai na ordem da página, não na do conteúdo
                .linha(124, 7, devedor("Packem", "20,0", "66,7%"))
                .linha(112, 7, devedor("Hohl", "10,0", "33,3%"))
                .linha(140, 7, 17, "TOTAL", 487, "30,0", 510, "100%");
        var rel = extrair(pdf);
        assertThat(rel.linhas()).extracting(l -> l.devedor().orElseThrow()).containsExactly("Hohl", "Packem");
        assertThat(rel.linhas()).extracting(RelatorioGerencial.Linha::ordem).containsExactly(1, 2);
        var origem = rel.linhas().getFirst().origem();
        assertThat(origem.pagina()).isEqualTo(2);
        assertThat(origem.y0()).as("topo acima da linha de base").isLessThan(origem.y1());
    }

    @Test
    void tituloEmFonteBemMaiorEncerraATabela() {
        var pdf = comCabecalho()
                .linha(112, 7, devedor("Hohl", "10,0", "100,0%"))
                .em(17, 130, 13, "Pipeline") // 13 pt > 1,5 × 8 pt do cabeçalho
                .linha(150, 7, 17, "TOTAL", 487, "10,0", 510, "100%");
        assertThatThrownBy(() -> extrair(pdf))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("linha de total não encontrada");
    }

    @Test
    void textoEmFonteUmaVezEMeiaODoCabecalhoAindaNaoEncerra() {
        var pdf = comCabecalho()
                .linha(112, 7, devedor("Hohl", "10,0", "100,0%"))
                .em(17, 130, 12, "Destaque") // exatamente 1,5 × 8 pt
                .linha(150, 7, 17, "TOTAL", 487, "10,0", 510, "100%");
        assertThat(extrair(pdf).totalMilhoes()).isEqualByComparingTo("10.0");
    }

    @Test
    void linhaDeTotalSemValorEhRecusada() {
        var pdf =
                comCabecalho().linha(112, 7, devedor("Hohl", "10,0", "100,0%")).linha(130, 7, 17, "TOTAL", 510, "100%");
        assertThatThrownBy(() -> extrair(pdf))
                .isInstanceOf(DocumentoRecusado.class)
                .hasMessageContaining("linha de total sem valor: TOTAL 100%");
    }

    @Test
    void continuacaoDeTextoSemValoresNaoViraLinhaNemLinhaIncompleta() {
        var pdf = comCabecalho()
                .linha(112, 7, devedor("Hohl", "10,0", "100,0%"))
                .linha(120, 7, 323, "+", 330, "AF", 342, "Terras") // garantia que continua na linha de baixo
                .linha(140, 7, 17, "TOTAL", 487, "10,0", 510, "100%");
        var rel = extrair(pdf);
        assertThat(rel.linhas()).hasSize(1);
        assertThat(rel.linhasIncompletas()).isEmpty();
    }

    @Test
    void linhaSoComTipoEValoresEntraSemDevedor() {
        var pdf = comCabecalho()
                .linha(112, 7, 400, "CRA", 426, "CDI+", 453, "2,00%", 487, "10,0", 510, "100,0%")
                .linha(140, 7, 17, "TOTAL", 487, "10,0", 510, "100%");
        var rel = extrair(pdf);
        assertThat(rel.linhas()).singleElement().satisfies(l -> {
            assertThat(l.devedor()).isEmpty();
            assertThat(l.tipo()).contains("CRA");
        });
    }

    @Test
    void linhaIncompletaGuardaOTextoDaLinha() {
        var pdf = comCabecalho()
                .linha(112, 7, 17, "Leal", 116, "Produtor", 400, "CRA", 487, "19,4")
                .linha(140, 7, 17, "TOTAL", 487, "19,4", 510, "100%");
        assertThat(extrair(pdf).linhasIncompletas()).containsExactly("p.1: Leal Produtor CRA 19,4");
    }

    @Test
    void fonteDoCabecalhoEhAMedianaDasPalavras() {
        // "Tipo" e "Index" em 4 pt no meio do cabeçalho: a mediana continua 8 pt (a palavra do meio, sem ordenar,
        // seria 4 pt), e linhas de 7 pt não encerram a tabela. "R$" e "MM" chegam juntos como "R$MM": 9 palavras.
        var pdf = new PdfDeTeste();
        for (int i = 0; i < CAB1.length; i += 2) {
            var texto = (String) CAB1[i + 1];
            pdf.em(((Number) CAB1[i]).floatValue(), 100, texto.equals("Tipo") || texto.equals("Index") ? 4 : 8, texto);
        }
        pdf.linha(112, 7, devedor("Hohl", "10,0", "100,0%")).linha(140, 7, 17, "TOTAL", 487, "10,0", 510, "100%");
        assertThat(extrair(pdf).linhas()).hasSize(1);
    }

    @Test
    void cabecalhoSemColunaConhecidaParaALeitura() {
        var semGarantia = new PdfDeTeste()
                .linha(100, 8, 17, "Devedor", 116, "Setor", 247, "Região", 398, "Tipo", 481, "R$", 510, "%PL")
                .linha(140, 7, 17, "TOTAL", 487, "10,0", 510, "100%");
        assertThatThrownBy(() -> extrair(semGarantia)).hasMessageContaining("cabeçalho sem a coluna Garantia");
        var semTipo = new PdfDeTeste()
                .linha(100, 8, 17, "Devedor", 116, "Setor", 247, "Região", 322, "Garantia", 481, "R$", 510, "%PL")
                .linha(140, 7, 17, "TOTAL", 487, "10,0", 510, "100%");
        assertThatThrownBy(() -> extrair(semTipo)).hasMessageContaining("cabeçalho sem a coluna Tipo");
    }

    /**
     * Um cabeçalho fora do perfil deve receber a mesma recusa documental que um PDF ilegível ou total ausente.
     * O chamador pode registrar a recusa sem tratar erro de estrutura como falha inesperada.
     */
    @Test
    void cabecalhoSemColunaDoPerfilRecusaODocumento() {
        var semGarantia = new PdfDeTeste()
                .linha(100, 8, 17, "Devedor", 116, "Setor", 247, "Região", 398, "Tipo", 481, "R$", 510, "%PL")
                .linha(140, 7, 17, "TOTAL", 487, "10,0", 510, "100%");
        assertThatThrownBy(() -> extrair(semGarantia)).isInstanceOf(DocumentoRecusado.class);
    }

    @Test
    void fronteirasDasColunasDaEsquerdaEDoLadoNumerico() {
        // "Soja" começa exatamente 3 pt antes do cabeçalho Setor (116): é setor. "CRA" começa exatamente 12 pt antes
        // do cabeçalho Tipo (398): já é lado numérico. "SP" tem o centro em 245 pt, depois de Região − 5 (242): é
        // região, embora comece antes do cabeçalho.
        float larguraSp = (667 + 667) * 7 / 1000f;
        var pdf = comCabecalho()
                .linha(
                        112,
                        7,
                        17,
                        "Hohl",
                        113,
                        "Soja",
                        245 - larguraSp / 2,
                        "SP",
                        323,
                        "Clean",
                        386,
                        "CRA",
                        426,
                        "CDI+",
                        453,
                        "2,00%",
                        487,
                        "10,0",
                        510,
                        "100,0%")
                .linha(140, 7, 17, "TOTAL", 487, "10,0", 510, "100%");
        var linha = extrair(pdf).linhas().getFirst();
        assertThat(linha.devedor()).contains("Hohl");
        assertThat(linha.setor()).isEqualTo("Soja");
        assertThat(linha.regiao()).isEqualTo("SP");
        assertThat(linha.garantia()).isEqualTo("Clean");
        assertThat(linha.tipo()).contains("CRA");
    }

    @Test
    void notaDesenhadaDepoisDaCelulaNaMesmaLinhaSai() {
        // a caneta volta para a esquerda na mesma linha de base: trecho novo, que começa pelo marcador
        var pdf = comCabecalho()
                .linha(112, 7, devedor("Hohl", "10,0", "100,0%"))
                .em(300, 112, 6, "¹ Nota")
                .linha(140, 7, 17, "TOTAL", 487, "10,0", 510, "100%");
        assertThat(extrair(pdf).linhas().getFirst().garantia()).isEqualTo("Clean");
    }

    @Test
    void notaDesenhadaLogoDepoisDeUmaCelulaComVaoGrandeSai() {
        // a caneta avança mais que o tamanho da fonte: trecho novo, mesmo indo para a direita na mesma linha
        var pdf = comCabecalho()
                .linha(112, 7, 17, "Hohl", 116, "Grãos", 253, "MT", 323, "Clean")
                .em(360, 112, 6, "¹ Nota")
                .linha(112, 7, 400, "CRA", 426, "CDI+", 453, "2,00%", 487, "10,0", 510, "100,0%")
                .linha(140, 7, 17, "TOTAL", 487, "10,0", 510, "100%");
        assertThat(extrair(pdf).linhas().getFirst().garantia()).isEqualTo("Clean");
    }

    @Test
    void marcadorSobrescritoUmPoucoAcimaDaLinhaContinuaONoMesmoTrecho() {
        // "¹" desenhado 1,5 pt acima e o texto da nota logo depois, na linha de base: é o mesmo trecho, e sai inteiro
        var pdf = comCabecalho()
                .linha(112, 7, devedor("Hohl", "10,0", "100,0%"))
                .em(300, 110.5f, 6, "¹")
                .em(303.7f, 112, 6, "Nota")
                .linha(140, 7, 17, "TOTAL", 487, "10,0", 510, "100%");
        assertThat(extrair(pdf).linhas().getFirst().garantia()).isEqualTo("Clean");
    }

    @Test
    void notaNaLinhaDeBaixoQueContinuaParaADireitaSai() {
        // a nota começa logo depois do fim da célula de cima ("100,0%" termina perto de 526 pt), mas em outra
        // linha: trecho novo mesmo sem a caneta voltar
        var pdf = comCabecalho()
                .linha(124, 7, devedor("Packem", "10,0", "50,0%"))
                .linha(112, 7, devedor("Hohl", "10,0", "50,0%"))
                .em(530, 124, 6, "¹ Nota")
                .linha(140, 7, 17, "TOTAL", 487, "20,0", 510, "100%");
        assertThat(extrair(pdf).linhas())
                .extracting(RelatorioGerencial.Linha::indexador)
                .containsExactly("CDI+", "CDI+");
    }
}
