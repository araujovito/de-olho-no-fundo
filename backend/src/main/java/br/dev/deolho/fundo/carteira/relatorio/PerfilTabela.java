package br.dev.deolho.fundo.carteira.relatorio;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Como a tabela de devedores de uma gestora aparece no PDF. Um layout novo é um perfil novo, não um desvio
 * dentro do extrator. Há dois jeitos de ler uma tabela, e cada perfil diz qual é o seu:
 *
 * <ul>
 *   <li>{@link PorFormato}: colunas de texto pela fronteira do cabeçalho e, à direita, cada valor reconhecido pelo
 *       formato (tipo, indexador, taxa, R$, %PL). Serve quando o cabeçalho nem sempre traz todas as colunas
 *       (Itaú Asset).</li>
 *   <li>{@link PorColunas}: cada palavra vai para a coluna cujo título está mais perto, na horizontal. Serve
 *       quando a tabela tem mais de uma coluna do mesmo formato (dois saldos, duas taxas), e o formato sozinho
 *       não decide (Kinea, XP).</li>
 * </ul>
 */
public sealed interface PerfilTabela permits PerfilTabela.PorFormato, PerfilTabela.PorColunas {

    String nome();

    /**
     * Relatório Gerencial do RURA11 (Itaú Asset), conferido de dez/2025 a out/2026. Em dez/2025 o cabeçalho
     * não traz a coluna "Taxa", e por isso as colunas da direita não dependem do cabeçalho.
     */
    PorFormato ITAU_ASSET_RURAL = new PorFormato(
            "itau-asset-rural",
            List.of("Devedor", "Setor"),
            List.of("Devedor", "Setor", "Região", "Garantia"),
            "Tipo",
            Set.of("CRA", "CRI", "CPR", "FIAGRO"),
            "TOTAL");

    /**
     * Relatório Gerencial do KNCA11 (Kinea), tabela "Carteira de ativos", conferida em set/2026 antes de ser
     * aplicada a dez/2025, mar e jun/2026. Duas taxas (aquisição e marcada a mercado) e dois saldos (aquisição e
     * MTM): vale a taxa de aquisição, a mais próxima da taxa contratada que a CDA traz, e o saldo MTM, que é o
     * critério da CDA. A última coluna é "% da carteira", não %PL; no relatório o total é o PL (diferença de
     * R$ 0,2 mi em set/2026), então a diferença fica no arredondamento. "LCI" e "Cx." são caixa, sem devedor.
     * Fora da amostra, dez/2025 mostrou código e devedor alinhados à esquerda (ver {@link TabelaPorColunas}).
     */
    PorColunas KINEA_CREDITO_AGRO = new PorColunas(
            "kinea-credito-agro",
            List.of("#", "ATIVO"),
            10f,
            List.of(
                    new Coluna(Campo.OUTRA, 1, "#"),
                    new Coluna(Campo.TIPO, 1, "ATIVO"),
                    new Coluna(Campo.CODIGO, 1, "CÓDIGO", "DO"),
                    new Coluna(Campo.DEVEDOR, 1, "DEVEDOR"),
                    new Coluna(Campo.OUTRA, 1, "EMISSOR"),
                    new Coluna(Campo.INDEXADOR, 1, "INDEXADOR"),
                    new Coluna(Campo.TAXA, 1, "TAXA"),
                    new Coluna(Campo.OUTRA, 1, "MTM"),
                    new Coluna(Campo.OUTRA, 1, "SALDO"),
                    new Coluna(Campo.VALOR_MILHOES, 2, "SALDO", "MTM"),
                    new Coluna(Campo.PERCENTUAL_PL, 1, "%", "da", "CARTEIRA")),
            Optional.of("Total"),
            Map.of("CRA", "CRA", "CRI", "CRI", "CPR", "CPR", "FIDC", "FIDC"),
            List.of(),
            Set.of("LCI", "Cx."),
            Map.of("IPCA+", "IPCA+", "CDI+", "CDI+", "%CDI", "%CDI", "Prefixado", "Pré"),
            List.of());

    /** KNCR11: carteira de CRI, ordem impressa sem título antes de ATIVO e saldo MTM em milhões. */
    PorColunas KINEA_CRI = new PorColunas(
            "kinea-cri",
            List.of("ATIVO", "DEVEDOR", "IMOBILIÁRIO"),
            10f,
            List.of(
                    new Coluna(Campo.TIPO, 1, "ATIVO"),
                    new Coluna(Campo.CODIGO, 1, "CÓDIGO", "DO"),
                    new Coluna(Campo.DEVEDOR, 1, "DEVEDOR", "IMOBILIÁRIO"),
                    new Coluna(Campo.OUTRA, 1, "EMISSOR"),
                    new Coluna(Campo.INDEXADOR, 1, "INDEX."),
                    new Coluna(Campo.TAXA, 1, "TAXA"),
                    new Coluna(Campo.OUTRA, 2, "TAXA"),
                    new Coluna(Campo.OUTRA, 1, "SALDO"),
                    new Coluna(Campo.VALOR_MILHOES, 2, "SALDO", "MTM"),
                    new Coluna(Campo.PERCENTUAL_PL, 1, "%", "DA")),
            Optional.of("Total"),
            Map.of("CRI", "CRI", "CRA", "CRA", "FII", "FII", "LCI", "LCI", "Cx.", "Cx."),
            List.of(),
            Set.of("LCI", "Cx."),
            Map.of("IPCA+", "IPCA+", "CDI+", "CDI+", "%CDI", "%CDI", "Prefixado", "Pré"),
            List.of(),
            true);

    /** KNUQ11: mesmas colunas da Kinea, com código e devedor impressos no mesmo trecho de texto. */
    PorColunas KINEA_UNIQUE_CRI = new PorColunas(
            "kinea-unique-cri",
            KINEA_CRI.inicioCabecalho(),
            KINEA_CRI.faixaCabecalho(),
            KINEA_CRI.colunas(),
            KINEA_CRI.marcadorTotal(),
            KINEA_CRI.tipos(),
            KINEA_CRI.tiposPeloCodigo(),
            KINEA_CRI.semDevedor(),
            KINEA_CRI.indexadores(),
            KINEA_CRI.rodape(),
            KINEA_CRI.ordemImpressa());

    /**
     * Relatório Gerencial do XPAG11 (XP Asset), tabela "Book de Crédito", conferida em set/2026 antes de ser
     * aplicada aos outros trimestres. Não há coluna de tipo: o tipo sai do código do ativo (código CETIP de CRA
     * ou de CRI; nome com FIDC ou FIAGRO nas cotas). Nomes longos quebram em linhas acima e abaixo da linha dos
     * valores. A linha de total não tem rótulo: é a linha só com o volume (e a duration média). O rodapé da página
     * é desenhado por cima da última linha e sai inteiro. Em set/2026 cada linha traz também um código invisível à
     * esquerda da margem, que fica de fora.
     */
    PorColunas XP_CREDITO_AGRO = new PorColunas(
            "xp-credito-agro",
            List.of("Código", "Securitizadora"),
            8f,
            List.of(
                    new Coluna(Campo.CODIGO, 1, "Código"),
                    new Coluna(Campo.OUTRA, 1, "Securitizadora"),
                    new Coluna(Campo.DEVEDOR, 1, "Devedor"),
                    new Coluna(Campo.OUTRA, 1, "/", "Série"),
                    new Coluna(Campo.OUTRA, 1, "Qnt"),
                    new Coluna(Campo.VALOR_MILHOES, 1, "Vol.", "(BRL"),
                    new Coluna(Campo.OUTRA, 1, "Duration", "(anos)"),
                    new Coluna(Campo.PERCENTUAL_PL, 1, "%", "PL"),
                    new Coluna(Campo.OUTRA, 1, "Data", "Aquis."),
                    new Coluna(Campo.OUTRA, 1, "Vcto."),
                    new Coluna(Campo.INDEXADOR, 1, "Index."),
                    new Coluna(Campo.TAXA, 1, "Taxa"),
                    new Coluna(Campo.OUTRA, 1, "Periodicidade")),
            Optional.empty(),
            Map.of(),
            List.of(
                    new TipoPeloCodigo(Pattern.compile("CRA[0-9A-Z]{8}"), "CRA"),
                    new TipoPeloCodigo(Pattern.compile("\\d{2}[A-L]\\d{7}"), "CRI"),
                    new TipoPeloCodigo(Pattern.compile("(?i).*\\bFIAGRO\\b.*"), "FIAGRO"),
                    new TipoPeloCodigo(Pattern.compile("(?i).*\\bFIDC\\b.*"), "FIDC")),
            Set.of(),
            Map.of("IPCA+", "IPCA+", "CDI+", "CDI+", "%CDI", "%CDI", "Pré", "Pré", "Prefixado", "Pré"),
            List.of("XPAG.xpasset.com.br"));

    /**
     * Perfil em que os valores da direita são reconhecidos pelo formato.
     *
     * @param inicioCabecalho  primeiras palavras da linha de cabeçalho, que marca o começo da tabela na página
     * @param colunasTexto     colunas de texto livre, da esquerda para a direita; as duas primeiras são
     *                         alinhadas à esquerda (vale a fronteira do cabeçalho), as demais são centralizadas
     * @param primeiraNumerica cabeçalho da primeira coluna do lado direito, a partir da qual o valor é
     *                         reconhecido pelo formato (tipo, indexador, taxa, R$, %PL), não pela posição
     * @param tipos            tipos de instrumento que a gestora usa na coluna de tipo
     * @param marcadorTotal    primeira palavra da linha de total
     */
    record PorFormato(
            String nome,
            List<String> inicioCabecalho,
            List<String> colunasTexto,
            String primeiraNumerica,
            Set<String> tipos,
            String marcadorTotal)
            implements PerfilTabela {}

    /** O que uma coluna da tabela traz. {@code OUTRA} é lida (para que as palavras não caiam na vizinha) e descartada. */
    enum Campo {
        DEVEDOR,
        TIPO,
        CODIGO,
        INDEXADOR,
        TAXA,
        VALOR_MILHOES,
        PERCENTUAL_PL,
        OUTRA
    }

    /**
     * Uma coluna, localizada pelo título. O título pode ter várias palavras, em linhas diferentes do cabeçalho
     * ("Vol. (BRL MM)"); o centro da coluna é o centro do trecho que vai da primeira à última delas.
     *
     * @param ocorrencia qual ocorrência da primeira palavra, da esquerda para a direita (1 = a primeira): "SALDO"
     *                   aparece duas vezes no cabeçalho da Kinea
     * @param cabecalho  palavras do título; cada uma depois da anterior, da esquerda para a direita
     */
    record Coluna(Campo campo, int ocorrencia, List<String> cabecalho) {
        public Coluna(Campo campo, int ocorrencia, String... cabecalho) {
            this(campo, ocorrencia, List.of(cabecalho));
        }

        public Coluna {
            if (ocorrencia < 1) throw new IllegalArgumentException("ocorrência começa em 1");
            if (cabecalho.isEmpty()) throw new IllegalArgumentException("coluna sem título");
            cabecalho = List.copyOf(cabecalho);
        }
    }

    /** Tipo do instrumento deduzido do código, quando a tabela não tem coluna de tipo. */
    record TipoPeloCodigo(Pattern padrao, String tipo) {}

    /**
     * Perfil em que cada palavra vai para a coluna de título mais próximo.
     *
     * @param inicioCabecalho primeiras palavras (da esquerda para a direita) da linha que marca o cabeçalho
     * @param faixaCabecalho  distância vertical, em pontos, acima e abaixo dessa linha em que ainda há título de
     *                        coluna (cabeçalhos de duas ou três linhas)
     * @param colunas         todas as colunas da tabela, inclusive as descartadas
     * @param marcadorTotal   primeira palavra da linha de total; vazio quando a linha de total não tem rótulo e é
     *                        reconhecida por trazer só o valor, sem devedor, código, tipo nem %PL
     * @param tipos           texto da coluna de tipo → tipo do instrumento; texto fora do mapa fica sem tipo
     * @param tiposPeloCodigo regras para deduzir o tipo do código, na ordem, quando não há coluna de tipo
     * @param semDevedor      textos de tipo ou de devedor que marcam caixa (a linha fica sem devedor)
     * @param indexadores     indexador como a gestora escreve (sem espaços) → como a conciliação o lê
     * @param rodape          começo de trechos de texto que não são da tabela (rodapé desenhado por cima dela)
     */
    record PorColunas(
            String nome,
            List<String> inicioCabecalho,
            float faixaCabecalho,
            List<Coluna> colunas,
            Optional<String> marcadorTotal,
            Map<String, String> tipos,
            List<TipoPeloCodigo> tiposPeloCodigo,
            Set<String> semDevedor,
            Map<String, String> indexadores,
            List<String> rodape,
            boolean ordemImpressa)
            implements PerfilTabela {
        public PorColunas(
                String nome,
                List<String> inicioCabecalho,
                float faixaCabecalho,
                List<Coluna> colunas,
                Optional<String> marcadorTotal,
                Map<String, String> tipos,
                List<TipoPeloCodigo> tiposPeloCodigo,
                Set<String> semDevedor,
                Map<String, String> indexadores,
                List<String> rodape) {
            this(
                    nome,
                    inicioCabecalho,
                    faixaCabecalho,
                    colunas,
                    marcadorTotal,
                    tipos,
                    tiposPeloCodigo,
                    semDevedor,
                    indexadores,
                    rodape,
                    false);
        }

        public PorColunas {
            colunas = List.copyOf(colunas);
            for (var campo : List.of(Campo.DEVEDOR, Campo.VALOR_MILHOES, Campo.PERCENTUAL_PL))
                if (colunas.stream().filter(c -> c.campo() == campo).count() != 1)
                    throw new IllegalArgumentException("perfil " + nome + " precisa de exatamente uma coluna " + campo);
        }
    }
}
