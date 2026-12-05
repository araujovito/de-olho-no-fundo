package br.dev.deolho.fundo;

import br.dev.deolho.fundo.carteira.rastreabilidade.Comparacao;
import br.dev.deolho.fundo.carteira.rastreabilidade.Rastreabilidade;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Comparador de rastreabilidade entre Fiagros de crédito. Só o que é comparável: mesma métrica, mesmo método e a
 * mesma competência para todos; a competência em que falta um fundo aparece com a falta, marcada como não
 * comparável. Não há preço de bolsa nem retorno (ver {@code docs/decisoes.md}).
 */
@RestController
@RequestMapping("/api/comparador/rastreabilidade")
class ComparadorController {
    static final String FUNDOS_NET = "https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=";
    static final String FORA_DA_COMPARACAO = "Preço de bolsa, rentabilidade e retorno total não fazem parte do "
            + "comparador: o preço não pode ser publicado (licença da B3) e não há proventos validados.";
    private final RastreabilidadeTrimestral rastreabilidade;

    ComparadorController(RastreabilidadeTrimestral rastreabilidade) {
        this.rastreabilidade = rastreabilidade;
    }

    record Fundo(String ticker, String cnpj, String nome, String gestora, String perfilDeLeitura) {}

    /**
     * Um fundo numa competência. Valores em R$ milhões com duas casas; percentuais do PL com duas casas. Campos
     * numéricos ausentes quando não há número (documento ausente ou leitura recusada).
     */
    record Celula(
            String ticker,
            String situacao,
            BigDecimal percentualDoPl,
            BigDecimal percentualCreditoDoPl,
            BigDecimal plCdaMilhoes,
            BigDecimal conciliadoMilhoes,
            BigDecimal creditoMilhoes,
            BigDecimal cotasMilhoes,
            int pares,
            int linhasRelatorio,
            String motivo,
            String cdaUrl,
            String relatorioUrl) {}

    record Competencia(String competencia, boolean comparavel, List<String> faltas, List<Celula> fundos) {}

    record Resposta(
            String metrica,
            String metodo,
            String foraDaComparacao,
            List<Fundo> fundos,
            List<String> competenciasComparaveis,
            List<Competencia> competencias) {}

    @GetMapping
    Resposta comparar() {
        var resultado = rastreabilidade.comparacao();
        var c = resultado.comparacao();
        var fundos = c.fundos().stream()
                .map(f -> new Fundo(
                        f.ticker(), f.cnpj(), f.nome(), f.gestora(), f.perfil().nome()))
                .toList();
        var competencias = c.competencias().stream()
                .map(comp -> new Competencia(
                        comp.competencia().toString(),
                        comp.comparavel(),
                        comp.faltas(),
                        comp.celulas().stream()
                                .map(cel -> {
                                    var registro = Optional.ofNullable(resultado
                                                    .registros()
                                                    .get(cel.fundo().ticker()))
                                            .map(r -> r.get(comp.competencia()));
                                    return celula(
                                            cel,
                                            registro.flatMap(RastreabilidadeTrimestral.Registro::documentoCda),
                                            registro.flatMap(RastreabilidadeTrimestral.Registro::documentoRelatorio));
                                })
                                .toList()))
                .toList();
        return new Resposta(
                "% do PL rastreável até o devedor",
                Comparacao.METODO,
                FORA_DA_COMPARACAO,
                fundos,
                c.comparaveis().stream()
                        .map(comp -> comp.competencia().toString())
                        .toList(),
                competencias);
    }

    private static Celula celula(Comparacao.Celula cel, Optional<Long> cda, Optional<Long> relatorio) {
        var m = cel.medida();
        boolean temNumero = m.comparavel();
        return new Celula(
                cel.fundo().ticker(),
                m.situacao().name(),
                m.percentualDoPl().orElse(null),
                m.percentualCreditoDoPl().orElse(null),
                m.plCda().map(ComparadorController::milhoes).orElse(null),
                temNumero ? milhoes(m.valorConciliado()) : null,
                temNumero ? milhoes(m.valorCredito()) : null,
                temNumero ? milhoes(m.valorCotas()) : null,
                m.pares(),
                m.linhasRelatorio(),
                m.situacao() == Rastreabilidade.Situacao.MEDIDA ? null : m.motivo(),
                cda.map(id -> FUNDOS_NET + id).orElse(null),
                relatorio.map(id -> FUNDOS_NET + id).orElse(null));
    }

    private static BigDecimal milhoes(BigDecimal reais) {
        return reais.movePointLeft(6).setScale(2, RoundingMode.HALF_UP);
    }
}
