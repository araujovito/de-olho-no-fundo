package br.dev.deolho.fundo.carteira.cda;

import java.util.Map;
import java.util.Optional;

/**
 * Nome do tipo de ativo ({@code COD_TP_ATIV} da CDA) pela "Tabela C - Tipos de Ativos" do padrão XML da CDA, versão
 * 3.0, publicado pela CVM em
 * <a href="https://cvmweb.cvm.gov.br/SWB/Sistemas/SCW/PadroesXML/PadraoXMLCDANetV3.aspx">PadraoXMLCDANetV3</a>
 * (lido em 06/12/2026; a versão do arquivo, {@code VERSAO}, é "3.0" nas CDAs do RURA11). A página não traz data de
 * atualização e chega com os acentos corrompidos: os nomes abaixo têm a grafia restaurada, não copiada byte a byte.
 *
 * <p>Código fora da tabela não ganha nome: quem mostra o tipo escreve o próprio código, sem palpite. No bloco
 * {@code TIT_AGRO_CRED_PRIV}, a Tabela B do mesmo padrão admite, para a aplicação 195 (títulos ligados ao agronegócio),
 * os ativos 31 a 37; para a 196 (crédito privado), 15, 38, 39 e 75; para a 193 (debêntures), 6, 7, 79 e 80.
 */
public final class TipoDeAtivo {
    private TipoDeAtivo() {}

    private static final Map<Integer, String> TABELA_C = Map.ofEntries(
            Map.entry(1, "Ação ordinária"),
            Map.entry(2, "Ação preferencial"),
            Map.entry(3, "Opção de compra"),
            Map.entry(4, "Opção de venda"),
            Map.entry(6, "Debênture simples"),
            Map.entry(7, "Debênture conversível"),
            Map.entry(9, "Contrato futuro"),
            Map.entry(11, "Certificado de depósito de ações"),
            Map.entry(12, "Recibo de depósito de ações"),
            Map.entry(13, "Ação ou recibo de ação do Mercosul"),
            Map.entry(14, "Bônus de subscrição"),
            Map.entry(15, "Nota promissória / commercial paper / export note"),
            Map.entry(17, "Certificado de investimento audiovisual"),
            Map.entry(18, "CRI"),
            Map.entry(19, "Título ou contrato de investimento coletivo"),
            Map.entry(20, "Depository receipt no exterior"),
            Map.entry(21, "Recibo de subscrição"),
            Map.entry(23, "Bônus privado"),
            Map.entry(24, "Certificado a termo de energia elétrica"),
            Map.entry(25, "Certificado de privatização"),
            Map.entry(26, "Swap"),
            Map.entry(27, "Título da dívida externa"),
            Map.entry(28, "Título público federal"),
            Map.entry(29, "Título público estadual"),
            Map.entry(30, "Título público municipal"),
            Map.entry(31, "CPR"),
            Map.entry(32, "NCA"),
            Map.entry(33, "CDA (certificado de depósito agropecuário)"),
            Map.entry(34, "CDCA"),
            Map.entry(35, "LCA"),
            Map.entry(36, "CRA"),
            Map.entry(37, "WA"),
            Map.entry(38, "CCB"),
            Map.entry(39, "CCCB"),
            Map.entry(40, "Fundo de investimento e de cotas"),
            Map.entry(41, "FMI Empresas Emergentes"),
            Map.entry(42, "FIDC"),
            Map.entry(43, "FI Participações"),
            Map.entry(44, "FI Imobiliário"),
            Map.entry(45, "Fundo de índice"),
            Map.entry(46, "Outros instrumentos derivativos"),
            Map.entry(47, "BDR nível I"),
            Map.entry(48, "BDR nível II"),
            Map.entry(49, "BDR nível III"),
            Map.entry(50, "Letra de câmbio / letra hipotecária / letra imobiliária"),
            Map.entry(51, "CDB/RDB"),
            Map.entry(52, "Futuro de ALA: álcool anidro"),
            Map.entry(53, "Futuro de B19: Global 2019"),
            Map.entry(54, "Futuro de B34: Global 2034"),
            Map.entry(55, "Futuro de B40: Global 2040"),
            Map.entry(56, "Futuro de BGI: boi gordo"),
            Map.entry(57, "Futuro de BRI: IBrX-50"),
            Map.entry(58, "Futuro de BZE: bezerro"),
            Map.entry(59, "Futuro de CNI: milho"),
            Map.entry(60, "Futuro de COT: algodão"),
            Map.entry(61, "Futuro de DAP: cupom de DI x IPCA"),
            Map.entry(62, "Futuro de DDI: cupom cambial"),
            Map.entry(63, "Futuro de DI1: DI de 1 dia"),
            Map.entry(64, "Futuro de DOL: dólar comercial"),
            Map.entry(65, "Futuro de EUR: euro"),
            Map.entry(66, "Futuro de IAP: IPCA"),
            Map.entry(67, "Futuro de ICF: café arábica"),
            Map.entry(68, "Futuro de IND: Ibovespa"),
            Map.entry(69, "Futuro de ISU: açúcar"),
            Map.entry(70, "Futuro de OZ1: ouro 250 g"),
            Map.entry(71, "Futuro de SOJ: soja"),
            Map.entry(72, "Futuro de T10: US T-Note 10 anos"),
            Map.entry(73, "Futuro de WDL: dólar comercial futuro"),
            Map.entry(74, "Futuro de WIN: Ibovespa futuro"),
            Map.entry(75, "CCI"),
            Map.entry(76, "Letra financeira"),
            Map.entry(77, "CDB com cláusula \"S\""),
            Map.entry(78, "DPGE"),
            Map.entry(79, "Debênture permutável"),
            Map.entry(80, "Debênture conversível permutável"),
            Map.entry(81, "BDR não patrocinado"),
            Map.entry(82, "Fundos offshore"),
            Map.entry(83, "Bonds e treasury"),
            Map.entry(84, "CDB vinculado"),
            Map.entry(85, "LF vinculada"),
            Map.entry(86, "LCI vinculada"),
            Map.entry(87, "Títulos públicos internacionais"),
            Map.entry(88, "BDR de ETF"),
            Map.entry(89, "Provisões"),
            Map.entry(90, "Outros certificados de recebíveis"),
            Map.entry(91, "Opção flexível de compra"),
            Map.entry(92, "Opção flexível de venda"),
            Map.entry(999, "Outros"));

    /**
     * Nome do tipo pela Tabela C; vazio quando o código é nulo ou não está na tabela.
     */
    public static Optional<String> nome(Integer codigo) {
        return codigo == null ? Optional.empty() : Optional.ofNullable(TABELA_C.get(codigo));
    }
}
