package br.dev.deolho.fundo.carteira.devedor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.carteira.devedor.ExposicaoConsolidada.*;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ExposicaoConsolidadaTest {
    static final String RAIZ = "42479593000160";
    static final String ITAUBA = "68164780000149";
    static final String GOPLAN = "51550112000157";
    static final YearMonth SET = YearMonth.of(2026, 9);

    static BigDecimal v(String s) {
        return new BigDecimal(s);
    }

    static LinhaDevedor linha(int ordem, String devedor, String milhoes, int pagina) {
        return new LinhaDevedor(ordem, devedor, v(milhoes), pagina);
    }

    static Ligacoes raiz(Map<String, List<LinhaDevedor>> pares, Map<String, String> sobras) {
        return new Ligacoes(RAIZ, 100, 200, "itau-asset-rural", pares, sobras);
    }

    static PosicaoIndireta indireta(String fundo, long cda, String no, String valor) {
        return new PosicaoIndireta(
                fundo,
                "Fundo " + fundo,
                1,
                cda,
                no,
                "LISTA_ATIV/COTAS[1]",
                v("0.5"),
                "02773542000122",
                "Opea",
                v(valor));
    }

    static Entrada entrada(
            List<PosicaoDireta> diretas,
            String diferenca,
            List<PosicaoIndireta> indiretas,
            String naoDetalhado,
            Ligacoes raiz,
            Map<Long, Fonte> investidos) {
        var total = v(diferenca).add(v(naoDetalhado));
        for (var d : diretas) total = total.add(d.valor());
        for (var i : indiretas) total = total.add(i.valor());
        return new Entrada(RAIZ, SET, total, 100, diretas, v(diferenca), indiretas, v(naoDetalhado), raiz, investidos);
    }

    @Test
    void diretaComParVaiAoDevedorESemParFicaSemDevedorComOMotivoDaConciliacao() {
        var r = ExposicaoConsolidada.calcular(entrada(
                List.of(
                        new PosicaoDireta("LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]", "02773542000122", "Opea", v("62.30")),
                        new PosicaoDireta("LISTA_ATIV/TIT_PUBLICO[1]", null, null, v("10.00")),
                        new PosicaoDireta("LISTA_ATIV/DEMAIS_N_CODIF[1]", null, null, v("1.00"))),
                "-0.20",
                List.of(),
                "5",
                raiz(
                        Map.of("LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]", List.of(linha(7, "Hohl", "62.3", 11))),
                        Map.of("LISTA_ATIV/TIT_PUBLICO[1]", "CAIXA_E_EQUIVALENTES: título público")),
                Map.of()));
        assertThat(r.devedores()).hasSize(1);
        var hohl = r.devedores().getFirst();
        assertThat(hohl.chave()).isEqualTo("hohl");
        assertThat(hohl.direta()).isEqualByComparingTo("62.30");
        assertThat(hohl.indireta()).isEqualByComparingTo("0");
        var p = hohl.parcelas().getFirst();
        assertThat(p.tipo()).isEqualTo(Tipo.DIRETA);
        assertThat(p.documentoRelatorio()).isEqualTo(200);
        assertThat(p.pagina()).isEqualTo(11);
        assertThat(p.linhaRelatorio()).isEqualTo(7);
        assertThat(p.caminhoXml()).isEqualTo("LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]");
        assertThat(p.nivel()).isZero();
        assertThat(p.fator()).isNull();
        assertThat(p.perfil()).isEqualTo("itau-asset-rural");

        assertThat(r.semDevedor())
                .extracting(SemDevedor::motivo, SemDevedor::detalhe, SemDevedor::valor)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(
                                Motivo.SEM_PAR_NO_RELATORIO, "CAIXA_E_EQUIVALENTES: título público", v("10.00")),
                        org.assertj.core.groups.Tuple.tuple(
                                Motivo.SEM_PAR_NO_RELATORIO, "posição fora da conciliação", v("1.00")),
                        org.assertj.core.groups.Tuple.tuple(
                                Motivo.DIFERENCA_SALDO_PL, "PL 78.10 menos as posições da CDA", v("-0.20")));
        assertThat(r.semDevedor()).allMatch(s -> s.categoria() == Categoria.DIRETA_SEM_DEVEDOR);
        assertThat(r.semDevedor().getLast().caminhoXml()).isNull();
        assertThat(r.diretaPorDevedor()).isEqualByComparingTo("62.30");
        assertThat(r.diretaSemDevedor()).isEqualByComparingTo("10.80");
        assertThat(r.indiretaPorDevedor()).isEqualByComparingTo("0");
        assertThat(r.indiretaAteEmissor()).isEqualByComparingTo("0");
        assertThat(r.total()).isEqualByComparingTo(r.patrimonioLiquido());
        assertThat(r.documentoRelatorioRaiz()).isEqualTo(200);
    }

    @Test
    void diferencaZeroNaoViraLinha() {
        var r = ExposicaoConsolidada.calcular(
                entrada(List.of(), "0", List.of(), "0", raiz(Map.of(), Map.of()), Map.of()));
        assertThat(r.semDevedor()).isEmpty();
    }

    @Test
    void indiretaDeFundoSemRelatorioFicaSoAteOEmissorComOMotivo() {
        var r = ExposicaoConsolidada.calcular(entrada(
                List.of(),
                "0",
                List.of(indireta(ITAUBA, 300, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]", "56.53")),
                "0",
                raiz(Map.of(), Map.of()),
                Map.of(
                        300L,
                        new Fonte.SemDevedor(Motivo.SEM_RELATORIO_GERENCIAL, "listagem sem relatório", null, null))));
        assertThat(r.devedores()).isEmpty();
        var s = r.semDevedor().getFirst();
        assertThat(s.categoria()).isEqualTo(Categoria.INDIRETA_ATE_EMISSOR);
        assertThat(s.motivo()).isEqualTo(Motivo.SEM_RELATORIO_GERENCIAL);
        assertThat(s.detalhe()).isEqualTo("listagem sem relatório");
        assertThat(s.emissorCnpj()).isEqualTo("02773542000122");
        assertThat(s.emissorNome()).isEqualTo("Opea");
        assertThat(s.nivel()).isEqualTo(1);
        assertThat(s.documentoCda()).isEqualTo(300);
        assertThat(s.cnpjFundo()).isEqualTo(ITAUBA);
        assertThat(r.indiretaAteEmissor()).isEqualByComparingTo("56.53");
        assertThat(r.investidos()).singleElement().satisfies(i -> {
            assertThat(i.conciliado()).isFalse();
            assertThat(i.motivo()).isEqualTo(Motivo.SEM_RELATORIO_GERENCIAL);
            assertThat(i.detalhe()).isEqualTo("listagem sem relatório");
            assertThat(i.cnpjFundo()).isEqualTo(ITAUBA);
            assertThat(i.documentoCda()).isEqualTo(300);
        });
        assertThat(r.total()).isEqualByComparingTo(r.patrimonioLiquido());
    }

    @Test
    void indiretaConciliadaSomaComADiretaDoMesmoDevedorPorIgualdadeNormalizada() {
        var goplan = new Ligacoes(
                GOPLAN,
                400,
                401,
                "perfil-goplan",
                Map.of(
                        "LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]",
                        List.of(linha(3, "HOHL", "20.0", 4)),
                        "LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]",
                        List.of(linha(4, "Ubyfol", "30.0", 4), linha(5, "Ubyfol Agro", "10.0", 5))),
                Map.of("LISTA_ATIV/TIT_AGRO_CRED_PRIV[3]", "SEM_LINHA_NAS_TOLERANCIAS: x"));
        var r = ExposicaoConsolidada.calcular(entrada(
                List.of(new PosicaoDireta("LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]", null, null, v("62.30"))),
                "0",
                List.of(
                        indireta(GOPLAN, 400, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]", "10.00000001"),
                        indireta(GOPLAN, 400, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[2]", "1.00"),
                        indireta(GOPLAN, 400, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[3]", "2.00")),
                "0",
                raiz(Map.of("LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]", List.of(linha(7, "Hohl", "62.3", 11))), Map.of()),
                Map.of(400L, new Fonte.Conciliada(goplan))));
        assertThat(r.devedores()).extracting(Devedor::chave).containsExactly("hohl", "ubyfol", "ubyfolagro");
        var hohl = r.devedores().getFirst();
        assertThat(hohl.nome()).isEqualTo("Hohl");
        assertThat(hohl.grafias()).containsExactly("HOHL", "Hohl");
        assertThat(hohl.direta()).isEqualByComparingTo("62.30");
        assertThat(hohl.indireta()).isEqualByComparingTo("10.00000001");
        assertThat(hohl.total()).isEqualByComparingTo("72.30000001");
        var ind = hohl.parcelas().getLast();
        assertThat(ind.tipo()).isEqualTo(Tipo.INDIRETA);
        assertThat(ind.documentoRelatorio()).isEqualTo(401);
        assertThat(ind.perfil()).isEqualTo("perfil-goplan");
        assertThat(ind.pagina()).isEqualTo(4);
        assertThat(ind.linhaRelatorio()).isEqualTo(3);
        assertThat(ind.cotaNaRaiz()).isEqualTo("LISTA_ATIV/COTAS[1]");
        assertThat(ind.fator()).isEqualByComparingTo("0.5");
        assertThat(ind.nivel()).isEqualTo(1);
        assertThat(ind.nomeFundo()).isEqualTo("Fundo " + GOPLAN);
        // 1,00 repartido 30:10 entre as duas linhas
        assertThat(r.devedores().get(1).indireta()).isEqualByComparingTo("0.75");
        assertThat(r.devedores().get(2).indireta()).isEqualByComparingTo("0.25");
        // "ubyfol" está contida em "ubyfolagro", mas é o mesmo relatório: não é ambiguidade entre gestoras
        assertThat(r.ambiguos()).isEmpty();
        assertThat(r.semDevedor()).singleElement().satisfies(s -> {
            assertThat(s.motivo()).isEqualTo(Motivo.SEM_PAR_NO_RELATORIO);
            assertThat(s.detalhe()).isEqualTo("SEM_LINHA_NAS_TOLERANCIAS: x");
            assertThat(s.documentoRelatorio()).isEqualTo(401);
            assertThat(s.categoria()).isEqualTo(Categoria.INDIRETA_ATE_EMISSOR);
        });
        assertThat(r.investidos()).singleElement().satisfies(i -> {
            assertThat(i.conciliado()).isTrue();
            assertThat(i.documentoRelatorio()).isEqualTo(401);
            assertThat(i.perfil()).isEqualTo("perfil-goplan");
            assertThat(i.motivo()).isNull();
        });
        assertThat(r.total()).isEqualByComparingTo(r.patrimonioLiquido());
    }

    @Test
    void nomeContidoEmOutroDeOutraGestoraNaoESomadoEFicaListado() {
        var goplan = new Ligacoes(
                GOPLAN,
                400,
                401,
                "p",
                Map.of("LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]", List.of(linha(1, "Agrogalaxy Sr", "1", 2))),
                Map.of());
        var r = ExposicaoConsolidada.calcular(entrada(
                List.of(new PosicaoDireta("N1", null, null, v("5"))),
                "0",
                List.of(indireta(GOPLAN, 400, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]", "3")),
                "0",
                raiz(Map.of("N1", List.of(linha(1, "Agrogalaxy", "5", 9))), Map.of()),
                Map.of(400L, new Fonte.Conciliada(goplan))));
        assertThat(r.devedores()).extracting(Devedor::chave).containsExactly("agrogalaxy", "agrogalaxysr");
        assertThat(r.ambiguos()).singleElement().satisfies(a -> {
            assertThat(a.chaveA()).isEqualTo("agrogalaxy");
            assertThat(a.nomeA()).isEqualTo("Agrogalaxy");
            assertThat(a.cnpjFonteA()).isEqualTo(RAIZ);
            assertThat(a.chaveB()).isEqualTo("agrogalaxysr");
            assertThat(a.nomeB()).isEqualTo("Agrogalaxy Sr");
            assertThat(a.cnpjFonteB()).isEqualTo(GOPLAN);
            assertThat(a.motivo()).contains("agrogalaxysr").contains("não foram somados");
        });
    }

    @Test
    void chaveCurtaNaoEntraNaListaDeAmbiguos() {
        var parcelas = List.of(
                parcela("BBB", RAIZ), parcela("BBB Agro", GOPLAN), parcela("Abcd", RAIZ), parcela("Abcd Agro", GOPLAN));
        assertThat(ExposicaoConsolidada.ambiguos(parcelas))
                .extracting(Ambiguo::chaveA)
                .containsExactly("abcd");
    }

    static Parcela parcela(String devedor, String fundo) {
        return new Parcela(Tipo.DIRETA, devedor, fundo, null, 0, 1, "N", null, null, 2, "p", 1, 1, BigDecimal.ONE);
    }

    @Test
    void rateioPelaProporcaoImpressaComAUltimaLinhaFechandoExato() {
        var partes = ExposicaoConsolidada.ratear(
                v("100"), List.of(linha(1, "A", "1", 1), linha(2, "B", "1", 1), linha(3, "C", "1", 1)));
        assertThat(partes).containsExactly(v("33.33333333"), v("33.33333333"), v("33.33333334"));
        assertThat(ExposicaoConsolidada.ratear(v("7"), List.of(linha(1, "A", "0", 1))))
                .containsExactly(v("7"));
        assertThat(ExposicaoConsolidada.ratear(v("7"), List.of(linha(1, "A", "1", 1), linha(2, "B", "-1", 1))))
                .isNull();
        assertThat(ExposicaoConsolidada.ratear(v("7"), List.of(linha(1, "A", "0", 1), linha(2, "B", "0", 1))))
                .isNull();
    }

    @Test
    void parSemBaseDeRateioFicaSemDevedor() {
        var linhas = List.of(linha(1, "A", "0", 1), linha(2, "B", "0", 1));
        var goplan = new Ligacoes(GOPLAN, 400, 401, "p", Map.of("X", linhas), Map.of());
        var r = ExposicaoConsolidada.calcular(entrada(
                List.of(new PosicaoDireta("N1", "1", "E", v("5"))),
                "0",
                List.of(indireta(GOPLAN, 400, "X", "3")),
                "0",
                raiz(Map.of("N1", linhas), Map.of()),
                Map.of(400L, new Fonte.Conciliada(goplan))));
        assertThat(r.devedores()).isEmpty();
        assertThat(r.semDevedor())
                .extracting(SemDevedor::categoria, SemDevedor::motivo, SemDevedor::detalhe, SemDevedor::emissorNome)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(
                                Categoria.DIRETA_SEM_DEVEDOR, Motivo.RATEIO_SEM_BASE, "linhas 1, 2", "E"),
                        org.assertj.core.groups.Tuple.tuple(
                                Categoria.INDIRETA_ATE_EMISSOR, Motivo.RATEIO_SEM_BASE, "linhas 1, 2", "Opea"));
        assertThat(r.semDevedor()).allMatch(s -> s.documentoRelatorio() != null);
    }

    @Test
    void recusaEntradaIncoerente() {
        assertThatThrownBy(() -> ExposicaoConsolidada.calcular(entrada(
                        List.of(),
                        "0",
                        List.of(),
                        "0",
                        new Ligacoes(RAIZ, 999, 200, "p", Map.of(), Map.of()),
                        Map.of())))
                .hasMessageContaining("CDA 999");
        assertThatThrownBy(() -> ExposicaoConsolidada.calcular(entrada(
                        List.of(),
                        "0",
                        List.of(),
                        "0",
                        new Ligacoes(GOPLAN, 100, 200, "p", Map.of(), Map.of()),
                        Map.of())))
                .hasMessageContaining("para o raiz");
        assertThatThrownBy(() -> ExposicaoConsolidada.calcular(entrada(
                        List.of(new PosicaoDireta("N", null, null, v("1")), new PosicaoDireta("N", null, null, v("1"))),
                        "0",
                        List.of(),
                        "0",
                        raiz(Map.of(), Map.of()),
                        Map.of())))
                .hasMessageContaining("repetido");
        assertThatThrownBy(() -> ExposicaoConsolidada.calcular(entrada(
                        List.of(),
                        "0",
                        List.of(indireta(GOPLAN, 400, "X", "1")),
                        "0",
                        raiz(Map.of(), Map.of()),
                        Map.of())))
                .hasMessageContaining("sem fonte de devedores");
        var outraCda = new Ligacoes(GOPLAN, 401, 402, "p", Map.of(), Map.of());
        assertThatThrownBy(() -> ExposicaoConsolidada.calcular(entrada(
                        List.of(),
                        "0",
                        List.of(indireta(GOPLAN, 400, "X", "1")),
                        "0",
                        raiz(Map.of(), Map.of()),
                        Map.of(400L, new Fonte.Conciliada(outraCda)))))
                .hasMessageContaining("CDA 401");
        var outroFundo = new Ligacoes(ITAUBA, 400, 402, "p", Map.of(), Map.of());
        assertThatThrownBy(() -> ExposicaoConsolidada.calcular(entrada(
                        List.of(),
                        "0",
                        List.of(indireta(GOPLAN, 400, "X", "1")),
                        "0",
                        raiz(Map.of(), Map.of()),
                        Map.of(400L, new Fonte.Conciliada(outroFundo)))))
                .hasMessageContaining(ITAUBA);
    }

    @Test
    void entradasValidam() {
        assertThatThrownBy(() -> new LinhaDevedor(1, " - ", BigDecimal.ONE, 1)).hasMessageContaining("linha 1");
        assertThatThrownBy(() -> new Ligacoes(RAIZ, 1, 2, "p", Map.of("N", List.of()), Map.of()))
                .hasMessageContaining("nó N");
        assertThatThrownBy(() -> new Fonte.SemDevedor(null, "x", null, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Fonte.SemDevedor(Motivo.SEM_RELATORIO_GERENCIAL, null, null, null))
                .isInstanceOf(NullPointerException.class);
        assertThat(Motivo.SEM_RELATORIO_GERENCIAL.descricao).contains("Relatório Gerencial");
    }

    @Test
    void devedoresDoMaiorParaOMenorEEmpatePelaChave() {
        var r = ExposicaoConsolidada.calcular(entrada(
                List.of(
                        new PosicaoDireta("A", null, null, v("1")),
                        new PosicaoDireta("B", null, null, v("3")),
                        new PosicaoDireta("C", null, null, v("1"))),
                "0",
                List.of(),
                "0",
                raiz(
                        Map.of(
                                "A", List.of(linha(1, "Zeta", "1", 1)),
                                "B", List.of(linha(2, "Mu", "3", 1)),
                                "C", List.of(linha(3, "Alfa", "1", 1))),
                        Map.of()),
                Map.of()));
        assertThat(r.devedores()).extracting(Devedor::nome).containsExactly("Mu", "Alfa", "Zeta");
    }
}
