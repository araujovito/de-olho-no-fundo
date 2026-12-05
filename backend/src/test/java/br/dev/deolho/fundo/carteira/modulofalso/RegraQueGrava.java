package br.dev.deolho.fundo.carteira.modulofalso;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Exemplo para {@code ArquiteturaRegrasTest}: um pacote novo em {@code carteira} (como será o {@code lookthrough})
 * que grava no banco. Fica nos testes, que a análise de {@code ArquiteturaTest} não importa.
 */
public class RegraQueGrava {
    private final JdbcTemplate jdbc;

    public RegraQueGrava(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Integer contar() {
        return jdbc.queryForObject("select 1", Integer.class);
    }
}
