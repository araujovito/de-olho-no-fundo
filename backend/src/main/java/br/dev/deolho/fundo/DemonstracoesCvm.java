package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.Base;
import br.dev.deolho.fundo.companhia.EntregaDfp;
import br.dev.deolho.fundo.companhia.Formulario;
import br.dev.deolho.fundo.companhia.LeitorDfp;
import br.dev.deolho.fundo.companhia.demonstracoes.ContaLida;
import br.dev.deolho.fundo.companhia.demonstracoes.DocumentoLido;
import br.dev.deolho.fundo.companhia.demonstracoes.LeitorContas;
import br.dev.deolho.fundo.companhia.demonstracoes.Montagem;
import br.dev.deolho.fundo.companhia.demonstracoes.Quadro;
import br.dev.deolho.fundo.companhia.demonstracoes.Recusa;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.net.URI;
import java.nio.charset.Charset;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipInputStream;
import org.springframework.stereotype.Component;

/**
 * Lê o ZIP anual da DFP ou do ITR da CVM inteiro (o índice e os 16 CSVs de demonstração: 8 demonstrações, individual
 * e consolidado) para as companhias da camada funda. Aqui ficam o ZIP, os limites e a decodificação; as regras de
 * cada linha e a junção com o índice estão em {@code companhia.demonstracoes}.
 *
 * <p>Os CSVs de demonstração são lidos em fluxo, linha a linha, em latin-1 (windows-1252), sem carregar o arquivo
 * na memória: a DMPL individual do ITR de 2021 tem 194 MB, acima do limite por CSV da camada larga. Se um arquivo
 * vier em outra codificação, {@code ORDEM_EXERC} deixa de casar com {@code ÚLTIMO}/{@code PENÚLTIMO} e o arquivo é
 * recusado, em vez de gravar texto trocado.
 */
@Component
class DemonstracoesCvm {
    static final Charset LATIN1 = Charset.forName("windows-1252");
    /** O maior CSV de demonstração em dez/2026 tinha 194 MB (DMPL individual do ITR de 2021). */
    static final long LIMITE_CSV = 512L * 1024 * 1024;

    /** Um ZIP anual lido: entregas do índice, versões com contas e recusas, com a fonte e o SHA-256 do ZIP. */
    record Lote(
            Formulario formulario,
            int ano,
            List<EntregaDfp> entregas,
            List<DocumentoLido> documentos,
            List<Recusa> recusas,
            URI fonte,
            String sha256,
            Instant coleta) {}

    static URI fonte(Formulario formulario, int ano) {
        return URI.create(
                "https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/" + formulario + "/DADOS/" + formulario.zip(ano));
    }

    Lote ler(Formulario formulario, byte[] zip, int ano, Set<String> cnpjs, Instant coleta) throws IOException {
        if (zip.length > CompanhiasCvm.LIMITE_ZIP) throw new IOException("ZIP acima do limite");
        var indiceNome = formulario.arquivoIndice(ano);
        var pedidos = new LinkedHashMap<String, Map.Entry<Quadro, Base>>();
        for (var q : Quadro.values())
            for (var b : Base.values()) pedidos.put(q.arquivo(formulario, b, ano), Map.entry(q, b));
        List<EntregaDfp> entregas = null;
        var contas = new ArrayList<ContaLida>();
        var lidos = new HashSet<String>();
        long total = 0;
        try (var entrada = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (var e = entrada.getNextEntry(); e != null; e = entrada.getNextEntry()) {
                var nome = e.getName();
                boolean usado = !e.isDirectory() && (nome.equals(indiceNome) || pedidos.containsKey(nome));
                if (usado && !lidos.add(nome)) throw new IOException("CSV duplicado no ZIP: " + nome);
                if (!usado) total += entrada.transferTo(OutputStream.nullOutputStream());
                else if (nome.equals(indiceNome)) {
                    var bytes = entrada.readNBytes(CompanhiasCvm.LIMITE_CSV + 1);
                    if (bytes.length > CompanhiasCvm.LIMITE_CSV) throw new IOException("CSV acima do limite: " + nome);
                    total += bytes.length;
                    entregas = LeitorDfp.lerIndice(formulario, nome, CsvCvm.texto(bytes), cnpjs);
                } else {
                    var p = pedidos.get(nome);
                    total += lerContas(entrada, formulario, p.getKey(), p.getValue(), nome, cnpjs, contas);
                }
                if (total > CompanhiasCvm.LIMITE_EXPANDIDO) throw new IOException("ZIP expandido acima do limite");
                entrada.closeEntry();
            }
        } catch (IllegalArgumentException e) {
            throw new IOException(formulario + " " + ano + " recusado: " + e.getMessage(), e);
        }
        if (entregas == null) throw new IOException("CSV não localizado: " + indiceNome);
        for (var nome : pedidos.keySet())
            if (!lidos.contains(nome)) throw new IOException("CSV não localizado: " + nome);
        var m = Montagem.montar(entregas, contas);
        return new Lote(
                formulario,
                ano,
                m.entregas(),
                m.documentos(),
                m.recusas(),
                fonte(formulario, ano),
                CsvCvm.sha256(zip),
                coleta);
    }

    /** Lê um CSV em fluxo, linha física a linha física; devolve quantos caracteres leu (para o limite do ZIP). */
    private static long lerContas(
            InputStream entrada,
            Formulario formulario,
            Quadro quadro,
            Base base,
            String nome,
            Set<String> cnpjs,
            List<ContaLida> contas)
            throws IOException {
        var leitor = new Linhas(new InputStreamReader(entrada, LATIN1), nome);
        var cabecalho = leitor.proxima();
        var linhas = LeitorContas.para(formulario, quadro, base, nome, cabecalho, cnpjs);
        int numero = 1;
        for (var linha = leitor.proxima(); linha != null; linha = leitor.proxima()) {
            numero++;
            var conta = linhas.ler(numero, linha);
            if (conta != null) contas.add(conta);
        }
        return leitor.lidos;
    }

    /**
     * Linhas físicas separadas por {@code \n} (o {@code \r} do fim é descartado), como em {@code companhia.LinhasCsv}:
     * o número da linha citado é o da linha física do arquivo da CVM.
     */
    private static final class Linhas {
        private final Reader reader;
        private final String nome;
        private final char[] buffer = new char[1 << 16];
        private int pos;
        private int fim;
        private long lidos;
        private boolean acabou;

        Linhas(Reader reader, String nome) {
            this.reader = reader;
            this.nome = nome;
        }

        String proxima() throws IOException {
            if (acabou) return null;
            var linha = new StringBuilder(256);
            while (true) {
                if (pos == fim) {
                    fim = reader.read(buffer);
                    pos = 0;
                    if (fim < 0) {
                        acabou = true;
                        fim = 0;
                        return linha.isEmpty() ? null : semRetorno(linha);
                    }
                    lidos += fim;
                    if (lidos > LIMITE_CSV) throw new IOException("CSV acima do limite: " + nome);
                }
                for (int i = pos; i < fim; i++)
                    if (buffer[i] == '\n') {
                        linha.append(buffer, pos, i - pos);
                        pos = i + 1;
                        return semRetorno(linha);
                    }
                linha.append(buffer, pos, fim - pos);
                pos = fim;
            }
        }

        private static String semRetorno(StringBuilder linha) {
            int n = linha.length();
            if (n > 0 && linha.charAt(n - 1) == '\r') linha.setLength(n - 1);
            return linha.toString();
        }
    }
}
