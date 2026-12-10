package br.dev.deolho.fundo;

import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.holding.Importacao;
import br.dev.deolho.fundo.holding.Insumo;
import br.dev.deolho.fundo.holding.Origem;
import br.dev.deolho.fundo.holding.SomaDasPartes;
import br.dev.deolho.fundo.holding.Valor;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava e lê o motor da holding (V23): insumos, verificações e o quadro de soma das partes. As conciliações não são
 * gravadas; quem as calcula é {@code holding.MotorHolding}, a partir dos insumos da importação mais recente.
 */
@Component
class HoldingsGravadas {
    private final JdbcTemplate banco;

    HoldingsGravadas(JdbcTemplate banco) {
        this.banco = banco;
    }

    record Gravada(
            long id,
            String cnpjHolding,
            LocalDate periodo,
            Instant importadoEm,
            List<Insumo> insumos,
            List<Verificacao> verificacoes) {}

    /** Grava o lote; devolve falso se a mesma importação (mesma impressão digital) já estava gravada. */
    @Transactional
    boolean gravar(Importacao.Lote lote, Instant agora) {
        var impressao = CsvCvm.sha256(impressao(lote).getBytes(StandardCharsets.UTF_8));
        var existe = banco.queryForObject(
                "SELECT count(*) FROM holding_importacao WHERE cnpj_holding = ? AND periodo = ? AND impressao = ?",
                Integer.class,
                lote.cnpjHolding(),
                Date.valueOf(lote.periodo()),
                impressao);
        if (existe != null && existe > 0) return false;
        var id = banco.queryForObject(
                "INSERT INTO holding_importacao (cnpj_holding, periodo, impressao, importado_em) VALUES (?, ?, ?, ?)"
                        + " RETURNING id",
                Long.class,
                lote.cnpjHolding(),
                Date.valueOf(lote.periodo()),
                impressao,
                Timestamp.from(agora));
        int ordem = 0;
        for (var v : lote.verificacoes())
            banco.update(
                    "INSERT INTO holding_verificacao (importacao_id, ordem, regra, gravidade, aprovada, detalhe)"
                            + " VALUES (?, ?, ?, ?, ?, ?)",
                    id,
                    ++ordem,
                    v.regra(),
                    v.gravidade().name().toLowerCase(),
                    v.aprovada(),
                    v.detalhe());
        ordem = 0;
        for (var i : lote.insumos()) {
            var o = i.valor().origem();
            banco.update(
                    "INSERT INTO holding_insumo (importacao_id, ordem, tipo, investida, data, valor, unidade, estado,"
                            + " motivo, texto, arquivo, linha, pagina, versao, documento, entregue_em, sha256, url,"
                            + " rotulo) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    id,
                    ++ordem,
                    i.tipo().codigo(),
                    i.investida(),
                    i.data() == null ? null : Date.valueOf(i.data()),
                    i.valor().valor(),
                    i.valor().unidade(),
                    i.valor().estado().codigo(),
                    i.valor().motivo(),
                    i.texto(),
                    o == null ? null : o.arquivo(),
                    o == null ? null : o.linha(),
                    o == null ? null : o.pagina(),
                    o == null ? null : o.versao(),
                    o == null ? null : o.documento(),
                    o == null || o.entregaEm() == null ? null : Date.valueOf(o.entregaEm()),
                    o == null ? null : o.sha256(),
                    o == null ? null : o.url(),
                    o == null ? null : o.rotulo());
        }
        for (var e : lote.somaDasPartes()) {
            var o = e.valor().origem();
            banco.update(
                    "INSERT INTO holding_soma_partes (importacao_id, data, ordem, tipo, investida, rotulo, metodo,"
                            + " data_base, participacao, valor, unidade, nota, arquivo, pagina, versao, documento,"
                            + " entregue_em, sha256, url, rotulo_fonte)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    id,
                    Date.valueOf(e.data()),
                    e.ordem(),
                    e.tipo().codigo(),
                    e.investida(),
                    e.rotulo(),
                    e.metodo(),
                    e.dataBase() == null ? null : Date.valueOf(e.dataBase()),
                    e.participacao().valor(),
                    e.valor().valor(),
                    e.valor().unidade(),
                    e.nota(),
                    o.arquivo(),
                    o.pagina(),
                    o.versao(),
                    o.documento(),
                    o.entregaEm() == null ? null : Date.valueOf(o.entregaEm()),
                    o.sha256(),
                    o.url(),
                    o.rotulo());
        }
        return true;
    }

    /** Texto estável com tudo o que a importação grava (fora a data), para a impressão digital. */
    static String impressao(Importacao.Lote lote) {
        var sb = new StringBuilder(lote.cnpjHolding())
                .append('|')
                .append(lote.periodo())
                .append('\n');
        lote.verificacoes().forEach(v -> sb.append(v).append('\n'));
        lote.insumos().forEach(i -> sb.append(i).append('\n'));
        lote.somaDasPartes().forEach(e -> sb.append(e).append('\n'));
        return sb.toString();
    }

    List<String> holdings() {
        return banco.queryForList("SELECT DISTINCT cnpj_holding FROM holding_importacao ORDER BY 1", String.class);
    }

    List<LocalDate> periodos(String cnpjHolding) {
        return banco
                .queryForList(
                        "SELECT DISTINCT periodo FROM holding_importacao WHERE cnpj_holding = ? ORDER BY 1",
                        Date.class,
                        cnpjHolding)
                .stream()
                .map(Date::toLocalDate)
                .toList();
    }

    Optional<Gravada> recente(String cnpjHolding, LocalDate periodo) {
        var ids = banco.queryForList(
                "SELECT id FROM holding_importacao WHERE cnpj_holding = ? AND periodo = ?"
                        + " ORDER BY importado_em DESC, id DESC LIMIT 1",
                Long.class,
                cnpjHolding,
                Date.valueOf(periodo));
        if (ids.isEmpty()) return Optional.empty();
        long id = ids.getFirst();
        var importadoEm =
                banco.queryForObject("SELECT importado_em FROM holding_importacao WHERE id = ?", Timestamp.class, id);
        var verificacoes = banco.query(
                "SELECT regra, gravidade, aprovada, detalhe FROM holding_verificacao WHERE importacao_id = ?"
                        + " ORDER BY ordem",
                (rs, n) -> new Verificacao(
                        rs.getString("regra"),
                        Verificacao.Gravidade.valueOf(rs.getString("gravidade").toUpperCase()),
                        rs.getBoolean("aprovada"),
                        rs.getString("detalhe")),
                id);
        var insumos = banco.query(
                "SELECT * FROM holding_insumo WHERE importacao_id = ? ORDER BY ordem",
                (rs, n) -> new Insumo(
                        Insumo.Tipo.deCodigo(rs.getString("tipo")),
                        rs.getString("investida"),
                        data(rs, "data"),
                        new Valor(
                                rs.getBigDecimal("valor"),
                                rs.getString("unidade"),
                                Valor.Estado.deCodigo(rs.getString("estado")),
                                rs.getString("motivo"),
                                origem(rs, "rotulo")),
                        rs.getString("texto")),
                id);
        return Optional.of(new Gravada(id, cnpjHolding, periodo, importadoEm.toInstant(), insumos, verificacoes));
    }

    /** Datas de quadro disponíveis para a holding, na importação mais recente de cada período. */
    List<LocalDate> datasDeQuadro(String cnpjHolding) {
        return banco
                .queryForList(
                        "SELECT DISTINCT s.data FROM holding_soma_partes s WHERE s.importacao_id IN (" + RECENTES
                                + ") ORDER BY 1",
                        Date.class,
                        cnpjHolding)
                .stream()
                .map(Date::toLocalDate)
                .toList();
    }

    /** As linhas do quadro de uma data, da importação mais recente que a traz. */
    List<SomaDasPartes.Entrada> quadro(String cnpjHolding, LocalDate data) {
        return banco.query(
                "SELECT * FROM holding_soma_partes WHERE data = ? AND importacao_id = (SELECT max(s.importacao_id)"
                        + " FROM holding_soma_partes s WHERE s.data = ? AND s.importacao_id IN (" + RECENTES
                        + ")) ORDER BY ordem",
                (rs, n) -> {
                    var tipo = SomaDasPartes.TipoEntrada.deCodigo(rs.getString("tipo"));
                    var o = origem(rs, "rotulo_fonte");
                    var participacao = rs.getBigDecimal("participacao");
                    return new SomaDasPartes.Entrada(
                            data(rs, "data"),
                            rs.getInt("ordem"),
                            tipo,
                            rs.getString("investida"),
                            rs.getString("rotulo"),
                            rs.getString("metodo"),
                            data(rs, "data_base"),
                            participacao != null
                                    ? Valor.informado(participacao, Valor.PERCENTUAL, o)
                                    : tipo == SomaDasPartes.TipoEntrada.INVESTIDA
                                            ? Valor.naoLocalizado(
                                                    Valor.PERCENTUAL, "o quadro não traz a participação nesta linha")
                                            : Valor.naoSeAplica(Valor.PERCENTUAL, "linha sem participação", null),
                            Valor.informado(rs.getBigDecimal("valor"), rs.getString("unidade"), o),
                            rs.getString("nota"));
                },
                Date.valueOf(data),
                Date.valueOf(data),
                cnpjHolding);
    }

    /** A importação mais recente de cada período da holding (parâmetro: CNPJ). */
    private static final String RECENTES = "SELECT DISTINCT ON (periodo) id FROM holding_importacao"
            + " WHERE cnpj_holding = ? ORDER BY periodo, importado_em DESC, id DESC";

    private static LocalDate data(ResultSet rs, String coluna) throws SQLException {
        var d = rs.getDate(coluna);
        return d == null ? null : d.toLocalDate();
    }

    private static Origem origem(ResultSet rs, String colunaRotulo) throws SQLException {
        var rotulo = rs.getString(colunaRotulo);
        if (rotulo == null) return null;
        int linha = 0;
        boolean temLinha = false;
        try {
            linha = rs.getInt("linha");
            temLinha = !rs.wasNull();
        } catch (SQLException semColuna) {
            // holding_soma_partes não tem linha
        }
        int pagina = rs.getInt("pagina");
        boolean temPagina = !rs.wasNull();
        int versao = rs.getInt("versao");
        boolean temVersao = !rs.wasNull();
        var sha = rs.getString("sha256");
        return new Origem(
                rs.getString("arquivo"),
                temLinha ? linha : null,
                temPagina ? pagina : null,
                temVersao ? versao : null,
                rs.getString("documento"),
                data(rs, "entregue_em"),
                sha == null ? null : sha.strip(),
                rs.getString("url"),
                rotulo);
    }
}
