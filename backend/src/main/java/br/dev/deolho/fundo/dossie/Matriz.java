package br.dev.deolho.fundo.dossie;

import br.dev.deolho.fundo.dossie.Devedor.Atributo;
import br.dev.deolho.fundo.dossie.Devedor.TipoAtributo;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Matriz de exposição devedor × fator, com regras escritas (docs/matriz-exposicao.md). Cada célula diz se um atributo
 * declarado em documento liga o devedor ao fator ("exposto", com a regra e o documento), se a regra não o liga ("não
 * exposto pela regra") ou se falta o atributo para decidir ("não dá para saber", com o que falta).
 *
 * <p>Exposição não é impacto: a célula não mede efeito nem estima perda. Ela diz só que o documento declara uma
 * cultura, um setor ou uma UF que a regra associa ao fator. Atributo ausente nunca vira "não exposto".
 */
public final class Matriz {
    private Matriz() {}

    public enum Estado {
        EXPOSTO("exposto"),
        NAO_EXPOSTO("não exposto pela regra"),
        NAO_DA_PARA_SABER("não dá para saber");

        private final String rotulo;

        Estado(String rotulo) {
            this.rotulo = rotulo;
        }

        public String rotulo() {
            return rotulo;
        }
    }

    /** Um fator da matriz e as séries de /api/fatores que o descrevem. */
    public record Fator(String codigo, String nome, List<String> series) {}

    /** Uma regra: o atributo documentado que liga o devedor ao fator, e a fonte da ligação quando ela não é óbvia. */
    public record Regra(String codigo, String fator, String texto, String fonte, String fonteUrl) {}

    /**
     * Uma célula. {@code recortes} são as UFs (diesel, ENSO) ou os prefixos "UF · PRODUTO" (Conab) cujos valores o
     * dossiê mostra; {@code fontes}, os documentos dos atributos usados.
     */
    public record Celula(
            String fator,
            Estado estado,
            String regra,
            String motivo,
            List<String> falta,
            List<String> recortes,
            List<Fonte> fontes) {
        public Celula {
            falta = List.copyOf(falta);
            recortes = List.copyOf(recortes);
            fontes = List.copyOf(fontes);
        }
    }

    public static final String MAPA_URL = "https://www.gov.br/agricultura/pt-br/campanhas/el-nino-agro";

    public static final List<Fator> FATORES = List.of(
            new Fator(
                    "enso",
                    "Fase do ENSO (El Niño / La Niña)",
                    List.of("enso-roni", "enso-oni", "enso-prob-el-nino", "enso-prob-neutro", "enso-prob-la-nina")),
            new Fator("soja", "Soja (preço internacional)", List.of("pink-soja")),
            new Fator("milho", "Milho (preço internacional)", List.of("pink-milho")),
            new Fator("algodao", "Algodão (preço internacional)", List.of("pink-algodao")),
            new Fator("acucar", "Açúcar (preço internacional)", List.of("pink-acucar")),
            new Fator(
                    "fertilizantes",
                    "Fertilizantes (ureia, DAP, cloreto de potássio)",
                    List.of("pink-ureia", "pink-dap", "pink-cloreto-potassio")),
            new Fator("diesel", "Diesel S10 na UF", List.of("anp-diesel-s10")),
            new Fator("safra", "Safra da cultura na UF (Conab)", List.of("conab-producao")));

    public static final List<Regra> REGRAS = List.of(
            new Regra(
                    "V0",
                    "todos",
                    "Devedor do tipo fundo (cota de Fiagro): não dá para saber. Os devedores finais do veículo não estão"
                            + " nos documentos lidos, e a regra não estende o fator ao veículo.",
                    null,
                    null),
            new Regra(
                    "E1",
                    "enso",
                    "Setor de produtor rural ou cooperativa, com cultura declarada em documento e UF declarada no Sul,"
                            + " Norte, Nordeste ou Centro-Oeste → exposto à fase do ENSO. UF do Sudeste: não dá para"
                            + " saber (a fonte descreve o Sudeste como padrão variável e separa o norte da região)."
                            + " Nenhum documento diz se a lavoura é irrigada ou de sequeiro; a regra não distingue.",
                    "Mapa, El Niño Agro: \"Sul (RS, SC, PR) – excesso de chuvas\"; \"Norte e Nordeste – estiagem e"
                            + " risco de incêndios\"; \"Centro-Oeste – gestão de janela e estresse térmico\";"
                            + " \"Sudeste – padrão variável\"",
                    MAPA_URL),
            new Regra(
                    "G1",
                    "soja, milho",
                    "Cultura declarada em documento = soja (ou milho) → exposto à série da Pink Sheet. \"Grãos\" sem"
                            + " dizer quais: não dá para saber.",
                    null,
                    null),
            new Regra(
                    "A1", "algodao", "Cultura declarada em documento = algodão → exposto a pink-algodao.", null, null),
            new Regra(
                    "S1",
                    "acucar",
                    "Setor declarado com \"Açúcar\" (Açúcar e Etanol) → exposto a pink-acucar. Cultura cana sem setor"
                            + " de açúcar: não dá para saber (o documento não diz o destino da cana).",
                    null,
                    null),
            new Regra(
                    "F1",
                    "fertilizantes",
                    "Setor declarado = Insumos Agrícolas → exposto a ureia, DAP e cloreto de potássio. A carta não"
                            + " separa fertilizantes de outros insumos.",
                    null,
                    null),
            new Regra(
                    "F2",
                    "fertilizantes",
                    "Setor de produtor rural com cultura agrícola declarada → exposto a ureia, DAP e cloreto de"
                            + " potássio, como custo de produção. Preço internacional não é custo contratado.",
                    null,
                    null),
            new Regra(
                    "D1",
                    "diesel",
                    "UF declarada em documento → exposto ao diesel S10 médio de cada UF declarada. Região \"Diversas\":"
                            + " não dá para saber.",
                    null,
                    null),
            new Regra(
                    "C1",
                    "safra",
                    "Cultura declarada coberta pelo levantamento de grãos da Conab (algodão, soja, milho, arroz, feijão,"
                            + " trigo, sorgo) e UF declarada → exposto à safra da cultura na UF, com os valores como a"
                            + " Conab imprime.",
                    null,
                    null),
            new Regra(
                    "X0",
                    "todos",
                    "Sem o atributo que a regra pede, em setor em que ele importaria (produtor rural, cooperativa,"
                            + " trading, revenda): não dá para saber. Em setor declarado que a regra não liga ao fator:"
                            + " não exposto pela regra.",
                    null,
                    null));

    static final Set<String> SUL = Set.of("PR", "SC", "RS");
    static final Set<String> NORTE = Set.of("AC", "AP", "AM", "PA", "RO", "RR", "TO");
    static final Set<String> NORDESTE = Set.of("AL", "BA", "CE", "MA", "PB", "PE", "PI", "RN", "SE");
    static final Set<String> CENTRO_OESTE = Set.of("DF", "GO", "MT", "MS");

    /** Culturas do levantamento de grãos da Conab e o começo do nome do produto no arquivo. */
    static final Map<String, String> CONAB = Map.of(
            "algodao", "ALGOD",
            "soja", "SOJA",
            "milho", "MILHO",
            "arroz", "ARROZ",
            "feijao", "FEIJ",
            "trigo", "TRIGO",
            "sorgo", "SORGO");

    public static List<Celula> celulas(Devedor d) {
        var celulas = new ArrayList<Celula>();
        for (var f : FATORES) celulas.add(celula(d, f.codigo()));
        return celulas;
    }

    public static Celula celula(Devedor d, String fator) {
        if (d.fundo())
            return new Celula(
                    fator,
                    Estado.NAO_DA_PARA_SABER,
                    "V0",
                    "Cota de fundo: os devedores finais do veículo não estão nos documentos lidos.",
                    List.of("devedores finais do fundo investido"),
                    List.of(),
                    List.of());
        return switch (fator) {
            case "enso" -> enso(d);
            case "soja", "milho", "algodao" -> cultura(d, fator);
            case "acucar" -> acucar(d);
            case "fertilizantes" -> fertilizantes(d);
            case "diesel" -> diesel(d);
            case "safra" -> safra(d);
            default -> throw new IllegalArgumentException("Fator fora da matriz: " + fator);
        };
    }

    static Celula enso(Devedor d) {
        var setores = d.atributos(TipoAtributo.SETOR);
        if (setores.stream().noneMatch(s -> produtor(s.valor()) || cooperativa(s.valor())))
            return naoLigado(d, "enso", "E1", "Setor declarado não é de produtor rural nem cooperativa.");
        var culturas = d.atributos(TipoAtributo.CULTURA);
        var ufs = d.atributos(TipoAtributo.UF);
        var falta = new ArrayList<String>();
        if (culturas.isEmpty()) falta.add("cultura");
        if (ufs.isEmpty()) falta.add("UF");
        if (!falta.isEmpty()) return semDado(d, "enso", "E1", falta);
        var ligadas = ufs.stream()
                .filter(u -> SUL.contains(u.valor())
                        || NORTE.contains(u.valor())
                        || NORDESTE.contains(u.valor())
                        || CENTRO_OESTE.contains(u.valor()))
                .toList();
        var fontes = fontes(setores, culturas, ligadas.isEmpty() ? ufs : ligadas);
        if (ligadas.isEmpty())
            return new Celula(
                    "enso",
                    Estado.NAO_DA_PARA_SABER,
                    "E1",
                    "UF declarada só no Sudeste (" + juntar(valores(ufs)) + "), que a fonte descreve como padrão"
                            + " variável.",
                    List.of("localização dentro da UF"),
                    List.of(),
                    fontes);
        return new Celula(
                "enso",
                Estado.EXPOSTO,
                "E1",
                "Cultura declarada (" + juntar(valores(culturas)) + ") em UF que a fonte associa ao ENSO ("
                        + juntar(regioes(valores(ligadas))) + ").",
                List.of(),
                valores(ligadas),
                fontes);
    }

    static Celula cultura(Devedor d, String fator) {
        var regra = fator.equals("algodao") ? "A1" : "G1";
        var culturas = d.atributos(TipoAtributo.CULTURA);
        if (culturas.isEmpty()) return semCultura(d, fator, regra);
        var com = culturas.stream().filter(c -> norma(c.valor()).equals(fator)).toList();
        if (!com.isEmpty())
            return new Celula(
                    fator,
                    Estado.EXPOSTO,
                    regra,
                    "Cultura declarada: " + com.getFirst().valor() + ".",
                    List.of(),
                    List.of(),
                    fontes(com));
        var graos = culturas.stream().filter(c -> graosSemNome(c.valor())).toList();
        if (!graos.isEmpty() && !fator.equals("algodao"))
            return new Celula(
                    fator,
                    Estado.NAO_DA_PARA_SABER,
                    regra,
                    "O documento diz \"grãos\" sem dizer quais.",
                    List.of("qual grão"),
                    List.of(),
                    fontes(graos));
        return new Celula(
                fator,
                Estado.NAO_EXPOSTO,
                regra,
                "Culturas declaradas (" + juntar(valores(culturas)) + ") não incluem " + nomeCultura(fator) + ".",
                List.of(),
                List.of(),
                fontes(culturas));
    }

    static Celula acucar(Devedor d) {
        var setores = d.atributos(TipoAtributo.SETOR);
        var acucar = setores.stream()
                .filter(s -> norma(s.valor()).contains("acucar"))
                .toList();
        if (!acucar.isEmpty())
            return new Celula(
                    "acucar",
                    Estado.EXPOSTO,
                    "S1",
                    "Setor declarado: " + acucar.getFirst().valor() + ".",
                    List.of(),
                    List.of(),
                    fontes(acucar));
        var cana = d.atributos(TipoAtributo.CULTURA).stream()
                .filter(c -> norma(c.valor()).equals("cana"))
                .toList();
        if (!cana.isEmpty())
            return new Celula(
                    "acucar",
                    Estado.NAO_DA_PARA_SABER,
                    "S1",
                    "Cultura cana declarada, sem setor de açúcar: o documento não diz o destino da cana.",
                    List.of("destino da cana"),
                    List.of(),
                    fontes(cana));
        if (d.atributos(TipoAtributo.CULTURA).isEmpty()) return semCultura(d, "acucar", "S1");
        return naoLigado(d, "acucar", "S1", "Nem o setor nem as culturas declaradas falam em açúcar ou cana.");
    }

    static Celula fertilizantes(Devedor d) {
        var setores = d.atributos(TipoAtributo.SETOR);
        var insumos = setores.stream()
                .filter(s -> norma(s.valor()).equals("insumos agricolas"))
                .toList();
        if (!insumos.isEmpty())
            return new Celula(
                    "fertilizantes",
                    Estado.EXPOSTO,
                    "F1",
                    "Setor declarado: " + insumos.getFirst().valor() + " (a carta não separa fertilizantes de outros"
                            + " insumos).",
                    List.of(),
                    List.of(),
                    fontes(insumos));
        var produtor = setores.stream().filter(s -> produtor(s.valor())).toList();
        var culturas = d.atributos(TipoAtributo.CULTURA);
        if (!produtor.isEmpty() && !culturas.isEmpty())
            return new Celula(
                    "fertilizantes",
                    Estado.EXPOSTO,
                    "F2",
                    "Produtor rural com cultura declarada (" + juntar(valores(culturas)) + "): fertilizante como custo"
                            + " de produção.",
                    List.of(),
                    List.of(),
                    fontes(produtor, culturas));
        if (!produtor.isEmpty()) return semDado(d, "fertilizantes", "F2", List.of("cultura"));
        if (setores.stream().anyMatch(s -> cooperativa(s.valor()) || revenda(s.valor())))
            return semDado(d, "fertilizantes", "F2", List.of("atividade (o que produz ou revende)"));
        return naoLigado(d, "fertilizantes", "F1", "Setor declarado não é de insumos nem de produtor rural.");
    }

    static Celula diesel(Devedor d) {
        var ufs = d.atributos(TipoAtributo.UF);
        if (ufs.isEmpty())
            return new Celula(
                    "diesel",
                    Estado.NAO_DA_PARA_SABER,
                    "D1",
                    "Região impressa sem UF (" + juntar(d.valores(TipoAtributo.REGIAO)) + ").",
                    List.of("UF"),
                    List.of(),
                    fontes(d.atributos(TipoAtributo.REGIAO)));
        return new Celula(
                "diesel",
                Estado.EXPOSTO,
                "D1",
                "UF declarada: " + juntar(valores(ufs)) + ".",
                List.of(),
                valores(ufs),
                fontes(ufs));
    }

    static Celula safra(Devedor d) {
        var culturas = d.atributos(TipoAtributo.CULTURA);
        if (culturas.isEmpty()) return semCultura(d, "safra", "C1");
        var cobertas = culturas.stream()
                .filter(c -> CONAB.containsKey(norma(c.valor())))
                .toList();
        if (cobertas.isEmpty()) {
            if (culturas.stream().anyMatch(c -> graosSemNome(c.valor())))
                return new Celula(
                        "safra",
                        Estado.NAO_DA_PARA_SABER,
                        "C1",
                        "O documento diz \"grãos\" sem dizer quais.",
                        List.of("qual grão"),
                        List.of(),
                        fontes(culturas));
            return new Celula(
                    "safra",
                    Estado.NAO_EXPOSTO,
                    "C1",
                    "Culturas declaradas (" + juntar(valores(culturas)) + ") fora do levantamento de grãos da Conab.",
                    List.of(),
                    List.of(),
                    fontes(culturas));
        }
        var ufs = d.atributos(TipoAtributo.UF);
        if (ufs.isEmpty()) return semDado(d, "safra", "C1", List.of("UF"));
        var recortes = new ArrayList<String>();
        for (var u : ufs)
            for (var c : cobertas) {
                var r = u.valor() + " · " + CONAB.get(norma(c.valor()));
                if (!recortes.contains(r)) recortes.add(r);
            }
        return new Celula(
                "safra",
                Estado.EXPOSTO,
                "C1",
                "Cultura declarada (" + juntar(valores(cobertas)) + ") em UF declarada (" + juntar(valores(ufs)) + ").",
                List.of(),
                recortes,
                fontes(cobertas, ufs));
    }

    /** Sem cultura: em setor agrícola falta o dado; em outro setor declarado, a regra não liga. */
    private static Celula semCultura(Devedor d, String fator, String regra) {
        if (d.atributos(TipoAtributo.SETOR).stream().anyMatch(s -> agricola(s.valor())))
            return semDado(d, fator, regra, List.of("cultura"));
        return naoLigado(d, fator, regra, "Setor declarado sem cultura, e a regra pede cultura.");
    }

    private static Celula semDado(Devedor d, String fator, String regra, List<String> falta) {
        return new Celula(
                fator,
                Estado.NAO_DA_PARA_SABER,
                regra,
                "Falta: " + String.join(", ", falta) + ".",
                falta,
                List.of(),
                fontes(d.atributos(TipoAtributo.SETOR)));
    }

    private static Celula naoLigado(Devedor d, String fator, String regra, String motivo) {
        return new Celula(
                fator,
                Estado.NAO_EXPOSTO,
                regra,
                motivo + " Setor: " + juntar(d.valores(TipoAtributo.SETOR)) + ".",
                List.of(),
                List.of(),
                fontes(d.atributos(TipoAtributo.SETOR)));
    }

    static boolean produtor(String setor) {
        return norma(setor).startsWith("produtor rural");
    }

    static boolean cooperativa(String setor) {
        return norma(setor).equals("cooperativa");
    }

    static boolean revenda(String setor) {
        return norma(setor).equals("revenda agricola");
    }

    /** Setores em que a cultura importaria e pode faltar: produtor, cooperativa, trading e revenda. */
    static boolean agricola(String setor) {
        return produtor(setor)
                || cooperativa(setor)
                || revenda(setor)
                || norma(setor).startsWith("trading");
    }

    static boolean graosSemNome(String cultura) {
        return norma(cultura).startsWith("graos");
    }

    /** Sem acento, minúsculas, sem espaço nas pontas: "Algodão" e "algodao" são a mesma cultura. */
    static String norma(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .strip();
    }

    static List<String> regioes(List<String> ufs) {
        var nomes = new LinkedHashMap<String, Boolean>();
        for (var uf : ufs) {
            if (SUL.contains(uf)) nomes.put("Sul", true);
            if (NORTE.contains(uf)) nomes.put("Norte", true);
            if (NORDESTE.contains(uf)) nomes.put("Nordeste", true);
            if (CENTRO_OESTE.contains(uf)) nomes.put("Centro-Oeste", true);
        }
        return List.copyOf(nomes.keySet());
    }

    private static String nomeCultura(String fator) {
        return fator.equals("algodao") ? "algodão" : fator;
    }

    private static List<String> valores(List<Atributo> atributos) {
        return atributos.stream().map(Atributo::valor).distinct().toList();
    }

    private static String juntar(List<String> valores) {
        return String.join(", ", valores);
    }

    @SafeVarargs
    private static List<Fonte> fontes(List<Atributo>... grupos) {
        var lista = new ArrayList<Fonte>();
        for (var g : grupos) for (var a : g) if (!lista.contains(a.fonte())) lista.add(a.fonte());
        return lista;
    }
}
