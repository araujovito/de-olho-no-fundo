package br.dev.deolho.fundo.lookthrough;

import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import br.dev.deolho.fundo.fundosnet.Formato;
import br.dev.deolho.fundo.fundosnet.FormatoInesperado;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.*;

/** Um Fundos.NET em memória que conta cada listagem e cada download. */
final class FonteFalsa implements ArquivoLocalFundosNet.Fonte {
    final Map<String, List<DocumentoListado>> listagens = new HashMap<>();
    final Map<Long, byte[]> arquivos = new HashMap<>();
    final List<String> listados = new ArrayList<>();
    final List<Long> baixados = new ArrayList<>();
    final Map<Long, Long> idTrocado = new HashMap<>();
    private boolean shaReal;

    /** O SHA-256 de verdade do conteúdo, em vez de {@code sha-<id>}; para quem confere o manifesto contra o disco. */
    FonteFalsa shaReal() {
        shaReal = true;
        return this;
    }

    static DocumentoListado cda(long id, YearMonth competencia, int versao, String status, String entrega) {
        return new DocumentoListado(
                id,
                "Informes Periódicos",
                ArquivoLocalFundosNet.TIPO_CDA,
                String.format("%02d/%d", competencia.getMonthValue(), competencia.getYear()),
                competencia,
                OffsetDateTime.parse(entrega),
                versao,
                status,
                "FUNDO\tCOM TAB");
    }

    static DocumentoListado relatorio(long id, YearMonth competencia) {
        return new DocumentoListado(
                id,
                "Relatórios",
                "Relatório Gerencial",
                "30/09/2026",
                competencia,
                OffsetDateTime.parse("2026-10-14T19:14-03:00"),
                1,
                "AC",
                null);
    }

    FonteFalsa fundo(String cnpj, DocumentoListado... documentos) {
        listagens.put(cnpj, List.of(documentos));
        return this;
    }

    FonteFalsa arquivo(long id, String conteudo) {
        arquivos.put(id, conteudo.getBytes(StandardCharsets.UTF_8));
        return this;
    }

    @Override
    public List<DocumentoListado> listar(String cnpj) throws IOException {
        listados.add(cnpj);
        var documentos = listagens.get(cnpj);
        if (documentos == null) throw new IOException("sem listagem para " + cnpj);
        return documentos;
    }

    @Override
    public ArquivoBaixado baixar(long id) throws IOException {
        baixados.add(id);
        var conteudo = arquivos.get(id);
        if (conteudo == null) throw new IOException("HTTP 404 em " + id);
        return new ArquivoBaixado(
                idTrocado.getOrDefault(id, id),
                URI.create("http://falso/" + id),
                conteudo,
                formato(conteudo),
                shaReal ? LookThroughDoDisco.sha256(conteudo) : "sha-" + id,
                Instant.parse("2026-12-05T12:00:00Z"));
    }

    private static Formato formato(byte[] conteudo) throws FormatoInesperado {
        return Formato.detectar(conteudo);
    }
}
