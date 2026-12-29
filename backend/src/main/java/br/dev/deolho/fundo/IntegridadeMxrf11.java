package br.dev.deolho.fundo;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;

/** Revalida as posições e as provas do JSON auditado antes de liberar a leitura ou a derivação para o radar. */
final class IntegridadeMxrf11 {
    private IntegridadeMxrf11() {}

    private record Chave(String cnpj, String emissao, String serie) {}

    private record Prova(int geral, int classe, int versao, String certificado) {}

    private record Registro(Chave chave, String codigo, Prova prova) {}

    static boolean conferir(JdbcTemplate banco, LocalDate data, int versao, String hashConteudo, JsonNode auditado) {
        try {
            var cnpj = ConciliacaoMxrfAmostra.CNPJ;
            var ativos = banco.query(
                    """
                    select ordem,tipo,emissor,cnpj_emissor_informado,cnpj_emissor,emissao,serie,codigo_acao,nome_ativo,
                        data_vencimento,quantidade,valor,codigo_titulo,registro_csv
                    from ativo_trimestral_fii where cnpj_classe=? and data_referencia=? and versao=? order by ordem
                    """,
                    (rs, i) -> {
                        var registro = rs.getObject("registro_csv", Integer.class);
                        if (registro == null || registro < 2) throw new IllegalStateException("Proveniência ausente");
                        var a = new InformeFiiCvm.AtivoFii(
                                rs.getInt("ordem"),
                                rs.getString("tipo"),
                                rs.getString("emissor"),
                                rs.getString("cnpj_emissor_informado"),
                                rs.getString("cnpj_emissor"),
                                rs.getString("emissao"),
                                rs.getString("serie"),
                                rs.getString("codigo_acao"),
                                rs.getString("nome_ativo"),
                                rs.getObject("data_vencimento", LocalDate.class),
                                rs.getBigDecimal("quantidade"),
                                rs.getBigDecimal("valor"),
                                registro);
                        if (a.ordem() != i + 1
                                || !Objects.equals(
                                        a.cnpjEmissor(), InformeFiiCvm.cnpjCompleto(a.cnpjEmissorInformado()))
                                || !Objects.equals(
                                        rs.getString("codigo_titulo"),
                                        a.codigoTitulo().orElse(null)))
                            throw new IllegalStateException("Posição trimestral divergente");
                        return a;
                    },
                    cnpj,
                    data,
                    versao);
            if (ativos.isEmpty()
                    || !hashConteudo.equals(GravadorInformeFii.conteudo(ativos))
                    || ativos.stream()
                                    .map(InformeFiiCvm.AtivoFii::registroCsv)
                                    .distinct()
                                    .count()
                            != ativos.size()) return false;
            var meta = banco.queryForMap(
                    """
                    select posicoes,valor_total,fonte_url,arquivos_csv from informe_trimestral_fii
                    where cnpj_classe=? and data_referencia=? and versao=?
                    """,
                    cnpj,
                    data,
                    versao);
            var total = ativos.stream().map(InformeFiiCvm.AtivoFii::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
            int ano = data.getYear();
            if (((Number) meta.get("posicoes")).intValue() != ativos.size()
                    || total.compareTo((BigDecimal) meta.get("valor_total")) != 0
                    || !InformeFiiCvm.fonteTrimestral(ano).toString().equals(meta.get("fonte_url"))
                    || !Set.of("inf_trimestral_fii_geral_" + ano + ".csv", "inf_trimestral_fii_ativo_" + ano + ".csv")
                            .equals(Set.of(((String) meta.get("arquivos_csv")).split(" \\+ ")))) return false;
            var porRegistro = ativos.stream()
                    .filter(a -> "CRI/CRA".equals(a.tipo()))
                    .collect(Collectors.toMap(InformeFiiCvm.AtivoFii::registroCsv, a -> a));
            var registros = banco.query(
                    """
                    select c.cnpj_emissora,e.emissao,c.serie,c.codigo_cetip,e.registro_geral,c.registro_classe,
                           e.versao,c.certificado
                    from radar_cri_classe c join radar_cri_emissao e using (competencia,cnpj_emissora,certificado)
                    where c.competencia=?
                    """,
                    (rs, i) -> new Registro(
                            new Chave(
                                    rs.getString("cnpj_emissora"),
                                    numero(rs.getString("emissao")),
                                    numero(rs.getString("serie"))),
                            Objects.toString(rs.getString("codigo_cetip"), ""),
                            new Prova(
                                    rs.getInt("registro_geral"),
                                    rs.getInt("registro_classe"),
                                    rs.getInt("versao"),
                                    rs.getString("certificado"))),
                    data.withDayOfMonth(1));
            var metaCri = banco.queryForMap(
                    """
                    select fonte_url,emissoes,classes,
                        (select count(*) from radar_cri_emissao e where e.competencia=l.competencia) as emissoes_lidas
                    from radar_cri_lote l where competencia=?
                    """,
                    data.withDayOfMonth(1));
            if (!InformeCriCvm.fonte(ano).toString().equals(metaCri.get("fonte_url"))
                    || ((Number) metaCri.get("classes")).intValue() != registros.size()
                    || ((Number) metaCri.get("emissoes")).longValue()
                            != ((Number) metaCri.get("emissoes_lidas")).longValue()) return false;
            var porCodigo = registros.stream().collect(Collectors.groupingBy(Registro::codigo));
            var porChave = registros.stream().collect(Collectors.groupingBy(Registro::chave));
            for (var p : auditado.required("posicoes")) {
                int registro = p.required("registro_fii").intValue();
                var a = porRegistro.remove(registro);
                var k = p.required("chave");
                var chave = new Chave(
                        k.required(0).asText(),
                        k.required(1).asText(),
                        k.required(2).asText());
                if (a == null
                        || !Objects.equals(chave, new Chave(a.cnpjEmissor(), numero(a.emissao()), numero(a.serie())))
                        || a.valor()
                                        .compareTo(new BigDecimal(
                                                p.required("valor_fii_reais").asText()))
                                != 0) return false;
                if (!"associacao_inequivoca".equals(p.required("estado").asText())) continue;
                var codigo = p.required("codigo_associado").asText();
                var linhas = porCodigo.getOrDefault(codigo, List.of());
                if (linhas.isEmpty()
                        || !linhas.stream()
                                .map(Registro::chave)
                                .collect(Collectors.toSet())
                                .equals(Set.of(chave))
                        || !porChave.getOrDefault(chave, List.of()).stream()
                                .map(Registro::codigo)
                                .collect(Collectors.toSet())
                                .equals(Set.of(codigo))) return false;
                var esperadas = new HashSet<Prova>();
                for (var prova : p.required("provas_registro"))
                    esperadas.add(new Prova(
                            prova.required("registro_geral").intValue(),
                            prova.required("registro_classe").intValue(),
                            prova.required("versao").intValue(),
                            prova.required("certificado").asText()));
                if (esperadas.isEmpty()
                        || !esperadas.equals(
                                linhas.stream().map(Registro::prova).collect(Collectors.toSet()))) return false;
            }
            return porRegistro.isEmpty();
        } catch (IllegalArgumentException | IllegalStateException e) {
            return false;
        }
    }

    private static String numero(String s) {
        return s != null && s.matches("[0-9]+") ? new BigInteger(s).toString() : "0";
    }
}
