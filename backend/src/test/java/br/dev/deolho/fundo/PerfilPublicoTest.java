package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;

class PerfilPublicoTest {
    @Test
    void bloqueiaConfiguracaoQueReativaFlywayOuPoolDeEscrita() {
        var factory = new DefaultListableBeanFactory();
        var ambiente = new MockEnvironment().withProperty("spring.datasource.hikari.read-only", "true");
        assertThatThrownBy(() ->
                        PerfilPublico.conferirConfiguracaoPublica(ambiente).postProcessBeanFactory(factory))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("migrações");
        ambiente.setProperty("spring.flyway.enabled", "false");
        PerfilPublico.conferirConfiguracaoPublica(ambiente).postProcessBeanFactory(factory);
        ambiente.setProperty("spring.datasource.hikari.read-only", "false");
        assertThatThrownBy(() ->
                        PerfilPublico.conferirConfiguracaoPublica(ambiente).postProcessBeanFactory(factory))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("modo de leitura");
    }

    @Test
    void recusaQualquerRunnerSemChamarBancoOuExecutarRunner() {
        var banco = mock(JdbcTemplate.class);
        var factory = new DefaultListableBeanFactory();
        factory.registerSingleton("operacaoFutura", (ApplicationRunner) args -> {
            throw new AssertionError("runner não pode ser chamado");
        });
        assertThatThrownBy(() -> new PerfilPublico()
                        .conferirPerfilPublico(factory, banco)
                        .afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("runners administrativos");
        factory.destroySingleton("operacaoFutura");
        factory.registerSingleton("comandoFuturo", (CommandLineRunner) args -> {
            throw new AssertionError("runner não pode ser chamado");
        });
        assertThatThrownBy(() -> new PerfilPublico()
                        .conferirPerfilPublico(factory, banco)
                        .afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("runners administrativos");
        verifyNoInteractions(banco);
    }
}
