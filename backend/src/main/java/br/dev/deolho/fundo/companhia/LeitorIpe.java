package br.dev.deolho.fundo.companhia;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

/**
 * Lê o CSV anual do IPE ({@code ipe_cia_aberta_AAAA.csv}) já decodificado: só fatos relevantes e comunicados ao
 * mercado das companhias pedidas.
 *
 * <p>O que os arquivos de 2024 a 2026 mostram, e por que a chave é o link:
 *
 * <ul>
 *   <li>{@code Protocolo_Entrega} não identifica o documento: uma entrega pode ter mais de um documento (fato
 *       relevante e comunicado no mesmo protocolo, com links diferentes).
 *   <li>O arquivo traz só a versão mais recente de cada documento; uma reapresentação vem com outro protocolo e outro
 *       link.
 *   <li>O link é único em cada arquivo. Um link repetido recusa o arquivo: escolher uma das linhas seria palpite.
 * </ul>
 */
public final class LeitorIpe {
    /** As categorias do IPE que entram, escritas como a CVM as publica. */
    public static final Set<String> CATEGORIAS = Set.of("Fato Relevante", "Comunicado ao Mercado");

    static final List<String> COLUNAS = List.of(
            "CNPJ_Companhia",
            "Nome_Companhia",
            "Codigo_CVM",
            "Data_Referencia",
            "Categoria",
            "Tipo",
            "Especie",
            "Assunto",
            "Data_Entrega",
            "Tipo_Apresentacao",
            "Protocolo_Entrega",
            "Versao",
            "Link_Download");

    private LeitorIpe() {}

    public static String arquivo(int ano) {
        return "ipe_cia_aberta_" + ano + ".csv";
    }

    public static List<DocumentoIpe> ler(String arquivo, String texto, Set<String> cnpjs) {
        var documentos = new ArrayList<DocumentoIpe>();
        var porLink = new HashMap<String, Integer>();
        LinhasCsv.percorrer(texto, arquivo, COLUNAS, (n, c) -> {
            var cnpj = Cnpj.normalizar(c.get("CNPJ_Companhia"));
            if (cnpj == null || !cnpjs.contains(cnpj) || !CATEGORIAS.contains(c.get("Categoria"))) return;
            try {
                var versao = Integer.parseInt(c.get("Versao"));
                var link = c.get("Link_Download");
                var protocolo = c.get("Protocolo_Entrega");
                if (versao < 1 || !link.startsWith("https://") || protocolo.isEmpty())
                    throw new IllegalArgumentException("versão, protocolo ou link inválidos");
                var anterior = porLink.put(link, n);
                if (anterior != null) throw new IllegalArgumentException("link repetido da linha " + anterior);
                documentos.add(new DocumentoIpe(
                        cnpj,
                        c.get("Codigo_CVM"),
                        c.get("Nome_Companhia"),
                        LocalDate.parse(c.get("Data_Referencia")),
                        LocalDate.parse(c.get("Data_Entrega")),
                        c.get("Categoria"),
                        vazioNulo(c.get("Tipo")),
                        vazioNulo(c.get("Especie")),
                        vazioNulo(c.get("Assunto")),
                        c.get("Tipo_Apresentacao"),
                        protocolo,
                        versao,
                        link,
                        arquivo,
                        n));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Linha " + n + " de " + arquivo + ": " + e.getMessage(), e);
            }
        });
        return List.copyOf(documentos);
    }

    private static String vazioNulo(String s) {
        return s.isEmpty() ? null : s;
    }
}
