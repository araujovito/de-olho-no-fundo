package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.Base;
import br.dev.deolho.fundo.companhia.CamadaLarga;
import br.dev.deolho.fundo.companhia.Demonstracao;
import br.dev.deolho.fundo.companhia.EntregaDfp;
import br.dev.deolho.fundo.companhia.ExtratorCamadaLarga;
import br.dev.deolho.fundo.companhia.LeitorCadastro;
import br.dev.deolho.fundo.companhia.LeitorDfp;
import br.dev.deolho.fundo.companhia.LinhaDfp;
import br.dev.deolho.fundo.companhia.RegistroCadastro;
import br.dev.deolho.fundo.companhia.Universo;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.time.Instant;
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
 * Lê os arquivos de companhias abertas da CVM (cadastro e ZIP anual da DFP) e entrega ao domínio
 * ({@code companhia}) o texto já decodificado. Aqui ficam o ZIP, os limites de tamanho e a decodificação; as regras
 * (critério do universo, contas, base, plano) estão no pacote {@code companhia}.
 */
@Component
class CompanhiasCvm {
    static final URI FONTE_CADASTRO =
            URI.create("https://dados.cvm.gov.br/dados/CIA_ABERTA/CAD/DADOS/cad_cia_aberta.csv");
    /** Em dez/2026 o cadastro tinha 1,5 MB. */
    static final int LIMITE_CADASTRO = 32 * 1024 * 1024;
    /** ZIP anual da DFP: em dez/2026 o maior (2023) tinha 13,6 MB comprimido e 288 MB expandido. */
    static final int LIMITE_ZIP = 64 * 1024 * 1024;

    static final long LIMITE_EXPANDIDO = 1024L * 1024 * 1024;
    /** O maior CSV usado (BPP individual de 2023) tinha 33 MB. */
    static final int LIMITE_CSV = 192 * 1024 * 1024;

    record LoteCadastro(
            List<RegistroCadastro> universo, int linhasNoCadastro, URI fonte, String sha256, Instant coleta) {}

    /** Uma DFP recusada inteira, com o motivo: nada dela é gravado. */
    record Recusa(EntregaDfp.Chave chave, String motivo) {}

    record LoteDfp(
            int ano,
            List<EntregaDfp> entregas,
            List<CamadaLarga> camadas,
            List<Recusa> recusas,
            URI fonte,
            String sha256,
            Instant coleta) {}

    static URI fonteDfp(int ano) {
        return URI.create("https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/DFP/DADOS/dfp_cia_aberta_" + ano + ".zip");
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
        if (zip.length > LIMITE_ZIP) throw new IOException("ZIP acima do limite");
        var indiceNome = LeitorDfp.arquivoIndice(ano);
        var pedidos = new LinkedHashMap<String, Map.Entry<Demonstracao, Base>>();
        for (var d : Demonstracao.values()) for (var b : Base.values()) pedidos.put(d.arquivo(b, ano), Map.entry(d, b));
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
                    if (nome.equals(indiceNome)) entregas = LeitorDfp.lerIndice(nome, texto, cnpjs);
                    else {
                        var p = pedidos.get(nome);
                        linhas.addAll(LeitorDfp.lerDemonstracao(nome, texto, p.getKey(), p.getValue(), cnpjs));
                    }
                }
                if (total > LIMITE_EXPANDIDO) throw new IOException("ZIP expandido acima do limite");
                entrada.closeEntry();
            }
        } catch (IllegalArgumentException e) {
            throw new IOException("DFP " + ano + " inválida: " + e.getMessage(), e);
        }
        if (entregas == null) throw new IOException("CSV não localizado: " + indiceNome);
        for (var nome : pedidos.keySet())
            if (!lidos.containsKey(nome)) throw new IOException("CSV não localizado: " + nome);
        return montar(ano, entregas, linhas, fonteDfp(ano), CsvCvm.sha256(zip), coleta);
    }

    /**
     * Junta índice e demonstrações por documento. O índice lista todas as versões; as demonstrações trazem uma. Um
     * documento sem linha no índice, ou com mais de uma linha para a mesma versão (o índice de 2025 tem um caso, fora
     * do universo), é recusado: sem a entrega certa não há data nem link a citar.
     */
    static LoteDfp montar(
            int ano, List<EntregaDfp> entregas, List<LinhaDfp> linhas, URI fonte, String sha256, Instant coleta) {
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
        var camadas = new ArrayList<CamadaLarga>();
        for (var d : documentos.entrySet()) {
            var chave = d.getKey();
            var noIndice = porChave.getOrDefault(chave, List.of());
            if (noIndice.isEmpty()) {
                recusas.add(new Recusa(chave, "Demonstrações sem linha correspondente no índice."));
                continue;
            }
            if (noIndice.size() > 1) continue;
            camadas.add(ExtratorCamadaLarga.extrair(
                    chave.cnpj(),
                    chave.dataReferencia(),
                    chave.versao(),
                    d.getValue().getOrDefault(Base.CONSOLIDADO, List.of()),
                    d.getValue().getOrDefault(Base.INDIVIDUAL, List.of())));
        }
        unicas.sort(Comparator.comparing(EntregaDfp::cnpj)
                .thenComparing(EntregaDfp::dataReferencia)
                .thenComparingInt(EntregaDfp::versao));
        return new LoteDfp(ano, List.copyOf(unicas), List.copyOf(camadas), List.copyOf(recusas), fonte, sha256, coleta);
    }
}
