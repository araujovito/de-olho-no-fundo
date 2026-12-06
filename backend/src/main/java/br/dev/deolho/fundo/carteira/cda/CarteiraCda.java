package br.dev.deolho.fundo.carteira.cda;

import br.dev.deolho.fundo.carteira.Verificacao;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/** Uma CDA lida: o patrimônio declarado e as posições, na ordem do documento. */
public record CarteiraCda(
        String cnpjFundo,
        YearMonth competencia,
        LocalDate geradoEm,
        BigDecimal patrimonioLiquido,
        List<PosicaoCda> posicoes) {

    public CarteiraCda {
        posicoes = List.copyOf(posicoes);
    }

    /** A conciliação não pode inferir vínculos em um documento com detalhe protegido. */
    public boolean permiteConciliacaoPublica() {
        return posicoes.stream().noneMatch(p -> p.aplicacao().diasConfidencialidade() != 0);
    }

    /** Ativos menos valores a pagar, sem derivativos (o valor declarado de um futuro não é patrimônio). */
    public BigDecimal saldoSemDerivativos() {
        var saldo = BigDecimal.ZERO;
        for (var p : posicoes) {
            var natureza = p instanceof PosicaoCda.OutroAtivo o ? o.natureza() : PosicaoCda.Natureza.ATIVO;
            saldo = switch (natureza) {
                case ATIVO -> saldo.add(p.valor());
                case PASSIVO -> saldo.subtract(p.valor());
                case DERIVATIVO -> saldo;
            };
        }
        return saldo;
    }

    /**
     * Regras que conferem o documento contra ele mesmo.
     *
     * <p>O saldo contra o PL é informativo: nos quatro trimestres conferidos a diferença ficou entre
     * R$ 0,2 mi e R$ 0,4 mi, mas em jun/2026 chegou a R$ 17,3 mi. A CDA não traz todas as contas do
     * balanço, e a diferença é registrada em vez de esconder o documento.
     */
    public List<Verificacao> verificar(String cnpjEsperado) {
        var v = new ArrayList<Verificacao>();
        v.add(Verificacao.bloqueante(
                "cnpj-do-fundo",
                cnpjFundo.equals(cnpjEsperado),
                "documento de " + cnpjFundo + ", esperado " + cnpjEsperado));
        v.add(Verificacao.bloqueante(
                "patrimonio-positivo", patrimonioLiquido.signum() > 0, "PL declarado " + patrimonioLiquido));
        v.add(Verificacao.bloqueante("ha-posicoes", !posicoes.isEmpty(), posicoes.size() + " posições"));
        var confidenciais = posicoes.stream()
                .filter(p -> p.aplicacao().diasConfidencialidade() > 0)
                .count();
        v.add(Verificacao.informativa(
                "sem-posicao-confidencial",
                confidenciais == 0,
                confidenciais + " posição(ões) com prazo de confidencialidade declarado"));
        if (patrimonioLiquido.signum() > 0) {
            var diferenca = saldoSemDerivativos().subtract(patrimonioLiquido);
            var relativa = diferenca.abs().divide(patrimonioLiquido, 6, RoundingMode.HALF_UP);
            v.add(Verificacao.informativa(
                    "saldo-contra-pl",
                    relativa.compareTo(new BigDecimal("0.001")) <= 0,
                    "ativos − a pagar − PL = R$ " + diferenca.setScale(2, RoundingMode.HALF_UP) + " ("
                            + relativa.movePointRight(2).setScale(3, RoundingMode.HALF_UP) + "% do PL)"));
        }
        return v;
    }
}
