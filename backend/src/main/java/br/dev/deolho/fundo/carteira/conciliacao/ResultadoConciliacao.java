package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.cda.PosicaoCda;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial.Linha;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.*;

/**
 * O que a conciliação de um relatório com a CDA da mesma data encontrou. Imutável.
 *
 * @param linhasDeCaixa linhas sem devedor ("Caixa, contas a pagar, e outros"), que ficam fora da conciliação
 */
public record ResultadoConciliacao(
        YearMonth competencia,
        Tolerancias tolerancias,
        List<Par> pares,
        List<SobraRelatorio> sobrasRelatorio,
        List<SobraCda> sobrasCda,
        List<Linha> linhasDeCaixa,
        List<Divergencia> divergencias) {

    public ResultadoConciliacao {
        pares = List.copyOf(pares);
        sobrasRelatorio = List.copyOf(sobrasRelatorio);
        sobrasCda = List.copyOf(sobrasCda);
        linhasDeCaixa = List.copyOf(linhasDeCaixa);
        divergencias = List.copyOf(divergencias);
    }

    /** Da regra mais estrita à mais frouxa. */
    public enum Etapa {
        TAXA_E_VALOR(1, "mesma taxa e valor dentro do arredondamento do relatório"),
        SO_VALOR(2, "só valor (taxa ausente na CDA ou diferente entre as fontes)"),
        COTA_VALOR_RELATIVO(3, "cota de Fiagro por valor relativo"),
        SOMA_DE_LINHAS(4, "várias linhas do relatório somando uma posição da CDA"),
        TAXA_E_PERCENTUAL_PL(5, "mesma taxa, com o %PL do relatório batendo com o valor da CDA");

        public final int numero;
        public final String descricao;

        Etapa(int numero, String descricao) {
            this.numero = numero;
            this.descricao = descricao;
        }
    }

    /**
     * Quantos candidatos a linha (ou a posição) tinha na etapa que a casou: 1 é alta, 2 é média, 3 ou mais é
     * baixa. Confiança baixa não quer dizer par errado; quer dizer que outro par também cabia na tolerância e
     * que a escolha foi pelo menor erro.
     *
     * <p>Com histórico de trimestres anteriores: um par que o histórico {@linkplain ConcordanciaHistorico#CONFIRMA
     * confirma} sobe um nível (baixa → média, média → alta), porque a mesma ligação já tinha saído de outro par de
     * documentos; um par que o histórico {@linkplain ConcordanciaHistorico#CONTRARIA contraria} fica baixa, por
     * mais que o valor seja único; um par em que {@linkplain ConcordanciaHistorico#ATRIBUTOS_MUDARAM os atributos do
     * título mudaram} desce um nível (alta → média, média → baixa): o histórico liga o devedor a uma chave que, nesta
     * CDA, descreve outro título (quantidade ou taxa fora da tolerância), então a ligação passada deixa de valer como
     * evidência e a própria chave fica suspeita, sem que outro devedor a reivindique. Sem histórico, é só a contagem
     * de candidatos.
     */
    public enum Confianca {
        ALTA,
        MEDIA,
        BAIXA;

        static Confianca deCandidatos(int candidatos) {
            return candidatos <= 1 ? ALTA : candidatos == 2 ? MEDIA : BAIXA;
        }

        static Confianca de(int candidatos, ConcordanciaHistorico historico) {
            var pelaContagem = deCandidatos(candidatos);
            return switch (historico) {
                case SEM_HISTORICO -> pelaContagem;
                case CONFIRMA -> pelaContagem == BAIXA ? MEDIA : ALTA;
                case CONTRARIA -> BAIXA;
                case ATRIBUTOS_MUDARAM -> pelaContagem == ALTA ? MEDIA : BAIXA;
            };
        }
    }

    /**
     * O que o histórico de trimestres anteriores ({@link HistoricoDePares}) diz do par: CONFIRMA se o devedor já
     * estava ligado a esta mesma posição (pelo {@link IdentificadorEstavel}); CONTRARIA se a posição estava ligada a
     * outro devedor; SEM_HISTORICO nos outros casos, inclusive devedor que ganhou posição nova. ATRIBUTOS_MUDARAM
     * quando o devedor estava ligado ao mesmo identificador, mas o título de crédito mudou de quantidade ou de taxa
     * além de {@link Tolerancias.Continuidade}: o identificador é inferido, e a continuidade não fica confirmada. O
     * motivo vai em {@link Par#motivoHistorico()}.
     */
    public enum ConcordanciaHistorico {
        CONFIRMA,
        SEM_HISTORICO,
        CONTRARIA,
        ATRIBUTOS_MUDARAM
    }

    /**
     * Os dois lados do par, lado a lado.
     *
     * @param valorRelatorioMilhoes  soma das linhas, como impressas
     * @param valorCdaMilhoes        valor da posição na CDA, em R$ milhões, sem arredondar
     * @param percentualPlRelatorio  soma do %PL impresso nas linhas
     * @param percentualPlCda        valor da posição ÷ PL da CDA, em %
     * @param erroNormalizado        erro da regra da etapa dividido pela tolerância dela (0 = exato, 1 = no limite)
     * @param regra                  a regra que aceitou o par, com a tolerância usada
     */
    public record Evidencia(
            BigDecimal valorRelatorioMilhoes,
            BigDecimal valorCdaMilhoes,
            BigDecimal percentualPlRelatorio,
            BigDecimal percentualPlCda,
            Optional<Taxa> taxaRelatorio,
            Optional<Taxa> taxaCda,
            double erroNormalizado,
            String regra) {
        public BigDecimal diferencaMilhoes() {
            return valorCdaMilhoes.subtract(valorRelatorioMilhoes);
        }
    }

    /**
     * Uma ou mais linhas do relatório ligadas a uma posição da CDA.
     *
     * @param motivoHistorico por que o histórico não confirmou, quando {@code historico} é ATRIBUTOS_MUDARAM (o que
     *                        mudou, de quanto para quanto, e o limite); vazio nos outros casos
     */
    public record Par(
            Etapa etapa,
            List<Linha> linhas,
            PosicaoCda posicao,
            Evidencia evidencia,
            int candidatos,
            ConcordanciaHistorico historico,
            Confianca confianca,
            Optional<String> motivoHistorico) {
        public Par {
            linhas = List.copyOf(linhas);
            if (motivoHistorico.isPresent() != (historico == ConcordanciaHistorico.ATRIBUTOS_MUDARAM))
                throw new IllegalArgumentException("motivo do histórico só em ATRIBUTOS_MUDARAM, e obrigatório nele");
        }

        /** Par sem motivo de histórico (toda concordância menos ATRIBUTOS_MUDARAM). */
        public Par(
                Etapa etapa,
                List<Linha> linhas,
                PosicaoCda posicao,
                Evidencia evidencia,
                int candidatos,
                ConcordanciaHistorico historico,
                Confianca confianca) {
            this(etapa, linhas, posicao, evidencia, candidatos, historico, confianca, Optional.empty());
        }

        public BigDecimal valorRelatorioMilhoes() {
            return evidencia.valorRelatorioMilhoes();
        }
    }

    public enum TipoDivergencia {
        TAXA_DIVERGE,
        VALOR_DIVERGE,
        PERCENTUAL_INCOERENTE,
        LINHAS_SOMADAS,
        /** A mesma posição (mesmo {@link IdentificadorEstavel}) ligada a devedores diferentes em trimestres consecutivos. */
        NOME_TROCADO_ENTRE_TRIMESTRES,
        /** Para auditoria: o par não é o de menor erro; o histórico desempatou dentro do arredondamento do relatório. */
        PAR_MUDOU_POR_DESEMPATE_HISTORICO
    }

    /**
     * Onde as fontes (ou o relatório consigo mesmo) não dizem a mesma coisa. A redação é neutra: diz o que cada
     * documento informa e não escolhe um lado.
     *
     * <p>No nome trocado entre trimestres, os dois lados do relatório são de trimestres diferentes, e
     * {@code relatorioInforma} já traz os dois com a competência de cada um ("em jun/2026 o relatório chama de X
     * (linha 2, p. 3); em set/2026, de Y (linha 4, p. 3)"); {@code linhas} são as do trimestre atual, e as do
     * anterior, em {@link HistoricoDePares#linhasDe}.
     */
    public record Divergencia(
            TipoDivergencia tipo,
            List<Linha> linhas,
            Optional<PosicaoCda> posicao,
            String relatorioInforma,
            String cdaInforma) {
        public Divergencia {
            linhas = List.copyOf(linhas);
        }

        public String redacao() {
            var relatorio = tipo == TipoDivergencia.NOME_TROCADO_ENTRE_TRIMESTRES
                    ? relatorioInforma
                    : "o relatório informa " + relatorioInforma;
            return relatorio + "; a CDA informa " + cdaInforma;
        }
    }

    public enum MotivoSobraRelatorio {
        SEM_POSICAO_NAS_TOLERANCIAS,
        TIPO_NAO_RECONHECIDO
    }

    public record SobraRelatorio(Linha linha, MotivoSobraRelatorio motivo, String detalhe) {}

    public enum MotivoSobraCda {
        /** Título público, disponibilidades, valores a pagar e a receber, derivativos: o relatório os agrega no caixa. */
        CAIXA_E_EQUIVALENTES,
        /** Cota cujo valor bate com uma linha de caixa do relatório, que fica fora da conciliação. */
        CORRESPONDE_A_LINHA_DE_CAIXA,
        SEM_LINHA_NAS_TOLERANCIAS
    }

    public record SobraCda(PosicaoCda posicao, MotivoSobraCda motivo, String detalhe) {}

    public record ResumoEtapa(Etapa etapa, int linhas, int pares, BigDecimal valorMilhoes) {}

    /** Soma das linhas com devedor: o que a conciliação tenta ligar. */
    public BigDecimal valorConciliavelMilhoes() {
        var linhas = new ArrayList<BigDecimal>();
        pares.forEach(p -> p.linhas().forEach(l -> linhas.add(l.valorMilhoes())));
        sobrasRelatorio.forEach(s -> linhas.add(s.linha().valorMilhoes()));
        return linhas.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal valorConciliadoMilhoes() {
        return pares.stream().map(Par::valorRelatorioMilhoes).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Fração do valor conciliável que ficou conciliada, entre 0 e 1. */
    public BigDecimal fracaoConciliada() {
        var total = valorConciliavelMilhoes();
        return total.signum() == 0 ? BigDecimal.ONE : valorConciliadoMilhoes().divide(total, 6, RoundingMode.HALF_UP);
    }

    public List<ResumoEtapa> porEtapa() {
        var resumo = new ArrayList<ResumoEtapa>();
        for (var etapa : Etapa.values()) {
            var daEtapa = pares.stream().filter(p -> p.etapa() == etapa).toList();
            resumo.add(new ResumoEtapa(
                    etapa,
                    daEtapa.stream().mapToInt(p -> p.linhas().size()).sum(),
                    daEtapa.size(),
                    daEtapa.stream().map(Par::valorRelatorioMilhoes).reduce(BigDecimal.ZERO, BigDecimal::add)));
        }
        return resumo;
    }

    public List<Par> paresDeConfiancaBaixa() {
        return pares.stream().filter(p -> p.confianca() == Confianca.BAIXA).toList();
    }
}
