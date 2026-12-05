package br.dev.deolho.fundo.carteira.lookthrough;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.lookthrough.Item.Classe;
import br.dev.deolho.fundo.carteira.lookthrough.Item.Emissor;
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
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

/**
 * Lê a CDA ({@code urn:cda}) de um fundo investido para o <i>look-through</i>.
 *
 * <p>O {@code LeitorCda} da Fase 2 recusa o documento inteiro diante de qualquer coisa desconhecida, e é o certo
 * para a carteira do próprio RURA11: um bloco ignorado poderia ser um passivo. Nas CDAs dos fundos investidos,
 * conferidas em 05/12/2026, essa regra recusaria 32 de 60 documentos por coisas que não impedem a leitura do
 * resto: blocos {@code SWAP} e {@code DEP_PRAZO_TIT_IF}, códigos de aplicação 37 e 200, CNPJ com 13 dígitos (o
 * zero à esquerda perdido), CPF de produtor rural como emissor de CPR. Aqui a recusa é <b>por posição</b>:
 * <ul>
 *   <li>bloco ou código desconhecido vira {@link Classe#NAO_CLASSIFICADO}, com o valor declarado; no cálculo ele
 *       é "exposição indireta não detalhada", nunca exposição a alguém;</li>
 *   <li>CNPJ com 13 dígitos é completado com zero só se o dígito verificador confere; o ajuste vai para os
 *       avisos;</li>
 *   <li>emissor pessoa física (ou número de 11 dígitos que é CPF válido) fica sem documento e sem nome.</li>
 * </ul>
 * O que impede a leitura da carteira (raiz diferente, PL ou valor ilegível, mais de um informe) recusa o
 * documento, como no leitor da Fase 2.
 */
public final class LeitorCarteiraInvestida {
    static final int LIMITE_BYTES = 10 * 1024 * 1024;
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("MM/uuuu");
    private static final Pattern DECIMAL = Pattern.compile("-?\\d+(,\\d+)?");
    private static final Pattern CNPJ_ALFANUMERICO = Pattern.compile("[0-9A-Z]{12}\\d{2}");
    private static final Pattern DIGITOS = Pattern.compile("\\d+");

    public Carteira ler(byte[] xml, String documento) {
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
            if (!"urn:cda".equals(raiz.getNamespaceURI()) || !"DOC_ARQ".equals(raiz.getLocalName()))
                throw new IllegalArgumentException("raiz não é DOC_ARQ em urn:cda");
            var cabecalho = unico(raiz, "CAB_INFORM");
            var informes = filhos(unico(raiz, "LISTA_INFORM"), "INFORM");
            if (informes.size() != 1)
                throw new IllegalArgumentException(informes.size() + " blocos INFORM; esperado 1");
            var informe = informes.getFirst();
            var avisos = new ArrayList<String>();
            var cnpjFundo = cnpj(texto(informe, "CNPJ_FDO"), "CNPJ_FDO", avisos)
                    .orElseThrow(() -> new IllegalArgumentException("CNPJ do fundo fora do padrão"));
            var itens = new ArrayList<Item>();
            var contagem = new HashMap<String, Integer>();
            for (var ativo : filhos(unico(informe, "LISTA_ATIV"), null)) {
                var bloco = ativo.getLocalName();
                var caminho = "LISTA_ATIV/" + bloco + "[" + contagem.merge(bloco, 1, Integer::sum) + "]";
                itens.add(item(ativo, bloco, itens.size() + 1, caminho, avisos));
            }
            return new Carteira(
                    cnpjFundo,
                    YearMonth.parse(texto(cabecalho, "DT_COMPT"), MES),
                    LocalDate.parse(texto(cabecalho, "DT_GERAC_ARQ"), DATA),
                    decimal(texto(informe, "VL_PL")),
                    documento,
                    itens,
                    avisos);
        } catch (IllegalArgumentException | DateTimeParseException e) {
            throw new DocumentoRecusado(documento, "CDA fora do formato conhecido: " + e.getMessage(), e);
        }
    }

    private static Item item(Element ativo, String bloco, int ordem, String caminho, List<String> avisos) {
        var aplicacao = unico(ativo, "APLIC");
        var posicaoFinal = unico(aplicacao, "POS_FIM");
        var valor = decimal(texto(posicaoFinal, "MERC_POS_FIM"));
        var codigoAplicacao = opcional(aplicacao, "COD_TP_APLIC").orElse(null);
        var codigo = codigoAplicacao == null ? bloco : bloco + "/" + codigoAplicacao;
        var classe = classe(bloco, codigoAplicacao);
        var marco = unicoOuNulo(aplicacao, "QTDE_DIAS_CONFID");
        var dias = marco == null ? 0 : Integer.parseInt(marco.getTextContent().strip());
        if (dias != 0) return new Item(ordem, caminho, classe, null, valor, null, null, null, null, null, dias);
        var quantidade = opcional(posicaoFinal, "QTDE_POS_FIM")
                .map(LeitorCarteiraInvestida::decimal)
                .orElse(null);
        var descricao = opcional(ativo, "DESC").orElse(null);
        var vencimento =
                opcional(ativo, "DT_VENC").map(v -> data(v, caminho, avisos)).orElse(null);
        String cnpjInvestido = null;
        if (classe == Classe.COTA_DE_FUNDO) {
            var bruto = texto(ativo, "CNPJ_FDO");
            cnpjInvestido = cnpj(bruto, caminho, avisos).orElse(null);
            if (cnpjInvestido == null) {
                // sem CNPJ válido a cota não pode ser aberta, mas o valor não pode sumir
                avisos.add(caminho + ": CNPJ do fundo investido fora do padrão; a posição fica não classificada");
                classe = Classe.NAO_CLASSIFICADO;
            }
        }
        var emissor = emissor(ativo, caminho, avisos);
        return new Item(
                ordem, caminho, classe, codigo, valor, quantidade, cnpjInvestido, emissor, descricao, vencimento);
    }

    /**
     * Bloco e código de aplicação. Os códigos de {@code DEMAIS_N_CODIF} são os mesmos que o {@code LeitorCda}
     * classifica (observados nas CDAs do RURA11, sem tabela oficial); os demais ficam não classificados.
     * {@code SWAP} também: os códigos 183 e 184 não dizem se a posição é ativa ou passiva.
     */
    static Classe classe(String bloco, String codigoAplicacao) {
        return switch (bloco) {
            case "TIT_PUB" -> Classe.TITULO_PUBLICO;
            case "TIT_AGRO_CRED_PRIV" -> Classe.CREDITO_PRIVADO;
            case "DEP_PRAZO_TIT_IF" -> Classe.DEPOSITO_E_TITULO_DE_IF;
            case "COTAS" -> Classe.COTA_DE_FUNDO;
            case "DEMAIS_N_CODIF" ->
                switch (codigoAplicacao == null ? "" : codigoAplicacao) {
                    case "48", "152" -> Classe.ATIVO_COM_DESCRICAO_LIVRE;
                    case "94" -> Classe.DISPONIBILIDADES;
                    case "97" -> Classe.VALOR_A_RECEBER;
                    case "96" -> Classe.VALOR_A_PAGAR;
                    case "102", "103" -> Classe.DERIVATIVO;
                    default -> Classe.NAO_CLASSIFICADO;
                };
            default -> Classe.NAO_CLASSIFICADO;
        };
    }

    private static Emissor emissor(Element ativo, String caminho, List<String> avisos) {
        var emis = unicoOuNulo(ativo, "EMIS");
        if (emis == null) return null;
        // TIT_AGRO_CRED_PRIV e DEMAIS_N_CODIF usam NR_PF_PJ_EMIS; DEP_PRAZO_TIT_IF usa CNPJ_EMIS
        var numero = opcional(emis, "NR_PF_PJ_EMIS").or(() -> opcional(emis, "CNPJ_EMIS"));
        if (numero.isEmpty()
                || DIGITOS.matcher(numero.get()).matches()
                        && numero.get().chars().allMatch(c -> c == '0')) return null;
        var tipo = opcional(emis, "TP_PF_PJ_EMIS").orElse("PJ");
        if ("PF".equals(tipo)) {
            avisos.add(caminho + ": emissor pessoa física; documento e nome omitidos");
            return Emissor.pessoaFisicaOmitida();
        }
        if (numero.get().length() == 11 && cpfValido(numero.get())) {
            avisos.add(caminho + ": emissor declarado PJ com número de 11 dígitos que é CPF válido; tratado como "
                    + "pessoa física, documento e nome omitidos");
            return Emissor.pessoaFisicaOmitida();
        }
        var cnpj = cnpj(numero.get(), caminho + " (emissor)", avisos);
        if (cnpj.isEmpty()) {
            avisos.add(caminho + ": documento do emissor fora do padrão; emissor omitido");
            return null;
        }
        return new Emissor(cnpj.get(), opcional(emis, "NM_EMIS").orElse(null), false);
    }

    /**
     * CNPJ no padrão (12 alfanuméricos + 2 dígitos). Com 13 dígitos, o zero à esquerda é recolocado só se o
     * dígito verificador confere, e o ajuste é registrado.
     */
    static Optional<String> cnpj(String valor, String onde, List<String> avisos) {
        if (CNPJ_ALFANUMERICO.matcher(valor).matches()) return Optional.of(valor);
        if (valor.length() == 13 && DIGITOS.matcher(valor).matches() && cnpjValido("0" + valor)) {
            avisos.add(onde + ": CNPJ com 13 dígitos (" + valor + ") completado com zero à esquerda");
            return Optional.of("0" + valor);
        }
        return Optional.empty();
    }

    static boolean cnpjValido(String cnpj) {
        if (cnpj.length() != 14 || !DIGITOS.matcher(cnpj).matches()) return false;
        return digito(cnpj, 12, new int[] {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2}) == cnpj.charAt(12) - '0'
                && digito(cnpj, 13, new int[] {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2}) == cnpj.charAt(13) - '0';
    }

    static boolean cpfValido(String cpf) {
        if (cpf.length() != 11
                || !DIGITOS.matcher(cpf).matches()
                || cpf.chars().distinct().count() == 1) return false;
        return digito(cpf, 9, new int[] {10, 9, 8, 7, 6, 5, 4, 3, 2}) == cpf.charAt(9) - '0'
                && digito(cpf, 10, new int[] {11, 10, 9, 8, 7, 6, 5, 4, 3, 2}) == cpf.charAt(10) - '0';
    }

    private static int digito(String numero, int tamanho, int[] pesos) {
        int soma = 0;
        for (int i = 0; i < tamanho; i++) soma += (numero.charAt(i) - '0') * pesos[i];
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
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

    /** O vencimento não entra no cálculo: ilegível, fica ausente e registrado, sem recusar a carteira. */
    private static LocalDate data(String valor, String caminho, List<String> avisos) {
        try {
            return LocalDate.parse(valor, DATA);
        } catch (DateTimeParseException e) {
            avisos.add(caminho + ": vencimento ilegível (" + valor + ")");
            return null;
        }
    }

    static BigDecimal decimal(String valor) {
        if (!DECIMAL.matcher(valor).matches()) throw new IllegalArgumentException("número fora do padrão: " + valor);
        return new BigDecimal(valor.replace(',', '.'));
    }
}
