package br.dev.deolho.fundo.carteira.lookthrough;

import static org.assertj.core.api.Assertions.assertThat;

import br.dev.deolho.fundo.carteira.cda.CarteiraCda;
import br.dev.deolho.fundo.carteira.cda.LeitorCda;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda;
import br.dev.deolho.fundo.carteira.conciliacao.MotorConciliacao;
import br.dev.deolho.fundo.carteira.relatorio.ExtratorRelatorioGerencial;
import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial;
import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import br.dev.deolho.fundo.lookthrough.ArquivoLocalFundosNet;
import br.dev.deolho.fundo.lookthrough.CarteirasEmDisco;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * O <i>look-through</i> do RURA11 nos documentos oficiais, lidos de {@code FUNDOSNET_LOOKTHROUGH} (o diretório da
 * coleta descrita em {@code docs/lookthrough.md}). Sem a variável, o teste é pulado. Grava
 * {@code target/lookthrough.md}, de onde saem os números do documento.
 */
@Tag("documentos-oficiais")
class LookThroughDocumentosOficiaisTest {
    static final String RURA11 = "42479593000160";
    static final List<YearMonth> TRIMESTRES =
            List.of(YearMonth.of(2025, 12), YearMonth.of(2026, 3), YearMonth.of(2026, 6), YearMonth.of(2026, 9));

    @Test
    void abreOsQuatroTrimestres() throws Exception {
        var dir = System.getenv("FUNDOSNET_LOOKTHROUGH");
        Assumptions.assumeTrue(dir != null && !dir.isBlank(), "FUNDOSNET_LOOKTHROUGH não definido");
        var arquivo = new ArquivoLocalFundosNet(Path.of(dir), semRede());
        var carteiras = new CarteirasEmDisco(arquivo);
        var motor = new LookThrough(LookThrough.Parametros.PADRAO);
        var md = new StringBuilder("# Look-through do RURA11 (gerado por LookThroughDocumentosOficiaisTest)\n\n");
        var resumo = new StringBuilder(
                "| Trimestre | PL | Direta | Cotas de fundos | Indireta detalhada | Indireta não detalhada |\n|---|---|---|---|---|---|\n");
        var razoes = new TreeMap<String, String>();
        for (var competencia : TRIMESTRES) {
            var raiz = carteiras.carteira(RURA11, competencia).orElseThrow();
            conferirContraLeitorDaFase2(arquivo, raiz);
            var r = motor.abrir(raiz, carteiras);

            assertThat(r.total()).isEqualByComparingTo(raiz.patrimonioLiquido());
            assertThat(new HashSet<>(r.chaves())).hasSameSizeAs(r.chaves());

            var cotas = r.porCotaDaRaiz().values().stream()
                    .map(ResultadoLookThrough.Abertura::total)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            resumo.append("| ")
                    .append(competencia)
                    .append(" | ")
                    .append(mi(r.patrimonioLiquido()))
                    .append(" | ")
                    .append(miPct(r.totalDireto(), r))
                    .append(" | ")
                    .append(miPct(cotas, r))
                    .append(" | ")
                    .append(miPct(r.totalIndiretoDetalhado(), r))
                    .append(" | ")
                    .append(miPct(r.totalIndiretoNaoDetalhado(), r))
                    .append(" |\n");
            md.append(trimestre(r, carteiras, razoes));
        }
        md.insert(md.indexOf("\n\n") + 2, resumo + "\n");
        md.append("## Diferença entre posições declaradas e PL, por CDA de fundo investido\n\n");
        razoes.forEach(
                (k, v) -> md.append("- ").append(k).append(": ").append(v).append('\n'));
        Files.createDirectories(Path.of("target"));
        Files.writeString(Path.of("target/lookthrough.md"), md);
    }

    /**
     * Os casos de recuperação de {@link Sucessoes} conferidos nos documentos: o CRA original está na CDA até a
     * última competência registrada e some depois; o veículo aparece como cota a partir da competência registrada;
     * e a conciliação liga a linha do devedor ao CRA (dez/2025) e à cota do veículo (set/2026).
     */
    @Test
    void sucessoesBatemComAsCdasEComAConciliacao() throws Exception {
        var dir = System.getenv("FUNDOSNET_LOOKTHROUGH");
        Assumptions.assumeTrue(dir != null && !dir.isBlank(), "FUNDOSNET_LOOKTHROUGH não definido");
        var arquivo = new ArquivoLocalFundosNet(Path.of(dir), semRede());
        var cdas = new HashMap<YearMonth, CarteiraCda>();
        var relatorios = new HashMap<YearMonth, RelatorioGerencial>();
        for (var r : arquivo.registros()) {
            if (!r.cnpj().equals(RURA11)) continue;
            var bytes = Files.readAllBytes(arquivo.caminho(r));
            if (ArquivoLocalFundosNet.TIPO_CDA.equals(r.tipo()))
                cdas.put(r.competencia(), new LeitorCda().ler(bytes, "id " + r.id()));
            else if (r.id() == 1082759 || r.id() == 1350030)
                relatorios.put(
                        r.competencia(),
                        new ExtratorRelatorioGerencial().extrair(bytes, "id " + r.id(), PerfilTabela.ITAU_ASSET_RURAL));
        }
        for (var s : Sucessoes.REGISTRADAS)
            for (var competencia : TRIMESTRES) {
                var posicoes = cdas.get(competencia).posicoes();
                boolean temCra = posicoes.stream()
                        .anyMatch(p -> p instanceof PosicaoCda.CreditoPrivado c
                                && c.emissor().cnpj().equals(s.original().securitizadora())
                                && c.vencimento().equals(s.original().vencimento()));
                boolean temVeiculo = posicoes.stream()
                        .anyMatch(p -> p instanceof PosicaoCda.CotaDeFundo c
                                && c.cnpjFundo().equals(s.veiculo()));
                assertThat(temCra)
                        .as(s.devedor() + ", CRA em " + competencia)
                        .isEqualTo(!competencia.isAfter(s.original().ultimaCompetencia()));
                assertThat(temVeiculo)
                        .as(s.devedor() + ", veículo em " + competencia)
                        .isEqualTo(!competencia.isBefore(s.primeiraCompetenciaDoVeiculo()));
            }

        Assumptions.assumeTrue(relatorios.size() == 2, "relatórios de dez/2025 e set/2026 não coletados");
        var motor = new MotorConciliacao();
        var dez = motor.conciliar(cdas.get(YearMonth.of(2025, 12)), relatorios.get(YearMonth.of(2025, 12)));
        var set = motor.conciliar(cdas.get(YearMonth.of(2026, 9)), relatorios.get(YearMonth.of(2026, 9)));
        for (var s : Sucessoes.REGISTRADAS) {
            assertThat(dez.pares()).as(s.devedor() + ": CRA original").anySatisfy(p -> {
                assertThat(p.linhas()).allMatch(l -> l.devedor().orElse("").equals(s.devedor()));
                assertThat(p.posicao()).isInstanceOfSatisfying(PosicaoCda.CreditoPrivado.class, c -> {
                    assertThat(c.emissor().cnpj()).isEqualTo(s.original().securitizadora());
                    assertThat(c.vencimento()).isEqualTo(s.original().vencimento());
                });
            });
            assertThat(set.pares()).as(s.devedor() + ": veículo").anySatisfy(p -> {
                assertThat(p.linhas()).allMatch(l -> l.devedor().orElse("").contains(s.devedor()));
                assertThat(p.posicao())
                        .isInstanceOfSatisfying(PosicaoCda.CotaDeFundo.class, c -> assertThat(c.cnpjFundo())
                                .isEqualTo(s.veiculo()));
            });
        }
    }

    /** O leitor tolerante e o da Fase 2 leem a carteira do RURA11 do mesmo jeito. */
    private static void conferirContraLeitorDaFase2(ArquivoLocalFundosNet arquivo, Carteira raiz) throws Exception {
        var registro = arquivo.registros().stream()
                .filter(r -> ("Fundos.NET id " + r.id()).equals(raiz.documento()))
                .findFirst()
                .orElseThrow();
        var estrita = new LeitorCda().ler(Files.readAllBytes(arquivo.caminho(registro)), raiz.documento());
        assertThat(raiz.patrimonioLiquido()).isEqualByComparingTo(estrita.patrimonioLiquido());
        assertThat(raiz.saldo()).isEqualByComparingTo(estrita.saldoSemDerivativos());
        assertThat(raiz.itens()).hasSameSizeAs(estrita.posicoes());
        assertThat(raiz.itens()).noneMatch(i -> i.classe() == Item.Classe.NAO_CLASSIFICADO);
        for (int i = 0; i < raiz.itens().size(); i++) {
            assertThat(raiz.itens().get(i).caminho())
                    .isEqualTo(estrita.posicoes().get(i).caminho());
            assertThat(raiz.itens().get(i).valorDeclarado())
                    .isEqualByComparingTo(estrita.posicoes().get(i).valor());
        }
    }

    private static String trimestre(ResultadoLookThrough r, CarteirasEmDisco carteiras, Map<String, String> razoes) {
        var sb = new StringBuilder(
                "## " + r.competencia() + " (" + r.documento() + ", gerada em " + r.geradoEm() + ")\n\n");
        sb.append("- PL: R$ ").append(mi(r.patrimonioLiquido())).append(" mi\n");
        sb.append("- Direta: R$ ")
                .append(miPct(r.totalDireto(), r))
                .append(" (diferença PL − posições declaradas: R$ ")
                .append(mi(r.diferencaSaldoPlRaiz()))
                .append(" mi)\n");
        sb.append("- Indireta detalhada: R$ ")
                .append(miPct(r.totalIndiretoDetalhado(), r))
                .append('\n');
        sb.append("- Indireta não detalhada: R$ ")
                .append(miPct(r.totalIndiretoNaoDetalhado(), r))
                .append(" — ")
                .append(r.naoDetalhadoPorMotivo().entrySet().stream()
                        .map(e -> e.getKey() + " " + mi(e.getValue()))
                        .collect(Collectors.joining("; ")))
                .append("\n\n");

        sb.append(
                "### Cotas do RURA11\n\n| Cota (nó) | Fundo | R$ mi | Detalhado | Não detalhado | CDA do investido | Participação |\n|---|---|---|---|---|---|---|\n");
        var abertos = r.fundosAbertos().stream()
                .filter(f -> f.nivel() == 1)
                .collect(Collectors.toMap(f -> f.caminho().getFirst(), f -> f));
        r.porCotaDaRaiz().values().stream()
                .sorted(Comparator.comparing(ResultadoLookThrough.Abertura::total)
                        .reversed())
                .forEach(a -> {
                    var f = abertos.get(a.passo());
                    sb.append("| ")
                            .append(a.passo().caminhoXml())
                            .append(" | ")
                            .append(a.passo().investido())
                            .append(" | ")
                            .append(mi(a.total()))
                            .append(" | ")
                            .append(mi(a.detalhado()))
                            .append(" | ")
                            .append(a.naoDetalhado().entrySet().stream()
                                    .map(e -> e.getKey() + " " + mi(e.getValue()))
                                    .collect(Collectors.joining("; ")))
                            .append(" | ")
                            .append(
                                    f == null
                                            ? "—"
                                            : f.documento() + ", " + f.competenciaInvestido() + ", gerada "
                                                    + f.geradoEm())
                            .append(" | ")
                            .append(
                                    f == null
                                            ? "—"
                                            : f.participacao().movePointRight(2).setScale(2, RoundingMode.HALF_UP)
                                                    + "%")
                            .append(" |\n");
                });

        sb.append("\n### Não detalhado, com o motivo\n\n");
        r.naoDetalhadas().stream()
                .filter(n -> n.valor().abs().compareTo(new BigDecimal("10000")) >= 0)
                .sorted(Comparator.comparing((ResultadoLookThrough.NaoDetalhada n) ->
                                n.valor().abs())
                        .reversed())
                .forEach(n -> sb.append("- ")
                        .append(n.caminho().stream()
                                .map(ResultadoLookThrough.Passo::investido)
                                .collect(Collectors.joining(" → ")))
                        .append(" — ")
                        .append(n.motivo())
                        .append(", R$ ")
                        .append(mi(n.valor()))
                        .append(" mi: ")
                        .append(n.detalhe())
                        .append('\n'));

        sb.append("\n### Fundos abertos (todos os níveis)\n\n");
        r.fundosAbertos().forEach(f -> sb.append("- nível ")
                .append(f.nivel())
                .append(" ")
                .append(f.cnpj())
                .append(": R$ ")
                .append(mi(f.valorAtribuido()))
                .append(" mi de PL ")
                .append(mi(f.plInvestido()))
                .append(" (posições ")
                .append(mi(f.saldoInvestido()))
                .append("); ")
                .append(f.documento())
                .append(", competência ")
                .append(f.competenciaInvestido())
                .append(", gerada ")
                .append(f.geradoEm())
                .append("; avisos: ")
                .append(f.avisos().size())
                .append('\n'));

        sb.append(
                "\n### Maiores emissores na exposição indireta detalhada (emissor declarado; securitizadora não é devedora)\n\n| Emissor | CNPJ | Direta R$ mi | Indireta R$ mi |\n|---|---|---|---|\n");
        r.porEmissor().stream()
                .filter(e -> e.indireta().signum() != 0)
                .sorted(Comparator.comparing(ResultadoLookThrough.PorEmissor::indireta)
                        .reversed())
                .limit(12)
                .forEach(e -> sb.append("| ")
                        .append(e.nome())
                        .append(" | ")
                        .append(e.cnpj())
                        .append(" | ")
                        .append(mi(e.direta()))
                        .append(" | ")
                        .append(mi(e.indireta()))
                        .append(" |\n"));

        sb.append("\n### Maiores posições indiretas detalhadas\n\n");
        r.indiretas().stream()
                .sorted(Comparator.comparing(ResultadoLookThrough.Indireta::valor)
                        .reversed())
                .limit(12)
                .forEach(i -> sb.append("- ")
                        .append(i.fundo())
                        .append(" ")
                        .append(i.item().caminho())
                        .append(" ")
                        .append(i.item().classe())
                        .append(" ")
                        .append(
                                i.item().emissor() == null
                                        ? "sem emissor"
                                        : i.item().emissor().pessoaFisica()
                                                ? "emissor pessoa física"
                                                : i.item().emissor().nome() + " ("
                                                        + i.item().emissor().cnpj() + ")")
                        .append(": R$ ")
                        .append(mi(i.valor()))
                        .append(" mi\n"));
        sb.append('\n');

        for (var cota : r.porCotaDaRaiz().keySet()) {
            carteiras
                    .carteira(cota.investido(), r.competencia())
                    .ifPresent(c -> razoes.put(
                            c.cnpj() + " " + c.competencia(),
                            c.patrimonioLiquido().signum() <= 0
                                    ? "PL " + mi(c.patrimonioLiquido())
                                    : c.saldo()
                                                    .subtract(c.patrimonioLiquido())
                                                    .abs()
                                                    .movePointRight(2)
                                                    .divide(c.patrimonioLiquido(), 2, RoundingMode.HALF_UP)
                                            + "% (PL " + mi(c.patrimonioLiquido())
                                            + ", posições " + mi(c.saldo()) + ")"));
        }
        return sb.toString();
    }

    private static String mi(BigDecimal valor) {
        return valor.movePointLeft(6).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String miPct(BigDecimal valor, ResultadoLookThrough r) {
        return mi(valor) + " (" + valor.movePointRight(2).divide(r.patrimonioLiquido(), 1, RoundingMode.HALF_UP) + "%)";
    }

    private static ArquivoLocalFundosNet.Fonte semRede() {
        return new ArquivoLocalFundosNet.Fonte() {
            @Override
            public List<DocumentoListado> listar(String cnpj) {
                throw new IllegalStateException("o teste não vai à rede");
            }

            @Override
            public ArquivoBaixado baixar(long id) {
                throw new IllegalStateException("o teste não vai à rede");
            }
        };
    }
}
