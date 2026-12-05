package br.dev.deolho.fundo;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
class InformesMensais {
    private static final String CNPJ = InformeCvm.CNPJ;
    private final JdbcTemplate banco;

    InformesMensais(JdbcTemplate banco) { this.banco = banco; }

    public record Observacao(String cnpjClasse, LocalDate competencia, int versao, LocalDate dataEntrega,
                             String isinInformado, BigDecimal patrimonioLiquido, BigDecimal valorPatrimonialCota,
                             int numeroCotistas, long cotasEmitidas, String fonteUrl, String arquivoSha256,
                             OffsetDateTime coletadoEm) {}

    @Transactional
    public int gravar(InformeCvm.Lote lote) {
        var ultima = lote.linhas().getLast();
        var url = lote.fonte().toString();
        banco.update("""
            insert into fundo(cnpj,nome,categoria,ticker,fonte_url,data_referencia)
            values (?,?,'FIAGRO','RURA11',?,?) on conflict (cnpj) do nothing
            """, CNPJ, ultima.nome(), url, ultima.competencia());
        // Serializa cargas deste piloto e evita que uma versão antiga vença uma gravação concorrente.
        banco.queryForObject("select cnpj from fundo where cnpj=? for update", String.class, CNPJ);
        int inseridas = 0;
        for (var r : lote.linhas()) {
            var atual = consultar(r.competencia(), r.versao()).stream().findFirst();
            if (atual.isPresent()) {
                var a = atual.get();
                if (!a.dataEntrega().equals(r.entrega()) || !java.util.Objects.equals(a.isinInformado(), r.isin())
                    || a.patrimonioLiquido().compareTo(r.pl()) != 0 || a.valorPatrimonialCota().compareTo(r.vpc()) != 0
                    || a.numeroCotistas() != r.cotistas() || a.cotasEmitidas() != r.cotas())
                    throw new IllegalStateException("Versão existente com valores diferentes: " + r.versao());
                continue;
            }
            inseridas += banco.update("""
                insert into informe_mensal_fiagro(cnpj_classe,competencia,versao,data_entrega,isin_informado,
                    patrimonio_liquido,valor_patrimonial_cota,numero_cotistas,cotas_emitidas,fonte_url,
                    arquivo_sha256,coletado_em)
                values (?,?,?,?,?,?,?,?,?,?,?,?)
                """, CNPJ, r.competencia(), r.versao(), r.entrega(), r.isin(), r.pl(), r.vpc(),
                r.cotistas(), r.cotas(), url, lote.sha256(), lote.coleta().atOffset(ZoneOffset.UTC));
        }
        if (inseridas > 0) {
            var vigente = consultar(ultima.competencia(), null).getFirst();
            banco.update("""
                insert into cota_mensal(fundo_cnpj,identificador_serie,data_referencia,valor_patrimonial_cota,
                    patrimonio_liquido,numero_cotistas,fonte_url)
                values (?,'CVM_FIAGRO_CLASSE',?,?,?,?,?)
                on conflict (fundo_cnpj,identificador_serie,data_referencia) do update set
                    valor_patrimonial_cota=excluded.valor_patrimonial_cota, patrimonio_liquido=excluded.patrimonio_liquido,
                    numero_cotistas=excluded.numero_cotistas, fonte_url=excluded.fonte_url
                """, CNPJ, vigente.competencia(), vigente.valorPatrimonialCota(), vigente.patrimonioLiquido(),
                    vigente.numeroCotistas(), vigente.fonteUrl());
            banco.update("""
                update fundo set nome=?, fonte_url=?, data_referencia=?
                where cnpj=? and data_referencia < ?
                """, ultima.nome(), url, ultima.competencia(), CNPJ, ultima.competencia());
        }
        return inseridas;
    }

    List<Observacao> vigentes() {
        return consultarSql("""
            select distinct on (competencia) * from informe_mensal_fiagro where cnpj_classe=?
            order by competencia desc, versao desc
            """, CNPJ);
    }

    List<Observacao> consultar(LocalDate competencia, Integer versao) {
        var base = "select * from informe_mensal_fiagro where cnpj_classe=? and competencia=?";
        return versao == null ? consultarSql(base + " order by versao desc", CNPJ, competencia)
                : consultarSql(base + " and versao=?", CNPJ, competencia, versao);
    }

    private List<Observacao> consultarSql(String sql, Object... args) {
        return banco.query(sql, (rs, i) -> new Observacao(rs.getString("cnpj_classe"),
                rs.getObject("competencia", LocalDate.class), rs.getInt("versao"),
                rs.getObject("data_entrega", LocalDate.class), rs.getString("isin_informado"),
                rs.getBigDecimal("patrimonio_liquido"), rs.getBigDecimal("valor_patrimonial_cota"),
                rs.getInt("numero_cotistas"), rs.getLong("cotas_emitidas"), rs.getString("fonte_url"),
                rs.getString("arquivo_sha256"), rs.getObject("coletado_em", OffsetDateTime.class)), args);
    }
}
