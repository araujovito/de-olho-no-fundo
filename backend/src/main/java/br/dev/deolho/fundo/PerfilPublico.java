package br.dev.deolho.fundo;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Fronteira de privilégio do processo HTTP público. Só é ativada expressamente;
 * o processo administrativo continua separado, responsável por migrações e ingestão.
 */
@Configuration(proxyBeanMethods = false)
@Profile("publico")
class PerfilPublico {
    @Bean
    static BeanFactoryPostProcessor conferirConfiguracaoPublica(Environment ambiente) {
        return factory -> {
            if (ambiente.getProperty("spring.flyway.enabled", Boolean.class, true))
                throw new IllegalStateException("Perfil público exige migrações em processo separado");
            if (!ambiente.getProperty("spring.datasource.hikari.read-only", Boolean.class, false))
                throw new IllegalStateException("Perfil público exige pool de conexões em modo de leitura");
        };
    }

    @Bean
    InitializingBean conferirPerfilPublico(ListableBeanFactory beans, JdbcTemplate banco) {
        return () -> {
            // Verifica os beans realmente registrados, inclusive runners futuros, não uma lista de flags.
            // Executado antes do ApplicationRunner e antes de aceitar tráfego HTTP.
            if (beans.getBeanNamesForType(ApplicationRunner.class, false, false).length > 0
                    || beans.getBeanNamesForType(CommandLineRunner.class, false, false).length > 0)
                throw new IllegalStateException("Perfil público não permite runners administrativos");

            conferirPapel(banco);
        };
    }

    static void conferirPapel(JdbcTemplate banco) {
        // Exigimos login dedicado com grants diretos; mesmo associação a papel somente leitura
        // é recusada nesta primeira versão para não depender de INHERIT/SET ROLE.
        // O readOnly do JDBC sozinho NÃO é controle de autorização.
        Boolean seguro = banco.queryForObject(
                """
                with papel as (
                    select oid, rolsuper, rolcreatedb, rolcreaterole, rolreplication, rolbypassrls, rolcanlogin
                    from pg_roles where rolname = current_user
                ), esquemas as (
                    select oid, nspowner from pg_namespace
                    where left(nspname,3) <> 'pg_' and nspname <> 'information_schema'
                )
                select not (p.rolsuper or p.rolcreatedb or p.rolcreaterole
                            or p.rolreplication or p.rolbypassrls)
                       and p.rolcanlogin and current_user = session_user
                       and not exists (select 1 from pg_auth_members m where m.member = p.oid)
                       and not has_database_privilege(current_user, current_database(), 'CREATE')
                       and not exists (select 1 from pg_database d where d.datname=current_database()
                                       and d.datdba=p.oid)
                       and not exists (
                           select 1 from esquemas n where n.nspowner=p.oid
                               or has_schema_privilege(current_user,n.oid,'CREATE')
                       )
                       and not exists (
                           select 1 from pg_class c join esquemas n on c.relnamespace=n.oid
                           where c.relowner=p.oid or (c.relkind in ('r','p','v','m','f') and (
                               has_table_privilege(current_user,c.oid,'INSERT,UPDATE,DELETE,TRUNCATE,REFERENCES,TRIGGER')
                               or has_any_column_privilege(current_user,c.oid,'INSERT,UPDATE,REFERENCES')
                           )) or (c.relkind = 'S' and has_sequence_privilege(current_user,c.oid,'USAGE,UPDATE'))
                       )
                       and not exists (
                           select 1 from pg_proc f join esquemas n on f.pronamespace=n.oid
                           where f.proowner=p.oid or (f.prosecdef and has_function_privilege(current_user,f.oid,'EXECUTE'))
                       )
                from papel p
                """,
                Boolean.class);
        if (!Boolean.TRUE.equals(seguro))
            throw new IllegalStateException(
                    "Perfil público exige papel dedicado sem privilégios de escrita ou administração");
    }
}
