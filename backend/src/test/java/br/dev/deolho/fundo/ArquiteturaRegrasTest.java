package br.dev.deolho.fundo;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import br.dev.deolho.fundo.carteira.conciliacao.MotorConciliacao;
import br.dev.deolho.fundo.carteira.modulofalso.RegraQueGrava;
import br.dev.deolho.fundo.dossie.Matriz;
import br.dev.deolho.fundo.dossie.RegraDoDossieQueGrava;
import br.dev.deolho.fundo.fundosnet.ColetorFundosNet;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RestController;

/** As regras de {@link ArquiteturaTest} pegam o que deveriam: diante de um exemplo que a viola, cada uma falha. */
class ArquiteturaRegrasTest {

    @RestController
    static class ControllerQueColeta {
        private final ColetorFundosNet coletor;

        ControllerQueColeta(ColetorFundosNet coletor) {
            this.coletor = coletor;
        }

        ColetorFundosNet coletor() {
            return coletor;
        }
    }

    static class ServicoQueChamaOController {
        ControllerQueColeta controller;
    }

    @Test
    void controllerQueImportaAColetaViolaARegraDaApi() {
        var classes = new ClassFileImporter().importClasses(ControllerQueColeta.class, ColetorFundosNet.class);
        assertThat(ArquiteturaTest.apiNaoChamaAColeta.evaluate(classes).hasViolation())
                .isTrue();
    }

    @Test
    void classeQueDependeDeUmControllerViolaARegra() {
        var classes =
                new ClassFileImporter().importClasses(ServicoQueChamaOController.class, ControllerQueColeta.class);
        assertThat(ArquiteturaTest.nadaDependeDosControllers.evaluate(classes).hasViolation())
                .isTrue();
    }

    @Test
    void pacoteNovoEmCarteiraEhDominioSemAjuste() {
        var classes = new ClassFileImporter().importClasses(RegraQueGrava.class);
        var resultado = ArquiteturaTest.dominioNaoDependeDeBancoNemHttp.evaluate(classes);
        assertThat(resultado.hasViolation()).isTrue();
        assertThat(resultado.getFailureReport().getDetails()).anyMatch(d -> d.contains("JdbcTemplate"));
    }

    @Test
    void oMotorDeConciliacaoPassaNasRegrasDoDominio() {
        var classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackagesOf(MotorConciliacao.class);
        assertThat(ArquiteturaTest.dominioNaoDependeDeSpring.evaluate(classes).hasViolation())
                .isFalse();
    }

    @Test
    void regraDoDossieQueGravaViolaARegraEOPacoteRealPassa() {
        var falsa = new ClassFileImporter().importClasses(RegraDoDossieQueGrava.class);
        var resultado = ArquiteturaTest.dossieSoJavaPuro.evaluate(falsa);
        assertThat(resultado.hasViolation()).isTrue();
        assertThat(resultado.getFailureReport().getDetails()).anyMatch(d -> d.contains("JdbcTemplate"));
        var reais = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackagesOf(Matriz.class);
        assertThat(ArquiteturaTest.dossieSoJavaPuro.evaluate(reais).hasViolation())
                .isFalse();
    }

    /**
     * A exceção da regra de leitura ({@code Processador*}) existe por causa de uma violação real. Se o
     * {@code ProcessadorCda} sair de {@code carteira.cda}, este teste falha e a exceção pode sair da regra.
     */
    @Test
    void aExcecaoDoProcessadorCdaContinuaNecessaria() {
        var classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("br.dev.deolho.fundo.carteira.cda");
        var semExcecao = noClasses()
                .that()
                .resideInAPackage("br.dev.deolho.fundo.carteira.cda..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage("org.springframework.jdbc..", "br.dev.deolho.fundo.fundosnet..");
        var resultado = semExcecao.evaluate(classes);
        assertThat(resultado.hasViolation()).isTrue();
        assertThat(resultado.getFailureReport().getDetails()).allMatch(d -> d.contains("ProcessadorCda"));
    }
}
