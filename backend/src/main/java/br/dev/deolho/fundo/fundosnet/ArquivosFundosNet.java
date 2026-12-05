package br.dev.deolho.fundo.fundosnet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Guarda e recupera o arquivo original de cada documento baixado do Fundos.NET. */
@Repository
public class ArquivosFundosNet {
    private static final Logger log = LoggerFactory.getLogger(ArquivosFundosNet.class);
    private final JdbcTemplate banco;

    public enum Guarda {
        /** Primeira vez que o id é guardado. */
        NOVO,
        /** O id já estava guardado com o mesmo SHA-256: nada muda. */
        IDENTICO,
        /** O id já estava guardado com outro conteúdo: o original fica, o novo vai para a tabela de divergências. */
        DIVERGENTE
    }

    public ArquivosFundosNet(JdbcTemplate banco) {
        this.banco = banco;
    }

    /**
     * Guarda o arquivo de um documento. O original nunca é sobrescrito: o Fundos.NET dá id novo a cada versão,
     * então um conteúdo diferente para o mesmo id é uma anomalia a investigar, e fica registrada.
     */
    @Transactional
    public Guarda guardar(String cnpjFundo, DocumentoListado documento, ArquivoBaixado arquivo) {
        if (documento.id() != arquivo.id())
            throw new IllegalArgumentException("arquivo " + arquivo.id() + " não é do documento " + documento.id());
        var coleta = arquivo.coletadoEm().atOffset(ZoneOffset.UTC);
        int inseridas = banco.update("""
                insert into documento_fundosnet(id,cnpj_fundo,categoria,tipo,data_referencia_texto,competencia,
                    data_entrega,versao,status,fonte_url,arquivo_sha256,tamanho_bytes,formato,coletado_em,arquivo)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) on conflict (id) do nothing
                """, documento.id(), cnpjFundo, documento.categoria(), documento.tipo(),
                documento.dataReferenciaTexto(), primeiroDia(documento.competencia()), documento.dataEntrega(),
                documento.versao(), documento.status(), arquivo.fonte().toString(), arquivo.sha256(),
                arquivo.conteudo().length, arquivo.formato().name(), coleta, arquivo.conteudo());
        if (inseridas == 1) return Guarda.NOVO;
        var guardado = banco.queryForObject("select arquivo_sha256 from documento_fundosnet where id=?",
                String.class, documento.id());
        if (arquivo.sha256().equals(guardado)) return Guarda.IDENTICO;
        banco.update("""
                insert into documento_fundosnet_divergente(documento_id,arquivo_sha256,tamanho_bytes,formato,
                    coletado_em,arquivo)
                values (?,?,?,?,?,?) on conflict (documento_id, arquivo_sha256) do nothing
                """, documento.id(), arquivo.sha256(), arquivo.conteudo().length, arquivo.formato().name(), coleta,
                arquivo.conteudo());
        log.warn("Fundos.NET: documento {} já guardado com SHA-256 {}; novo conteúdo {} registrado como divergente",
                documento.id(), guardado, arquivo.sha256());
        return Guarda.DIVERGENTE;
    }

    public Set<Long> idsGuardados(String cnpjFundo) {
        return new HashSet<>(banco.queryForList("select id from documento_fundosnet where cnpj_fundo=?", Long.class,
                cnpjFundo));
    }

    /** Ids guardados de um tipo, do mais antigo ao mais novo. */
    public List<Long> ids(String cnpjFundo, TipoColetado tipo) {
        return banco.queryForList("select id from documento_fundosnet where cnpj_fundo=? and tipo=? order by id",
                Long.class, cnpjFundo, tipo.rotulo());
    }

    public DocumentoGuardado carregar(long id) {
        return banco.queryForObject("""
                select id,cnpj_fundo,tipo,competencia,formato,arquivo,arquivo_sha256
                from documento_fundosnet where id=?
                """, (rs, i) -> {
            var competencia = rs.getObject("competencia", LocalDate.class);
            return new DocumentoGuardado(rs.getLong("id"), rs.getString("cnpj_fundo"), rs.getString("tipo"),
                    competencia == null ? null : YearMonth.from(competencia), Formato.valueOf(rs.getString("formato")),
                    rs.getBytes("arquivo"), rs.getString("arquivo_sha256"));
        }, id);
    }

    private static LocalDate primeiroDia(YearMonth competencia) {
        return competencia == null ? null : competencia.atDay(1);
    }
}
