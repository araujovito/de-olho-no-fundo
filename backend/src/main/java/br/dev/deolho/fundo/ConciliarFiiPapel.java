package br.dev.deolho.fundo;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.fii.ConciliacaoPorCodigo;
import br.dev.deolho.fundo.carteira.fii.LinhaRelatorio;
import br.dev.deolho.fundo.carteira.fii.LoteInforme;
import br.dev.deolho.fundo.carteira.fii.ResultadoPorCodigo;
import br.dev.deolho.fundo.carteira.relatorio.ExtratorRelatorioGerencial;
import br.dev.deolho.fundo.carteira.relatorio.PerfilTabela;
import br.dev.deolho.fundo.carteira.relatorio.RelatorioGerencial;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

/** Conciliação de KNCR11, KNSC11 e KNUQ11: nunca mistura competências ou usa a carteira de outro fundo. */
@Service
class ConciliarFiiPapel {
    private static final String CNPJ_KNCR = "16706958000132";
    private static final String CNPJ_KNSC = "35864448000138";
    private static final Set<String> TIPOS = Set.of("CRI/CRA", "CRI", "CRA");
    private final ExtratorRelatorioGerencial extrator;

    ConciliarFiiPapel(ExtratorRelatorioGerencial extrator) {
        this.extrator = extrator;
    }

    record FonteRelatorio(long idFundosNet, LocalDate dataReferencia, int versao) {
        FonteRelatorio {
            if (idFundosNet <= 0 || dataReferencia == null || versao <= 0)
                throw new IllegalArgumentException("Metadados do relatório ausentes");
        }

        String url() {
            return "https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=" + idFundosNet;
        }
    }

    record LoteSemChave(InformeFiiCvm.AtivoFii ativo, String motivo) {}

    record Resultado(
            String cnpj,
            LocalDate dataReferencia,
            int versaoInforme,
            String urlInforme,
            String sha256Informe,
            List<String> arquivosInforme,
            FonteRelatorio relatorio,
            String sha256Relatorio,
            List<Verificacao> verificacoes,
            ResultadoPorCodigo conciliacao,
            List<LoteSemChave> lotesSemChave,
            List<RelatorioGerencial.Linha> linhasAgrupadas,
            BigDecimal totalCriInformeReais,
            BigDecimal totalCriRelatorioMilhoes,
            BigDecimal valorInformeLigadoReais,
            Optional<BigDecimal> fracaoInformeLigada) {}

    Resultado conciliarKncr(InformeFiiCvm.LoteTrimestral lote, FonteRelatorio fonte, byte[] pdf) {
        return conciliar(lote, fonte, pdf, CNPJ_KNCR, "KNCR11", "16.706.958/0001-32", PerfilTabela.KINEA_CRI);
    }

    Resultado conciliarKnsc(InformeFiiCvm.LoteTrimestral lote, FonteRelatorio fonte, byte[] pdf) {
        return conciliar(lote, fonte, pdf, CNPJ_KNSC, "KNSC11", "35.864.448/0001-38", PerfilTabela.KINEA_CRI);
    }

    Resultado conciliarKnuq(InformeFiiCvm.LoteTrimestral lote, FonteRelatorio fonte, byte[] pdf) {
        var fundo = FundoConciliavel.KNUQ11;
        return conciliar(
                lote, fonte, pdf, fundo.cnpj, fundo.name(), fundo.cnpjFormatado, PerfilTabela.KINEA_UNIQUE_CRI);
    }

    private Resultado conciliar(
            InformeFiiCvm.LoteTrimestral lote,
            FonteRelatorio fonte,
            byte[] pdf,
            String cnpj,
            String ticker,
            String cnpjFormatado,
            PerfilTabela perfil) {
        if (!cnpj.equals(lote.cnpjClasse()))
            throw new IllegalArgumentException("A conciliação " + ticker + " exige informe da classe " + ticker);
        var data = fonte.dataReferencia();
        var t = lote.trimestres().stream()
                .filter(x -> x.dataReferencia().equals(data))
                .max(Comparator.comparingInt(InformeFiiCvm.TrimestreFii::versao))
                .orElseThrow(() -> new IllegalArgumentException("Sem informe trimestral na data exata do relatório"));
        conferirCapa(pdf, fonte, ticker, cnpjFormatado);
        var r = extrator.extrair(pdf, fonte.url(), perfil);
        var verificacoes = r.verificar(Optional.empty());
        Verificacao.exigir(fonte.url(), verificacoes);
        var linhas = new ArrayList<LinhaRelatorio>();
        var agrupadas = new ArrayList<RelatorioGerencial.Linha>();
        BigDecimal totalRel = BigDecimal.ZERO;
        for (var l : r.linhas()) {
            if (!TIPOS.contains(l.tipoInformado())) continue;
            totalRel = totalRel.add(l.valorMilhoes());
            if (l.codigoAgrupado()) {
                agrupadas.add(l);
                continue;
            }
            linhas.add(new LinhaRelatorio(
                    l.ordem(),
                    l.codigoTitulo().orElseThrow(),
                    l.devedor().orElse(""),
                    l.indexador(),
                    l.valorMilhoes(),
                    fonte.url() + " p." + l.origem().pagina() + " " + l.origem()));
        }
        var lotes = new ArrayList<LoteInforme>();
        var semChave = new ArrayList<LoteSemChave>();
        BigDecimal totalInforme = BigDecimal.ZERO;
        var csvAtivo = lote.arquivos().stream()
                .filter(x -> x.contains("_ativo_"))
                .findFirst()
                .orElseThrow();
        for (var a : t.ativos()) {
            if (!TIPOS.contains(a.tipo())) continue;
            if (a.valor().signum() < 0) {
                throw new DocumentoRecusado(lote.fonte().toString(), "posição de crédito negativa");
            }
            totalInforme = totalInforme.add(a.valor());
            if (a.codigoTitulo().isEmpty()) {
                semChave.add(new LoteSemChave(a, "CÓDIGO_AUSENTE_OU_AMBÍGUO"));
                continue;
            }
            if (a.quantidade() == null) {
                semChave.add(new LoteSemChave(a, "QUANTIDADE_AUSENTE"));
                continue;
            }
            long qtd;
            try {
                qtd = a.quantidade().longValueExact();
            } catch (ArithmeticException e) {
                semChave.add(new LoteSemChave(a, "QUANTIDADE_NÃO_INTEIRA_OU_FORA_DO_LIMITE"));
                continue;
            }
            if (qtd < 0) {
                throw new DocumentoRecusado(lote.fonte().toString(), "posição de crédito negativa");
            }
            lotes.add(new LoteInforme(
                    a.codigoTitulo().orElseThrow(),
                    a.emissor(),
                    qtd,
                    a.valor(),
                    csvAtivo + " registro " + a.registroCsv()));
        }
        var resultado = new ConciliacaoPorCodigo().conciliar(linhas, lotes);
        var ligado = resultado.grupos().stream()
                .map(ResultadoPorCodigo.Grupo::somaInformeMilhoes)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .movePointRight(6);
        var fracao = totalInforme.signum() > 0
                ? Optional.of(ligado.divide(totalInforme, MathContext.DECIMAL64))
                : Optional.<BigDecimal>empty();
        return new Resultado(
                lote.cnpjClasse(),
                data,
                t.versao(),
                lote.fonte().toString(),
                lote.sha256(),
                List.copyOf(lote.arquivos()),
                fonte,
                CsvCvm.sha256(pdf),
                List.copyOf(verificacoes),
                resultado,
                List.copyOf(semChave),
                List.copyOf(agrupadas),
                totalInforme,
                totalRel,
                ligado,
                fracao);
    }

    /** O coletor opt-in usa a mesma prova de identidade, mesmo antes de existir informe trimestral. */
    static void conferirCapaKncr(byte[] pdf, FonteRelatorio fonte) {
        conferirCapaFundo(pdf, fonte, FundoConciliavel.KNCR11);
    }

    static void conferirCapaFundo(byte[] pdf, FonteRelatorio fonte, FundoConciliavel fundo) {
        conferirCapa(pdf, fonte, fundo.name(), fundo.cnpjFormatado);
    }

    private static void conferirCapa(byte[] pdf, FonteRelatorio fonte, String ticker, String cnpjFormatado) {
        if (pdf == null || pdf.length > 30 * 1024 * 1024)
            throw new DocumentoRecusado(fonte.url(), "PDF ausente ou grande demais");
        try (var doc = Loader.loadPDF(pdf)) {
            var leitor = new PDFTextStripper();
            leitor.setSortByPosition(true);
            leitor.setStartPage(1);
            leitor.setEndPage(1);
            var texto = leitor.getText(doc).replaceAll("\\s+", " ");
            var data = fonte.dataReferencia().format(DateTimeFormatter.ofPattern("dd/MM/yy"));
            if (!texto.contains(ticker)
                    || !texto.contains(cnpjFormatado)
                    || !texto.contains("COTA PATRIMONIAL EM " + data))
                throw new DocumentoRecusado(fonte.url(), "Capa não confirma " + ticker + ", CNPJ e data do informe");
        } catch (IOException e) {
            throw new DocumentoRecusado(fonte.url(), "PDF de relatório ilegível", e);
        }
    }
}
