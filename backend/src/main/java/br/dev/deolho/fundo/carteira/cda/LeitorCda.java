package br.dev.deolho.fundo.carteira.cda;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda.*;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

/**
 * Lê a Composição da Carteira (CDA) entregue em XML ({@code urn:cda}) no Fundos.NET.
 *
 * <p>Qualquer coisa fora do formato conhecido recusa o documento inteiro: um bloco desconhecido pode ser
 * um passivo, e ignorá-lo mudaria a carteira sem aviso.
 */
@Component
public class LeitorCda {
    public static final String NAMESPACE = "urn:cda";
    static final int LIMITE_BYTES = 10 * 1024 * 1024;
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("MM/uuuu");
    private static final Pattern DECIMAL = Pattern.compile("-?\\d+(,\\d+)?");
    /** 12 posições alfanuméricas + 2 dígitos verificadores: o CNPJ alfanumérico existe desde jul/2026. */
    private static final Pattern CNPJ = Pattern.compile("[0-9A-Z]{12}\\d{2}");

    private static final Set<String> CAMPOS_DO_INFORME = Set.of("CNPJ_FDO", "VL_PL", "LISTA_ATIV");

    public CarteiraCda ler(byte[] xml, String documento) {
        if (xml.length > LIMITE_BYTES) throw new DocumentoRecusado(documento, "XML acima do limite");
        Element raiz;
        try {
            raiz = fabricaSegura()
                    .newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml))
                    .getDocumentElement();
        } catch (SAXException | IOException | ParserConfigurationException e) {
            throw new DocumentoRecusado(documento, "XML ilegível", e);
        }
        try {
            if (!NAMESPACE.equals(raiz.getNamespaceURI()) || !"DOC_ARQ".equals(raiz.getLocalName()))
                throw new IllegalArgumentException("raiz não é DOC_ARQ em " + NAMESPACE);
            var cabecalho = unico(raiz, "CAB_INFORM");
            var informes = filhos(unico(raiz, "LISTA_INFORM"), "INFORM");
            if (informes.size() != 1)
                throw new IllegalArgumentException(informes.size() + " blocos INFORM; esperado 1");
            var informe = informes.getFirst();
            for (var campo : filhos(informe, null))
                if (!CAMPOS_DO_INFORME.contains(campo.getLocalName()))
                    throw new IllegalArgumentException("campo desconhecido " + campo.getLocalName() + " em INFORM");
            var posicoes = new ArrayList<PosicaoCda>();
            var contagem = new HashMap<String, Integer>();
            for (var ativo : filhos(unico(informe, "LISTA_ATIV"), null)) {
                var bloco = ativo.getLocalName();
                var caminho = "LISTA_ATIV/" + bloco + "[" + contagem.merge(bloco, 1, Integer::sum) + "]";
                posicoes.add(posicao(ativo, bloco, posicoes.size() + 1, caminho));
            }
            return new CarteiraCda(
                    cnpj(texto(informe, "CNPJ_FDO")),
                    YearMonth.parse(texto(cabecalho, "DT_COMPT"), MES),
                    LocalDate.parse(texto(cabecalho, "DT_GERAC_ARQ"), DATA),
                    decimal(texto(informe, "VL_PL")),
                    posicoes);
        } catch (IllegalArgumentException | DateTimeParseException e) {
            throw new DocumentoRecusado(documento, "CDA fora do formato conhecido: " + e.getMessage(), e);
        }
    }

    private static PosicaoCda posicao(Element ativo, String bloco, int ordem, String caminho) {
        var aplicacao = unico(ativo, "APLIC");
        var posicaoFinal = unico(aplicacao, "POS_FIM");
        var valor = decimal(texto(posicaoFinal, "MERC_POS_FIM"));
        var dados = new Aplicacao(
                opcional(aplicacao, "COD_TP_APLIC").map(Integer::parseInt).orElse(null),
                opcional(posicaoFinal, "QTDE_POS_FIM").map(LeitorCda::decimal).orElse(null),
                opcional(aplicacao, "QTDE_DIAS_CONFID").map(Integer::parseInt).orElse(0),
                simNao(aplicacao, "EMPR_LIGADA").orElse(null));
        return switch (bloco) {
            case "TIT_PUB" ->
                new TituloPublico(
                        ordem,
                        caminho,
                        texto(ativo, "COD_SELIC"),
                        LocalDate.parse(texto(ativo, "DT_VENC"), DATA),
                        valor,
                        dados);
            case "TIT_AGRO_CRED_PRIV" ->
                new CreditoPrivado(
                        ordem,
                        caminho,
                        Integer.parseInt(texto(ativo, "COD_TP_ATIV")),
                        emissor(ativo).orElseThrow(() -> new IllegalArgumentException(caminho + " sem emissor")),
                        LocalDate.parse(texto(ativo, "DT_VENC"), DATA),
                        remuneracao(ativo),
                        simNao(ativo, "ST_TIT_REG_CETIP").orElse(false),
                        valor,
                        dados);
            case "COTAS" -> new CotaDeFundo(ordem, caminho, cnpj(texto(ativo, "CNPJ_FDO")), valor, dados);
            case "DEMAIS_N_CODIF" ->
                new OutroAtivo(
                        ordem,
                        caminho,
                        Integer.parseInt(texto(ativo, "COD_TP_ATIV")),
                        texto(ativo, "DESC"),
                        emissor(ativo),
                        Natureza.doCodigoAplicacao(dados.tipoAplicacao()),
                        valor,
                        dados);
            // Depósito a prazo e outros títulos de instituição financeira (CDB, LCI, LCA): ativo do fundo, mas o
            // devedor é o banco; a conciliação o trata como caixa e equivalentes. O emissor vem em CNPJ_EMIS.
            case "DEP_PRAZO_TIT_IF" ->
                new OutroAtivo(
                        ordem,
                        caminho,
                        Integer.parseInt(texto(ativo, "COD_TP_ATIV")),
                        "depósito a prazo ou título de instituição financeira, vencimento " + texto(ativo, "DT_VENC"),
                        emissorDeInstituicao(ativo),
                        Natureza.ATIVO,
                        valor,
                        dados);
            // Título identificado só pelo código (CRI na CDA da XP): sem emissor, sem taxa
            case "DEMAIS_CODIF" ->
                new OutroAtivo(
                        ordem,
                        caminho,
                        Integer.parseInt(texto(ativo, "COD_TP_ATIV")),
                        "código " + texto(ativo, "COD_ATIV"),
                        Optional.empty(),
                        Natureza.doCodigoAplicacao(dados.tipoAplicacao()),
                        valor,
                        dados);
            default -> throw new IllegalArgumentException("bloco desconhecido " + bloco + " em " + caminho);
        };
    }

    private static Optional<Parte> emissor(Element ativo) {
        // O bloco EMIS pode vir com todos os campos vazios (valores a receber) e o nome pode faltar mesmo com
        // CNPJ (CRA da Ceres em jun/2026): nesses casos o nome fica ausente, não inventado.
        var emis = unicoOuNulo(ativo, "EMIS");
        var documento = emis == null ? Optional.<String>empty() : opcional(emis, "NR_PF_PJ_EMIS");
        if (documento.isEmpty()) return Optional.empty();
        if (!"PJ".equals(texto(emis, "TP_PF_PJ_EMIS")))
            // CPF de emissor pessoa física não é necessário ao projeto e não deve ser gravado; não há caso hoje
            throw new IllegalArgumentException("emissor pessoa física não é tratado");
        return Optional.of(
                new Parte(cnpj(documento.get()), opcional(emis, "NM_EMIS").orElse(null)));
    }

    /** O bloco EMIS de DEP_PRAZO_TIT_IF traz CNPJ_EMIS e NM_EMIS, não o tipo e o número de pessoa. */
    private static Optional<Parte> emissorDeInstituicao(Element ativo) {
        var emis = unicoOuNulo(ativo, "EMIS");
        if (emis == null) return Optional.empty();
        return opcional(emis, "CNPJ_EMIS")
                .map(c -> new Parte(cnpj(c), opcional(emis, "NM_EMIS").orElse(null)));
    }

    private static Remuneracao remuneracao(Element ativo) {
        var preFixada = opcional(ativo, "TIT_PRE_FIX_TAXA_CONTR");
        var posFixada = simNao(ativo, "ST_TIT_POS_FIX").orElse(false);
        var indice = unicoOuNulo(ativo, "TIT_POS_FIX_INDEX");
        boolean indicePreenchido = indice != null && !indice.getTextContent().isBlank();
        if (posFixada && preFixada.isPresent())
            throw new IllegalArgumentException("título pré e pós-fixado ao mesmo tempo");
        if (!posFixada && indicePreenchido)
            throw new IllegalArgumentException("índice pós-fixado preenchido com ST_TIT_POS_FIX diferente de S");
        if (preFixada.isPresent()) return new Remuneracao.PreFixada(decimal(preFixada.get()));
        if (!posFixada) return new Remuneracao.NaoInformada();
        if (!indicePreenchido) throw new IllegalArgumentException("título pós-fixado sem TIT_POS_FIX_INDEX");
        return new Remuneracao.PosFixada(
                texto(indice, "TIT_POS_FIX_COD_INDEX"),
                decimal(texto(indice, "TIT_POS_FIX_PR_INDEX")),
                // cupom ausente fica ausente: "0" é valor real (106,5% do DI + 0) e não pode ser inventado
                opcional(indice, "TIT_POS_FIX_CUPOM").map(LeitorCda::decimal).orElse(null));
    }

    /** S ou N; qualquer outro valor recusa o documento, porque "não é S" não quer dizer "N". */
    private static Optional<Boolean> simNao(Element pai, String nome) {
        return opcional(pai, nome).map(v -> switch (v) {
            case "S" -> true;
            case "N" -> false;
            default -> throw new IllegalArgumentException(nome + " fora de S/N: " + v);
        });
    }

    // ------------------------------------------------------------------ utilidades de DOM

    private static DocumentBuilderFactory fabricaSegura() throws ParserConfigurationException {
        var f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        f.setXIncludeAware(false);
        f.setExpandEntityReferences(false);
        f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        return f;
    }

    private static List<Element> filhos(Element pai, String nome) {
        var lista = new ArrayList<Element>();
        for (Node n = pai.getFirstChild(); n != null; n = n.getNextSibling())
            if (n instanceof Element e && (nome == null || nome.equals(e.getLocalName()))) lista.add(e);
        return lista;
    }

    private static Element unicoOuNulo(Element pai, String nome) {
        var lista = filhos(pai, nome);
        if (lista.size() > 1) throw new IllegalArgumentException(nome + " repetido em " + pai.getLocalName());
        return lista.isEmpty() ? null : lista.getFirst();
    }

    private static Element unico(Element pai, String nome) {
        var e = unicoOuNulo(pai, nome);
        if (e == null) throw new IllegalArgumentException(nome + " ausente em " + pai.getLocalName());
        return e;
    }

    private static Optional<String> opcional(Element pai, String nome) {
        return Optional.ofNullable(unicoOuNulo(pai, nome))
                .map(e -> e.getTextContent().strip())
                .filter(s -> !s.isEmpty());
    }

    private static String texto(Element pai, String nome) {
        return opcional(pai, nome)
                .orElseThrow(() -> new IllegalArgumentException(nome + " vazio em " + pai.getLocalName()));
    }

    static BigDecimal decimal(String valor) {
        if (!DECIMAL.matcher(valor).matches()) throw new IllegalArgumentException("número fora do padrão: " + valor);
        return new BigDecimal(valor.replace(',', '.'));
    }

    private static String cnpj(String valor) {
        if (!CNPJ.matcher(valor).matches()) throw new IllegalArgumentException("CNPJ fora do padrão: " + valor);
        return valor;
    }
}
