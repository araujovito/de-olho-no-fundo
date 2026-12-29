package br.dev.deolho.fundo;

import br.dev.deolho.fundo.InformeCriCvm.Tipo;
import br.dev.deolho.fundo.carteira.CodigoDoTitulo;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;

/** Inventário local de coleta documental. Não acessa rede, banco, fundos nem classifica eventos. */
public final class AuditoriaColetaEventos {
    private static final String FNET = "https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=";
    private static final int LIMITE_DOCUMENTOS = 1000;
    private static final long LIMITE_PDF = 16L * 1024 * 1024;
    private static final int LIMITE_PAGINAS = 1000;
    private static final int LIMITE_TEXTO = 5_000_000;
    private static final ObjectMapper JSON = new ObjectMapper();

    private AuditoriaColetaEventos() {}

    enum Coleta {
        BAIXADO,
        FALHA_ACESSO,
        LIMITE_DOWNLOAD
    }

    enum Estado {
        FONTE_INACESSIVEL,
        LIMITE_ATINGIDO,
        HASH_DIVERGENTE,
        PDF_ILEGIVEL,
        LEITURA_PARCIAL,
        SEM_CITACAO_NO_TEXTO_EXAMINADO,
        FONTE_IDENTIDADE_INDISPONIVEL,
        IDENTIDADE_AMBIGUA,
        IDENTIDADE_NAO_COMPROVADA,
        CANDIDATO_REVISAO_MANUAL
    }

    record Pedido(long documentoId, String codigo, String competencia, String sha256Esperado, Coleta coleta) {
        Pedido {
            if (documentoId < 1 || !CodigoDoTitulo.valido(codigo) || coleta == null)
                throw new IllegalArgumentException("Documento, código e estado de coleta obrigatórios");
            if (competencia == null || !competencia.matches("[0-9]{4}-[0-9]{2}"))
                throw new IllegalArgumentException("Competência deve ter formato AAAA-MM");
            YearMonth.parse(competencia);
            if (sha256Esperado != null && !sha256Esperado.matches("[0-9a-f]{64}"))
                throw new IllegalArgumentException("SHA-256 esperado inválido");
        }
    }

    record ProvaCvm(
            String url,
            String sha256,
            String cnpjEmissora,
            String certificado,
            String emissao,
            String serie,
            int registroGeral,
            int registroClasse) {}

    record Resultado(
            Pedido pedido,
            String url,
            String sha256,
            Estado estado,
            int paginas,
            List<Integer> paginasExaminadas,
            List<Integer> paginasSemTexto,
            List<Integer> paginasCodigo,
            List<Integer> paginasCodigoECnpj,
            List<ProvaCvm> candidatosIdentidade,
            boolean leituraTextualSemPaginaVazia,
            String motivo) {}

    record Manifesto(
            String auditadoEm,
            int recortesSolicitados,
            int documentosDistintos,
            Map<Estado, Integer> porEstado,
            int recortesSemPaginaVazia,
            String aviso,
            List<Resultado> resultados) {}

    private record Recorte(Tipo tipo, YearMonth mes) {}

    private record Pdf(String sha256, Estado falha, String motivo, List<String> paginas) {}

    /** Entrada: JSON com array de pedidos; ZIPs CVM de ano correspondente em fontes; PDFs em documentos/<ID>.pdf. */
    public static void main(String[] args) throws IOException {
        if (args.length != 3)
            throw new IllegalArgumentException(
                    "Uso: AuditoriaColetaEventos pedidos.json diretorio-pdfs diretorio-fontes-cvm");
        var pedidosJson = Path.of(args[0]);
        if (Files.size(pedidosJson) > 1024 * 1024) throw new IllegalArgumentException("Pedidos excedem o limite");
        var pedidos = JSON.readValue(Files.readAllBytes(pedidosJson), Pedido[].class);
        var manifesto = auditar(List.of(pedidos), Path.of(args[1]), Path.of(args[2]));
        System.out.println(JSON.writerWithDefaultPrettyPrinter().writeValueAsString(manifesto));
    }

    static Manifesto auditar(List<Pedido> pedidos, Path documentos, Path fontes) {
        if (pedidos.size() > LIMITE_DOCUMENTOS) throw new IllegalArgumentException("Limite de recortes por auditoria");
        var vistos = new HashSet<List<Object>>();
        var coletaPorId = new HashMap<Long, Coleta>();
        var pdfs = new LinkedHashMap<Long, Pdf>(4, 0.75f, true);
        var lotes = new LinkedHashMap<Recorte, Optional<InformeCriCvm.Lote>>(4, 0.75f, true);
        var resultados = new ArrayList<Resultado>();
        for (var p : pedidos) {
            if (!vistos.add(List.of(p.documentoId(), p.codigo(), p.competencia())))
                throw new IllegalArgumentException("Recorte documento/código/competência repetido");
            var anterior = coletaPorId.putIfAbsent(p.documentoId(), p.coleta());
            if (anterior != null && anterior != p.coleta())
                throw new IllegalArgumentException("Estados conflitantes para o mesmo ID na rodada");
            Resultado resultado;
            if (p.coleta() != Coleta.BAIXADO) {
                resultado = falha(
                        p,
                        null,
                        p.coleta() == Coleta.FALHA_ACESSO ? Estado.FONTE_INACESSIVEL : Estado.LIMITE_ATINGIDO,
                        "Estado informado pelo operador; nenhum PDF examinado");
            } else {
                var pdf = pdfs.computeIfAbsent(p.documentoId(), id -> lerPdf(documentos.resolve(id + ".pdf")));
                if (pdfs.size() > 4) pdfs.pollFirstEntry();
                if (p.sha256Esperado() != null
                        && pdf.sha256() != null
                        && !p.sha256Esperado().equals(pdf.sha256()))
                    resultado = falha(p, pdf.sha256(), Estado.HASH_DIVERGENTE, "Bytes diferem do SHA esperado");
                else if (pdf.falha() != null) resultado = falha(p, pdf.sha256(), pdf.falha(), pdf.motivo());
                else {
                    var tipo = p.codigo().startsWith("CRA") ? Tipo.CRA : Tipo.CRI;
                    var recorte = new Recorte(tipo, YearMonth.parse(p.competencia()));
                    resultado = analisar(p, pdf, recorte, lotes, fontes);
                }
            }
            resultados.add(resultado);
        }
        var contagem = new TreeMap<Estado, Integer>();
        resultados.forEach(r -> contagem.merge(r.estado(), 1, Integer::sum));
        return new Manifesto(
                Instant.now().toString(),
                pedidos.size(),
                coletaPorId.size(),
                contagem,
                (int) resultados.stream()
                        .filter(Resultado::leituraTextualSemPaginaVazia)
                        .count(),
                "Somente os documentos e códigos fornecidos nesta rodada. Zero citações não demonstra ausência de"
                        + " eventos, risco ou perdas. Não comprova exaustividade do Fundos.NET, não cria vínculo com"
                        + " fundos e não confirma ocorrência, escopo, pagamento ou inadimplência. Revisão humana"
                        + " obrigatória.",
                List.copyOf(resultados));
    }

    private static Resultado falha(Pedido p, String sha, Estado estado, String motivo) {
        return new Resultado(
                p,
                FNET + p.documentoId(),
                sha,
                estado,
                0,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                false,
                motivo);
    }

    private static Pdf lerPdf(Path arquivo) {
        String sha = null;
        try {
            if (!Files.isRegularFile(arquivo))
                return new Pdf(null, Estado.FONTE_INACESSIVEL, "Arquivo local ausente", List.of());
            if (Files.size(arquivo) > LIMITE_PDF)
                return new Pdf(null, Estado.LIMITE_ATINGIDO, "PDF excede limite de bytes", List.of());
            byte[] bytes;
            try (var in = Files.newInputStream(arquivo)) {
                bytes = in.readNBytes((int) LIMITE_PDF + 1);
            }
            if (bytes.length > LIMITE_PDF)
                return new Pdf(null, Estado.LIMITE_ATINGIDO, "PDF excede limite de bytes", List.of());
            sha = CsvCvm.sha256(bytes);
            try (var pdf = Loader.loadPDF(bytes)) {
                if (pdf.getNumberOfPages() > LIMITE_PAGINAS)
                    return new Pdf(sha, Estado.LIMITE_ATINGIDO, "PDF excede limite de páginas", List.of());
                var extrator = new PDFTextStripper();
                extrator.setSortByPosition(true);
                var paginas = new ArrayList<String>();
                int total = 0;
                for (int n = 1; n <= pdf.getNumberOfPages(); n++) {
                    extrator.setStartPage(n);
                    extrator.setEndPage(n);
                    var texto = EvidenciaEventoCredito.normalizar(extrator.getText(pdf));
                    if ((total += texto.length()) > LIMITE_TEXTO)
                        return new Pdf(sha, Estado.LIMITE_ATINGIDO, "PDF excede limite de texto extraído", List.of());
                    paginas.add(texto);
                }
                return new Pdf(sha, null, null, List.copyOf(paginas));
            }
        } catch (IOException | RuntimeException e) {
            // Não revela caminho local ou texto de documentos; registra o motivo sem inferir uma identidade.
            return new Pdf(
                    sha,
                    sha == null ? Estado.FONTE_INACESSIVEL : Estado.PDF_ILEGIVEL,
                    "Falha na leitura: " + e.getClass().getSimpleName(),
                    List.of());
        }
    }

    private static Optional<InformeCriCvm.Lote> lerLote(Recorte r, Path fontes) {
        try {
            var arquivo = fontes.resolve(
                    "inf_mensal_" + r.tipo().sigla + "_" + r.mes().getYear() + ".zip");
            if (Files.size(arquivo) > InformeCriCvm.LIMITE_ZIP) return Optional.empty();
            return Optional.of(new InformeCriCvm()
                    .ler(r.tipo(), Files.readAllBytes(arquivo), r.mes().atDay(1), Instant.now()));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    private static Resultado analisar(
            Pedido p, Pdf pdf, Recorte r, LinkedHashMap<Recorte, Optional<InformeCriCvm.Lote>> lotes, Path fontes) {
        var examinadas = new ArrayList<Integer>();
        var semTexto = new ArrayList<Integer>();
        var comCodigo = new ArrayList<Integer>();
        var comProva = new ArrayList<Integer>();
        var prova = new ArrayList<ProvaCvm>();
        var codigo = Pattern.compile("(?<![0-9A-Z])" + Pattern.quote(p.codigo()) + "(?![0-9A-Z])");
        for (int n = 0; n < pdf.paginas().size(); n++) {
            var texto = pdf.paginas().get(n);
            if (texto.isBlank()) semTexto.add(n + 1);
            else {
                examinadas.add(n + 1);
                if (codigo.matcher(texto).find()) comCodigo.add(n + 1);
            }
        }
        Estado estado;
        String motivo;
        if (examinadas.isEmpty()) {
            estado = Estado.PDF_ILEGIVEL;
            motivo = "Não há camada de texto examinável";
        } else if (comCodigo.isEmpty()) {
            estado = semTexto.isEmpty() ? Estado.SEM_CITACAO_NO_TEXTO_EXAMINADO : Estado.LEITURA_PARCIAL;
            motivo = "Nenhuma citação literal do código no texto examinado";
        } else {
            var lote = lotes.computeIfAbsent(r, recorte -> lerLote(recorte, fontes));
            if (lotes.size() > 4) lotes.pollFirstEntry();
            if (lote.isEmpty()) {
                estado = Estado.FONTE_IDENTIDADE_INDISPONIVEL;
                motivo = "Lote mensal CVM ausente, inválido ou acima do limite";
            } else {
                var l = lote.get();
                var gerais = new HashMap<InformeCriCvm.Chave, InformeCriCvm.Geral>();
                l.emissoes().forEach(e -> gerais.put(e.geral().chave(), e.geral()));
                for (var c : l.classes()) {
                    if (!p.codigo().equals(c.codigo())) continue;
                    var g = gerais.get(c.chave());
                    prova.add(new ProvaCvm(
                            l.fonte().toString(),
                            l.sha256(),
                            c.chave().cnpj(),
                            c.chave().certificado(),
                            g.emissao(),
                            c.serie(),
                            g.registro(),
                            c.registro()));
                }
                if (prova.size() > 1) {
                    estado = Estado.IDENTIDADE_AMBIGUA;
                    motivo = "Mais de uma classe no mesmo recorte CVM; nenhuma escolhida";
                } else if (prova.isEmpty()
                        || !positivo(prova.getFirst().emissao())
                        || !positivo(prova.getFirst().serie())) {
                    estado = Estado.IDENTIDADE_NAO_COMPROVADA;
                    motivo = "Não há classe única com emissão e série válidas";
                } else {
                    var cnpj = prova.getFirst().cnpjEmissora();
                    String formatado = cnpj.replaceFirst("(\\d{2})(\\d{3})(\\d{3})(\\d{4})(\\d{2})", "$1.$2.$3/$4-$5");
                    var padrao = Pattern.compile(
                            "(?<![0-9])(?:" + Pattern.quote(cnpj) + "|" + Pattern.quote(formatado) + ")(?![0-9])");
                    for (int n : comCodigo)
                        if (padrao.matcher(pdf.paginas().get(n - 1)).find()) comProva.add(n);
                    estado = comProva.isEmpty() ? Estado.IDENTIDADE_NAO_COMPROVADA : Estado.CANDIDATO_REVISAO_MANUAL;
                    motivo = comProva.isEmpty()
                            ? "Código e CNPJ da securitizadora não encontrados na mesma página"
                            : "Identidade e página candidatas; ainda não há declaração classificada";
                }
            }
        }
        return new Resultado(
                p,
                FNET + p.documentoId(),
                pdf.sha256(),
                estado,
                pdf.paginas().size(),
                List.copyOf(examinadas),
                List.copyOf(semTexto),
                List.copyOf(comCodigo),
                List.copyOf(comProva),
                List.copyOf(prova),
                !examinadas.isEmpty() && semTexto.isEmpty(),
                motivo);
    }

    private static boolean positivo(String v) {
        return v != null && v.matches("[0-9]{1,30}") && v.chars().anyMatch(c -> c != '0');
    }
}
