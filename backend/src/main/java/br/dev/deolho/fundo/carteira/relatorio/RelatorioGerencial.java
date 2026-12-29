package br.dev.deolho.fundo.carteira.relatorio;

import br.dev.deolho.fundo.carteira.CodigoDoTitulo;
import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.relatorio.PalavraPdf.Retangulo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A tabela de devedores de um Relatório Gerencial, como a gestora a publicou. Valores em R$ milhões, com uma
 * casa decimal, exatamente como impressos.
 */
public record RelatorioGerencial(
        String perfil,
        List<Linha> linhas,
        BigDecimal totalMilhoes,
        Retangulo origemTotal,
        List<String> linhasIncompletas) {

    public RelatorioGerencial {
        linhas = List.copyOf(linhas);
        linhasIncompletas = List.copyOf(linhasIncompletas);
    }

    /**
     * Uma linha da tabela. {@code devedor} falta nas linhas de caixa, que não têm devedor; {@code tipo} falta
     * quando a gestora escreve algo fora dos tipos conhecidos (fica em {@code tipoInformado}).
     */
    public record Linha(
            int ordem,
            Optional<String> devedor,
            String setor,
            String regiao,
            String garantia,
            Optional<String> tipo,
            String tipoInformado,
            String indexador,
            BigDecimal taxa,
            BigDecimal valorMilhoes,
            BigDecimal percentualPl,
            Retangulo origem,
            String codigoInformado) {
        public Linha(
                int ordem,
                Optional<String> devedor,
                String setor,
                String regiao,
                String garantia,
                Optional<String> tipo,
                String tipoInformado,
                String indexador,
                BigDecimal taxa,
                BigDecimal valorMilhoes,
                BigDecimal percentualPl,
                Retangulo origem) {
            this(
                    ordem,
                    devedor,
                    setor,
                    regiao,
                    garantia,
                    tipo,
                    tipoInformado,
                    indexador,
                    taxa,
                    valorMilhoes,
                    percentualPl,
                    origem,
                    "");
        }

        public Optional<String> codigoTitulo() {
            return Optional.ofNullable(codigoInformado).filter(CodigoDoTitulo::valido);
        }

        public boolean codigoAgrupado() {
            return codigoInformado != null && codigoInformado.matches("(?iu)Múltiplos[¹²³⁴⁵⁶⁷⁸⁹⁰]?");
        }
    }

    /**
     * R$ 1 trilhão em milhões. Nenhum Fiagro chega perto; um total desse tamanho quer dizer que a tabela foi impressa
     * em reais (layout antigo da gestora, até ago/2025), não em R$ milhões.
     */
    static final BigDecimal TETO_EM_MILHOES = new BigDecimal("1000000");

    /** Meio décimo de milhão: o erro máximo de arredondamento de cada valor impresso. */
    static final BigDecimal MEIO_DECIMO = new BigDecimal("0.05");

    public BigDecimal somaDasLinhas() {
        return linhas.stream().map(Linha::valorMilhoes).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Regras que conferem a leitura contra o próprio documento.
     *
     * <p>Bloqueiam: tabela vazia, linha lida pela metade, soma das linhas fora do total declarado além do
     * arredondamento possível (meio décimo por linha) e tabela que não está em R$ milhões. Uma linha perdida na
     * leitura muda a soma e é pega aqui. Valores em reais lidos como milhões passariam pela soma (as duas pontas
     * estão na mesma unidade) e chegariam à página como "R$ 22.853.121 mi"; por isso a unidade é conferida à parte.
     *
     * <p>Informam: o total contra o PL da CDA da mesma data, quando houver, e o %PL de cada linha contra
     * valor ÷ total. Essas divergências são do documento, não da leitura, e são guardadas.
     */
    public List<Verificacao> verificar(Optional<BigDecimal> plCdaEmReais) {
        var v = new ArrayList<Verificacao>();
        v.add(Verificacao.bloqueante("tabela-encontrada", !linhas.isEmpty(), linhas.size() + " linhas"));
        v.add(Verificacao.bloqueante(
                "linhas-completas",
                linhasIncompletas.isEmpty(),
                linhasIncompletas.isEmpty() ? "todas com R$ e %PL" : String.join(" | ", linhasIncompletas)));
        if (perfil.equals(PerfilTabela.KINEA_CRI.nome()) || perfil.equals(PerfilTabela.KINEA_UNIQUE_CRI.nome())) {
            boolean continua = true;
            for (int i = 0; i < linhas.size(); i++) continua &= linhas.get(i).ordem() == i + 1;
            v.add(Verificacao.bloqueante("ordem-continua", continua, "ordem impressa de 1 a " + linhas.size()));
            for (var l : linhas) {
                boolean titulo = Set.of("CRI", "CRA").contains(l.tipoInformado());
                v.add(Verificacao.bloqueante("tipo-conhecido", l.tipo().isPresent(), "linha " + l.ordem()));
                if (titulo) {
                    v.add(Verificacao.bloqueante(
                            "codigo-nas-linhas-de-titulo",
                            l.codigoTitulo().isPresent() || l.codigoAgrupado(),
                            "linha " + l.ordem() + ": " + l.codigoInformado()));
                    if (l.codigoAgrupado())
                        v.add(Verificacao.informativa(
                                "codigo-agrupado",
                                false,
                                "linha " + l.ordem() + ": relatório não identifica os códigos individualmente"));
                }
            }
        }
        var emMilhoes = totalMilhoes.abs().compareTo(TETO_EM_MILHOES) < 0
                && linhas.stream().allMatch(l -> l.valorMilhoes().abs().compareTo(TETO_EM_MILHOES) < 0);
        v.add(Verificacao.bloqueante(
                "escala-em-milhoes",
                emMilhoes,
                emMilhoes
                        ? "total " + totalMilhoes + " em R$ milhões"
                        : "total " + totalMilhoes
                                + ": a tabela parece impressa em reais, não em R$ milhões; layout não suportado"));
        var diferenca = somaDasLinhas().subtract(totalMilhoes);
        var limite = MEIO_DECIMO.multiply(BigDecimal.valueOf(linhas.size() + 1L));
        v.add(Verificacao.bloqueante(
                "soma-contra-total",
                diferenca.abs().compareTo(limite) <= 0,
                "soma " + somaDasLinhas() + " − total " + totalMilhoes + " = " + diferenca + " (limite ±" + limite
                        + ")"));
        plCdaEmReais.ifPresent(pl -> {
            var plMilhoes = pl.movePointLeft(6);
            var dif = totalMilhoes.subtract(plMilhoes);
            v.add(Verificacao.informativa(
                    "total-contra-pl-da-cda",
                    dif.abs().compareTo(MEIO_DECIMO) <= 0,
                    "total " + totalMilhoes + " − PL da CDA " + plMilhoes.setScale(2, RoundingMode.HALF_UP) + " = "
                            + dif.setScale(2, RoundingMode.HALF_UP)));
        });
        if (totalMilhoes.signum() > 0) {
            for (var l : linhas) {
                var calculado = l.valorMilhoes().movePointRight(2).divide(totalMilhoes, 4, RoundingMode.HALF_UP);
                // %PL impresso com uma casa (±0,05) e valor com uma casa (±0,05/total, desprezível aqui)
                var tolerancia = new BigDecimal("0.06");
                if (calculado.subtract(l.percentualPl()).abs().compareTo(tolerancia) > 0)
                    v.add(Verificacao.informativa(
                            "percentual-coerente",
                            false,
                            l.devedor().orElse(l.setor()) + " (linha " + l.ordem() + "): R$ " + l.valorMilhoes()
                                    + " mi é " + calculado.setScale(2, RoundingMode.HALF_UP) + "% do total, impresso "
                                    + l.percentualPl() + "%"));
            }
        }
        return v;
    }
}
