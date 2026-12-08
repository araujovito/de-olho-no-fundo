package br.dev.deolho.fundo.carteira.demonstracao;

import static org.assertj.core.api.Assertions.assertThat;

import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.demonstracao.ExtratorDemonstracaoFinanceira.Linha;
import br.dev.deolho.fundo.carteira.relatorio.PalavraPdf;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Regras de geometria do extrator com palavras posicionadas à mão (sem PDF): agrupamento em linhas, recorte do
 * cabeçalho da página, distribuição das células de várias linhas e colunas de valor.
 */
class ExtratorGeometriaTest {
    private static final float F = 8;

    /** Palavras de uma linha, a partir de x, com 5 pontos por caractere e 4 de espaço. */
    private static List<PalavraPdf> linha(int pagina, float base, float x, String texto) {
        var lista = new ArrayList<PalavraPdf>();
        for (var t : texto.split(" ")) {
            float x1 = x + 5 * t.length();
            lista.add(new PalavraPdf(t, pagina, 0, x, x1, base - F, base, F));
            x = x1 + 4;
        }
        return lista;
    }

    private static PalavraPdf em(int pagina, float base, float centro, String texto) {
        float meia = 2.5f * texto.length();
        return new PalavraPdf(texto, pagina, 0, centro - meia, centro + meia, base - F, base, F);
    }

    private static Linha ancora(float base) {
        return new Linha(1, base, List.of(em(1, base, 20, "1")));
    }

    private static List<String> textos(List<List<PalavraPdf>> celulas) {
        return celulas.stream()
                .map(c -> c.isEmpty() ? "" : ExtratorDemonstracaoFinanceira.Tabelas.celula(c))
                .toList();
    }

    @Test
    void agrupaPorLinhaDeBaseComToleranciaDaFonte() {
        var palavras = new ArrayList<PalavraPdf>();
        palavras.add(em(1, 102.3f, 60, "B"));
        palavras.add(em(1, 100, 30, "A"));
        palavras.add(em(1, 102.35f, 90, "C"));
        palavras.add(em(1, 110, 30, "D"));
        var linhas = ExtratorDemonstracaoFinanceira.linhas(palavras);
        assertThat(linhas).extracting(Linha::texto).containsExactly("A B C", "D");
        assertThat(linhas.getFirst().base()).isEqualTo(100f);
        // tolerância de 0,3 × fonte 8 = 2,4 pontos, medida a partir da primeira palavra da linha
        var limite = ExtratorDemonstracaoFinanceira.linhas(List.of(em(1, 100, 30, "A"), em(1, 102.39f, 60, "B")));
        assertThat(limite).hasSize(1);
        var fora = ExtratorDemonstracaoFinanceira.linhas(List.of(em(1, 100, 30, "A"), em(1, 102.6f, 60, "B")));
        assertThat(fora).hasSize(2);
    }

    @Test
    void corpoSemCabecalhoRepetidoNemEnvelope() {
        var linhas = new ArrayList<Linha>();
        for (int i = 0; i < 20; i++)
            linhas.add(new Linha(1, 10 * i, linha(1, 10 * i, 10, i == 2 ? "(Em milhares de reais)" : "linha " + i)));
        linhas.set(5, new Linha(1, 50, linha(1, 50, 10, "Docusign Envelope ID: X")));
        var corpo = ExtratorDemonstracaoFinanceira.corpo(linhas);
        assertThat(corpo.getFirst().texto()).isEqualTo("linha 3");
        assertThat(corpo).hasSize(16).noneMatch(l -> l.texto().startsWith("Docusign"));
        // depois da 15ª linha não é mais cabeçalho
        linhas.set(15, new Linha(1, 150, linha(1, 150, 10, "(Em milhares de reais)")));
        linhas.set(14, new Linha(1, 140, linha(1, 140, 10, "(Em milhares de reais)")));
        assertThat(ExtratorDemonstracaoFinanceira.corpo(linhas).getFirst().texto())
                .isEqualTo("(Em milhares de reais)");
        var semCabecalho = List.of(new Linha(1, 10, linha(1, 10, 10, "texto")));
        assertThat(ExtratorDemonstracaoFinanceira.corpo(semCabecalho)).hasSize(1);
    }

    @Test
    void celulaCentradaNaPropriaAncora() {
        var ancoras = List.of(ancora(100), ancora(130), ancora(160));
        var coluna = new ArrayList<PalavraPdf>();
        coluna.add(em(1, 90, 100, "acima"));
        coluna.add(em(1, 100, 100, "um"));
        coluna.add(em(1, 110, 100, "um-b"));
        // quatro linhas centradas em 130: a primeira (115) está mais perto de 100 do que de 130
        coluna.add(em(1, 115, 100, "dois-a"));
        coluna.add(em(1, 125, 100, "dois-b"));
        coluna.add(em(1, 135, 100, "dois-c"));
        coluna.add(em(1, 145, 100, "dois-d"));
        coluna.add(em(1, 170, 100, "abaixo"));
        var celulas = ExtratorDemonstracaoFinanceira.Tabelas.distribuir(ancoras, coluna);
        assertThat(textos(celulas)).containsExactly("acima um um-b", "dois-a dois-b dois-c dois-d", "abaixo");
    }

    @Test
    void ancoraSemTextoNaColunaFicaVazia() {
        var ancoras = List.of(ancora(100), ancora(120));
        var celulas = ExtratorDemonstracaoFinanceira.Tabelas.distribuir(ancoras, List.of(em(1, 121, 100, "b")));
        assertThat(textos(celulas)).containsExactly("", "b");
        assertThat(ExtratorDemonstracaoFinanceira.Tabelas.celula(List.of())).isNull();
        // uma linha só, no meio do vão, fica com a de cima se a deixa menos descentrada
        var meio = ExtratorDemonstracaoFinanceira.Tabelas.distribuir(
                ancoras, List.of(em(1, 100, 100, "a"), em(1, 108, 100, "x"), em(1, 120, 100, "b")));
        assertThat(textos(meio)).containsExactly("a", "x b");
        var vazio = ExtratorDemonstracaoFinanceira.Tabelas.distribuir(
                ancoras, List.of(em(1, 109, 100, "x"), em(1, 120, 100, "b")));
        assertThat(textos(vazio)).containsExactly("", "x b");
    }

    /** Uma DF mínima montada palavra a palavra. */
    private static List<List<PalavraPdf>> df(List<List<PalavraPdf>> extras) {
        var p = new ArrayList<PalavraPdf>();
        p.addAll(linha(1, 20, 10, "Em 30 de junho de 2026 e 2025"));
        p.addAll(linha(1, 30, 10, "CNPJ: 42.479.593/0001-60"));
        p.addAll(linha(1, 40, 10, "5. Composição"));
        p.addAll(linha(1, 50, 10, "(d) CRA"));
        // cabeçalho: Título 30-55, Emissor 100-135, Rating 170-200, Devedor 230-265, Código 300-330,
        // Vencimento 360-410, anos 460-480 e 520-540
        p.add(new PalavraPdf("Título", 1, 0, 30, 55, 52, 60, F));
        p.add(new PalavraPdf("Emissor", 1, 0, 100, 135, 52, 60, F));
        p.add(new PalavraPdf("Rating", 1, 0, 170, 200, 52, 60, F));
        p.add(new PalavraPdf("Devedor", 1, 0, 230, 265, 52, 60, F));
        p.add(new PalavraPdf("Código", 1, 0, 300, 330, 52, 60, F));
        p.add(new PalavraPdf("Vencimento", 1, 0, 360, 410, 52, 60, F));
        p.add(new PalavraPdf("2026", 1, 0, 460, 480, 52, 60, F));
        p.add(new PalavraPdf("2025", 1, 0, 520, 540, 52, 60, F));
        for (var e : extras) p.addAll(e);
        return List.of(p);
    }

    private static List<PalavraPdf> titulo(float base, String n, String codigo, String venc, String... valores) {
        return titulo("CRA", base, n, codigo, venc, valores);
    }

    /** O cabeçalho da tabela na altura {@code base}, com as mesmas colunas do de {@link #df}. */
    private static List<PalavraPdf> cabecalho(float base) {
        var p = new ArrayList<PalavraPdf>();
        float y0 = base - F;
        p.add(new PalavraPdf("Título", 1, 0, 30, 55, y0, base, F));
        p.add(new PalavraPdf("Emissor", 1, 0, 100, 135, y0, base, F));
        p.add(new PalavraPdf("Rating", 1, 0, 170, 200, y0, base, F));
        p.add(new PalavraPdf("Devedor", 1, 0, 230, 265, y0, base, F));
        p.add(new PalavraPdf("Código", 1, 0, 300, 330, y0, base, F));
        p.add(new PalavraPdf("Vencimento", 1, 0, 360, 410, y0, base, F));
        p.add(new PalavraPdf("2026", 1, 0, 460, 480, y0, base, F));
        p.add(new PalavraPdf("2025", 1, 0, 520, 540, y0, base, F));
        return p;
    }

    /** Linha "Total" com os valores alinhados à direita das colunas 2026 e 2025. */
    private static List<PalavraPdf> total(float base, String v2026, String v2025) {
        var l = new ArrayList<>(linha(1, base, 30, "Total"));
        l.add(new PalavraPdf(v2026, 1, 0, 480 - 5 * v2026.length(), 480, base - F, base, F));
        l.add(new PalavraPdf(v2025, 1, 0, 540 - 5 * v2025.length(), 540, base - F, base, F));
        return l;
    }

    private static List<PalavraPdf> titulo(
            String tipo, float base, String n, String codigo, String venc, String... valores) {
        var l = new ArrayList<PalavraPdf>();
        l.add(em(1, base, 20, n));
        l.add(em(1, base, 42, tipo));
        l.add(em(1, base, 117, "Emissora"));
        l.add(em(1, base, 247, "Devedora"));
        l.add(em(1, base, 312, codigo));
        l.add(em(1, base, 385, venc));
        // valores alinhados à direita da coluna do ano
        float[] direita = {480, 540};
        for (int i = 0; i < valores.length; i++)
            if (valores[i] != null) {
                float largura = 5 * valores[i].length();
                l.add(new PalavraPdf(valores[i], 1, 0, direita[i] - largura, direita[i], base - F, base, F));
            }
        return l;
    }

    private static Verificacao regra(DemonstracaoFinanceira df, String regra) {
        return df.verificacoes().stream()
                .filter(v -> v.regra().equals(regra))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void valorVaiParaAColunaDoAnoMaisProxima() {
        var df = new ExtratorDemonstracaoFinanceira()
                .extrair(df(List.of(
                        titulo(70, "1", "CRA0000001A", "01/01/2030", "10", "20"),
                        titulo(80, "2", "CRA0000002A", "01/01/2031", null, "1.000"),
                        titulo(90, "3", "CRA0000003A", "01/01/2032", "7", null),
                        linha(1, 100, 30, "Total"),
                        List.of(
                                new PalavraPdf("17", 1, 0, 470, 480, 92, 100, F),
                                new PalavraPdf("1.020", 1, 0, 515, 540, 92, 100, F)),
                        linha(1, 110, 10, "(*) nota de rodapé"))));
        assertThat(df.titulos()).hasSize(3);
        assertThat(df.titulos().get(0).secao()).isEqualTo("5(d)");
        assertThat(df.titulos().get(0).emissor()).isEqualTo("Emissora");
        assertThat(df.titulos().get(0).devedor()).isEqualTo("Devedora");
        assertThat(df.titulos().get(0).valores()).extracting(v -> v.impresso()).containsExactly("10", "20");
        assertThat(df.titulos().get(1).valores()).extracting(v -> v.impresso()).containsExactly("1.000");
        assertThat(df.titulos().get(2).valores()).extracting(v -> v.impresso()).containsExactly("7");
        assertThat(df.verificacoes()).noneMatch(Verificacao::bloqueia);
        assertThat(regra(df, "total-cra-2026-06-30").detalhe())
                .isEqualTo("soma das linhas 17 = 17; total impresso 17 (R$ mil)");
        assertThat(regra(df, "provisao-da-tabela-na-nota").aprovada()).isTrue();
    }

    @Test
    void linhaSemNumeroOuForaDaColunaNaoEhTitulo() {
        var semNumero = new ArrayList<>(titulo(70, "1", "CRA0000001A", "01/01/2030", "10", "20"));
        semNumero.removeFirst();
        var tipoForaDaColuna = new ArrayList<>(titulo(80, "2", "CRA0000002A", "01/01/2030", "10", "20"));
        tipoForaDaColuna.set(1, em(1, 80, 90, "CRA"));
        var numeroDepois = new ArrayList<>(titulo(90, "3", "CRA0000003A", "01/01/2030", "10", "20"));
        numeroDepois.set(0, em(1, 90, 44, "3"));
        var df = new ExtratorDemonstracaoFinanceira()
                .extrair(df(List.of(
                        semNumero,
                        tipoForaDaColuna,
                        numeroDepois,
                        titulo(100, "4", "CRA0000004A", "01/01/2030", "10", "20"))));
        assertThat(df.titulos()).extracting(t -> t.numero()).containsExactly(4);
    }

    @Test
    void semCodigoNemVencimentoRecusa() {
        var semCodigo = new ArrayList<>(titulo(70, "1", "CRA0000001A", "data", "10", "20"));
        semCodigo.remove(4);
        var df = new ExtratorDemonstracaoFinanceira().extrair(df(List.of(semCodigo)));
        var t = df.titulos().getFirst();
        assertThat(t.codigo()).isNull();
        assertThat(t.vencimento()).isNull();
        assertThat(t.vencimentoImpresso()).isNull();
        assertThat(regra(df, "codigo-de-cada-titulo").detalhe()).isEqualTo("ilegíveis: [CRA 1 (null)]; repetidos: []");
        assertThat(regra(df, "vencimento-de-cada-titulo").detalhe()).isEqualTo("sem data: [CRA 1]");
        assertThat(regra(df, "vencimento-de-cada-titulo").bloqueia()).isTrue();
    }

    @Test
    void provisaoDaTabelaSemItemNaNota() {
        var df = new ExtratorDemonstracaoFinanceira()
                .extrair(df(List.of(
                        titulo(70, "1", "CRA0000001A", "01/01/2030", "10", "20"),
                        linha(1, 80, 30, "Provisão para perdas"),
                        List.of(
                                new PalavraPdf("(3)", 1, 0, 465, 480, 72, 80, F),
                                new PalavraPdf("-", 1, 0, 535, 540, 72, 80, F)),
                        linha(1, 90, 30, "Total"),
                        List.of(new PalavraPdf("7", 1, 0, 475, 480, 82, 90, F)))));
        var v = regra(df, "provisao-da-tabela-na-nota");
        assertThat(v.aprovada()).isFalse();
        assertThat(v.bloqueia()).isFalse();
        assertThat(v.detalhe()).isEqualTo("provisão da tabela sem item de mesmo montante na nota: [CRA -3]");
        assertThat(regra(df, "total-cra-2026-06-30").detalhe())
                .isEqualTo("soma das linhas 10 + provisão -3 = 7; total impresso 7 (R$ mil)");
        assertThat(df.verificacoes())
                .filteredOn(x -> x.regra().startsWith("total-"))
                .hasSize(1);
    }

    @Test
    void totalDeUmaTabelaSemRodapeNaoLevaOTotalDaTabelaSeguinte() {
        // CPR fechando em Total, sem "(*)", e logo abaixo, na mesma página, a tabela de CRA com o total dela
        var df = new ExtratorDemonstracaoFinanceira()
                .extrair(df(List.of(
                        titulo("CPR", 70, "1", "CPR0000001A", "01/01/2030", "10", "20"),
                        total(80, "10", "20"),
                        cabecalho(100),
                        titulo(110, "2", "CRA0000002A", "01/01/2031", "300", "400"),
                        titulo(120, "3", "CRA0000003A", "01/01/2032", "5", "6"),
                        total(130, "305", "406"))));
        assertThat(df.titulos()).extracting(t -> t.tipo().name()).containsExactly("CPR", "CRA", "CRA");
        assertThat(regra(df, "total-cpr-2026-06-30").detalhe())
                .isEqualTo("soma das linhas 10 = 10; total impresso 10 (R$ mil)");
        assertThat(regra(df, "total-cpr-2025-06-30").detalhe())
                .isEqualTo("soma das linhas 20 = 20; total impresso 20 (R$ mil)");
        assertThat(regra(df, "total-cra-2026-06-30").detalhe())
                .isEqualTo("soma das linhas 305 = 305; total impresso 305 (R$ mil)");
        assertThat(df.verificacoes()).noneMatch(Verificacao::bloqueia);
    }

    @Test
    void duasTabelasDoMesmoTipoConferemCadaUmaComOProprioTotal() {
        // duas tabelas de CRA (por exemplo, em notas diferentes), cada uma com o seu Total
        var df = new ExtratorDemonstracaoFinanceira()
                .extrair(df(List.of(
                        titulo(70, "1", "CRA0000001A", "01/01/2030", "10", "20"),
                        linha(1, 80, 30, "Provisão para perdas"),
                        List.of(new PalavraPdf("(4)", 1, 0, 465, 480, 72, 80, F)),
                        total(90, "6", "20"),
                        cabecalho(110),
                        titulo(120, "2", "CRA0000002A", "01/01/2031", "300", "400"),
                        titulo(130, "3", "CRA0000003A", "01/01/2032", "5", "6"),
                        total(140, "305", "406"))));
        assertThat(regra(df, "total-cra-2026-06-30").detalhe())
                .isEqualTo("soma das linhas 10 + provisão -4 = 6; total impresso 6 (R$ mil)");
        assertThat(regra(df, "total-cra-2025-06-30").detalhe())
                .isEqualTo("soma das linhas 20 = 20; total impresso 20 (R$ mil)");
        // a provisão da primeira tabela não entra na conta da segunda
        assertThat(regra(df, "total-cra-2-2026-06-30").detalhe())
                .isEqualTo("soma das linhas 305 = 305; total impresso 305 (R$ mil)");
        assertThat(regra(df, "total-cra-2-2025-06-30").aprovada()).isTrue();
        assertThat(df.verificacoes()).noneMatch(Verificacao::bloqueia);
        assertThat(regra(df, "provisao-da-tabela-na-nota").detalhe())
                .isEqualTo("provisão da tabela sem item de mesmo montante na nota: [CRA -4]");
    }

    /** As palavras, levadas para a página 2 (mesma posição). */
    private static List<PalavraPdf> naPagina2(List<PalavraPdf> palavras) {
        return palavras.stream()
                .map(p -> new PalavraPdf(
                        p.texto(), 2, p.trecho(), p.x0(), p.x1(), p.topo(), p.linhaBase(), p.tamanhoFonte()))
                .toList();
    }

    /** A DF mínima de {@link #df} com uma segunda página, sem o cabeçalho repetido da página (o corpo começa nela). */
    private static List<List<PalavraPdf>> df(List<List<PalavraPdf>> pagina1, List<List<PalavraPdf>> pagina2) {
        var paginas = new ArrayList<>(df(pagina1));
        var p2 = new ArrayList<PalavraPdf>();
        for (var e : pagina2) p2.addAll(naPagina2(e));
        paginas.add(p2);
        return paginas;
    }

    @Test
    void tabelaMistaQueContinuaNaPaginaSeguinteEhUmaSo() {
        // CRA na página 1 sem Total; a página 2 começa pelo cabeçalho repetido e segue com um CRI: é a mesma tabela,
        // e o Total da página 2 soma as duas partes
        var df = new ExtratorDemonstracaoFinanceira()
                .extrair(df(
                        List.of(titulo(70, "1", "CRA0000001A", "01/01/2030", "10", "20")),
                        List.of(
                                cabecalho(50),
                                titulo("CRI", 60, "2", "CRI0000002A", "01/01/2031", "300", "400"),
                                total(70, "310", "420"))));
        assertThat(df.titulos()).extracting(t -> t.tipo().name()).containsExactly("CRA", "CRI");
        assertThat(regra(df, "total-cra-2026-06-30").detalhe())
                .isEqualTo("soma das linhas 310 = 310; total impresso 310 (R$ mil)");
        assertThat(regra(df, "total-cra-2025-06-30").aprovada()).isTrue();
        assertThat(df.verificacoes()).noneMatch(v -> v.regra().startsWith("total-cri"));
        assertThat(regra(df, "tabela-sem-total").aprovada()).isTrue();
        assertThat(regra(df, "tabela-sem-total").detalhe()).isEqualTo("cada tabela fecha numa linha Total");
        assertThat(df.verificacoes()).noneMatch(Verificacao::bloqueia);
    }

    @Test
    void tabelaSemTotalFicaRegistradaENaoContinuaNaTabelaSeguinte() {
        // CPR sem Total e com nota de rodapé; a tabela da página seguinte não vem logo depois dela: é outra
        var separada = new ExtratorDemonstracaoFinanceira()
                .extrair(df(
                        List.of(
                                titulo("CPR", 70, "1", "CPR0000001A", "01/01/2030", "5", "6"),
                                linha(1, 80, 10, "(*) Os CPR não foram objeto de análise de classificação de risco.")),
                        List.of(
                                cabecalho(50),
                                titulo(60, "2", "CRA0000002A", "01/01/2031", "7", "8"),
                                total(70, "7", "8"))));
        assertThat(regra(separada, "total-cra-2026-06-30").detalhe())
                .isEqualTo("soma das linhas 7 = 7; total impresso 7 (R$ mil)");
        var v = regra(separada, "tabela-sem-total");
        assertThat(v.aprovada()).isFalse();
        assertThat(v.bloqueia()).isFalse();
        assertThat(v.detalhe()).isEqualTo("tabelas sem linha Total, linhas não conferidas: [CPR (p. 1)]");
        // cabeçalho repetido na mesma página, depois de uma tabela sem Total: também é outra tabela
        var mesmaPagina = new ExtratorDemonstracaoFinanceira()
                .extrair(df(List.of(
                        titulo(70, "1", "CRA0000001A", "01/01/2030", "10", "20"),
                        cabecalho(90),
                        titulo(100, "2", "CRA0000002A", "01/01/2031", "300", "400"),
                        total(110, "300", "400"))));
        assertThat(regra(mesmaPagina, "total-cra-2026-06-30").detalhe())
                .isEqualTo("soma das linhas 300 = 300; total impresso 300 (R$ mil)");
        assertThat(regra(mesmaPagina, "tabela-sem-total").detalhe())
                .isEqualTo("tabelas sem linha Total, linhas não conferidas: [CRA (p. 1)]");
        // tabela fechada não continua, mesmo com o cabeçalho logo no início da página seguinte
        var fechada = new ExtratorDemonstracaoFinanceira()
                .extrair(df(
                        List.of(titulo(70, "1", "CRA0000001A", "01/01/2030", "10", "20"), total(80, "10", "20")),
                        List.of(
                                cabecalho(50),
                                titulo(60, "2", "CRA0000002A", "01/01/2031", "7", "8"),
                                total(70, "7", "8"))));
        assertThat(regra(fechada, "total-cra-2-2026-06-30").detalhe())
                .isEqualTo("soma das linhas 7 = 7; total impresso 7 (R$ mil)");
        assertThat(regra(fechada, "tabela-sem-total").aprovada()).isTrue();
        assertThat(fechada.verificacoes()).noneMatch(Verificacao::bloqueia);
    }

    @Test
    void fechamentoVaiAteALinhaQueNaoEhProvisaoNemTotalNoCabecalhoNoRodapeOuNaPagina() {
        var corpo = new ArrayList<Linha>();
        corpo.add(new Linha(1, 10, linha(1, 10, 30, "Provisão para perdas")));
        corpo.add(new Linha(1, 20, linha(1, 20, 30, "Total 1")));
        corpo.add(new Linha(1, 30, linha(1, 30, 30, "Provisão para perdas")));
        corpo.add(new Linha(1, 40, linha(1, 40, 30, "Total 2")));
        corpo.add(new Linha(1, 50, linha(1, 50, 30, "1 CRA0000009A texto que já não é rodapé")));
        assertThat(ExtratorDemonstracaoFinanceira.Tabelas.fechamento(corpo, 0, 1))
                .isEqualTo(4);
        var cabecalho = new ArrayList<Linha>(List.of(corpo.getFirst()));
        cabecalho.add(new Linha(1, 20, linha(1, 20, 30, "Título Emissor Devedor Vencimento")));
        assertThat(ExtratorDemonstracaoFinanceira.Tabelas.fechamento(cabecalho, 0, 1))
                .isEqualTo(1);
        var rodape = new ArrayList<Linha>(List.of(corpo.getFirst()));
        rodape.add(new Linha(1, 20, linha(1, 20, 30, "(*) nota")));
        assertThat(ExtratorDemonstracaoFinanceira.Tabelas.fechamento(rodape, 0, 1))
                .isEqualTo(1);
        var outraPagina = new ArrayList<Linha>(List.of(corpo.getFirst()));
        outraPagina.add(new Linha(2, 20, linha(2, 20, 30, "Total 3")));
        assertThat(ExtratorDemonstracaoFinanceira.Tabelas.fechamento(outraPagina, 0, 1))
                .isEqualTo(1);
        assertThat(ExtratorDemonstracaoFinanceira.Tabelas.fechamento(corpo, 4, 1))
                .isEqualTo(4);
    }

    /** Uma linha "Provisão para perdas" com os valores nas colunas de 2026 e 2025. */
    private static List<PalavraPdf> provisao(float base, String v2026, String v2025) {
        var l = new ArrayList<>(linha(1, base, 30, "Provisão para perdas"));
        l.add(new PalavraPdf(v2026, 1, 0, 480 - 5 * v2026.length(), 480, base - F, base, F));
        l.add(new PalavraPdf(v2025, 1, 0, 540 - 5 * v2025.length(), 540, base - F, base, F));
        return l;
    }

    @Test
    void rodapeComTotalBrutoProvisaoETotalLiquidoConfereOsDois() {
        // Total bruto, provisão e Total líquido: soma = bruto e bruto + provisão = líquido
        var df = new ExtratorDemonstracaoFinanceira()
                .extrair(df(List.of(
                        titulo(70, "1", "CRA0000001A", "01/01/2030", "300", "400"),
                        titulo(80, "2", "CRA0000002A", "01/01/2031", "10", "20"),
                        total(90, "310", "420"),
                        provisao(100, "(10)", "(20)"),
                        total(110, "300", "400"))));
        assertThat(regra(df, "total-cra-2026-06-30").detalhe())
                .isEqualTo("soma das linhas 310 = 310; total impresso 310 (R$ mil)");
        assertThat(regra(df, "total-liquido-cra-2026-06-30").detalhe())
                .isEqualTo("total bruto 310 + provisão -10 = 300; total líquido impresso 300 (R$ mil)");
        assertThat(regra(df, "total-liquido-cra-2025-06-30").aprovada()).isTrue();
        assertThat(df.verificacoes()).noneMatch(Verificacao::bloqueia);
        // líquido que não fecha com bruto menos provisão: recusa
        var errado = new ExtratorDemonstracaoFinanceira()
                .extrair(df(List.of(
                        titulo(70, "1", "CRA0000001A", "01/01/2030", "300", "400"),
                        total(90, "300", "400"),
                        provisao(100, "(10)", "(20)"),
                        total(110, "299", "380"))));
        assertThat(regra(errado, "total-cra-2026-06-30").aprovada()).isTrue();
        var v = regra(errado, "total-liquido-cra-2026-06-30");
        assertThat(v.bloqueia()).isTrue();
        assertThat(v.detalhe()).isEqualTo("total bruto 300 + provisão -10 = 290; total líquido impresso 299 (R$ mil)");
        assertThat(regra(errado, "total-liquido-cra-2025-06-30").aprovada()).isTrue();
        // só o bruto e a provisão depois dele: a soma é conferida com o bruto, sem a provisão
        var soBruto = new ExtratorDemonstracaoFinanceira()
                .extrair(df(List.of(
                        titulo(70, "1", "CRA0000001A", "01/01/2030", "300", "400"),
                        total(90, "300", "400"),
                        provisao(100, "(10)", "(20)"))));
        assertThat(regra(soBruto, "total-cra-2026-06-30").detalhe())
                .isEqualTo("soma das linhas 300 = 300; total impresso 300 (R$ mil)");
        assertThat(soBruto.verificacoes()).noneMatch(x -> x.regra().startsWith("total-liquido"));
        assertThat(soBruto.verificacoes()).noneMatch(Verificacao::bloqueia);
    }

    @Test
    void numeroRepetidoNoMesmoTipoRecusa() {
        // duas linhas "1" de CRA: a chave (tipo, número) de df_titulo não aceitaria as duas
        var df = new ExtratorDemonstracaoFinanceira()
                .extrair(df(List.of(
                        titulo(70, "1", "CRA0000001A", "01/01/2030", "10", "20"),
                        titulo(80, "1", "CRA0000002A", "01/01/2031", "1", "2"),
                        titulo("CPR", 90, "1", "CPR0000003A", "01/01/2032", "3", "4"))));
        var v = regra(df, "numero-unico-por-tipo");
        assertThat(v.bloqueia()).isTrue();
        assertThat(v.detalhe()).isEqualTo("repetidos: [CRA 1]");
        var ok = new ExtratorDemonstracaoFinanceira()
                .extrair(df(List.of(titulo(70, "1", "CRA0000001A", "01/01/2030", "10", "20"))));
        assertThat(regra(ok, "numero-unico-por-tipo").aprovada()).isTrue();
        assertThat(regra(ok, "numero-unico-por-tipo").detalhe()).isEqualTo("um número por linha em cada tipo");
    }

    private static List<DemonstracaoFinanceira.Provisao> provisoes(String... linhas) {
        var p = new ArrayList<PalavraPdf>();
        p.addAll(linha(1, 10, 10, "21. Informações adicionais"));
        for (int i = 0; i < linhas.length; i++) p.addAll(linha(1, 20 + 10 * i, 10, linhas[i]));
        return ExtratorDemonstracaoFinanceira.provisoes(ExtratorDemonstracaoFinanceira.linhas(p));
    }

    @Test
    void percentualForaDeZeroACemRecusa() {
        var fora = provisoes(
                "a) Provisão para perdas no montante de R$ (10), provisão de 150%",
                "b) Provisão para perdas no montante de R$ (20) dos CRAs:",
                "b.1) CRA0000001A - provisão de 0%",
                "b.2) CRA0000002A - provisão de 100%");
        var v = ExtratorDemonstracaoFinanceira.percentuaisNaFaixa(fora);
        assertThat(v.bloqueia()).isTrue();
        assertThat(v.detalhe()).isEqualTo("fora de (0, 100]: [21(a): provisão de 150%, b.1: provisão de 0%]");
        var dentro = provisoes(
                "a) Provisão para perdas no montante de R$ (10), provisão de 100%",
                "b) Provisão para perdas no montante de R$ (20), provisão de 0,5%",
                "c) Provisão para perdas no montante de R$ (30) sem percentual");
        assertThat(ExtratorDemonstracaoFinanceira.percentuaisNaFaixa(dentro).aprovada())
                .isTrue();
        assertThat(ExtratorDemonstracaoFinanceira.percentuaisNaFaixa(dentro).detalhe())
                .isEqualTo("todo percentual impresso em (0, 100]");
    }

    @Test
    void numeroZeroNaLinhaRecusa() {
        // "0" casa com a coluna N° (até três dígitos), mas df_titulo exige número maior que zero
        var df = new ExtratorDemonstracaoFinanceira()
                .extrair(df(List.of(titulo(70, "0", "CRA0000001A", "01/01/2030", "10", "20"))));
        var v = regra(df, "numero-positivo");
        assertThat(v.bloqueia()).isTrue();
        assertThat(v.detalhe()).isEqualTo("número zero ou negativo: [CRA 0 (CRA0000001A)]");
        var ok = new ExtratorDemonstracaoFinanceira()
                .extrair(df(List.of(titulo(70, "1", "CRA0000001A", "01/01/2030", "10", "20"))));
        assertThat(regra(ok, "numero-positivo").aprovada()).isTrue();
        assertThat(regra(ok, "numero-positivo").detalhe()).isEqualTo("todo número de linha maior que zero");
    }

    @Test
    void montanteDeProvisaoNegativoOuAusenteRecusa() {
        var lidas = provisoes("a) Provisão para perdas no montante de R$ (10)");
        assertThat(lidas.getFirst().totalMil()).isEqualByComparingTo("10");
        var ok = ExtratorDemonstracaoFinanceira.montanteNaoNegativo(lidas);
        assertThat(ok.aprovada()).isTrue();
        assertThat(ok.detalhe()).isEqualTo("todo montante de provisão lido e não negativo");
        // a leitura de hoje nunca produz montante negativo; a regra protege a restrição do banco de uma mudança nela
        var p = lidas.getFirst();
        var negativo = new DemonstracaoFinanceira.Provisao(
                p.nota(),
                "b",
                p.pagina(),
                new BigDecimal("-10"),
                p.texto(),
                p.codigos(),
                p.percentual(),
                p.percentualImpresso(),
                p.subitens());
        var semMontante = new DemonstracaoFinanceira.Provisao(
                p.nota(),
                "c",
                p.pagina(),
                null,
                p.texto(),
                p.codigos(),
                p.percentual(),
                p.percentualImpresso(),
                p.subitens());
        var v = ExtratorDemonstracaoFinanceira.montanteNaoNegativo(List.of(p, negativo, semMontante));
        assertThat(v.bloqueia()).isTrue();
        assertThat(v.detalhe()).isEqualTo("montante ausente ou negativo: [21(b): -10, 21(c): null]");
    }

    @Test
    void itemDeProvisaoRepetidoNaMesmaNotaRecusa() {
        var repetido = provisoes(
                "a) Provisão para perdas no montante de R$ (10)",
                "a) Provisão para perdas no montante de R$ (20)",
                "b) Provisão para perdas no montante de R$ (30)");
        var v = ExtratorDemonstracaoFinanceira.itemDeProvisaoUnico(repetido);
        assertThat(v.bloqueia()).isTrue();
        assertThat(v.detalhe()).isEqualTo("repetidos: [21(a)]");
        var unico = ExtratorDemonstracaoFinanceira.itemDeProvisaoUnico(repetido.subList(1, 3));
        assertThat(unico.aprovada()).isTrue();
        assertThat(unico.detalhe()).isEqualTo("uma letra por item em cada nota");
    }

    @Test
    void semCnpjRecusa() {
        var p = linha(1, 20, 10, "Em 30 de junho de 2026 e 2025");
        var df = new ExtratorDemonstracaoFinanceira().extrair(List.of(p));
        assertThat(df.cnpjFundo()).isNull();
        assertThat(regra(df, "cnpj-impresso").detalhe()).isEqualTo("nenhum CNPJ no documento");
        assertThat(regra(df, "cnpj-impresso").bloqueia()).isTrue();
    }

    private static List<PalavraPdf> juntas() {
        var p = new ArrayList<PalavraPdf>();
        p.addAll(linha(1, 20, 10, "1. O CRA é lastreado e conta com garantias."));
        p.addAll(linha(1, 30, 10, "Composição da carteira em 30/06/2026"));
        p.addAll(linha(1, 40, 10, "2. O CRA tem a garantia de Aval."));
        p.addAll(linha(1, 50, 10, "2. O CRA repetido."));
        p.addAll(linha(1, 60, 10, "3. O CRA no fim do documento"));
        p.addAll(linha(1, 70, 10, "segue"));
        return p;
    }

    @Test
    void notasPeloTexto() {
        var linhas = ExtratorDemonstracaoFinanceira.linhas(juntas());
        var notas = ExtratorDemonstracaoFinanceira.notasDosTitulos(linhas);
        assertThat(notas.get("CRA#1").texto()).isEqualTo("1. O CRA é lastreado e conta com garantias.");
        assertThat(notas.get("CRA#2").texto()).isEqualTo("2. O CRA tem a garantia de Aval.");
        assertThat(notas.get("CRA#3").texto()).isEqualTo("3. O CRA no fim do documento segue");
        // a tabela também fecha a nota
        var comTabela = new ArrayList<PalavraPdf>(linha(1, 20, 10, "1. O CRA X."));
        comTabela.addAll(linha(1, 30, 10, "Título Emissor Devedor Vencimento"));
        assertThat(ExtratorDemonstracaoFinanceira.notasDosTitulos(ExtratorDemonstracaoFinanceira.linhas(comTabela))
                        .get("CRA#1")
                        .texto())
                .isEqualTo("1. O CRA X.");
    }

    @Test
    void notaDeTituloFechaItemDeProvisao() {
        var p = new ArrayList<PalavraPdf>();
        p.addAll(linha(1, 20, 10, "21. Informações adicionais"));
        p.addAll(linha(1, 30, 10, "a) Provisão para perdas no montante de R$ (10)"));
        p.addAll(linha(1, 40, 10, "1. O CRA citado CRA0000009Z depois"));
        p.addAll(linha(1, 50, 10, "a.1) solto CRA0000008Z"));
        var provisoes = ExtratorDemonstracaoFinanceira.provisoes(ExtratorDemonstracaoFinanceira.linhas(p));
        assertThat(provisoes).hasSize(1);
        assertThat(provisoes.getFirst().codigos()).isEmpty();
        assertThat(provisoes.getFirst().subitens()).isEmpty();
        assertThat(provisoes.getFirst().nota()).isEqualTo(21);
    }
}
