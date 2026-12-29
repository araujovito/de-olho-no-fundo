package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.Cnpj;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/** Leitor dos informes mensais abertos CRI e CRA. Não atribui devedores, pagamentos ou riscos aos FIIs. */
final class InformeCriCvm {
    static final int LIMITE_ZIP = 50_000_000;
    private static final int LIMITE_EXPANDIDO = 180_000_000;

    enum Tipo {
        CRI("cri", "creditos", "Creditos"),
        CRA("cra", "direitos_creditorios", "Direitos_Creditorios");

        final String sigla;
        final String abaCreditos;
        final String campoTotalCreditos;

        Tipo(String sigla, String abaCreditos, String campoTotalCreditos) {
            this.sigla = sigla;
            this.abaCreditos = abaCreditos;
            this.campoTotalCreditos = campoTotalCreditos;
        }

        URI fonte(int ano) {
            String pasta = name();
            return URI.create("https://dados.cvm.gov.br/dados/SECURIT/DOC/INF_MENSAL_" + pasta + "/DADOS/inf_mensal_"
                    + sigla + "_" + ano + ".zip");
        }

        String arquivo(String aba, int ano) {
            return "inf_mensal_" + sigla + "_" + aba + "_" + ano + ".csv";
        }

        List<String> arquivosCsv(int ano) {
            return List.of(
                    arquivo("geral", ano),
                    arquivo("classe", ano),
                    arquivo("ativo_passivo", ano),
                    arquivo(abaCreditos, ano));
        }

        String tabela(String parte) {
            return "radar_" + sigla + "_" + parte;
        }
    }

    record Chave(String cnpj, String certificado) {}

    record Geral(Chave chave, int versao, LocalDate entrega, String emissao, int registro) {}

    record AtivoPassivo(
            int registro,
            BigDecimal creditos,
            BigDecimal semAtraso,
            BigDecimal comAtraso,
            BigDecimal vencidos,
            BigDecimal reducao) {}

    record Creditos(int registro, BigDecimal parcelasAtraso, BigDecimal naoPagos) {}

    record Classe(
            Chave chave, int registro, String codigo, String isin, String serie, String classe, String situacao) {}

    record Emissao(Geral geral, AtivoPassivo ativoPassivo, Creditos creditos) {}

    record Lote(
            Tipo tipo,
            LocalDate competencia,
            URI fonte,
            String sha256,
            Instant coleta,
            List<Emissao> emissoes,
            List<Classe> classes) {
        Lote {
            emissoes = List.copyOf(emissoes);
            classes = List.copyOf(classes);
        }
    }

    static URI fonte(int ano) {
        return Tipo.CRI.fonte(ano);
    }

    static String arquivo(String tipo, int ano) {
        return Tipo.CRI.arquivo(tipo, ano);
    }

    Lote ler(byte[] zip, LocalDate competencia, Instant coleta) throws IOException {
        return ler(Tipo.CRI, zip, competencia, coleta);
    }

    Lote ler(Tipo tipo, byte[] zip, LocalDate competencia, Instant coleta) throws IOException {
        if (competencia == null || competencia.getDayOfMonth() != 1 || coleta == null || zip.length > LIMITE_ZIP)
            throw new IllegalArgumentException("Competência mensal, coleta e ZIP limitado são obrigatórios");
        var ano = competencia.getYear();
        String geral = tipo.arquivo("geral", ano),
                classe = tipo.arquivo("classe", ano),
                ap = tipo.arquivo("ativo_passivo", ano),
                cr = tipo.arquivo(tipo.abaCreditos, ano);
        var nomes = Set.of(geral, classe, ap, cr);
        var csvs = CsvCvm.entradas(zip, nomes, LIMITE_EXPANDIDO);
        if (!csvs.keySet().equals(nomes)) throw new IOException("Faltam CSVs obrigatórios do informe de " + tipo);
        var gs = new LinkedHashMap<Chave, Geral>();
        var versoes = new HashSet<List<Object>>();
        for (var r : linhas(csvs.get(geral), competencia, "Data_Entrega", "Numero_Emissao")) {
            var g = new Geral(r.chave(), r.versao(), r.data("Data_Entrega"), r.texto("Numero_Emissao"), r.registro());
            if (g.entrega().isBefore(competencia) || !versoes.add(List.of(g.chave(), g.versao())))
                throw new IOException("Versão geral duplicada ou entrega anterior à competência: " + r.registro());
            gs.merge(g.chave(), g, (a, b) -> a.versao() > b.versao() ? a : b);
        }
        var aps = new HashMap<Chave, AtivoPassivo>();
        for (var r : linhas(
                csvs.get(ap),
                competencia,
                tipo.campoTotalCreditos,
                "Creditos_A_Vencer_Sem_Parcelas_Atraso",
                "Creditos_A_Vencer_Com_Parcelas_Atraso",
                "Creditos_Vencidos",
                "Reducao_Valor_Recuperacao")) {
            if (!vigente(r, gs, versoes)) continue;
            if (aps.putIfAbsent(
                            r.chave(),
                            new AtivoPassivo(
                                    r.registro(),
                                    r.numero(tipo.campoTotalCreditos),
                                    r.numero("Creditos_A_Vencer_Sem_Parcelas_Atraso"),
                                    r.numero("Creditos_A_Vencer_Com_Parcelas_Atraso"),
                                    r.numero("Creditos_Vencidos"),
                                    r.numero("Reducao_Valor_Recuperacao")))
                    != null) throw new IOException("Ativo/passivo duplicado: " + r.registro());
        }
        var cs = new HashMap<Chave, Creditos>();
        for (var r : linhas(csvs.get(cr), competencia, "Parcelas_Atraso", "Nao_Pagos")) {
            if (!vigente(r, gs, versoes)) continue;
            if (cs.putIfAbsent(
                            r.chave(), new Creditos(r.registro(), r.numero("Parcelas_Atraso"), r.numero("Nao_Pagos")))
                    != null) throw new IOException("Créditos duplicados: " + r.registro());
        }
        var classes = new ArrayList<Classe>();
        for (var r : linhas(
                csvs.get(classe), competencia, "Codigo_CETIP", "Codigo_ISIN", "Numero_Serie", "Classe", "Situacao")) {
            if (!vigente(r, gs, versoes)) continue;
            // Código ausente não é inventado; duplicidades são preservadas para não resolver colisões por heurística.
            classes.add(new Classe(
                    r.chave(),
                    r.registro(),
                    r.texto("Codigo_CETIP"),
                    r.texto("Codigo_ISIN"),
                    r.texto("Numero_Serie"),
                    r.texto("Classe"),
                    r.texto("Situacao")));
        }
        if (gs.isEmpty() || classes.isEmpty()) throw new IOException("Competência sem documentos geral/classe");
        var emissoes = gs.values().stream()
                .map(g -> new Emissao(g, aps.get(g.chave()), cs.get(g.chave())))
                .toList();
        return new Lote(tipo, competencia, tipo.fonte(ano), CsvCvm.sha256(zip), coleta, emissoes, classes);
    }

    private static boolean vigente(Linha r, Map<Chave, Geral> gs, Set<List<Object>> versoes) throws IOException {
        if (!versoes.contains(List.of(r.chave(), r.versao())))
            throw new IOException("Registro sem documento geral da mesma versão: " + r.registro());
        return gs.get(r.chave()).versao() == r.versao();
    }

    private record Linha(Map<String, String> campos, int registro, Chave chave, int versao) {
        String texto(String campo) {
            String valor = campos.get(campo).strip();
            return valor.isEmpty() ? null : valor;
        }

        BigDecimal numero(String campo) throws IOException {
            var v = texto(campo);
            if (v == null) return null;
            try {
                return new BigDecimal(v);
            } catch (NumberFormatException e) {
                throw new IOException("Valor inválido: " + campo + ", registro " + registro, e);
            }
        }

        LocalDate data(String campo) throws IOException {
            try {
                return LocalDate.parse(texto(campo));
            } catch (RuntimeException e) {
                throw new IOException("Data inválida: " + campo + ", registro " + registro, e);
            }
        }
    }

    // Os CSVs mensais CRI e CRA conferidos contêm aspas literais. Não use interpretação de aspas que engole linhas.
    // Falha se qualquer linha mudar de largura, inclusive fora da competência escolhida.
    private static List<Linha> linhas(byte[] bytes, LocalDate competencia, String... campos) throws IOException {
        var linhas = CsvCvm.texto(bytes).lines().iterator();
        if (!linhas.hasNext()) throw new IOException("CSV vazio");
        var header = List.of(linhas.next().split(";", -1));
        var requeridos = new HashSet<>(List.of(campos));
        requeridos.addAll(List.of("CNPJ_Emissora", "Codigo_Identificacao_Certificado", "Data_Referencia", "Versao"));
        if (new HashSet<>(header).size() != header.size() || !header.containsAll(requeridos))
            throw new IOException("Cabeçalho do CSV de securitização não reconhecido");
        var resultado = new ArrayList<Linha>();
        int registro = 1;
        while (linhas.hasNext()) {
            ++registro;
            var valores = linhas.next().split(";", -1);
            if (valores.length != header.size()) throw new IOException("Largura CSV inválida, registro " + registro);
            if (!valores[header.indexOf("Data_Referencia")].equals(competencia.toString())) continue;
            var m = new HashMap<String, String>();
            for (var campo : requeridos) m.put(campo, valores[header.indexOf(campo)]);
            var cnpj = Cnpj.normalizar(m.get("CNPJ_Emissora"));
            var certificado = m.get("Codigo_Identificacao_Certificado").strip();
            try {
                int versao = Integer.parseInt(m.get("Versao"));
                if (cnpj == null || certificado.isBlank() || versao < 1) throw new IllegalArgumentException();
                resultado.add(new Linha(m, registro, new Chave(cnpj, certificado), versao));
            } catch (RuntimeException e) {
                throw new IOException("Identidade ou versão inválida, registro " + registro, e);
            }
        }
        return resultado;
    }
}
