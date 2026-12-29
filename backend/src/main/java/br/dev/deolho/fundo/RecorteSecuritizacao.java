package br.dev.deolho.fundo;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** Projeção semântica do leitor radar; sem ordinal de arquivo, com multiplicidade e presença das abas. */
final class RecorteSecuritizacao {
    private static final ObjectMapper JSON = new ObjectMapper();

    private RecorteSecuritizacao() {}

    static String hash(InformeCriCvm.Lote lote) {
        var emissoes = lote.emissoes().stream()
                .map(e -> {
                    var g = e.geral();
                    var a = e.ativoPassivo();
                    var c = e.creditos();
                    return linha(
                            g.chave().cnpj(),
                            g.chave().certificado(),
                            g.versao(),
                            g.entrega().toString(),
                            g.emissao(),
                            a != null,
                            a == null ? null : a.creditos(),
                            a == null ? null : a.semAtraso(),
                            a == null ? null : a.comAtraso(),
                            a == null ? null : a.vencidos(),
                            a == null ? null : a.reducao(),
                            c != null,
                            c == null ? null : c.parcelasAtraso(),
                            c == null ? null : c.naoPagos());
                })
                .sorted()
                .toList();
        var classes = lote.classes().stream()
                .map(c -> linha(
                        c.chave().cnpj(),
                        c.chave().certificado(),
                        c.codigo(),
                        c.isin(),
                        c.serie(),
                        c.classe(),
                        c.situacao()))
                .sorted()
                .toList();
        return hash(lote.tipo(), lote.competencia(), emissoes, classes);
    }

    static String hashGuardado(
            JdbcTemplate banco, InformeCriCvm.Tipo tipo, LocalDate mes, int qtdEmissoes, int qtdClasses) {
        var emissoes = banco.query(
                """
                select cnpj_emissora,certificado,versao,data_entrega,emissao,registro_ativo_passivo,registro_creditos,
                    creditos,creditos_a_vencer_sem_atraso,creditos_a_vencer_com_atraso,creditos_vencidos,
                    reducao_valor_recuperacao,parcelas_atraso,nao_pagos
                from %s where competencia=?
                """
                        .formatted(tipo.tabela("emissao")),
                (r, i) -> linha(
                        r.getString("cnpj_emissora"),
                        r.getString("certificado"),
                        r.getInt("versao"),
                        r.getObject("data_entrega", LocalDate.class).toString(),
                        r.getString("emissao"),
                        r.getObject("registro_ativo_passivo") != null,
                        r.getBigDecimal("creditos"),
                        r.getBigDecimal("creditos_a_vencer_sem_atraso"),
                        r.getBigDecimal("creditos_a_vencer_com_atraso"),
                        r.getBigDecimal("creditos_vencidos"),
                        r.getBigDecimal("reducao_valor_recuperacao"),
                        r.getObject("registro_creditos") != null,
                        r.getBigDecimal("parcelas_atraso"),
                        r.getBigDecimal("nao_pagos")),
                mes);
        var classes = banco.query(
                """
                select cnpj_emissora,certificado,codigo_cetip,codigo_isin,serie,classe,situacao
                from %s where competencia=?
                """
                        .formatted(tipo.tabela("classe")),
                (r, i) -> linha(
                        r.getString("cnpj_emissora"),
                        r.getString("certificado"),
                        r.getString("codigo_cetip"),
                        r.getString("codigo_isin"),
                        r.getString("serie"),
                        r.getString("classe"),
                        r.getString("situacao")),
                mes);
        if (emissoes.size() != qtdEmissoes || classes.size() != qtdClasses)
            throw new IllegalStateException("Recorte aceito incompleto");
        return hash(
                tipo,
                mes,
                emissoes.stream().sorted().toList(),
                classes.stream().sorted().toList());
    }

    private static String hash(InformeCriCvm.Tipo tipo, LocalDate mes, List<String> emissoes, List<String> classes) {
        // JSON arrays e strings ordenadas tornam delimitadores literais inofensivos, sem deduplicar.
        return CsvCvm.sha256(linha("radar-recorte-v1", tipo.name(), mes.toString(), emissoes, classes)
                .getBytes(StandardCharsets.UTF_8));
    }

    private static String linha(Object... campos) {
        var lista = new ArrayList<>();
        for (var campo : campos)
            lista.add(campo instanceof BigDecimal n ? n.stripTrailingZeros().toPlainString() : campo);
        try {
            return JSON.writeValueAsString(lista);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Recorte não serializável", e);
        }
    }
}
