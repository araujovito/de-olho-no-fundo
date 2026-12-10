package br.dev.deolho.fundo.holding;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.holding.Insumo.Tipo;
import br.dev.deolho.fundo.holding.SomaDasPartes.Entrada;
import br.dev.deolho.fundo.holding.SomaDasPartes.TipoEntrada;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Monta os insumos do motor da holding (Itaúsa, 30/09/2026) a partir dos documentos já lidos, e confere tudo antes:
 * uma regra bloqueante reprovada recusa a importação inteira ({@link DocumentoRecusado}).
 *
 * <p>Fontes: CSVs do ITR de 2026 (índice, DRE individual e consolidada, DFC individual pelo método indireto), CSVs
 * do FRE de 2026 (índice e participações), o PDF do ITR gerado pela CVM (texto das notas e do Relatório da
 * Administração) e os recursos versionados em {@code holding/itausa-2026-09-30/} (transcrições das tabelas sem
 * camada de texto, soma das partes publicada e causas declaradas).
 */
public final class Importacao {
    public static final LocalDate PERIODO = LocalDate.of(2026, 9, 30);
    public static final LocalDate INICIO_EXERCICIO = LocalDate.of(2026, 1, 1);
    public static final String URL_QUADRO =
            "https://ri.itausa.com.br/informacoes-financeiras/valor-do-portfolio-e-desconto/";
    public static final String ROTULO_RI = "gerencial, RI";
    public static final String ROTULO_NOTA = "CVM, nota explicativa";
    public static final String ROTULO_TRANSCRICAO = "CVM, nota explicativa (transcrição conferida)";
    static final String CONTROLADORES = "Atribuído a Sócios da Empresa Controladora";

    /** Os arquivos lidos, com o nome dentro do ZIP, o SHA-256 do ZIP e o endereço oficial. */
    public record Fontes(
            String zipItr,
            String shaItr,
            String itrIndice,
            String itrDreInd,
            String itrDreCon,
            String itrDfcInd,
            String zipFre,
            String shaFre,
            String freIndice,
            String freParticipacao,
            String pdfArquivo,
            String shaPdf,
            byte[] pdf,
            String movimentacao,
            String reconciliacao,
            String somaDasPartes,
            String causas) {}

    public record Lote(
            String cnpjHolding,
            LocalDate periodo,
            List<Insumo> insumos,
            List<Entrada> somaDasPartes,
            List<Verificacao> verificacoes) {}

    private Importacao() {}

    public static Lote montar(Fontes f) throws IOException {
        var v = new ArrayList<Verificacao>();
        var insumos = new ArrayList<Insumo>();
        var cnpjs = new HashSet<String>();
        cnpjs.add(Investida.CNPJ_ITAUSA);
        Investida.DA_ITAUSA.stream().map(Investida::cnpj).filter(c -> c != null).forEach(cnpjs::add);

        // ---- índice do ITR: versão, ID, entrega e link de cada companhia
        var entregas = LeitorCvm.indice(f.itrIndice(), "itr_cia_aberta_2026.csv", cnpjs).stream()
                .filter(e -> e.referencia().equals(PERIODO))
                .collect(Collectors.toMap(LeitorCvm.Entrega::cnpj, e -> e, (a, b) -> a.versao() >= b.versao() ? a : b));
        var itrItausa = entregas.get(Investida.CNPJ_ITAUSA);
        if (itrItausa == null) throw new DocumentoRecusado("ITR da Itaúsa", "sem ITR de 30/09/2026 no índice da CVM");

        // ---- CSV individual: equivalência (3.04.06) e proventos (6.02.07, 6.03.03)
        var dreInd = LeitorCvm.contas(f.itrDreInd(), "itr_cia_aberta_DRE_ind_2026.csv", cnpjs, PERIODO);
        var dfcInd = LeitorCvm.contas(f.itrDfcInd(), "itr_cia_aberta_DFC_MI_ind_2026.csv", cnpjs, PERIODO);
        var dreCon = LeitorCvm.contas(f.itrDreCon(), "itr_cia_aberta_DRE_con_2026.csv", cnpjs, PERIODO);
        var equivalencia = acumulada(dreInd, Investida.CNPJ_ITAUSA, "3.04.06");
        equivalencia.ifPresent(c -> insumos.add(
                new Insumo(Tipo.EQUIVALENCIA_CVM, null, PERIODO, conta(c, f, entregas, "CVM, ITR individual"), null)));
        acumulada(dfcInd, Investida.CNPJ_ITAUSA, "6.02.07")
                .ifPresent(c -> insumos.add(new Insumo(
                        Tipo.PROVENTO_RECEBIDO_CVM,
                        null,
                        PERIODO,
                        conta(c, f, entregas, "CVM, ITR individual"),
                        null)));
        acumulada(dfcInd, Investida.CNPJ_ITAUSA, "6.03.03")
                .ifPresent(c -> insumos.add(new Insumo(
                        Tipo.PROVENTO_PAGO_CVM, null, PERIODO, conta(c, f, entregas, "CVM, ITR individual"), null)));

        // ---- lucro de cada investida (consolidado, atribuído aos controladores)
        for (var inv : Investida.DA_ITAUSA) {
            if (inv.chave().equals("nts")) continue;
            var lucro = inv.cnpj() == null ? Optional.<LeitorCvm.Conta>empty() : lucroControladores(dreCon, inv.cnpj());
            Valor valor = lucro.map(c -> conta(c, f, entregas, "CVM, ITR consolidado"))
                    .orElseGet(() -> Valor.naoLocalizado(Valor.MILHOES, semLucro(inv, entregas)));
            insumos.add(new Insumo(Tipo.LUCRO_INVESTIDA, inv.chave(), PERIODO, valor, null));
        }

        // ---- FRE: participação declarada, com a versão e a entrega do índice
        var freEntregas =
                LeitorCvm.indice(f.freIndice(), "fre_cia_aberta_2026.csv", java.util.Set.of(Investida.CNPJ_ITAUSA));
        var participacoes = LeitorCvm.participacoesFre(
                f.freParticipacao(), "fre_cia_aberta_participacao_sociedade_2026.csv", Investida.CNPJ_ITAUSA);
        for (var p : participacoes) {
            var inv = p.cnpjSociedade().equals("00000000000000")
                    ? Investida.porChave("ith-zux-cayman")
                    : Investida.porCnpj(p.cnpjSociedade());
            if (inv.isEmpty() || p.percentual() == null) continue;
            var entrega = freEntregas.stream()
                    .filter(e -> e.versao() == p.versao() && e.documento().equals(p.documento()))
                    .findFirst()
                    .orElseThrow(() -> new IOException("FRE " + p.documento() + " sem entrega no índice"));
            var origem = new Origem(
                    f.zipFre() + "/" + p.arquivo(),
                    p.linha(),
                    null,
                    p.versao(),
                    p.documento(),
                    entrega.entregaEm(),
                    f.shaFre(),
                    entrega.url(),
                    "CVM, FRE");
            insumos.add(new Insumo(
                    Tipo.PARTICIPACAO_FRE,
                    inv.get().chave(),
                    entrega.entregaEm(),
                    Valor.informado(
                            p.percentual().setScale(2, java.math.RoundingMode.UNNECESSARY), Valor.PERCENTUAL, origem),
                    null));
        }
        v.add(Verificacao.bloqueante(
                "fre-sociedades",
                participacoes.size() == Investida.DA_ITAUSA.size(),
                participacoes.size() + " sociedades no FRE da Itaúsa; o catálogo tem " + Investida.DA_ITAUSA.size()));

        // ---- PDF do ITR: âncoras, trechos e causas
        var pdf = PaginasPdf.ler(f.pdf());
        var base = new Origem(
                f.pdfArquivo(),
                null,
                null,
                itrItausa.versao(),
                itrItausa.documento(),
                itrItausa.entregaEm(),
                f.shaPdf(),
                itrItausa.url(),
                ROTULO_NOTA);
        for (var ancora : List.of(
                Map.entry(60, "12.2. Movimentação dos investimentos"),
                Map.entry(63, "12.3. Reconciliação dos investimentos"),
                Map.entry(31, "Valor de Mercado do Portfólio"))) {
            v.add(Verificacao.bloqueante(
                    "ancora-p" + ancora.getKey(),
                    pdf.contem(ancora.getKey(), ancora.getValue()),
                    "página " + ancora.getKey() + " do PDF traz \"" + ancora.getValue() + "\""));
        }
        var titulo = pdf.pagina(60)
                .flatMap(p -> p.palavras().stream()
                        .filter(w -> w.texto().equals("Movimentação"))
                        .findFirst())
                .map(w -> w.linhaBase())
                .orElse(Float.MAX_VALUE);
        var numeros = pdf.numerosAbaixoDe(60, titulo + 1);
        v.add(Verificacao.informativa(
                "tabela-12.2-sem-camada-de-texto",
                numeros == 0,
                numeros == 0
                        ? "a tabela da página 60 é desenho vetorial, sem números no texto: entra pela transcrição"
                                + " conferida"
                        : numeros + " números no texto da tabela da página 60: a leitura por palavras passou a ser"
                                + " possível e deve substituir a transcrição"));

        var lidos = new Trechos(pdf, v, base);
        var aegeaNota = lidos.numero(
                "nota-aegea-percentual",
                62,
                "participação da ITAÚSA no Capital social total da Aegea de ([\\d,]+)% para ([\\d,]+)%",
                2,
                false);
        var alpaNota = lidos.numero(
                "nota-alpargatas-percentual",
                62,
                "passando a ITAÚSA a deter uma participação total de ([\\d,]+)%",
                1,
                true);
        var itauNota = lidos.numero(
                "nota-itau-percentual-total",
                65,
                "totalizando ([\\d,]+)% \\(([\\d,]+)% em 31 de dezembro de 2025\\) de participação no capital social",
                1,
                false);
        var aegeaRi = lidos.numero(
                "ri-aegea-percentual",
                22,
                "participação no capital total da investida de ([\\d,]+)% para ([\\d,]+)%",
                2,
                false);
        var recebidosRi = lidos.numero(
                "ri-proventos-recebidos",
                29,
                "recebimento de proventos das investidas \\(\\+R\\$ ([\\d.]+) milhões\\)",
                1,
                false);
        var pagosRi = lidos.numero(
                "ri-proventos-pagos",
                29,
                "pagamento de proventos aos acionistas \\(-R\\$ ([\\d.]+) milhões\\)",
                1,
                false);
        var navRi = lidos.numero(
                "ri-valor-liquido-2026-09-30",
                22,
                "Valor de Mercado do Portfólio \\(NAV\\) ?4? ([\\d.]{5,})",
                1,
                false);
        var vmRi = lidos.numero(
                "ri-valor-mercado-itausa-2026-09-30", 22, "Valor de Mercado da Itaúsa (?:3 )?([\\d.]{5,})", 1, false);
        var aegeaOn = lidos.numero("ri-aegea-ordinarias", 31, "totalizando R\\$ ([\\d.]+) milhões\\)", 1, false);
        var aegeaPn = lidos.numero("ri-aegea-preferenciais", 31, "\\(R\\$ ([\\d.]+) milhões\\), para Copa", 1, false);
        var itauMercado = lidos.numero(
                "nota-itau-valor-mercado-total",
                61,
                "corresponde a R\\$ ?([\\d.]+) \\(R\\$ ?[\\d.]+ em 31 de dezembro de 2025\\)",
                1,
                false);
        v.add(Verificacao.bloqueante(
                "trecho-desconto-publicado-2026-09-30",
                pdf.contem(22, "17,9%"),
                "página 22 traz o desconto de holding de 17,9%"));

        // ---- transcrições conferidas
        var mov = TabelaTranscrita.ler("nota-12-2-movimentacao.csv", f.movimentacao());
        var rec = TabelaTranscrita.ler("nota-12-3-reconciliacao.csv", f.reconciliacao());
        v.addAll(VerificacoesNota.movimentacao(mov));
        v.add(VerificacoesNota.contraCvm(
                mov, equivalencia.map(LeitorCvm.Conta::emMilhoes).orElse(null)));
        v.addAll(VerificacoesNota.reconciliacao(rec, mov));
        var origemMov = base.naPagina(mov.pagina()).comRotulo(ROTULO_TRANSCRICAO);
        var origemRec = base.naPagina(rec.pagina()).comRotulo(ROTULO_TRANSCRICAO);
        var resultado = mov.exigir("resultado");
        for (var col : mov.colunas()) {
            if (col.equals("total")) continue;
            var celula = resultado.celula(col);
            var valor = celula.traco()
                    ? Valor.informado(BigDecimal.ZERO, Valor.MILHOES, origemMov)
                    : Valor.informado(celula.valor(), Valor.MILHOES, origemMov);
            insumos.add(new Insumo(Tipo.EQUIVALENCIA_NOTA, Investida.exigir(col).chave(), PERIODO, valor, null));
        }
        var pct = rec.exigir("percentual");
        for (var col : rec.colunas()) {
            var valor = Valor.informado(pct.celula(col).valor(), Valor.PERCENTUAL, origemRec);
            insumos.add(new Insumo(Tipo.PARTICIPACAO_NOTA_DIRETA, col, PERIODO, valor, null));
            if (!col.equals("itau-unibanco"))
                insumos.add(new Insumo(Tipo.PARTICIPACAO_NOTA, col, PERIODO, valor, null));
        }
        aegeaNota.ifPresent(x -> {
            insumos.add(new Insumo(Tipo.PARTICIPACAO_NOTA, "aegea", PERIODO, x, null));
            insumos.add(new Insumo(Tipo.PARTICIPACAO_NOTA_DIRETA, "aegea", PERIODO, x, null));
        });
        alpaNota.ifPresent(x -> v.add(Verificacao.bloqueante(
                "alpargatas-texto-contra-tabela",
                x.valor().compareTo(pct.celula("alpargatas").valor()) == 0,
                "texto da nota 12.2.3 (" + x.valor() + "%) × tabela 12.3 ("
                        + pct.celula("alpargatas").valor() + "%)")));
        itauNota.ifPresent(x -> insumos.add(new Insumo(Tipo.PARTICIPACAO_NOTA, "itau-unibanco", PERIODO, x, null)));
        var ra = base.comRotulo(ROTULO_RI);
        aegeaRi.ifPresent(
                x -> insumos.add(new Insumo(Tipo.PARTICIPACAO_RI, "aegea", PERIODO, comRotulo(x, ROTULO_RI), null)));
        recebidosRi.ifPresent(
                x -> insumos.add(new Insumo(Tipo.PROVENTO_RECEBIDO_RI, null, PERIODO, comRotulo(x, ROTULO_RI), null)));
        pagosRi.ifPresent(x -> insumos.add(new Insumo(
                Tipo.PROVENTO_PAGO_RI,
                null,
                PERIODO,
                Valor.informado(x.valor().negate(), Valor.MILHOES, x.origem().comRotulo(ROTULO_RI)),
                null)));

        // ---- causas declaradas: só entram se o trecho estiver na página
        for (var causa : causas(f.causas())) {
            boolean achou = pdf.contem(causa.pagina(), causa.trecho());
            v.add(Verificacao.bloqueante(
                    "causa-" + causa.tipo() + "-" + causa.investida() + "-p" + causa.pagina(),
                    achou,
                    "trecho da causa " + (achou ? "encontrado" : "não encontrado") + " na página " + causa.pagina()));
            var tipo =
                    switch (causa.tipo()) {
                        case "participacao" -> Tipo.CAUSA_PARTICIPACAO;
                        case "equivalencia" -> Tipo.CAUSA_EQUIVALENCIA;
                        case "proventos" -> Tipo.CAUSA_PROVENTOS;
                        case "metodo" -> Tipo.METODO_SEM_EQUIVALENCIA;
                        default -> throw new IllegalArgumentException("Tipo de causa desconhecido: " + causa.tipo());
                    };
            var origem = base.naPagina(causa.pagina()).comRotulo(causa.rotulo());
            insumos.add(new Insumo(
                    tipo,
                    causa.investida().isEmpty()
                            ? null
                            : Investida.exigir(causa.investida()).chave(),
                    PERIODO,
                    Valor.naoSeAplica("texto", "trecho do documento", origem),
                    PaginasPdf.normalizar(causa.trecho())));
        }

        // ---- soma das partes publicada
        var entradas = SomaDasPartes.ler(f.somaDasPartes(), (fonte, pagina, linha) -> switch (fonte) {
            case "ra" -> ra.naPagina(pagina);
            case "quadro" ->
                new Origem(
                        null,
                        null,
                        null,
                        null,
                        "Valor do portfólio e desconto (quadro mensal do RI)",
                        null,
                        null,
                        URL_QUADRO,
                        ROTULO_RI);
            default -> throw new IllegalArgumentException("Fonte desconhecida no quadro: " + fonte);
        });
        for (var data : entradas.stream().map(Entrada::data).distinct().sorted().toList()) {
            var doQuadro = entradas.stream().filter(e -> e.data().equals(data)).toList();
            var vm = SomaDasPartes.unica(doQuadro, TipoEntrada.VALOR_MERCADO_HOLDING);
            var partes = doQuadro.stream()
                    .filter(e -> e.tipo() != TipoEntrada.VALOR_MERCADO_HOLDING)
                    .toList();
            var r = SomaDasPartes.calcular(partes, vm);
            v.add(Verificacao.bloqueante(
                    "soma-das-partes-" + data,
                    r.valorLiquidoConfere(),
                    "soma das linhas = " + r.valorLiquido().valor().toPlainString() + "; valor líquido publicado = "
                            + r.valorLiquidoPublicado().valor().valor().toPlainString()));
            for (var e : doQuadro)
                if (e.tipo() == TipoEntrada.INVESTIDA && e.participacao().temNumero())
                    insumos.add(new Insumo(Tipo.PARTICIPACAO_RI, e.investida(), data, e.participacao(), null));
        }
        var setembro = entradas.stream().filter(e -> e.data().equals(PERIODO)).toList();
        navRi.ifPresent(x -> v.add(igual(
                "quadro-valor-liquido-contra-texto-p22",
                linha(setembro, TipoEntrada.VALOR_LIQUIDO_PUBLICADO, null),
                x.valor(),
                true)));
        vmRi.ifPresent(x -> v.add(igual(
                "quadro-valor-itausa-contra-texto-p22",
                linha(setembro, TipoEntrada.VALOR_MERCADO_HOLDING, null),
                x.valor(),
                true)));
        itauMercado.ifPresent(x -> v.add(igual(
                "quadro-itau-contra-nota-p61",
                linha(setembro, TipoEntrada.INVESTIDA, "itau-unibanco"),
                x.valor(),
                false)));
        var mercado = mov.exigir("mercado-2026-09-30");
        for (var col : List.of("motiva", "alpargatas", "dexco"))
            v.add(igual(
                    "quadro-" + col + "-contra-nota-p60",
                    linha(setembro, TipoEntrada.INVESTIDA, col),
                    mercado.celula(col).valor(),
                    false));
        v.add(igual(
                "quadro-copa-contra-saldo-contabil-p60",
                linha(setembro, TipoEntrada.INVESTIDA, "copa-energia"),
                mov.exigir("saldo-final").celula("copa-energia").valor(),
                false));
        if (aegeaOn.isPresent() && aegeaPn.isPresent())
            v.add(igual(
                    "quadro-aegea-contra-texto-p31",
                    linha(setembro, TipoEntrada.INVESTIDA, "aegea"),
                    aegeaOn.get().valor().add(aegeaPn.get().valor()),
                    false));

        Verificacao.exigir("motor da holding, Itaúsa 30/09/2026", v);
        return new Lote(Investida.CNPJ_ITAUSA, PERIODO, List.copyOf(insumos), entradas, List.copyOf(v));
    }

    static Valor comRotulo(Valor x, String rotulo) {
        return Valor.informado(x.valor(), x.unidade(), x.origem().comRotulo(rotulo));
    }

    static BigDecimal linha(List<Entrada> entradas, TipoEntrada tipo, String investida) {
        return entradas.stream()
                .filter(e -> e.tipo() == tipo && (investida == null || investida.equals(e.investida())))
                .map(e -> e.valor().valor())
                .findFirst()
                .orElse(null);
    }

    static Verificacao igual(String regra, BigDecimal quadro, BigDecimal documento, boolean bloqueante) {
        boolean ok = quadro != null && documento != null && quadro.compareTo(documento) == 0;
        var detalhe = "quadro " + (quadro == null ? "ausente" : quadro.toPlainString()) + " × documento "
                + (documento == null ? "ausente" : documento.toPlainString());
        return bloqueante ? Verificacao.bloqueante(regra, ok, detalhe) : Verificacao.informativa(regra, ok, detalhe);
    }

    /** A conta acumulada do exercício (DT_INI_EXERC = 01/01): a DRE do ITR traz também o trimestre. */
    static Optional<LeitorCvm.Conta> acumulada(List<LeitorCvm.Conta> contas, String cnpj, String codigo) {
        var achadas = contas.stream()
                .filter(c -> c.cnpj().equals(cnpj) && c.codigo().equals(codigo))
                .filter(c -> INICIO_EXERCICIO.equals(c.inicio()))
                .toList();
        if (achadas.size() > 1) throw new IllegalArgumentException("Conta " + codigo + " repetida para " + cnpj);
        return achadas.stream().findFirst();
    }

    /**
     * O lucro atribuído aos controladores na DRE consolidada, acumulado: a conta de nível 3 com essa descrição (3.11.01
     * no plano das empresas, 3.09.01 no dos bancos). Procurar pela descrição, e não pelo código, é o que funciona
     * nos dois planos.
     */
    static Optional<LeitorCvm.Conta> lucroControladores(List<LeitorCvm.Conta> contas, String cnpj) {
        var achadas = contas.stream()
                .filter(c -> c.cnpj().equals(cnpj) && INICIO_EXERCICIO.equals(c.inicio()))
                .filter(c -> c.descricao().equalsIgnoreCase(CONTROLADORES))
                .filter(c -> c.codigo().matches("3\\.\\d{2}\\.01"))
                .toList();
        if (achadas.size() > 1) throw new IllegalArgumentException("Lucro dos controladores repetido para " + cnpj);
        return achadas.stream().findFirst();
    }

    static String semLucro(Investida inv, Map<String, LeitorCvm.Entrega> entregas) {
        if (inv.cnpj() == null) return "controlada no exterior, sem CNPJ nem registro na CVM";
        if (inv.chave().equals("copa-energia")) return "sem registro na CVM: lacuna declarada (roteiro, I2)";
        if (!entregas.containsKey(inv.cnpj())) return "sem ITR de 30/09/2026 nos dados abertos da CVM";
        return "conta de lucro atribuído aos controladores não localizada na DRE consolidada";
    }

    static Valor conta(LeitorCvm.Conta c, Fontes f, Map<String, LeitorCvm.Entrega> entregas, String rotulo) {
        var e = entregas.get(c.cnpj());
        var origem = new Origem(
                f.zipItr() + "/" + c.arquivo(),
                c.linha(),
                null,
                c.versao(),
                e == null ? null : e.documento(),
                e == null ? null : e.entregaEm(),
                f.shaItr(),
                e == null ? null : e.url(),
                rotulo);
        return Valor.informado(c.emMilhoes(), Valor.MILHOES, origem);
    }

    record Causa(String tipo, String investida, int pagina, String rotulo, String trecho) {}

    static List<Causa> causas(String texto) {
        var lista = new ArrayList<Causa>();
        boolean cabecalho = false;
        for (var l : texto.split("\r?\n")) {
            if (l.isBlank() || l.startsWith("#")) continue;
            var c = l.split(";", 5);
            if (!cabecalho) {
                if (!l.equals("tipo;investida;pagina;rotulo;trecho"))
                    throw new IllegalArgumentException("Cabeçalho inesperado em causas-declaradas.csv");
                cabecalho = true;
                continue;
            }
            if (c.length != 5) throw new IllegalArgumentException("causas-declaradas.csv: linha incompleta: " + l);
            lista.add(new Causa(c[0], c[1], Integer.parseInt(c[2]), c[3], c[4]));
        }
        return lista;
    }

    /** Números tirados do texto do PDF por expressão regular; cada um vira uma regra bloqueante. */
    private record Trechos(PaginasPdf pdf, List<Verificacao> v, Origem base) {
        Optional<Valor> numero(String chave, int pagina, String padrao, int grupo, boolean ultimo) {
            var achados = pdf.procurar(pagina, Pattern.compile(padrao));
            v.add(Verificacao.bloqueante(
                    "trecho-" + chave, !achados.isEmpty(), "página " + pagina + ": /" + padrao + "/"));
            if (achados.isEmpty()) return Optional.empty();
            var m = ultimo ? achados.getLast() : achados.getFirst();
            var unidade = padrao.contains("%") ? Valor.PERCENTUAL : Valor.MILHOES;
            return Optional.of(
                    Valor.informado(NumeroImpresso.ler(m.group(grupo)).valor(), unidade, base.naPagina(pagina)));
        }
    }
}
