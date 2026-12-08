package br.dev.deolho.fundo.carteira.demonstracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.demonstracao.DemonstracaoFinanceira.EstadoGarantia;
import br.dev.deolho.fundo.carteira.demonstracao.DemonstracaoFinanceira.TipoTitulo;
import br.dev.deolho.fundo.carteira.demonstracao.DemonstracaoFinanceira.Titulo;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A DF de 30/06/2026 do RURA11 (Fundos.NET 1329258, 64 páginas) lida pelo extrator de produção e conferida por amostra
 * contra o PDF: as linhas da tabela abaixo foram lidas à mão nas páginas indicadas. Roda só com {@code df-2026-06.pdf}
 * em {@code FUNDO_FIXTURES}; o documento não fica no repositório.
 */
class DemonstracaoFinanceiraOficialTest {
    private static final LocalDate JUN26 = LocalDate.of(2026, 6, 30);
    private static final LocalDate JUN25 = LocalDate.of(2025, 6, 30);
    private static DemonstracaoFinanceira df;

    @BeforeAll
    static void ler() throws Exception {
        var dir = System.getenv("FUNDO_FIXTURES");
        if (dir == null || dir.isBlank()) return;
        var pdf = Path.of(dir, "df-2026-06.pdf");
        if (!Files.exists(pdf)) return;
        df = new ExtratorDemonstracaoFinanceira().extrair(Files.readAllBytes(pdf));
    }

    private static Titulo titulo(String codigo) {
        return df.titulo(codigo).orElseThrow();
    }

    private static String impressos(Titulo t) {
        return t.valores().stream().map(v -> v.impresso()).collect(Collectors.joining(" "));
    }

    @Test
    void todasAsVerificacoesAprovadas() {
        assumeTrue(df != null, "DF de jun/2026 é opcional");
        // a única divergência é a tabela de CPR (nota 5(c), uma linha), que a DF imprime sem linha Total
        assertThat(df.verificacoes()).noneMatch(Verificacao::bloqueia);
        assertThat(df.verificacoes())
                .filteredOn(v -> !v.aprovada())
                .extracting(Verificacao::regra, Verificacao::detalhe)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(
                        "tabela-sem-total", "tabelas sem linha Total, linhas não conferidas: [CPR (p. 21)]"));
        assertThat(df.cnpjFundo()).isEqualTo("42479593000160");
        assertThat(df.dataBase()).isEqualTo(JUN26);
        assertThat(df.exercicioAnterior()).isEqualTo(JUN25);
        assertThat(df.paginas()).isEqualTo(64);
        var porTipo = df.titulos().stream().collect(Collectors.groupingBy(Titulo::tipo, Collectors.counting()));
        assertThat(porTipo)
                .containsEntry(TipoTitulo.CRA, 67L)
                .containsEntry(TipoTitulo.CRI, 1L)
                .containsEntry(TipoTitulo.CPR, 1L);
        // 47 CRAs com saldo em 2026 (as linhas 48 a 67 só têm a coluna de 2025)
        assertThat(df.titulos().stream()
                        .filter(t -> t.valor(JUN26).orElseThrow().valorMil() != null))
                .hasSize(49);
        assertThat(df.titulos()).allMatch(t -> t.nota() != null);
    }

    @Test
    void amostraDaTabelaContraOPdf() {
        assumeTrue(df != null, "DF de jun/2026 é opcional");
        // p. 22, linha 1: a célula do emissor só tem "Canal Companhia de" no PDF
        var canal = titulo("CRA024002S4");
        assertThat(canal.numero()).isEqualTo(1);
        assertThat(canal.secao()).isEqualTo("5(d)");
        assertThat(canal.emissor()).isEqualTo("Canal Companhia de");
        assertThat(canal.devedor()).isEqualTo("Pessoa Física");
        assertThat(canal.vencimento()).isEqualTo(LocalDate.of(2030, 5, 6));
        assertThat(impressos(canal)).isEqualTo("72.218 60.033");
        assertThat(canal.origem().pagina()).isEqualTo(22);
        // p. 22, linha 7: três linhas de emissor e três de devedor
        var valeGrande = titulo("CRA02300I7L");
        assertThat(valeGrande.emissor()).isEqualTo("Eco Securitizadora de Direitos Creditórios do Agronegócio S.A.");
        assertThat(valeGrande.devedor()).isEqualTo("Vale Grande Indústria e Comércio de Alimentos S.A.");
        assertThat(valeGrande.garantia()).isEqualTo(EstadoGarantia.SEM_DETALHE);
        // p. 23, linha 29 (grafia da DF, não corrigida) e nota 29, p. 28
        var copagri = titulo("CRA022007KK");
        assertThat(copagri.numero()).isEqualTo(29);
        assertThat(copagri.emissor()).isEqualTo("Opea Securitizadora S.A.");
        assertThat(copagri.devedor()).isEqualTo("Copagri Comercial Paranaesnse Agrícola S.A.");
        assertThat(copagri.vencimento()).isEqualTo(LocalDate.of(2026, 11, 18));
        assertThat(impressos(copagri)).isEqualTo("12.305 12.305");
        assertThat(copagri.origem().pagina()).isEqualTo(23);
        assertThat(copagri.nota().pagina()).isEqualTo(28);
        assertThat(copagri.nota().garantias()).containsExactly("Aval", "Cessão Fiduciária");
        assertThat(copagri.nota().emitidoEm()).isEqualTo(LocalDate.of(2022, 11, 7));
        assertThat(copagri.nota().taxaAquisicao()).isEqualTo("CDI + 5,50%");
        // p. 23, linhas 31 e 32: a célula de quatro linhas da Tecnomyl não invade a da Dacalda
        assertThat(titulo("CRA02200AYH").devedor()).isEqualTo("Dacalda Açúcar e Álcool Ltda.");
        assertThat(titulo("CRA022008HL").devedor())
                .isEqualTo("Tecnomyl Brasil Distribuidora de Produtos Agrícolas Ltda.");
        // p. 24, linha 67: só a coluna de 2025
        var coruripe = titulo("CRA0190020E");
        assertThat(coruripe.numero()).isEqualTo(67);
        assertThat(coruripe.devedor()).isEqualTo("S.A. Usina Coruripe Açúcar e Álcool");
        assertThat(impressos(coruripe)).isEqualTo("- 884");
        assertThat(coruripe.valor(JUN26).orElseThrow().valorMil()).isNull();
        // nota 4(e), p. 18, e nota 5(c), p. 21
        var cri = titulo("22K1802248");
        assertThat(cri.tipo()).isEqualTo(TipoTitulo.CRI);
        assertThat(cri.secao()).isEqualTo("4(e)");
        assertThat(cri.devedor()).isEqualTo("Cibrafértil Companhia Brasileira de Fertilizantes");
        assertThat(cri.nota().taxaAquisicao()).isEqualTo("CDI + 4,90% a.a.");
        var cpr = titulo("26F00006801");
        assertThat(cpr.tipo()).isEqualTo(TipoTitulo.CPR);
        assertThat(cpr.secao()).isEqualTo("5(c)");
        assertThat(cpr.devedor()).isEqualTo("Vilas Boas");
        assertThat(cpr.nota().garantias()).containsExactly("Alienação Fiduciária de Terras");
        assertThat(impressos(cpr)).isEqualTo("20.437 -");
        // notas 9 e 34
        assertThat(titulo("CRA026001JL").garantia()).isEqualTo(EstadoGarantia.SEM_GARANTIA_DECLARADA);
        assertThat(titulo("CRA026001JL").nota().taxaAquisicao()).isEqualTo("106,50% do CDI");
        assertThat(titulo("CRA02500C1D").nota().taxaAquisicao()).isEqualTo("pré-fixada 14,08%");
    }

    @Test
    void provisoesDaNota21() {
        assumeTrue(df != null, "DF de jun/2026 é opcional");
        assertThat(df.provisoes()).hasSize(2);
        var a = df.provisoes().get(0);
        assertThat(a.nota()).isEqualTo(21);
        assertThat(a.pagina()).isEqualTo(61);
        assertThat(a.totalMil()).isEqualByComparingTo("15285");
        assertThat(a.codigos()).containsExactly("4JATOMZ4", "CRA02300GTM");
        assertThat(a.percentual()).isEqualByComparingTo("95.24");
        var b = df.provisoes().get(1);
        assertThat(b.totalMil()).isEqualByComparingTo("48160");
        assertThat(b.codigos()).containsExactly("CRA023006BT", "CRA024002S4", "CRA0240058Y", "CRA022007KK");
        assertThat(b.subitens()).extracting(s -> s.rotulo()).containsExactly("b.1", "b.2", "b.3", "b.4");
        assertThat(b.subitens()).extracting(s -> s.pagina()).containsOnly(62);
        assertThat(b.subitem("CRA024002S4").orElseThrow().percentual()).isEqualByComparingTo("20");
        assertThat(b.subitens().stream().filter(s -> s.percentual() != null)).hasSize(1);
        assertThat(b.subitem("CRA022007KK").orElseThrow().texto()).contains("O ativo encontra-se inadimplente");
    }
}
