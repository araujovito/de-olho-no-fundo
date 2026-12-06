package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.Base;
import br.dev.deolho.fundo.companhia.CamadaLarga;
import br.dev.deolho.fundo.companhia.CamadaTrimestral;
import br.dev.deolho.fundo.companhia.Demonstracao;
import br.dev.deolho.fundo.companhia.DocumentoIpe;
import br.dev.deolho.fundo.companhia.EntregaDfp;
import br.dev.deolho.fundo.companhia.ExtratorCamadaLarga;
import br.dev.deolho.fundo.companhia.ExtratorTrimestre;
import br.dev.deolho.fundo.companhia.Formulario;
import br.dev.deolho.fundo.companhia.LeitorCadastro;
import br.dev.deolho.fundo.companhia.LeitorDfp;
import br.dev.deolho.fundo.companhia.LeitorIpe;
import br.dev.deolho.fundo.companhia.LinhaDfp;
import br.dev.deolho.fundo.companhia.RegistroCadastro;
import br.dev.deolho.fundo.companhia.Universo;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipInputStream;
import org.springframework.stereotype.Component;

/**
 * Lê os arquivos de companhias abertas da CVM (cadastro e ZIPs anuais da DFP, do ITR e do IPE) e entrega ao domínio
 * ({@code companhia}) o texto já decodificado. Aqui ficam o ZIP, os limites de tamanho e a decodificação; as regras
 * (critério do universo, contas, base, plano, períodos do ITR, categorias do IPE) estão no pacote {@code companhia}.
 */
@Component
class CompanhiasCvm {
    static final URI FONTE_CADASTRO =
            URI.create("https://dados.cvm.gov.br/dados/CIA_ABERTA/CAD/DADOS/cad_cia_aberta.csv");
    /** Em dez/2026 o cadastro tinha 1,5 MB. */
    static final int LIMITE_CADASTRO = 32 * 1024 * 1024;
    /**
     * ZIP anual: em dez/2026 o maior da DFP (2023) tinha 13,6 MB comprimido e 288 MB expandido; o maior do ITR
     * (2024), 32,7 MB e 875 MB; o maior do IPE, 2,3 MB e 18 MB.
     */
    static final int LIMITE_ZIP = 64 * 1024 * 1024;

    static final long LIMITE_EXPANDIDO = 2048L * 1024 * 1024;
    /** O maior CSV usado (BPP individual do ITR de 2024) tinha 97 MB; na DFP, o BPP individual de 2023, 33 MB. */
    static final int LIMITE_CSV = 192 * 1024 * 1024;

    record LoteCadastro(
            List<RegistroCadastro> universo, int linhasNoCadastro, URI fonte, String sha256, Instant coleta) {}

    /** Um documento (DFP ou ITR) recusado inteiro, com o motivo: nada dele é gravado. */
    record Recusa(EntregaDfp.Chave chave, String motivo) {}

    record LoteDfp(
            int ano,
            List<EntregaDfp> entregas,
            List<CamadaLarga> camadas,
            List<Recusa> recusas,
            URI fonte,
            String sha256,
            Instant coleta) {}

    /** O ZIP anual do ITR: as entregas do índice (mesmo formato da DFP) e uma camada trimestral por documento. */
    record LoteItr(
            int ano,
            List<EntregaDfp> entregas,
            List<CamadaTrimestral> camadas,
            List<Recusa> recusas,
            URI fonte,
            String sha256,
            Instant coleta) {}

    record LoteIpe(int ano, List<DocumentoIpe> documentos, URI fonte, String sha256, Instant coleta) {}

    static URI fonteDfp(int ano) {
        return fonte(Formulario.DFP, ano);
    }

    static URI fonteItr(int ano) {
        return fonte(Formulario.ITR, ano);
    }

    private static URI fonte(Formulario formulario, int ano) {
        return URI.create(
                "https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/" + formulario + "/DADOS/" + formulario.zip(ano));
    }

    static URI fonteIpe(int ano) {
        return URI.create("https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/IPE/DADOS/ipe_cia_aberta_" + ano + ".zip");
    }

    LoteCadastro lerCadastro(byte[] csv, Instant coleta) throws IOException {
        if (csv.length > LIMITE_CADASTRO) throw new IOException("Cadastro acima do limite");
        try {
            var cadastro = LeitorCadastro.ler(CsvCvm.texto(csv));
            var universo = Universo.selecionar(cadastro);
            if (universo.isEmpty()) throw new IOException("Nenhuma companhia satisfaz o critério do universo");
            return new LoteCadastro(universo, cadastro.size(), FONTE_CADASTRO, CsvCvm.sha256(csv), coleta);
        } catch (IllegalArgumentException e) {
            throw new IOException("Cadastro de companhias inválido: " + e.getMessage(), e);
        }
    }

    LoteDfp lerDfp(byte[] zip, int ano, Set<String> cnpjs, Instant coleta) throws IOException {
        var lido = lerZip(Formulario.DFP, zip, ano, cnpjs);
        return montar(ano, lido.entregas(), lido.linhas(), fonteDfp(ano), CsvCvm.sha256(zip), coleta);
    }

    /** O ZIP anual do ITR: mesma leitura da DFP, com os dois períodos da DRE separados ({@code ExtratorTrimestre}). */
    LoteItr lerItr(byte[] zip, int ano, Set<String> cnpjs, Instant coleta) throws IOException {
        var lido = lerZip(Formulario.ITR, zip, ano, cnpjs);
        var m = agrupar(lido.entregas(), lido.linhas(), ExtratorTrimestre::extrair);
        return new LoteItr(ano, m.entregas(), m.camadas(), m.recusas(), fonteItr(ano), CsvCvm.sha256(zip), coleta);
    }

    /** O ZIP anual do IPE, com um CSV só: fatos relevantes e comunicados das companhias pedidas. */
    LoteIpe lerIpe(byte[] zip, int ano, Set<String> cnpjs, Instant coleta) throws IOException {
        if (zip.length > LIMITE_ZIP) throw new IOException("ZIP acima do limite");
        var nome = LeitorIpe.arquivo(ano);
        List<DocumentoIpe> documentos = null;
        long total = 0;
        try (var entrada = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (var e = entrada.getNextEntry(); e != null; e = entrada.getNextEntry()) {
                if (!e.getName().equals(nome) || e.isDirectory()) {
                    total += entrada.transferTo(OutputStream.nullOutputStream());
                } else {
                    if (documentos != null) throw new IOException("CSV duplicado no ZIP: " + nome);
                    var bytes = entrada.readNBytes(LIMITE_CSV + 1);
                    if (bytes.length > LIMITE_CSV) throw new IOException("CSV acima do limite: " + nome);
                    total += bytes.length;
                    documentos = LeitorIpe.ler(nome, CsvCvm.texto(bytes), cnpjs);
                }
                if (total > LIMITE_EXPANDIDO) throw new IOException("ZIP expandido acima do limite");
                entrada.closeEntry();
            }
        } catch (IllegalArgumentException e) {
            throw new IOException("IPE " + ano + " inválido: " + e.getMessage(), e);
        }
        if (documentos == null) throw new IOException("CSV não localizado: " + nome);
        return new LoteIpe(ano, documentos, fonteIpe(ano), CsvCvm.sha256(zip), coleta);
    }

    private record Lido(List<EntregaDfp> entregas, List<LinhaDfp> linhas) {}

    /** O índice e as seis demonstrações (BPA, BPP e DRE, consolidada e individual) do ZIP anual da DFP ou do ITR. */
    private Lido lerZip(Formulario formulario, byte[] zip, int ano, Set<String> cnpjs) throws IOException {
        if (zip.length > LIMITE_ZIP) throw new IOException("ZIP acima do limite");
        var indiceNome = formulario.arquivoIndice(ano);
        var pedidos = new LinkedHashMap<String, Map.Entry<Demonstracao, Base>>();
        for (var d : Demonstracao.values())
            for (var b : Base.values()) pedidos.put(formulario.arquivo(d, b, ano), Map.entry(d, b));
        List<EntregaDfp> entregas = null;
        var linhas = new ArrayList<LinhaDfp>();
        var lidos = new HashMap<String, Boolean>();
        long total = 0;
        try (var entrada = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (var e = entrada.getNextEntry(); e != null; e = entrada.getNextEntry()) {
                var nome = e.getName();
                boolean usado = nome.equals(indiceNome) || pedidos.containsKey(nome);
                if (!usado || e.isDirectory()) {
                    total += entrada.transferTo(OutputStream.nullOutputStream());
                } else {
                    if (lidos.put(nome, true) != null) throw new IOException("CSV duplicado no ZIP: " + nome);
                    var bytes = entrada.readNBytes(LIMITE_CSV + 1);
                    if (bytes.length > LIMITE_CSV) throw new IOException("CSV acima do limite: " + nome);
                    total += bytes.length;
                    var texto = CsvCvm.texto(bytes);
                    if (nome.equals(indiceNome)) entregas = LeitorDfp.lerIndice(formulario, nome, texto, cnpjs);
                    else {
                        var p = pedidos.get(nome);
                        linhas.addAll(
                                LeitorDfp.lerDemonstracao(formulario, nome, texto, p.getKey(), p.getValue(), cnpjs));
                    }
                }
                if (total > LIMITE_EXPANDIDO) throw new IOException("ZIP expandido acima do limite");
                entrada.closeEntry();
            }
        } catch (IllegalArgumentException e) {
            var invalido = formulario == Formulario.DFP ? " inválida: " : " inválido: ";
            throw new IOException(formulario + " " + ano + invalido + e.getMessage(), e);
        }
        if (entregas == null) throw new IOException("CSV não localizado: " + indiceNome);
        for (var nome : pedidos.keySet())
            if (!lidos.containsKey(nome)) throw new IOException("CSV não localizado: " + nome);
        return new Lido(entregas, linhas);
    }

    static LoteDfp montar(
            int ano, List<EntregaDfp> entregas, List<LinhaDfp> linhas, URI fonte, String sha256, Instant coleta) {
        var m = agrupar(entregas, linhas, ExtratorCamadaLarga::extrair);
        return new LoteDfp(ano, m.entregas(), m.camadas(), m.recusas(), fonte, sha256, coleta);
    }

    /** A regra de extração de um documento: a da DFP ({@code ExtratorCamadaLarga}) ou a do ITR. */
    interface Extrator<T> {
        T extrair(
                String cnpj,
                LocalDate dataReferencia,
                int versao,
                List<LinhaDfp> consolidado,
                List<LinhaDfp> individual);
    }

    record Montagem<T>(List<EntregaDfp> entregas, List<T> camadas, List<Recusa> recusas) {}

    /**
     * Junta índice e demonstrações por documento. O índice lista todas as versões; as demonstrações trazem uma. Um
     * documento sem linha no índice, ou com mais de uma linha para a mesma versão (o índice da DFP de 2025 tem um caso,
     * fora do universo), é recusado: sem a entrega certa não há data nem link a citar.
     */
    static <T> Montagem<T> agrupar(List<EntregaDfp> entregas, List<LinhaDfp> linhas, Extrator<T> extrator) {
        var porChave = new HashMap<EntregaDfp.Chave, List<EntregaDfp>>();
        for (var e : entregas)
            porChave.computeIfAbsent(e.chave(), k -> new ArrayList<>()).add(e);
        var recusas = new ArrayList<Recusa>();
        var unicas = new ArrayList<EntregaDfp>();
        for (var e : porChave.entrySet()) {
            if (e.getValue().size() == 1) unicas.add(e.getValue().getFirst());
            else
                recusas.add(new Recusa(
                        e.getKey(),
                        "O índice tem " + e.getValue().size()
                                + " documentos para a mesma versão (linhas "
                                + e.getValue().stream()
                                        .map(x -> String.valueOf(x.linha()))
                                        .toList() + ")."));
        }
        var documentos =
                new TreeMap<EntregaDfp.Chave, Map<Base, List<LinhaDfp>>>(Comparator.comparing(EntregaDfp.Chave::cnpj)
                        .thenComparing(EntregaDfp.Chave::dataReferencia)
                        .thenComparingInt(EntregaDfp.Chave::versao));
        for (var l : linhas)
            documentos
                    .computeIfAbsent(
                            new EntregaDfp.Chave(l.cnpj(), l.dataReferencia(), l.versao()), k -> new HashMap<>())
                    .computeIfAbsent(l.base(), k -> new ArrayList<>())
                    .add(l);
        var camadas = new ArrayList<T>();
        for (var d : documentos.entrySet()) {
            var chave = d.getKey();
            var noIndice = porChave.getOrDefault(chave, List.of());
            if (noIndice.isEmpty()) {
                recusas.add(new Recusa(chave, "Demonstrações sem linha correspondente no índice."));
                continue;
            }
            if (noIndice.size() > 1) continue;
            camadas.add(extrator.extrair(
                    chave.cnpj(),
                    chave.dataReferencia(),
                    chave.versao(),
                    d.getValue().getOrDefault(Base.CONSOLIDADO, List.of()),
                    d.getValue().getOrDefault(Base.INDIVIDUAL, List.of())));
        }
        unicas.sort(Comparator.comparing(EntregaDfp::cnpj)
                .thenComparing(EntregaDfp::dataReferencia)
                .thenComparingInt(EntregaDfp::versao));
        return new Montagem<>(List.copyOf(unicas), List.copyOf(camadas), List.copyOf(recusas));
    }
}
