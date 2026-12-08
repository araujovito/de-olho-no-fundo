package br.dev.deolho.fundo.alerta;

import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Grava e lê os documentos verificados e os pares (documento, código) da V16 (e a falha de leitura, da V18). */
@Repository
public class AlertasGravados {
    private final JdbcTemplate banco;

    public AlertasGravados(JdbcTemplate banco) {
        this.banco = banco;
    }

    /** Um documento novo que cita um código vigiado, como a API o serve: metadados, trecho e link, sem o arquivo. */
    public record Alerta(
            long documentoId,
            String codigo,
            String categoria,
            String tipo,
            String dataReferencia,
            OffsetDateTime dataEntrega,
            int versao,
            String status,
            String cnpj,
            String origem,
            String descricaoOrigem,
            int ocorrencias,
            String trecho,
            OffsetDateTime vistoEm,
            String fonte) {}

    /** O que já foi verificado para um código: permite distinguir "nenhum alerta" de "nada verificado ainda". */
    public record Cobertura(String codigo, int documentosVerificados, OffsetDateTime ultimaVerificacao) {}

    /** Por id de documento, os códigos já verificados nele. */
    public Map<Long, Set<String>> verificados(Collection<Long> ids) {
        var mapa = new HashMap<Long, Set<String>>();
        if (ids.isEmpty()) return mapa;
        banco.query(
                "select documento_id, codigo from alerta_verificacao where documento_id = any(?)",
                rs -> {
                    mapa.computeIfAbsent(rs.getLong(1), k -> new HashSet<>()).add(rs.getString(2));
                },
                (Object) ids.toArray(Long[]::new));
        return mapa;
    }

    /** O texto guardado do documento, se ele já foi baixado: é o cache que evita um segundo download. */
    public Optional<String> texto(long documentoId) {
        return banco
                .queryForList(
                        "select texto from alerta_documento where documento_id=? and texto is not null",
                        String.class,
                        documentoId)
                .stream()
                .findFirst();
    }

    /** O documento foi baixado numa execução anterior e o texto não pôde ser extraído: não é baixado de novo. */
    public boolean ilegivel(long documentoId) {
        return !banco.queryForList(
                        "select 1 from alerta_documento where documento_id=? and falha_na_leitura is not null",
                        Integer.class,
                        documentoId)
                .isEmpty();
    }

    /**
     * Atualiza versão e status dos documentos já guardados que voltaram na listagem (uma versão ativa que virou
     * inativa, por exemplo). Só metadados: nada é baixado.
     *
     * @return quantos mudaram
     */
    public int atualizarStatus(List<DocumentoListado> listados, Instant agora) {
        var conferido = agora.atOffset(ZoneOffset.UTC);
        int mudaram = 0;
        for (var d : listados)
            mudaram += banco.update(
                    "update alerta_documento set status=?, versao=?, status_conferido_em=? "
                            + "where documento_id=? and (status<>? or versao<>?)",
                    d.status(),
                    d.versao(),
                    conferido,
                    d.id(),
                    d.status(),
                    d.versao());
        return mudaram;
    }

    /** Guarda metadados e texto do documento baixado. Um id já guardado não é sobrescrito. */
    public void gravarDocumento(
            ListaDeAcompanhamento.Origem origem, DocumentoListado documento, ArquivoBaixado arquivo, String texto) {
        inserir(origem, documento, arquivo, texto, null);
    }

    /**
     * Guarda metadados do documento baixado cujo texto não pôde ser extraído, com o motivo (cortado em 500
     * caracteres), sem texto. Nenhuma verificação é gravada para ele.
     */
    public void gravarIlegivel(
            ListaDeAcompanhamento.Origem origem, DocumentoListado documento, ArquivoBaixado arquivo, String motivo) {
        var curto = motivo == null || motivo.isBlank() ? "motivo não informado" : motivo.strip();
        inserir(origem, documento, arquivo, null, curto.length() > 500 ? curto.substring(0, 500) : curto);
    }

    private void inserir(
            ListaDeAcompanhamento.Origem origem,
            DocumentoListado documento,
            ArquivoBaixado arquivo,
            String texto,
            String falha) {
        if (documento.id() != arquivo.id())
            throw new IllegalArgumentException("arquivo " + arquivo.id() + " não é do documento " + documento.id());
        var baixado = arquivo.coletadoEm().atOffset(ZoneOffset.UTC);
        banco.update(
                """
                insert into alerta_documento(documento_id, origem, cnpj, descricao_origem, categoria, tipo,
                    data_referencia_texto, data_entrega, versao, status, status_conferido_em, fonte_url, formato,
                    arquivo_sha256, tamanho_bytes, texto, falha_na_leitura, baixado_em)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) on conflict (documento_id) do nothing
                """,
                documento.id(),
                origem.fundosNet().chave(),
                origem.cnpj(),
                documento.descricaoFundo() == null ? origem.nome() : documento.descricaoFundo(),
                documento.categoria(),
                documento.tipo(),
                documento.dataReferenciaTexto(),
                documento.dataEntrega(),
                documento.versao(),
                documento.status(),
                baixado,
                arquivo.fonte().toString(),
                arquivo.formato().name(),
                arquivo.sha256(),
                arquivo.conteudo().length,
                texto,
                falha,
                baixado);
    }

    /**
     * Registra a verificação de um código num documento.
     *
     * @return {@code true} se o par era novo; {@code false} se já estava gravado (reexecução)
     */
    public boolean gravarVerificacao(
            long documentoId, String codigo, Optional<BuscaDeCodigo.Ocorrencia> ocorrencia, Instant agora) {
        return banco.update(
                        """
                        insert into alerta_verificacao(documento_id, codigo, ocorrencias, trecho, verificado_em)
                        values (?,?,?,?,?) on conflict (documento_id, codigo) do nothing
                        """,
                        documentoId,
                        codigo,
                        ocorrencia.map(BuscaDeCodigo.Ocorrencia::ocorrencias).orElse(0),
                        ocorrencia.map(BuscaDeCodigo.Ocorrencia::trecho).orElse(null),
                        agora.atOffset(ZoneOffset.UTC))
                == 1;
    }

    /** Alertas do documento entregue mais recentemente para o mais antigo; {@code codigo} nulo traz todos. */
    public List<Alerta> alertas(String codigo, int limite) {
        return banco.query(
                """
                select d.documento_id, v.codigo, d.categoria, d.tipo, d.data_referencia_texto, d.data_entrega,
                       d.versao, d.status, d.cnpj, d.origem, d.descricao_origem, v.ocorrencias, v.trecho,
                       v.verificado_em, d.fonte_url
                from alerta_verificacao v join alerta_documento d using (documento_id)
                where v.ocorrencias > 0 and (cast(? as text) is null or v.codigo = ?)
                order by d.data_entrega desc, d.documento_id desc, v.codigo
                limit ?
                """,
                AlertasGravados::alerta,
                codigo,
                codigo,
                limite);
    }

    public Optional<Cobertura> cobertura(String codigo) {
        return banco
                .query(
                        """
                        select count(*), max(verificado_em) from alerta_verificacao where codigo=?
                        """,
                        (rs, i) -> rs.getInt(1) == 0
                                ? null
                                : new Cobertura(codigo, rs.getInt(1), rs.getObject(2, OffsetDateTime.class)),
                        codigo)
                .stream()
                .filter(java.util.Objects::nonNull)
                .findFirst();
    }

    private static Alerta alerta(ResultSet rs, int i) throws SQLException {
        return new Alerta(
                rs.getLong("documento_id"),
                rs.getString("codigo"),
                rs.getString("categoria"),
                rs.getString("tipo"),
                rs.getString("data_referencia_texto"),
                rs.getObject("data_entrega", OffsetDateTime.class),
                rs.getInt("versao"),
                rs.getString("status"),
                rs.getString("cnpj"),
                rs.getString("origem"),
                rs.getString("descricao_origem"),
                rs.getInt("ocorrencias"),
                rs.getString("trecho"),
                rs.getObject("verificado_em", OffsetDateTime.class),
                rs.getString("fonte_url"));
    }
}
