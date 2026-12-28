package br.dev.deolho.fundo;

import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.ArquivosFundosNet;
import br.dev.deolho.fundo.fundosnet.ClienteFundosNet;
import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import br.dev.deolho.fundo.fundosnet.Formato;
import br.dev.deolho.fundo.fundosnet.TipoColetado;
import java.io.IOException;
import java.net.URI;
import java.text.Normalizer;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Coleta apenas datas trimestrais explicitamente solicitadas do piloto KNCR11. Sem rotas públicas/agendamento. */
@Service
class ColetarRelatoriosFiiPapel {
    static final String CNPJ = "16706958000132";
    static final int MAX_DATAS = 12;
    private static final Logger log = LoggerFactory.getLogger(ColetarRelatoriosFiiPapel.class);
    private static final DateTimeFormatter DATA_FNET = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final String FONTE = "https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=";
    private final ClienteFundosNet cliente;
    private final RelatoriosFiiPapelGuardados guardados;
    private final ConciliacoesFiiPapelGravadas conciliacoes;

    ColetarRelatoriosFiiPapel(
            ClienteFundosNet cliente,
            RelatoriosFiiPapelGuardados guardados,
            ConciliacoesFiiPapelGravadas conciliacoes) {
        this.cliente = cliente;
        this.guardados = guardados;
        this.conciliacoes = conciliacoes;
    }

    record Resultado(
            LocalDate dataReferencia,
            long documentoId,
            int versao,
            String sha256,
            ArquivosFundosNet.Guarda guarda,
            Optional<ConciliacoesFiiPapelGravadas.Gravacao> conciliacao) {}

    private record Selecionado(LocalDate data, DocumentoListado ativo) {}

    List<Resultado> importarKncr(List<LocalDate> datas, boolean conciliar, Instant agora)
            throws IOException, InterruptedException {
        var datasValidas = validarDatas(datas);
        Objects.requireNonNull(agora, "momento da execução");
        // Listagem completa por CNPJ, uma única rodada por chamada; falha de listagem não é "nenhum relatório".
        var listagem = cliente.listar(CNPJ);
        var selecionados = new ArrayList<Selecionado>();
        for (var data : datasValidas) {
            var candidatos = listagem.stream()
                    .filter(d -> TipoColetado.RELATORIO_GERENCIAL.rotulo().equals(d.tipo())
                            && data.format(DATA_FNET).equals(d.dataReferenciaTexto()))
                    .toList();
            candidatos.forEach(d -> validarMetadados(d, data));
            // Atualiza só situações IC/CC realmente observadas. Ausência não equivale a cancelamento.
            guardados.atualizarInativos(candidatos.stream()
                    .filter(d -> List.of("IC", "CC").contains(d.status()))
                    .toList());
            selecionados.add(new Selecionado(data, selecionarAtivo(candidatos, data)));
        }

        // Cada PDF é uma transação própria, como na coleta legada. Falha posterior não desfaz arquivos anteriores.
        var resultados = new ArrayList<Resultado>();
        for (var escolhido : selecionados) {
            var data = escolhido.data();
            var documento = escolhido.ativo();
            var arquivo = cliente.baixar(documento.id());
            conferirArquivo(documento, data, arquivo);
            var guarda = guardados.guardar(documento, arquivo);
            if (guarda == ArquivosFundosNet.Guarda.DIVERGENTE)
                throw new IllegalStateException(
                        "Arquivo divergente para id " + documento.id() + "; original preservado");
            log.info(
                    "KNCR11 {}: relatório id={} v{} {} SHA-256={}",
                    data,
                    documento.id(),
                    documento.versao(),
                    guarda,
                    arquivo.sha256());
            Optional<ConciliacoesFiiPapelGravadas.Gravacao> gravacao = Optional.empty();
            if (conciliar) {
                try {
                    gravacao = Optional.of(conciliacoes.gravarKncr(data, documento.id(), agora));
                } catch (RuntimeException e) {
                    throw new IllegalStateException(
                            "PDF " + documento.id() + " guardado; conciliação KNCR11 " + data + " não gravada: "
                                    + e.getMessage(),
                            e);
                }
            }
            gravacao.ifPresent(g -> log.info(
                    "KNCR11 {}: conciliação interna v{} ({})", data, g.versao(), g.nova() ? "nova" : "já guardada"));
            resultados.add(new Resultado(data, documento.id(), documento.versao(), arquivo.sha256(), guarda, gravacao));
        }
        return List.copyOf(resultados);
    }

    static List<LocalDate> validarDatas(List<LocalDate> datas) {
        if (datas == null || datas.isEmpty() || datas.size() > MAX_DATAS)
            throw new IllegalArgumentException("Informe de 1 a " + MAX_DATAS + " datas trimestrais exatas");
        for (var data : datas)
            if (data == null || data.getMonthValue() % 3 != 0 || data.getDayOfMonth() != data.lengthOfMonth())
                throw new IllegalArgumentException("Data exata de encerramento trimestral exigida: " + data);
        if (new HashSet<>(datas).size() != datas.size())
            throw new IllegalArgumentException("Datas trimestrais repetidas");
        return datas.stream().sorted().toList();
    }

    private static DocumentoListado selecionarAtivo(List<DocumentoListado> candidatos, LocalDate data) {
        var ativos = candidatos.stream()
                .filter(d -> "AC".equals(d.status()))
                .sorted(Comparator.comparingInt(DocumentoListado::versao).reversed())
                .toList();
        if (ativos.isEmpty()) throw new IllegalStateException("Sem relatório KNCR11 ativo na data exata " + data);
        var vigente = ativos.getFirst();
        if (ativos.size() > 1 && ativos.get(1).versao() == vigente.versao())
            throw new IllegalStateException("Versão vigente ambígua do relatório KNCR11 em " + data);
        return vigente; // não tenta uma versão anterior se o download/leitura/integração desta falhar
    }

    private static void validarMetadados(DocumentoListado d, LocalDate data) {
        var nome = d.descricaoFundo() == null
                ? ""
                : Normalizer.normalize(d.descricaoFundo(), Normalizer.Form.NFD)
                        .replaceAll("\\p{M}", "")
                        .strip()
                        .toUpperCase(Locale.ROOT);
        if (!YearMonth.from(data).equals(d.competencia())
                || d.id() <= 0
                || d.versao() <= 0
                || d.dataEntrega() == null
                || !List.of("AC", "IC", "CC").contains(d.status())
                || !nome.startsWith("KINEA RENDIMENTOS IMOBILIARIOS ")
                        && !nome.equals("KINEA RENDIMENTOS IMOBILIARIOS"))
            throw new IllegalStateException("Metadados do Fundos.NET não confirmam relatório KNCR11 id=" + d.id());
    }

    private static void conferirArquivo(DocumentoListado d, LocalDate data, ArquivoBaixado a) throws IOException {
        if (a.id() != d.id()
                || !URI.create(FONTE + d.id()).equals(a.fonte())
                || a.conteudo() == null
                || a.formato() != Formato.PDF
                || Formato.detectar(a.conteudo()) != Formato.PDF
                || !CsvCvm.sha256(a.conteudo()).equals(a.sha256())
                || a.coletadoEm() == null)
            throw new IllegalStateException("PDF, origem ou SHA-256 não corresponde ao relatório " + d.id());
        ConciliarFiiPapel.conferirCapaKncr(
                a.conteudo(), new ConciliarFiiPapel.FonteRelatorio(d.id(), data, d.versao()));
    }
}
