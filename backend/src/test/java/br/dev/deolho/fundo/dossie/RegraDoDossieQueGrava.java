package br.dev.deolho.fundo.dossie;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Exemplo para {@code ArquiteturaRegrasTest}: uma regra do dossiê que grava no banco, o que a regra {@code
 * dossieSoJavaPuro} proíbe. Fica nos testes, que a análise de {@code ArquiteturaTest} não importa.
 */
public class RegraDoDossieQueGrava {
    private final JdbcTemplate jdbc;

    public RegraDoDossieQueGrava(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Integer contar() {
        return jdbc.queryForObject("select 1", Integer.class);
    }
}
