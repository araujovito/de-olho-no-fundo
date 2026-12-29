package br.dev.deolho.fundo;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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
        return evidenciaMensalDivergente(banco, cnpj, data, versao, false);
    }

    /** Catálogo recente também considera competência posterior observada e ainda não importada. */
    static boolean evidenciaMensalDivergente(
            JdbcTemplate banco, String cnpj, LocalDate data, int versao, boolean considerarDataPosterior) {
        return Boolean.TRUE.equals(banco.queryForObject(
                """
                select exists (
                    select 1 from manifesto_coleta_fii m
                    where m.cnpj_classe=? and m.ano>=?
                      and (exists (
                            select 1 from jsonb_array_elements(
                                coalesce(m.detalhe->'conflitosMensais', '[]'::jsonb)
                            ) c
                            where c->>'competencia'=? and (c->>'versao')::int>=?
                        ) or exists (
                            select 1 from jsonb_array_elements(
                                coalesce(nullif(m.detalhe #> '{coberturaMensal,informes}', 'null'::jsonb), '[]'::jsonb)
                            ) i
                            where (i->>'competencia'=? and (i->>'versao')::int>?)
                               or (? and i->>'competencia' > ?)
                        ))
                )
                """,
                Boolean.class,
                cnpj,
                data.getYear(),
                data.toString(),
                versao,
                data.toString(),
                versao,
                considerarDataPosterior,
                data.toString()));
    }

    /** Conflito só nas rubricas de resultado; não contamina automaticamente posições de carteira. */
    static boolean evidenciaResultadoDivergente(JdbcTemplate banco, String cnpj, LocalDate data, int versao) {
        return Boolean.TRUE.equals(banco.queryForObject(
                """
                select exists (
                    select 1 from manifesto_coleta_fii m
                    where m.cnpj_classe=? and m.ano=?
                      and exists (
                          select 1 from jsonb_array_elements(
                              coalesce(nullif(m.detalhe->'conflitosResultados', 'null'::jsonb), '[]'::jsonb)
                          ) c
                          where c->>'dataReferencia'=? and (c->>'versao')::int>=?
                      )
                )
                """,
                Boolean.class,
                cnpj,
                data.getYear(),
                data.toString(),
                versao));
    }

    record RecorteTrimestral(LocalDate data, int versao) {}

    static boolean evidenciaDivergente(
            JdbcTemplate banco, String cnpj, LocalDate data, int versao, boolean considerarDataPosterior) {
        return evidenciasDivergentes(banco, cnpj, List.of(new RecorteTrimestral(data, versao)), considerarDataPosterior)
                .getFirst();
    }

    /** Uma ida ao banco por página, em vez de uma chamada por versão histórica. */
    static List<Boolean> evidenciasDivergentes(
            JdbcTemplate banco, String cnpj, List<RecorteTrimestral> recortes, boolean considerarDataPosterior) {
        if (recortes.isEmpty()) return List.of();
        var parametros = new ArrayList<Object>();
        for (int i = 0; i < recortes.size(); i++) {
            var r = recortes.get(i);
            parametros.add(r.data());
            parametros.add(r.versao());
            parametros.add(i);
        }
        parametros.add(cnpj);
        parametros.add(considerarDataPosterior);
        String valores = String.join(",", Collections.nCopies(recortes.size(), "(?::date,?::int,?::int)"));
        return banco.queryForList(
                "with recortes(data,versao,ordem) as (values " + valores + ") "
                        + """
                select exists (
                    select 1 from manifesto_coleta_fii m
                    where m.cnpj_classe=? and m.ano>=extract(year from r.data)::int
                      and (
                        (m.detalhe #>> '{conflitoTrimestral,dataReferencia}' = r.data::text
                         and (m.detalhe #>> '{conflitoTrimestral,versao}')::int >= r.versao)
                        or exists (
                            select 1 from jsonb_array_elements(
                                coalesce(nullif(m.detalhe->'conflitosTrimestrais', 'null'::jsonb), '[]'::jsonb)
                            ) c
                            where c->>'dataReferencia'=r.data::text and (c->>'versao')::int>=r.versao
                        )
                        or exists (
                            select 1 from jsonb_array_elements(
                                coalesce(nullif(m.detalhe #> '{coberturaTrimestral,informes}', 'null'::jsonb), '[]'::jsonb)
                            ) i
                            where (i->>'competencia' = r.data::text and (i->>'versao')::int > r.versao)
                               or (? and i->>'competencia' > r.data::text)
                        )
                      )
                ) from recortes r order by r.ordem
                """,
                Boolean.class,
                parametros.toArray());
    }
}
