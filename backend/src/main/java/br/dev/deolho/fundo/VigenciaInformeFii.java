package br.dev.deolho.fundo;

import java.time.LocalDate;
import org.springframework.jdbc.core.JdbcTemplate;

/** O rollback preserva a fonte antiga, mas não deve ocultar uma contradição já observada na coleta. */
final class VigenciaInformeFii {
    private VigenciaInformeFii() {}

    /** Consulta a mesma competência mensal; uma sucessora válida supera apenas versões inferiores. */
    static boolean evidenciaMensalDivergente(JdbcTemplate banco, String cnpj, LocalDate data) {
        var versao = banco.queryForObject(
                "select max(versao) from informe_mensal_fii where cnpj_classe=? and competencia=?",
                Integer.class,
                cnpj,
                data);
        return versao != null && evidenciaMensalDivergente(banco, cnpj, data, versao);
    }

    static boolean evidenciaMensalDivergente(JdbcTemplate banco, String cnpj, LocalDate data, int versao) {
        return Boolean.TRUE.equals(banco.queryForObject(
                """
                select exists (
                    select 1 from manifesto_coleta_fii m
                    where m.cnpj_classe=? and m.ano=?
                      and (exists (
                            select 1 from jsonb_array_elements(
                                coalesce(m.detalhe->'conflitosMensais', '[]'::jsonb)
                            ) c
                            where c->>'competencia'=? and (c->>'versao')::int>=?
                        ) or exists (
                            select 1 from jsonb_array_elements(
                                coalesce(nullif(m.detalhe #> '{coberturaMensal,informes}', 'null'::jsonb), '[]'::jsonb)
                            ) i
                            where i->>'competencia'=? and (i->>'versao')::int>?
                        ))
                )
                """,
                Boolean.class,
                cnpj,
                data.getYear(),
                data.toString(),
                versao,
                data.toString(),
                versao));
    }

    static boolean evidenciaDivergente(
            JdbcTemplate banco, String cnpj, LocalDate data, int versao, boolean considerarDataPosterior) {
        return Boolean.TRUE.equals(banco.queryForObject(
                """
                select exists (
                    select 1 from manifesto_coleta_fii m
                    where m.cnpj_classe=? and m.ano>=?
                      and (
                        (m.detalhe #>> '{conflitoTrimestral,dataReferencia}' = ?
                         and (m.detalhe #>> '{conflitoTrimestral,versao}')::int >= ?)
                        or exists (
                            select 1 from jsonb_array_elements(
                                coalesce(m.detalhe->'conflitosTrimestrais', '[]'::jsonb)
                            ) c
                            where c->>'dataReferencia'=? and (c->>'versao')::int>=?
                        )
                        or exists (
                            select 1 from jsonb_array_elements(
                                coalesce(m.detalhe #> '{coberturaTrimestral,informes}', '[]'::jsonb)
                            ) i
                            where (i->>'competencia' = ? and (i->>'versao')::int > ?)
                               or (? and i->>'competencia' > ?)
                        )
                      )
                )
                """,
                Boolean.class,
                cnpj,
                data.getYear(),
                data.toString(),
                versao,
                data.toString(),
                versao,
                data.toString(),
                versao,
                considerarDataPosterior,
                data.toString()));
    }
}
