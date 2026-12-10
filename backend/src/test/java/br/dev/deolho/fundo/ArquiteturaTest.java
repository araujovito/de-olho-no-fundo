package br.dev.deolho.fundo;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.simpleNameStartingWith;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

/**
 * Fronteiras entre os módulos, escritas a partir das dependências que o código tem hoje (dez/2026).
 *
 * <ul>
 *   <li><b>Coleta</b> ({@code fundosnet}): fala com o Fundos.NET e guarda o arquivo cru.</li>
 *   <li><b>Leitura</b> ({@code carteira.cda}, {@code carteira.relatorio}): transforma XML e PDF em tipos Java.</li>
 *   <li><b>Domínio</b> (todo pacote em {@code carteira} que não é leitura: hoje {@code carteira.conciliacao} e os
 *       tipos comuns de {@code carteira}). Um pacote novo, como {@code carteira.lookthrough}, entra aqui sem ajuste.</li>
 *   <li><b>Companhias</b> ({@code companhia}): critério do universo, leitura dos CSVs da CVM já decodificados e regras
 *       da camada larga; como o domínio, roda sem Spring, banco nem HTTP.</li>
 *   <li><b>Fatores externos</b> ({@code fator}): leitura dos arquivos do CPC/NOAA, do Banco Mundial, da ANP e da Conab
 *       já baixados, e o catálogo das séries; roda sem Spring, banco nem HTTP. Baixar e gravar ficam na raiz.</li>
 *   <li><b>Dossiê de devedores</b> ({@code dossie}): leitura do inventário, do levantamento de documentos, dos
 *       Informes Mensais e da classificação dos trechos, e as regras da matriz de exposição; roda sem Spring, banco nem
 *       HTTP. Gravar e servir ficam na raiz.</li>
 *   <li><b>Motor da holding</b> ({@code holding}): leitura dos CSVs do ITR e do FRE já decodificados, das páginas
 *       do PDF do ITR e das transcrições conferidas, e as conciliações e a soma das partes; roda sem Spring, banco nem
 *       HTTP. Usa só a verificação e a leitura de palavras do PDF de {@code carteira}. Gravar e servir ficam na raiz.</li>
 *   <li><b>Alertas</b> ({@code alerta}): lista de acompanhamento, seleção dos documentos, busca do código e a
 *       gravação dos alertas; usa a coleta para listar e baixar, e nada da carteira nem da raiz.</li>
 *   <li><b>Raiz</b> ({@code br.dev.deolho.fundo}): aplicação, importadores e controllers (API).</li>
 * </ul>
 *
 * <p>Violação conhecida e aceita: {@code ProcessadorCda} fica em {@code carteira.cda}, mas é o adaptador entre a
 * coleta e a leitura (implementa {@code fundosnet.ProcessadorDocumento} e grava as posições por JDBC). Movê-lo
 * para a raiz mudaria o pacote de uma classe que outros branches tocam; a regra de leitura o exclui pelo nome
 * ({@code Processador*}), e a decisão está em {@code docs/decisoes.md}.
 */
@AnalyzeClasses(packages = "br.dev.deolho.fundo", importOptions = ImportOption.DoNotIncludeTests.class)
class ArquiteturaTest {
    private static final String RAIZ = "br.dev.deolho.fundo";
    private static final String COLETA = "br.dev.deolho.fundo.fundosnet..";
    private static final String CARTEIRA = "br.dev.deolho.fundo.carteira..";
    private static final String COMPANHIA = "br.dev.deolho.fundo.companhia..";
    private static final String ALERTA = "br.dev.deolho.fundo.alerta..";
    private static final String FATOR = "br.dev.deolho.fundo.fator..";
    private static final String DOSSIE = "br.dev.deolho.fundo.dossie..";
    private static final String HOLDING = "br.dev.deolho.fundo.holding..";
    private static final String[] LEITURA = {
        "br.dev.deolho.fundo.carteira.cda..", "br.dev.deolho.fundo.carteira.relatorio.."
    };

    private static final String[] SPRING = {"org.springframework.."};
    private static final String[] JDBC = {"java.sql..", "javax.sql..", "org.springframework.jdbc..", "org.postgresql.."
    };
    private static final String[] HTTP = {
        "java.net.http..", "org.springframework.web..", "org.springframework.http..", "jakarta.servlet.."
    };

    private static final DescribedPredicate<JavaClass> DOMINIO = resideInAPackage(CARTEIRA)
            .and(not(resideInAnyPackage(LEITURA)))
            .as("domínio (carteira, fora da leitura de CDA e relatório)");

    private static final DescribedPredicate<JavaClass> LEITURA_SEM_ADAPTADOR = resideInAnyPackage(LEITURA)
            .and(not(simpleNameStartingWith("Processador")))
            .as("leitura de CDA e relatório (fora os processadores, que fazem a ponte com a coleta)");

    /** Controller anotado, ou classe aninhada nele (os records de resposta). */
    private static final DescribedPredicate<JavaClass> API = DescribedPredicate.describe(
            "controllers da API",
            c -> ehController(c)
                    || c.getEnclosingClass().map(ArquiteturaTest::ehController).orElse(false));

    private static boolean ehController(JavaClass c) {
        return c.isAnnotatedWith(RestController.class) || c.isAnnotatedWith(Controller.class);
    }

    @ArchTest
    static final ArchRule dominioNaoDependeDeSpring = noClasses()
            .that(DOMINIO)
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(SPRING)
            .because("as regras rodam sem contexto Spring nos testes de propriedade e de mutação");

    @ArchTest
    static final ArchRule dominioNaoDependeDeBancoNemHttp = noClasses()
            .that(DOMINIO)
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(concat(JDBC, HTTP))
            .because("o domínio recebe documentos já lidos e devolve resultados; quem grava e quem serve fica fora");

    @ArchTest
    static final ArchRule dominioNaoDependeDaColetaNemDaRaiz = noClasses()
            .that(DOMINIO)
            .should()
            .dependOnClassesThat()
            .resideInAPackage(COLETA)
            .orShould()
            .dependOnClassesThat()
            .resideInAPackage(RAIZ)
            .because("o domínio não sabe de onde o documento veio nem quem o chama");

    @ArchTest
    static final ArchRule leituraNaoDependeDoDominio = noClasses()
            .that()
            .resideInAnyPackage(LEITURA)
            .should()
            .dependOnClassesThat(DOMINIO.and(not(resideInAPackage("br.dev.deolho.fundo.carteira"))))
            .because("ler um documento não depende de conciliá-lo; os tipos comuns de carteira são a exceção");

    @ArchTest
    static final ArchRule leituraNaoDependeDeBancoHttpNemColeta = noClasses()
            .that(LEITURA_SEM_ADAPTADOR)
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(concat(JDBC, HTTP, new String[] {COLETA}))
            .because("o leitor recebe bytes e devolve tipos; gravar e baixar são do adaptador e da coleta");

    @ArchTest
    static final ArchRule coletaNaoDependeDaCarteira = noClasses()
            .that()
            .resideInAPackage(COLETA)
            .should()
            .dependOnClassesThat()
            .resideInAPackage(CARTEIRA)
            .orShould()
            .dependOnClassesThat()
            .resideInAPackage(RAIZ)
            .because("a coleta guarda o arquivo cru e chama processadores pela interface ProcessadorDocumento");

    @ArchTest
    static final ArchRule nadaDependeDosControllers = noClasses()
            .that(not(API))
            .should()
            .dependOnClassesThat(API)
            .because("a API é a borda: nada de dentro chama um controller");

    @ArchTest
    static final ArchRule apiNaoChamaAColeta = noClasses()
            .that(API)
            .should()
            .dependOnClassesThat()
            .resideInAPackage(COLETA)
            .because("a API serve o que já foi coletado e importado; não dispara coleta no Fundos.NET");

    @ArchTest
    static final ArchRule companhiaSoJavaPuro = noClasses()
            .that()
            .resideInAPackage(COMPANHIA)
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(concat(SPRING, JDBC, HTTP, new String[] {COLETA, CARTEIRA}))
            .orShould()
            .dependOnClassesThat()
            .resideInAPackage(RAIZ)
            .because("as regras da camada larga rodam sem contexto nos testes de propriedade e de mutação; quem baixa,"
                    + " grava e serve fica na raiz");

    @ArchTest
    static final ArchRule fatorSoJavaPuro = noClasses()
            .that()
            .resideInAPackage(FATOR)
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(concat(SPRING, JDBC, HTTP, new String[] {COLETA, CARTEIRA, COMPANHIA, ALERTA}))
            .orShould()
            .dependOnClassesThat()
            .resideInAPackage(RAIZ)
            .because("a leitura dos fatores externos recebe bytes já baixados e devolve pontos; baixar, gravar e servir"
                    + " ficam na raiz, e os testes de mutação rodam sem contexto");

    @ArchTest
    static final ArchRule dossieSoJavaPuro = noClasses()
            .that()
            .resideInAPackage(DOSSIE)
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(concat(SPRING, JDBC, HTTP, new String[] {COLETA, CARTEIRA, COMPANHIA, ALERTA, FATOR}))
            .orShould()
            .dependOnClassesThat()
            .resideInAPackage(RAIZ)
            .because("as regras do dossiê (quem é exposto a quê, que trecho sustenta que evento) rodam sem contexto nos"
                    + " testes de mutação; gravar e servir ficam na raiz");

    @ArchTest
    static final ArchRule holdingSoJavaPuro = noClasses()
            .that()
            .resideInAPackage(HOLDING)
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(concat(SPRING, JDBC, HTTP, new String[] {COLETA, COMPANHIA, ALERTA, FATOR, DOSSIE}))
            .orShould()
            .dependOnClassesThat()
            .resideInAPackage(RAIZ)
            .because("as conciliações e a soma das partes rodam sem contexto nos testes de propriedade e de mutação;"
                    + " gravar e servir ficam na raiz");

    @ArchTest
    static final ArchRule alertaNaoDependeDaCarteiraNemDaRaiz = noClasses()
            .that()
            .resideInAPackage(ALERTA)
            .should()
            .dependOnClassesThat()
            .resideInAPackage(CARTEIRA)
            .orShould()
            .dependOnClassesThat()
            .resideInAPackage(RAIZ)
            .because("o alerta só registra que um documento cita um código; não lê carteira nem chama a API");

    @ArchTest
    static final ArchRule pacotesSemCiclos =
            slices().matching("br.dev.deolho.fundo.(**)").should().beFreeOfCycles();

    private static String[] concat(String[]... grupos) {
        return java.util.Arrays.stream(grupos).flatMap(java.util.Arrays::stream).toArray(String[]::new);
    }
}
