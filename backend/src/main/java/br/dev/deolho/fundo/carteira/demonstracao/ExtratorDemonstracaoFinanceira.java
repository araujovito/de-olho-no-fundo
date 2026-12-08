package br.dev.deolho.fundo.carteira.demonstracao;

import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.demonstracao.DemonstracaoFinanceira.EstadoGarantia;
import br.dev.deolho.fundo.carteira.demonstracao.DemonstracaoFinanceira.Nota;
import br.dev.deolho.fundo.carteira.demonstracao.DemonstracaoFinanceira.Provisao;
import br.dev.deolho.fundo.carteira.demonstracao.DemonstracaoFinanceira.Subitem;
import br.dev.deolho.fundo.carteira.demonstracao.DemonstracaoFinanceira.TipoTitulo;
import br.dev.deolho.fundo.carteira.demonstracao.DemonstracaoFinanceira.Titulo;
import br.dev.deolho.fundo.carteira.demonstracao.DemonstracaoFinanceira.Valor;
import br.dev.deolho.fundo.carteira.relatorio.LeitorPalavrasPdf;
import br.dev.deolho.fundo.carteira.relatorio.PalavraPdf;
import br.dev.deolho.fundo.carteira.relatorio.PalavraPdf.Retangulo;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lê a Demonstração Financeira anual de um Fiagro (o PDF auditado que o administrador entrega no Fundos.NET).
 *
 * <p>Três partes, cada uma pela forma do documento, não pela posição fixa na página:
 *
 * <ol>
 *   <li><b>Tabelas de composição da carteira</b> (CRA, CRI, CPR). O cabeçalho ("Título", "Emissor", "Rating",
 *       "Devedor", "Código Ativo", "Vencimento" e os anos) dá as colunas. Cada linha começa pelo número e pelo tipo do
 *       título na mesma altura do código, do vencimento e dos valores. Emissor e devedor podem ocupar várias linhas,
 *       centradas na linha do código: cada pedaço vai para a linha da tabela de altura mais próxima.</li>
 *   <li><b>Notas dos títulos</b> ("29. O CRA é lastreado ..."), ligadas à linha da tabela pelo número e pelo tipo.</li>
 *   <li><b>Provisões para perda</b>: os itens ("b) ... provisão para perdas ... no montante de R$ (48.160)") e os
 *       subitens ("b.4) CRA022007KK - ..."), como impressos.</li>
 * </ol>
 *
 * <p>O texto vem do {@link LeitorPalavrasPdf}, na ordem do conteúdo e com a posição de cada palavra. O extrator não
 * corrige grafia, não rateia agregados e não completa o que a DF não imprime. Cada tabela é conferida contra a linha
 * de total dela na própria DF; se não fecha, a leitura é recusada.
 */
public final class ExtratorDemonstracaoFinanceira {
    private static final Pattern NUMERO_LINHA = Pattern.compile("\\d{1,3}");
    private static final Pattern DATA = Pattern.compile("\\d{2}/\\d{2}/\\d{4}");
    private static final Pattern VALOR = Pattern.compile("-|\\(?\\d{1,3}(\\.\\d{3})*(,\\d+)?\\)?");
    /** Código de ativo: letras maiúsculas e dígitos, com ao menos um de cada (CRA022007KK, 22K1802248, 4JATOMZ4). */
    static final Pattern CODIGO = Pattern.compile("(?=[A-Z0-9]*\\d)(?=[A-Z0-9]*[A-Z])[A-Z0-9]{8,14}");

    private static final Pattern CODIGO_NO_TEXTO = Pattern.compile("\\b" + CODIGO.pattern() + "\\b");
    private static final Pattern DATA_BASE = Pattern.compile(
            "Em (\\d{1,2}) de (janeiro|fevereiro|março|abril|maio|junho|julho|agosto|setembro|outubro|novembro|"
                    + "dezembro) de (\\d{4})(?: e (\\d{4}))?");
    private static final List<String> MESES = List.of(
            "janeiro",
            "fevereiro",
            "março",
            "abril",
            "maio",
            "junho",
            "julho",
            "agosto",
            "setembro",
            "outubro",
            "novembro",
            "dezembro");
    private static final Pattern CNPJ = Pattern.compile("CNPJ:?\\s*(\\d{2}\\.\\d{3}\\.\\d{3}/\\d{4}-\\d{2})");

    private static final Pattern NOTA_TITULO = Pattern.compile("^(\\d{1,3})\\. O (CRA|CRI|CPR) .*");
    private static final Pattern CABECALHO_NOTA = Pattern.compile("^(\\d{1,2})\\. (?!O (?:CRA|CRI|CPR) )\\p{Lu}.*");
    private static final Pattern SECAO = Pattern.compile("^\\(([a-z])\\) .*");
    private static final Pattern ITEM = Pattern.compile("^([a-z])\\) (.*)");
    private static final Pattern SUBITEM = Pattern.compile("^([a-z])\\.\\s?(\\d{1,2})\\) (.*)");
    private static final Pattern ASSINATURA = Pattern.compile("^[\\p{Lu} .]{6,}$|^CRC .*|^Certificado de Conclusão.*");

    private static final Pattern SEM_GARANTIA = Pattern.compile("não conta com garantias?\\b");
    private static final Pattern GARANTIAS = Pattern.compile(
            "conta com (?:as seguintes garantias|a seguinte garantia|a garantia de)\\s*:?\\s*(.+?)\\.(?:\\s+O (?:CRA|CRI|CPR)"
                    + " foi|\\s*$)");
    private static final Pattern SEM_DETALHE = Pattern.compile("conta com garantias\\s*\\.");
    private static final Pattern MARCADOR = Pattern.compile("\\((?:i|ii|iii|iv|v|vi|vii|viii|ix|x)\\)");
    private static final Pattern FIM_DE_ITEM = Pattern.compile("[\\s;,]*(?:\\be\\b)?[\\s;,]*$");
    private static final Pattern EMITIDO = Pattern.compile("emitid[oa] em (\\d{2}/\\d{2}/\\d{4})");
    private static final Pattern TAXA = Pattern.compile("com a taxa (?:de )?(.+?%(?: a\\.a\\.| ao ano| do CDI)?)");
    private static final Pattern MONTANTE =
            Pattern.compile("montante de R\\$\\s*\\(?(\\d{1,3}(?:\\.\\d{3})*(?:,\\d+)?)\\)?");
    private static final Pattern PERCENTUAL =
            Pattern.compile("provisão (?:de|equivalente a)(?: aproximadamente)? (\\d{1,3}(?:,\\d+)?)\\s?%");
    private static final DateTimeFormatter DIA =
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);

    /** Uma linha de texto: palavras da mesma página com a mesma linha de base, da esquerda para a direita. */
    record Linha(int pagina, float base, List<PalavraPdf> palavras) {
        String texto() {
            var sb = new StringBuilder();
            for (var p : palavras) {
                if (!sb.isEmpty()) sb.append(' ');
                sb.append(p.texto());
            }
            return sb.toString();
        }

        PalavraPdf primeira() {
            return palavras.getFirst();
        }
    }

    public DemonstracaoFinanceira extrair(byte[] pdf) {
        List<List<PalavraPdf>> paginas;
        try {
            paginas = LeitorPalavrasPdf.porPagina(pdf);
        } catch (IOException e) {
            throw new IllegalArgumentException("PDF ilegível: " + e.getMessage(), e);
        }
        return extrair(paginas);
    }

    DemonstracaoFinanceira extrair(List<List<PalavraPdf>> paginas) {
        var todas = new ArrayList<Linha>();
        var corpo = new ArrayList<Linha>();
        for (var palavras : paginas) {
            var linhas = linhas(palavras);
            todas.addAll(linhas);
            corpo.addAll(corpo(linhas));
        }
        var verificacoes = new ArrayList<Verificacao>();
        var dataBase = primeiro(todas, DATA_BASE);
        LocalDate base = dataBase == null ? null : data(dataBase.group(1), dataBase.group(2), dataBase.group(3));
        LocalDate anterior = dataBase == null || dataBase.group(4) == null
                ? null
                : data(dataBase.group(1), dataBase.group(2), dataBase.group(4));
        verificacoes.add(Verificacao.bloqueante(
                "data-base-impressa",
                base != null,
                base == null
                        ? "a DF não imprime \"Em <dia> de <mês> de <ano>\""
                        : "data-base " + base
                                + (anterior == null ? ", sem exercício comparativo" : ", comparativo " + anterior)));
        var cnpj = primeiro(todas, CNPJ);
        verificacoes.add(Verificacao.bloqueante(
                "cnpj-impresso",
                cnpj != null,
                cnpj == null ? "nenhum CNPJ no documento" : "CNPJ do fundo " + cnpj.group(1)));

        var tabelas = new Tabelas(base, anterior);
        tabelas.ler(corpo);
        var notas = notasDosTitulos(corpo);
        var titulos = new ArrayList<Titulo>();
        for (var t : tabelas.titulos)
            titulos.add(new Titulo(
                    t.tipo(),
                    t.secao(),
                    t.numero(),
                    t.emissor(),
                    t.devedor(),
                    t.codigo(),
                    t.vencimento(),
                    t.vencimentoImpresso(),
                    t.valores(),
                    t.origem(),
                    notas.get(t.tipo() + "#" + t.numero())));
        verificacoes.addAll(tabelas.verificar(titulos));
        verificacoes.add(numeroUnicoPorTipo(titulos));
        verificacoes.add(numeroPositivo(titulos));
        var semNota = titulos.stream()
                .filter(t -> t.nota() == null)
                .map(t -> t.tipo() + " " + t.numero())
                .toList();
        verificacoes.add(Verificacao.informativa(
                "nota-de-cada-titulo",
                semNota.isEmpty(),
                semNota.isEmpty()
                        ? "cada título tem a nota com o mesmo número"
                        : "sem nota com o número: " + String.join(", ", semNota)));
        var provisoes = provisoes(corpo);
        verificacoes.add(tabelas.provisaoConfere(provisoes));
        verificacoes.add(itemDeProvisaoUnico(provisoes));
        verificacoes.add(montanteNaoNegativo(provisoes));
        verificacoes.add(percentuaisNaFaixa(provisoes));
        return new DemonstracaoFinanceira(
                cnpj == null ? null : cnpj.group(1).replaceAll("\\D", ""),
                base,
                anterior,
                paginas.size(),
                titulos,
                provisoes,
                verificacoes);
    }

    // ------------------------------------------------------------------ o que o banco exige

    /*
     * As cinco regras abaixo são as restrições do banco (V15) que a leitura pode violar: chave de df_titulo e número
     * maior que zero, chave de df_provisao e montante não negativo, e o percentual em (0, 100]. Conferidas aqui, viram
     * recusa registrada com o motivo, em vez de um erro de banco que desfaz a transação sem dizer o que estava errado
     * na DF. O montante hoje sai sempre sem sinal (o padrão lê só dígitos, sem os parênteses); a regra fica para que
     * uma mudança na leitura não chegue ao banco como violação de restrição.
     */

    /** Tipo e número identificam a linha e ligam a nota: dois títulos com o mesmo par não têm como ser gravados. */
    static Verificacao numeroUnicoPorTipo(List<Titulo> titulos) {
        var vistos = new HashSet<String>();
        var repetidos = titulos.stream()
                .map(t -> t.tipo() + " " + t.numero())
                .filter(chave -> !vistos.add(chave))
                .distinct()
                .toList();
        return Verificacao.bloqueante(
                "numero-unico-por-tipo",
                repetidos.isEmpty(),
                repetidos.isEmpty() ? "um número por linha em cada tipo" : "repetidos: " + repetidos);
    }

    /** A coluna "N°" aceita até três dígitos, e "0" casa: o banco exige número maior que zero (df_titulo.numero). */
    static Verificacao numeroPositivo(List<Titulo> titulos) {
        var invalidos = titulos.stream()
                .filter(t -> t.numero() <= 0)
                .map(t -> t.tipo() + " " + t.numero() + " (" + t.codigo() + ")")
                .toList();
        return Verificacao.bloqueante(
                "numero-positivo",
                invalidos.isEmpty(),
                invalidos.isEmpty() ? "todo número de linha maior que zero" : "número zero ou negativo: " + invalidos);
    }

    /** O montante do item de provisão é gravado em valor absoluto (df_provisao.total_mil >= 0). */
    static Verificacao montanteNaoNegativo(List<Provisao> provisoes) {
        var invalidos = provisoes.stream()
                .filter(p -> p.totalMil() == null || p.totalMil().signum() < 0)
                .map(p -> p.nota() + "(" + p.item() + "): " + p.totalMil())
                .toList();
        return Verificacao.bloqueante(
                "montante-de-provisao",
                invalidos.isEmpty(),
                invalidos.isEmpty()
                        ? "todo montante de provisão lido e não negativo"
                        : "montante ausente ou negativo: " + invalidos);
    }

    /** Nota e letra identificam o item de provisão; um item repetido teria os subitens misturados. */
    static Verificacao itemDeProvisaoUnico(List<Provisao> provisoes) {
        var vistos = new HashSet<String>();
        var repetidos = provisoes.stream()
                .map(p -> p.nota() + "(" + p.item() + ")")
                .filter(chave -> !vistos.add(chave))
                .distinct()
                .toList();
        return Verificacao.bloqueante(
                "item-de-provisao-unico",
                repetidos.isEmpty(),
                repetidos.isEmpty() ? "uma letra por item em cada nota" : "repetidos: " + repetidos);
    }

    /** Percentual de provisão impresso fora de (0, 100]: a leitura pegou outro número, ou a DF tem um erro a olhar. */
    static Verificacao percentuaisNaFaixa(List<Provisao> provisoes) {
        var fora = new ArrayList<String>();
        for (var p : provisoes) {
            if (foraDaFaixa(p.percentual())) fora.add(p.nota() + "(" + p.item() + "): " + p.percentualImpresso());
            for (var s : p.subitens())
                if (foraDaFaixa(s.percentual())) fora.add(s.rotulo() + ": " + s.percentualImpresso());
        }
        return Verificacao.bloqueante(
                "percentual-de-provisao",
                fora.isEmpty(),
                fora.isEmpty() ? "todo percentual impresso em (0, 100]" : "fora de (0, 100]: " + fora);
    }

    private static boolean foraDaFaixa(BigDecimal percentual) {
        return percentual != null && (percentual.signum() <= 0 || percentual.compareTo(CEM) > 0);
    }

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    // ------------------------------------------------------------------ texto

    /** Agrupa as palavras de uma página em linhas pela linha de base. */
    static List<Linha> linhas(List<PalavraPdf> palavras) {
        var ordenadas = new ArrayList<>(palavras);
        ordenadas.sort(Comparator.comparingDouble(PalavraPdf::linhaBase).thenComparingDouble(PalavraPdf::x0));
        var linhas = new ArrayList<Linha>();
        var atual = new ArrayList<PalavraPdf>();
        float base = 0;
        for (var p : ordenadas) {
            if (!atual.isEmpty() && Math.abs(p.linhaBase() - base) > 0.3f * p.tamanhoFonte()) {
                linhas.add(linha(atual, base));
                atual = new ArrayList<>();
            }
            if (atual.isEmpty()) base = p.linhaBase();
            atual.add(p);
        }
        if (!atual.isEmpty()) linhas.add(linha(atual, base));
        return linhas;
    }

    private static Linha linha(List<PalavraPdf> palavras, float base) {
        var ordem = new ArrayList<>(palavras);
        ordem.sort(Comparator.comparingDouble(PalavraPdf::x0));
        return new Linha(ordem.getFirst().pagina(), base, List.copyOf(ordem));
    }

    /**
     * O corpo da página: sem o cabeçalho que se repete (nome do fundo, CNPJs, título das notas, "(Em milhares de
     * reais...)") e sem a linha do envelope de assinatura eletrônica.
     */
    static List<Linha> corpo(List<Linha> linhas) {
        int inicio = 0;
        for (int i = 0; i < Math.min(linhas.size(), 15); i++)
            if (linhas.get(i).texto().startsWith("(Em milhares de reais")) inicio = i + 1;
        return linhas.subList(inicio, linhas.size()).stream()
                .filter(l -> !l.texto().startsWith("Docusign Envelope ID"))
                .toList();
    }

    private static Matcher primeiro(List<Linha> linhas, Pattern padrao) {
        for (var l : linhas) {
            var m = padrao.matcher(l.texto());
            if (m.find()) return m;
        }
        return null;
    }

    static LocalDate data(String dia, String mes, String ano) {
        var ym = YearMonth.of(Integer.parseInt(ano), MESES.indexOf(mes) + 1);
        int d = Integer.parseInt(dia);
        return d > ym.lengthOfMonth() ? ym.atEndOfMonth() : ym.atDay(d);
    }

    static LocalDate dia(String texto) {
        try {
            return LocalDate.parse(texto, DIA);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** "72.218" → 72218; "(48.160)" → -48160; "-" → nulo. */
    static BigDecimal valorMil(String impresso) {
        if (impresso.equals("-")) return null;
        boolean negativo = impresso.startsWith("(");
        var numero =
                new BigDecimal(impresso.replaceAll("[()]", "").replace(".", "").replace(',', '.'));
        return negativo ? numero.negate() : numero;
    }

    /** Junta linhas de um parágrafo; uma linha terminada em hífen continua a palavra na seguinte. */
    static String juntar(List<String> partes) {
        var sb = new StringBuilder();
        for (var p : partes) {
            if (!sb.isEmpty() && sb.charAt(sb.length() - 1) != '-') sb.append(' ');
            sb.append(p);
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ notas dos títulos

    /** Os parágrafos "N. O CRA ...", por tipo e número; o primeiro de cada par vale. */
    static Map<String, Nota> notasDosTitulos(List<Linha> corpo) {
        var notas = new LinkedHashMap<String, Nota>();
        String chave = null;
        int numero = 0;
        int pagina = 0;
        var partes = new ArrayList<String>();
        for (var l : corpo) {
            var texto = l.texto();
            var m = NOTA_TITULO.matcher(texto);
            boolean fim = m.matches()
                    || CABECALHO_NOTA.matcher(texto).matches()
                    || SECAO.matcher(texto).matches()
                    || texto.startsWith("(*")
                    || ehCabecalhoDeTabela(l)
                    || texto.startsWith("Composição da carteira");
            if (fim && chave != null) {
                notas.putIfAbsent(chave, nota(numero, pagina, juntar(partes)));
                chave = null;
            }
            if (m.matches()) {
                numero = Integer.parseInt(m.group(1));
                chave = m.group(2) + "#" + numero;
                pagina = l.pagina();
                partes.clear();
            }
            if (chave != null) partes.add(texto);
        }
        if (chave != null) notas.putIfAbsent(chave, nota(numero, pagina, juntar(partes)));
        return notas;
    }

    static Nota nota(int numero, int pagina, String texto) {
        EstadoGarantia estado;
        List<String> garantias = List.of();
        var lista = GARANTIAS.matcher(texto);
        if (SEM_GARANTIA.matcher(texto).find()) estado = EstadoGarantia.SEM_GARANTIA_DECLARADA;
        else if (lista.find()) {
            estado = EstadoGarantia.DESCRITA;
            garantias = garantias(lista.group(1));
        } else if (SEM_DETALHE.matcher(texto).find()) estado = EstadoGarantia.SEM_DETALHE;
        else estado = EstadoGarantia.NAO_RECONHECIDA;
        var emitido = EMITIDO.matcher(texto);
        var taxa = TAXA.matcher(texto);
        return new Nota(
                numero,
                pagina,
                texto,
                estado,
                garantias,
                emitido.find() ? dia(emitido.group(1)) : null,
                taxa.find() ? taxa.group(1).trim() : null);
    }

    /** "(i) Aval; e (ii) Alienação Fiduciária" → [Aval, Alienação Fiduciária]. */
    static List<String> garantias(String lista) {
        var itens = new ArrayList<String>();
        for (var parte : MARCADOR.split(lista)) {
            var limpo = FIM_DE_ITEM.matcher(parte.trim()).replaceAll("").trim();
            if (!limpo.isEmpty()) itens.add(limpo);
        }
        return itens;
    }

    // ------------------------------------------------------------------ provisões

    private static final class Bloco {
        final String rotulo;
        final int pagina;
        final int nota;
        final List<String> partes = new ArrayList<>();
        final List<Bloco> subitens = new ArrayList<>();

        Bloco(String rotulo, int pagina, int nota, String inicio) {
            this.rotulo = rotulo;
            this.pagina = pagina;
            this.nota = nota;
            partes.add(inicio);
        }

        String texto() {
            return juntar(partes);
        }
    }

    /**
     * Os itens com letra ("b) ...") que registram provisão para perdas com montante, com os subitens ("b.1) ...").
     * A nota é a do último cabeçalho numerado antes do item.
     */
    static List<Provisao> provisoes(List<Linha> corpo) {
        var itens = new ArrayList<Bloco>();
        Bloco item = null;
        Bloco sub = null;
        int nota = 0;
        for (var l : corpo) {
            var texto = l.texto();
            var cabecalho = CABECALHO_NOTA.matcher(texto);
            if (cabecalho.matches()
                    || NOTA_TITULO.matcher(texto).matches()
                    || ASSINATURA.matcher(texto).matches()) {
                if (cabecalho.matches()) nota = Integer.parseInt(cabecalho.group(1));
                item = null;
                sub = null;
                continue;
            }
            var mi = ITEM.matcher(texto);
            var ms = SUBITEM.matcher(texto);
            if (mi.matches()) {
                item = new Bloco(mi.group(1), l.pagina(), nota, mi.group(2));
                itens.add(item);
                sub = null;
            } else if (ms.matches() && item != null && ms.group(1).equals(item.rotulo)) {
                sub = new Bloco(ms.group(1) + "." + ms.group(2), l.pagina(), nota, ms.group(3));
                item.subitens.add(sub);
            } else if (sub != null) sub.partes.add(texto);
            else if (item != null) item.partes.add(texto);
        }
        var provisoes = new ArrayList<Provisao>();
        for (var b : itens) {
            var caput = b.texto();
            if (!caput.toLowerCase(Locale.ROOT).contains("provisão para perdas")) continue;
            var montante = MONTANTE.matcher(caput);
            if (!montante.find()) continue;
            var codigos = new LinkedHashSet<String>(codigos(caput));
            var subitens = new ArrayList<Subitem>();
            for (var s : b.subitens) {
                var texto = s.texto();
                codigos.addAll(codigos(texto));
                var inicio =
                        Pattern.compile("^(" + CODIGO.pattern() + ")\\s*[-–]").matcher(texto);
                var pct = PERCENTUAL.matcher(texto);
                boolean temPct = pct.find();
                subitens.add(new Subitem(
                        s.rotulo,
                        inicio.find() ? inicio.group(1) : null,
                        texto,
                        temPct ? percentual(pct.group(1)) : null,
                        temPct ? pct.group() : null,
                        s.pagina));
            }
            var pct = PERCENTUAL.matcher(caput);
            boolean temPct = pct.find();
            provisoes.add(new Provisao(
                    b.nota,
                    b.rotulo,
                    b.pagina,
                    valorMil(montante.group(1)),
                    caput,
                    List.copyOf(codigos),
                    temPct ? percentual(pct.group(1)) : null,
                    temPct ? pct.group() : null,
                    subitens));
        }
        return provisoes;
    }

    static List<String> codigos(String texto) {
        var lista = new ArrayList<String>();
        var m = CODIGO_NO_TEXTO.matcher(texto);
        while (m.find()) lista.add(m.group());
        return lista;
    }

    private static BigDecimal percentual(String impresso) {
        return new BigDecimal(impresso.replace(',', '.'));
    }

    // ------------------------------------------------------------------ tabelas

    static boolean ehCabecalhoDeTabela(Linha l) {
        var textos = l.palavras().stream().map(PalavraPdf::texto).toList();
        return textos.containsAll(List.of("Título", "Emissor", "Devedor", "Vencimento"));
    }

    /** Uma linha da tabela antes de receber a nota. */
    record Lida(
            TipoTitulo tipo,
            String secao,
            int numero,
            String emissor,
            String devedor,
            String codigo,
            LocalDate vencimento,
            String vencimentoImpresso,
            List<Valor> valores,
            Retangulo origem) {}

    /**
     * Uma tabela de composição da carteira, do cabeçalho até a linha "Total" que a fecha: as linhas lidas, a linha
     * "Provisão para perdas" e o total impressos, por exercício. Uma tabela que continua na página seguinte (cabeçalho
     * repetido, sem Total na primeira parte) é um quadro só, porque o Total da última parte soma as duas.
     *
     * @param tipo   o tipo da primeira linha; uma tabela pode misturar tipos (CRA e CRI), e o total é da tabela
     * @param pagina a página do primeiro cabeçalho
     */
    static final class Quadro {
        final TipoTitulo tipo;
        final int pagina;
        final List<Lida> linhas = new ArrayList<>();
        final Map<LocalDate, BigDecimal> provisao = new TreeMap<>();
        /**
         * As linhas Total do rodapé, na ordem impressa: uma só (líquido, com a provisão antes dela, ou bruto, sem
         * provisão) ou bruto e líquido, com a provisão entre as duas.
         */
        final List<Map<LocalDate, BigDecimal>> totais = new ArrayList<>();
        /** Quantas linhas Total vieram antes da linha "Provisão" (-1 sem provisão). */
        int provisaoDepoisDe = -1;

        boolean fechado;

        Quadro(TipoTitulo tipo, int pagina) {
            this.tipo = tipo;
            this.pagina = pagina;
        }
    }

    /** As tabelas de composição da carteira do documento inteiro, cada uma com a sua provisão e o seu total. */
    static final class Tabelas {
        private final LocalDate base;
        private final LocalDate anterior;
        final List<Lida> titulos = new ArrayList<>();
        /** Na ordem do documento. O total de cada tabela é conferido só com as linhas dela. */
        final List<Quadro> quadros = new ArrayList<>();

        final List<String> anosSemExercicio = new ArrayList<>();

        Tabelas(LocalDate base, LocalDate anterior) {
            this.base = base;
            this.anterior = anterior;
        }

        void ler(List<Linha> corpo) {
            String nota = null;
            String letra = null;
            // fim do trecho de tabela anterior no corpo: um cabeçalho exatamente ali, numa página seguinte, é a
            // mesma tabela repetindo o cabeçalho (o corpo já não tem o cabeçalho da página nem o envelope)
            int fimAnterior = -1;
            int paginaAnterior = 0;
            for (int i = 0; i < corpo.size(); i++) {
                var texto = corpo.get(i).texto();
                var cabecalho = CABECALHO_NOTA.matcher(texto);
                if (cabecalho.matches()) {
                    nota = cabecalho.group(1);
                    letra = null;
                }
                var secao = SECAO.matcher(texto);
                if (secao.matches()) letra = secao.group(1);
                if (!ehCabecalhoDeTabela(corpo.get(i))) continue;
                int fim = i + 1;
                while (fim < corpo.size()
                        && corpo.get(fim).pagina() == corpo.get(i).pagina()
                        && !fimDaTabela(corpo.get(fim))) fim++;
                int rodape = fechamento(corpo, fim, corpo.get(i).pagina());
                boolean continua = i == fimAnterior && corpo.get(i).pagina() > paginaAnterior;
                tabela(
                        corpo.get(i),
                        corpo.subList(i + 1, fim),
                        corpo.subList(fim, rodape),
                        nota != null && letra != null ? nota + "(" + letra + ")" : null,
                        continua);
                fimAnterior = rodape;
                paginaAnterior = corpo.get(i).pagina();
                i = fim - 1;
            }
        }

        /**
         * Onde acaba o fechamento (linhas de provisão e de total) que começa em {@code inicio}: na primeira linha
         * "Total" (inclusive), no rodapé "(*", no cabeçalho de outra tabela ou no fim da página. Sem o limite do total e
         * do cabeçalho, uma tabela sem nota de rodapé seguida de outra na mesma página levava as linhas da seguinte,
         * e o total dela era gravado como o desta.
         */
        static int fechamento(List<Linha> corpo, int inicio, int pagina) {
            int fim = inicio;
            while (fim < corpo.size()
                    && corpo.get(fim).pagina() == pagina
                    && !corpo.get(fim).texto().startsWith("(*")
                    && !ehCabecalhoDeTabela(corpo.get(fim))
                    && ehLinhaDeRodape(corpo.get(fim))) fim++;
            return fim;
        }

        /** O rodapé de uma tabela só tem linhas "Provisão ..." e "Total": qualquer outra já é outra coisa. */
        private static boolean ehLinhaDeRodape(Linha l) {
            var primeira = l.primeira().texto();
            return primeira.equals("Provisão") || primeira.equalsIgnoreCase("Total");
        }

        private static boolean fimDaTabela(Linha l) {
            var primeira = l.primeira().texto();
            return primeira.equals("Provisão")
                    || primeira.equalsIgnoreCase("Total")
                    || primeira.startsWith("(*")
                    || ehCabecalhoDeTabela(l);
        }

        private static PalavraPdf palavra(Linha l, String texto) {
            return l.palavras().stream()
                    .filter(p -> p.texto().equals(texto))
                    .findFirst()
                    .orElseThrow();
        }

        private void tabela(
                Linha cabecalho, List<Linha> linhas, List<Linha> fechamento, String secao, boolean continua) {
            var titulo = palavra(cabecalho, "Título");
            var emissor = palavra(cabecalho, "Emissor");
            var devedor = palavra(cabecalho, "Devedor");
            var vencimento = palavra(cabecalho, "Vencimento");
            var codigo = cabecalho.palavras().stream()
                    .filter(p -> p.texto().equals("Código"))
                    .findFirst()
                    .orElse(vencimento);
            var rating = cabecalho.palavras().stream()
                    .filter(p -> p.texto().equals("Rating"))
                    .findFirst();
            float divisa = rating.map(PalavraPdf::centro).orElse((emissor.centro() + devedor.centro()) / 2);
            var anos = new ArrayList<PalavraPdf>();
            var exercicios = new ArrayList<LocalDate>();
            for (var p : cabecalho.palavras()) {
                if (!p.texto().matches("\\d{4}") || p.x0() < vencimento.x1()) continue;
                anos.add(p);
                int ano = Integer.parseInt(p.texto());
                LocalDate exercicio = base != null && base.getYear() == ano
                        ? base
                        : anterior != null && anterior.getYear() == ano ? anterior : null;
                if (exercicio == null) anosSemExercicio.add(p.texto() + " (p. " + p.pagina() + ")");
                exercicios.add(exercicio);
            }

            // linhas-âncora: número e tipo na coluna "Título"
            var ancoras = new ArrayList<Linha>();
            var tipos = new ArrayList<TipoTitulo>();
            for (var l : linhas) {
                var tipo = l.palavras().stream()
                        .filter(p -> p.texto().matches("CRA|CRI|CPR")
                                && p.centro() > titulo.x0() - 20
                                && p.centro() < titulo.x1() + 20)
                        .findFirst();
                if (tipo.isEmpty()) continue;
                boolean numerada = l.palavras().stream()
                        .anyMatch(p -> p.x1() <= tipo.get().x0()
                                && NUMERO_LINHA.matcher(p.texto()).matches());
                if (!numerada) continue;
                ancoras.add(l);
                tipos.add(TipoTitulo.valueOf(tipo.get().texto()));
            }
            if (ancoras.isEmpty()) return;

            // emissor e devedor: palavras de cada coluna, distribuídas pelas âncoras
            var colunaEmissor = new ArrayList<PalavraPdf>();
            var colunaDevedor = new ArrayList<PalavraPdf>();
            for (var l : linhas) {
                for (var p : l.palavras()) {
                    if (p.texto().matches("\\*+")) continue;
                    float c = p.centro();
                    if (c > titulo.x1() + 2 && c < divisa) colunaEmissor.add(p);
                    else if (c > divisa && c < codigo.x0() - 2) colunaDevedor.add(p);
                }
            }
            var emissores = distribuir(ancoras, colunaEmissor);
            var devedores = distribuir(ancoras, colunaDevedor);
            var retangulos = new ArrayList<Retangulo>();
            for (int k = 0; k < ancoras.size(); k++) {
                var r = ancoras.get(k).primeira().retangulo();
                for (var p : ancoras.get(k).palavras()) r = r.unir(p.retangulo());
                for (var p : emissores.get(k)) r = r.unir(p.retangulo());
                for (var p : devedores.get(k)) r = r.unir(p.retangulo());
                retangulos.add(r);
            }
            var lidas = new ArrayList<Lida>();
            for (int k = 0; k < ancoras.size(); k++) {
                var a = ancoras.get(k);
                var palavras = a.palavras();
                int numero = Integer.parseInt(palavras.stream()
                        .filter(p -> NUMERO_LINHA.matcher(p.texto()).matches())
                        .findFirst()
                        .orElseThrow()
                        .texto());
                var cod = palavras.stream()
                        .filter(p -> p.centro() > codigo.x0() - 10 && p.centro() < vencimento.x0())
                        .map(PalavraPdf::texto)
                        .findFirst()
                        .orElse(null);
                var venc = palavras.stream()
                        .filter(p -> DATA.matcher(p.texto()).matches())
                        .map(PalavraPdf::texto)
                        .findFirst()
                        .orElse(null);
                var valores = new ArrayList<Valor>();
                var celulas = valores(a, vencimento, anos);
                for (int j = 0; j < anos.size(); j++)
                    if (exercicios.get(j) != null && celulas.get(j) != null)
                        valores.add(new Valor(exercicios.get(j), valorMil(celulas.get(j)), celulas.get(j)));
                lidas.add(new Lida(
                        tipos.get(k),
                        secao,
                        numero,
                        celula(emissores.get(k)),
                        celula(devedores.get(k)),
                        cod,
                        venc == null ? null : dia(venc),
                        venc,
                        valores,
                        retangulos.get(k)));
            }
            titulos.addAll(lidas);
            var quadro = quadro(tipos.getFirst(), cabecalho.pagina(), continua);
            quadro.linhas.addAll(lidas);
            for (var l : fechamento) {
                var primeira = l.primeira().texto();
                boolean total = primeira.equalsIgnoreCase("Total");
                Map<LocalDate, BigDecimal> destino;
                if (total) {
                    destino = new TreeMap<>();
                    quadro.totais.add(destino);
                    quadro.fechado = true;
                } else if (primeira.equals("Provisão")) {
                    destino = quadro.provisao;
                    quadro.provisaoDepoisDe = quadro.totais.size();
                } else continue;
                var celulas = valores(l, vencimento, anos);
                for (int j = 0; j < anos.size(); j++)
                    if (exercicios.get(j) != null
                            && celulas.get(j) != null
                            && !celulas.get(j).equals("-")) destino.put(exercicios.get(j), valorMil(celulas.get(j)));
            }
        }

        /**
         * O quadro aberto, quando o cabeçalho repetido vem logo depois dele na página seguinte (a tabela continua,
         * qualquer que seja o tipo da primeira linha nova); senão, um novo.
         */
        private Quadro quadro(TipoTitulo tipo, int pagina, boolean continua) {
            var ultimo = quadros.isEmpty() ? null : quadros.getLast();
            if (continua && ultimo != null && !ultimo.fechado) return ultimo;
            var novo = new Quadro(tipo, pagina);
            quadros.add(novo);
            return novo;
        }

        /** As células de valor da linha, uma por coluna de ano (nula se a coluna está vazia). */
        private static List<String> valores(Linha l, PalavraPdf vencimento, List<PalavraPdf> anos) {
            var celulas = new ArrayList<String>(Collections.nCopies(anos.size(), null));
            for (var p : l.palavras()) {
                if (p.x0() < vencimento.x1() || !VALOR.matcher(p.texto()).matches()) continue;
                int melhor = -1;
                float distancia = Float.MAX_VALUE;
                for (int j = 0; j < anos.size(); j++) {
                    float d = Math.min(
                            Math.abs(p.x1() - anos.get(j).x1()),
                            Math.abs(p.centro() - anos.get(j).centro()));
                    if (d < distancia) {
                        distancia = d;
                        melhor = j;
                    }
                }
                if (melhor >= 0) celulas.set(melhor, p.texto());
            }
            return celulas;
        }

        /**
         * Distribui as linhas de texto de uma coluna pelas linhas da tabela. A célula é centrada na altura do código:
         * o que está acima da primeira âncora é dela, o que está abaixo da última também, e entre duas âncoras o corte
         * é o que deixa a célula de cima mais bem centrada na própria âncora. "Mais próxima" não serve: uma célula de
         * quatro linhas começa mais perto da âncora de cima do que da sua.
         */
        static List<List<PalavraPdf>> distribuir(List<Linha> ancoras, List<PalavraPdf> coluna) {
            var celulas = new ArrayList<List<Linha>>();
            for (int k = 0; k < ancoras.size(); k++) celulas.add(new ArrayList<>());
            var entre = new ArrayList<List<Linha>>();
            for (int k = 0; k <= ancoras.size(); k++) entre.add(new ArrayList<>());
            for (var l : linhas(coluna)) {
                int k = 0;
                while (k < ancoras.size() && ancoras.get(k).base() < l.base() - tolerancia(l)) k++;
                if (k < ancoras.size() && Math.abs(ancoras.get(k).base() - l.base()) <= tolerancia(l))
                    celulas.get(k).add(l);
                else entre.get(k).add(l);
            }
            celulas.getFirst().addAll(entre.getFirst());
            celulas.getLast().addAll(entre.getLast());
            for (int k = 0; k + 1 < ancoras.size(); k++) {
                var vao = entre.get(k + 1);
                int melhor = 0;
                double desvio = Double.MAX_VALUE;
                for (int corte = 0; corte <= vao.size(); corte++) {
                    var celula = new ArrayList<>(celulas.get(k));
                    celula.addAll(vao.subList(0, corte));
                    double d = celula.isEmpty()
                            ? 0
                            : Math.abs(celula.stream()
                                            .mapToDouble(Linha::base)
                                            .average()
                                            .orElseThrow()
                                    - ancoras.get(k).base());
                    if (d < desvio - 0.01) {
                        desvio = d;
                        melhor = corte;
                    }
                }
                celulas.get(k).addAll(vao.subList(0, melhor));
                celulas.get(k + 1).addAll(vao.subList(melhor, vao.size()));
            }
            var palavras = new ArrayList<List<PalavraPdf>>();
            for (var c : celulas) {
                var lista = new ArrayList<PalavraPdf>();
                c.forEach(l -> lista.addAll(l.palavras()));
                palavras.add(lista);
            }
            return palavras;
        }

        private static float tolerancia(Linha l) {
            return 0.3f * l.primeira().tamanhoFonte();
        }

        /** O texto de uma célula de várias linhas: por linha de base, da esquerda para a direita. */
        static String celula(List<PalavraPdf> palavras) {
            if (palavras.isEmpty()) return null;
            var porLinha = linhas(palavras);
            return juntar(porLinha.stream().map(Linha::texto).toList());
        }

        List<Verificacao> verificar(List<Titulo> lidos) {
            var verificacoes = new ArrayList<Verificacao>();
            var porTipo = new EnumMap<TipoTitulo, Integer>(TipoTitulo.class);
            lidos.forEach(t -> porTipo.merge(t.tipo(), 1, Integer::sum));
            verificacoes.add(Verificacao.bloqueante(
                    "titulos-na-tabela",
                    !lidos.isEmpty(),
                    lidos.isEmpty() ? "nenhuma linha de CRA, CRI ou CPR" : "linhas por tipo: " + porTipo));
            var ilegiveis = lidos.stream()
                    .filter(t ->
                            t.codigo() == null || !CODIGO.matcher(t.codigo()).matches())
                    .map(t -> t.tipo() + " " + t.numero() + " (" + t.codigo() + ")")
                    .toList();
            var vistos = new HashSet<String>();
            var repetidos = lidos.stream()
                    .map(Titulo::codigo)
                    .filter(c -> c != null && !vistos.add(c))
                    .toList();
            boolean codigosOk = ilegiveis.isEmpty() && repetidos.isEmpty();
            verificacoes.add(Verificacao.bloqueante(
                    "codigo-de-cada-titulo",
                    codigosOk,
                    codigosOk
                            ? "um código legível e único por linha"
                            : "ilegíveis: " + ilegiveis + "; repetidos: " + repetidos));
            var semVencimento = lidos.stream()
                    .filter(t -> t.vencimento() == null)
                    .map(t -> t.tipo() + " " + t.numero())
                    .toList();
            verificacoes.add(Verificacao.bloqueante(
                    "vencimento-de-cada-titulo",
                    semVencimento.isEmpty(),
                    semVencimento.isEmpty() ? "uma data por linha" : "sem data: " + semVencimento));
            verificacoes.add(Verificacao.bloqueante(
                    "colunas-de-valor",
                    anosSemExercicio.isEmpty(),
                    anosSemExercicio.isEmpty()
                            ? "cada ano do cabeçalho é a data-base ou o comparativo"
                            : "anos sem data-base correspondente: " + anosSemExercicio));
            // Cada tabela contra o próprio total. A primeira de cada tipo é "total-cra-<data>"; a segunda tabela de CRA
            // vira "total-cra-2-<data>", e assim por diante, porque a regra é única por documento.
            var ordem = new EnumMap<TipoTitulo, Integer>(TipoTitulo.class);
            for (var q : quadros) {
                if (q.totais.isEmpty()) continue;
                int n = ordem.merge(q.tipo, 1, Integer::sum);
                var sufixo = q.tipo.name().toLowerCase(Locale.ROOT) + (n == 1 ? "" : "-" + n) + "-";
                var datas = new TreeSet<LocalDate>();
                q.totais.forEach(t -> datas.addAll(t.keySet()));
                for (var d : datas) verificacoes.addAll(conferirRodape(q, d, sufixo));
            }
            // Informativa, não bloqueante: a DF oficial de jun/2026 imprime a tabela de CPR (uma linha) sem Total, e
            // recusar por isso recusaria o documento autêntico. Fica registrado que as linhas dessa tabela não foram
            // conferidas com nada.
            var semTotal = quadros.stream()
                    .filter(q -> !q.linhas.isEmpty() && !q.fechado)
                    .map(q -> q.tipo + " (p. " + q.pagina + ")")
                    .toList();
            verificacoes.add(Verificacao.informativa(
                    "tabela-sem-total",
                    semTotal.isEmpty(),
                    semTotal.isEmpty()
                            ? "cada tabela fecha numa linha Total"
                            : "tabelas sem linha Total, linhas não conferidas: " + semTotal));
            return verificacoes;
        }

        /**
         * O rodapé da tabela num exercício. Layouts aceitos: "Provisão, Total" (a DF de jun/2026: soma + provisão =
         * total), "Total" sem provisão (soma = total), "Total, Provisão" (soma = total; a provisão fica só informada) e
         * "Total, Provisão, Total" (soma = bruto, regra total-...; bruto + provisão = líquido, regra total-liquido-...).
         * A provisão é impressa negativa, entre parênteses: "bruto + provisão" é o bruto menos a provisão.
         */
        private List<Verificacao> conferirRodape(Quadro q, LocalDate d, String sufixo) {
            var resultado = new ArrayList<Verificacao>();
            var soma = q.linhas.stream()
                    .flatMap(x -> x.valores().stream())
                    .filter(v -> v.exercicio().equals(d) && v.valorMil() != null)
                    .map(Valor::valorMil)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            var pdd = q.provisao.getOrDefault(d, BigDecimal.ZERO);
            // o valor de onde a próxima linha Total parte: a soma das linhas e, depois do primeiro Total, o anterior
            BigDecimal anterior = null;
            boolean provisaoPendente = false;
            int conferidos = 0;
            for (int k = 0; k < q.totais.size(); k++) {
                if (q.provisaoDepoisDe == k) provisaoPendente = true;
                var impresso = q.totais.get(k).get(d);
                if (impresso == null) continue;
                var parcela = provisaoPendente ? pdd : BigDecimal.ZERO;
                provisaoPendente = false;
                var base = anterior == null ? soma : anterior;
                var calculado = base.add(parcela);
                var nome = conferidos == 0
                        ? "total-" + sufixo
                        : "total-liquido-" + sufixo + (conferidos == 1 ? "" : conferidos + "-");
                var origem = anterior == null ? "soma das linhas " : "total bruto ";
                resultado.add(Verificacao.bloqueante(
                        nome + d,
                        calculado.compareTo(impresso) == 0,
                        origem + base.toPlainString()
                                + (parcela.signum() == 0 ? "" : " + provisão " + parcela.toPlainString())
                                + " = " + calculado.toPlainString()
                                + (anterior == null ? "; total impresso " : "; total líquido impresso ")
                                + impresso.toPlainString() + " (R$ mil)"));
                anterior = impresso;
                conferidos++;
            }
            return resultado;
        }

        /** A provisão impressa na tabela de cada tipo é o montante de um item da nota de provisões. */
        Verificacao provisaoConfere(List<Provisao> provisoes) {
            var semItem = new ArrayList<String>();
            for (var q : quadros) {
                var valor = base == null ? null : q.provisao.get(base);
                if (valor == null) continue;
                boolean achou = provisoes.stream().anyMatch(p -> p.totalMil().compareTo(valor.abs()) == 0);
                if (!achou) semItem.add(q.tipo + " " + valor.toPlainString());
            }
            return Verificacao.informativa(
                    "provisao-da-tabela-na-nota",
                    semItem.isEmpty(),
                    semItem.isEmpty()
                            ? "a provisão de cada tabela na data-base é o montante de um item da nota"
                            : "provisão da tabela sem item de mesmo montante na nota: " + semItem);
        }
    }
}
