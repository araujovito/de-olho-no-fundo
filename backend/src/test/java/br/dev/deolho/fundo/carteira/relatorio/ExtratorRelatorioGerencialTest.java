package br.dev.deolho.fundo.carteira.relatorio;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.cda.LeitorCda;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static br.dev.deolho.fundo.carteira.relatorio.PerfilTabela.ITAU_ASSET_RURAL;
import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ExtratorRelatorioGerencialTest {
    private final ExtratorRelatorioGerencial extrator = new ExtratorRelatorioGerencial();

    // Colunas da página 1 (com "Taxa" no cabeçalho), como em set/2026
    private static final Object[] CAB1 = {17, "Devedor", 116, "Setor", 247, "Região", 322, "Garantia", 398, "Tipo",
            423, "Index", 454, "Taxa", 481, "R$", 491, "MM", 510, "%PL"};

    /** Página 2 em outra posição e sem a coluna "Taxa", como em dez/2025. */
    private static final Object[] CAB2 = {16, "Devedor", 89, "Setor", 218, "Região", 292, "Garantia", 369, "Tipo",
            402, "Index", 470, "R$", 481, "MM", 509, "%PL"};

    /**
     * As armadilhas dos relatórios reais, nos tamanhos medidos neles:
     * <ul>
     *   <li>página 1 como dez/2025: cabeçalho e linhas em 8 pt; a garantia longa da Packem em 6 pt na mesma
     *       linha de base, começando mais perto do cabeçalho "Região" que do "Garantia"; e uma região longa
     *       ("GO - MT - TO", como a da Comber) começando antes do cabeçalho "Região";</li>
     *   <li>página 2 como set/2026: cabeçalho em 8 pt e linhas em 6 pt, com as notas de rodapé também em 6 pt,
     *       desenhadas antes da tabela (como no PDF real) e por cima das linhas da Minerva e do caixa, a nota ¹
     *       começando antes do fim da palavra "Clean".</li>
     * </ul>
     */
    private static PdfDeTeste relatorioComArmadilhas(String total) {
        return new PdfDeTeste()
                .em(40, 60, 26, "Portfólio de investimentos")
                .linha(100, 8, CAB1)
                .linha(112, 8, 17, "Hohl", 116, "Máquinas", 155, "Agrícolas", 238, "GO - MT - TO", 323, "AF", 332, "Terras",
                        400, "CRA", 426, "USD+¹", 453, "2,50%", 487, "62,3", 510, "3,8%")
                .linha(124, 8, 17, "Packem", 116, "Insumos", 247, "SC", 400, "CRA", 426, "CDI+", 453, "4,90%",
                        487, "23,3", 510, "1,4%")
                .em(272, 123.5f, 6, "CF Contrato ToP + AF Máquinas + AF Ações")
                .em(480, 800, 7, "RURA1").em(480, 810, 7, "1") // rodapé da página
                .novaPagina()
                .linha(80, 8, CAB2)
                .em(308, 92, 6, "¹ As operações em USD+ possuem hedge na carteira para a taxa correspondente em CDI+")
                .em(288, 101.2f, 6, "² Sobre a parcela de caixa cujo instrumento é Over DI ou LFT, há incidência de IR")
                .linha(92, 6, 16, "Minerva", 89, "Frigorífico", 217, "Diversas", 298, "Clean", 369, "CRA", 403, "CDI+",
                        431, "1,50%", 475, "0,6", 508, "0,0%")
                .linha(104, 6, 89, "Caixa", 115, "Fiagro", 140, "Itaúba", 230, "-", 305, "-", 364, "FIAGRO",
                        400, "% CDI ²", 431, "91%", 475, "254,01", 508, "15,45%")
                .linha(116, 6, 369, "LFT", 380, "/", 384, "Over", 400, "/")
                .linha(124, 6, 89, "Caixa,", 113, "contas", 138, "a", 143, "pagar,", 165, "e", 170, "outros", 230, "-",
                        305, "-", 403, "%", 410, "CDI", 431, "100,0%", 475, "65,89", 508, "4,01%")
                .linha(132, 6, 369, "REPO")
                .linha(150, 8, 16, "TOTAL", 470, total, 508, "100%")
                .em(40, 200, 26, "Pipeline de Ativos")
                .linha(230, 6, 16, "Outubro/26", 89, "Etanol", 369, "CPR", 403, "CDI+", 431, "2,25%", 475, "50,0", 508, "3,0%");
    }

    @Test
    void remontaATabelaPelaPosicaoMesmoComAsArmadilhasDosRelatoriosReais() {
        var rel = extrator.extrair(relatorioComArmadilhas("406,1").bytes(), "sintetico", ITAU_ASSET_RURAL);

        assertThat(rel.linhas()).extracting(l -> l.devedor().orElse("(caixa)"))
                .containsExactly("Hohl", "Packem", "Minerva", "(caixa)", "(caixa)");
        assertThat(rel.totalMilhoes()).isEqualByComparingTo("406.1");
        assertThat(rel.linhasIncompletas()).isEmpty();

        var hohl = rel.linhas().get(0);
        assertThat(hohl.setor()).isEqualTo("Máquinas Agrícolas");
        assertThat(hohl.regiao()).isEqualTo("GO - MT - TO");
        assertThat(hohl.indexador()).isEqualTo("USD+"); // marcador no fim da célula não é nota

        var packem = rel.linhas().get(1);
        assertThat(packem.garantia()).isEqualTo("CF Contrato ToP + AF Máquinas + AF Ações");
        assertThat(packem.tipo()).contains("CRA");
        assertThat(packem.taxa()).isEqualByComparingTo("4.90");

        var minerva = rel.linhas().get(2);
        assertThat(minerva.garantia()).isEqualTo("Clean"); // a nota de rodapé não entrou nem se misturou
        assertThat(minerva.indexador()).isEqualTo("CDI+");
        assertThat(minerva.taxa()).isEqualByComparingTo("1.50"); // página sem "Taxa" no cabeçalho
        assertThat(minerva.valorMilhoes()).isEqualByComparingTo("0.6");
        assertThat(minerva.origem().pagina()).isEqualTo(2);

        var caixa = rel.linhas().get(3);
        assertThat(caixa.setor()).isEqualTo("Caixa Fiagro Itaúba");
        assertThat(caixa.tipo()).contains("FIAGRO");
        assertThat(caixa.indexador()).isEqualTo("%CDI");
        assertThat(caixa.valorMilhoes()).isEqualByComparingTo("254.01");

        var caixaOutros = rel.linhas().get(4);
        assertThat(caixaOutros.tipo()).isEmpty(); // "LFT / Over / REPO" está em outras linhas
        assertThat(caixaOutros.valorMilhoes()).isEqualByComparingTo("65.89");

        assertThat(rel.verificar(Optional.empty())).filteredOn(Verificacao::bloqueia).isEmpty();
    }

    @Test
    void aTabelaTerminaNoTotalEOPipelineNaoEntra() {
        var rel = extrator.extrair(relatorioComArmadilhas("406,1").bytes(), "sintetico", ITAU_ASSET_RURAL);
        assertThat(rel.linhas()).noneMatch(l -> l.tipoInformado().equals("CPR"));
        assertThat(rel.origemTotal().pagina()).isEqualTo(2);
    }

    @Test
    void linhaPerdidaNaLeituraAparecePelaSomaEBloqueia() {
        // total declarado com uma linha de R$ 23,3 mi a mais do que o PDF traz
        var rel = extrator.extrair(relatorioComArmadilhas("429,4").bytes(), "sintetico", ITAU_ASSET_RURAL);
        var verificacoes = rel.verificar(Optional.empty());
        assertThat(verificacoes).filteredOn(Verificacao::bloqueia).extracting(Verificacao::regra)
                .containsExactly("soma-contra-total");
        assertThatThrownBy(() -> Verificacao.exigir("sintetico", verificacoes)).isInstanceOf(DocumentoRecusado.class);
    }

    @Test
    void percentualQueNaoBateComOValorViraDivergenciaInformativa() {
        var pdf = new PdfDeTeste()
                .linha(100, 8, CAB1)
                .linha(112, 7, 17, "Leal", 116, "Produtor", 253, "BA", 323, "AF", 332, "Terras", 400, "CRA", 426, "CDI+",
                        453, "4,75%", 487, "19,4", 510, "1,7%")
                .linha(124, 7, 17, "Outro", 116, "Algodão", 253, "MT", 323, "Clean", 400, "CRA", 426, "CDI+",
                        453, "3,00%", 482, "1.625,7", 510, "98,8%")
                .linha(140, 7, 17, "TOTAL", 482, "1.645,1", 510, "100%")
                .bytes();
        var rel = extrator.extrair(pdf, "sintetico", ITAU_ASSET_RURAL);
        assertThat(rel.linhas().get(1).valorMilhoes()).isEqualByComparingTo("1625.7");
        var divergencias = rel.verificar(Optional.empty()).stream().filter(v -> !v.aprovada()).toList();
        assertThat(divergencias).singleElement().satisfies(v -> {
            assertThat(v.regra()).isEqualTo("percentual-coerente");
            assertThat(v.bloqueia()).isFalse();
            assertThat(v.detalhe()).contains("Leal", "1.18%", "1.7%");
        });
    }

    @Test
    void semLinhaDeTotalODocumentoEhRecusado() {
        var pdf = new PdfDeTeste().linha(100, 8, CAB1)
                .linha(112, 7, 17, "Hohl", 116, "Máquinas", 253, "GO", 323, "Clean", 400, "CRA", 426, "CDI+",
                        453, "2,50%", 487, "62,3", 510, "3,8%").bytes();
        assertThatThrownBy(() -> extrator.extrair(pdf, "sintetico", ITAU_ASSET_RURAL))
                .isInstanceOf(DocumentoRecusado.class).hasMessageContaining("linha de total não encontrada");
    }

    @Test
    void arquivoQueNaoEhPdfEhRecusado() {
        assertThatThrownBy(() -> extrator.extrair("não é pdf".getBytes(), "x", ITAU_ASSET_RURAL))
                .isInstanceOf(DocumentoRecusado.class).hasMessageContaining("PDF ilegível");
    }

    /**
     * Cinco relatórios oficiais do RURA11, se estiverem em {@code FUNDO_FIXTURES} ({@code relatorio-AAAA-MM.pdf},
     * com a CDA do mesmo mês quando houver). Os números esperados foram contados à parte, por outra ferramenta
     * ({@code pdftotext}), e não pelo código sob teste.
     */
    @Test
    @Tag("documentos-oficiais")
    void confereOsRelatoriosOficiaisSeDisponiveis() throws IOException {
        var dir = System.getenv("FUNDO_FIXTURES");
        assumeTrue(dir != null && !dir.isBlank(), "Relatórios oficiais locais são opcionais");
        record Esperado(String mes, int linhas, String total) {}
        for (var e : List.of(new Esperado("2025-12", 69, "1649.3"), new Esperado("2026-03", 68, "1651.4"),
                new Esperado("2026-06", 69, "1650.5"), new Esperado("2026-09", 71, "1645.1"),
                new Esperado("2026-10", 73, "1637.5"))) {
            var pdf = Path.of(dir, "relatorio-" + e.mes() + ".pdf");
            var cda = Path.of(dir, "cda-" + e.mes() + ".xml");
            var rel = extrator.extrair(Files.readAllBytes(pdf), pdf.toString(), ITAU_ASSET_RURAL);
            Optional<BigDecimal> pl = Files.exists(cda)
                    ? Optional.of(new LeitorCda().ler(Files.readAllBytes(cda), cda.toString()).patrimonioLiquido())
                    : Optional.empty();
            var verificacoes = rel.verificar(pl);
            assertThat(rel.linhas()).as(e.mes()).hasSize(e.linhas());
            assertThat(rel.totalMilhoes()).as(e.mes()).isEqualByComparingTo(e.total());
            assertThat(verificacoes).as(e.mes()).filteredOn(Verificacao::bloqueia).isEmpty();
            pl.ifPresent(x -> assertThat(verificacoes).as(e.mes())
                    .anySatisfy(v -> assertThat(v.regra() + v.aprovada()).isEqualTo("total-contra-pl-da-cdatrue")));
            if (e.mes().equals("2026-09"))
                assertThat(verificacoes).filteredOn(v -> !v.aprovada()).extracting(Verificacao::detalhe)
                        .anySatisfy(d -> assertThat(d).startsWith("Leal"));
        }
    }
}
