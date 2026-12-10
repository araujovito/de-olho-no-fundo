package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.governanca.AgregadorVlmo;
import br.dev.deolho.fundo.companhia.governanca.Auditor;
import br.dev.deolho.fundo.companhia.governanca.Formulario;
import br.dev.deolho.fundo.companhia.governanca.GrupoVlmo;
import br.dev.deolho.fundo.companhia.governanca.Indice;
import br.dev.deolho.fundo.companhia.governanca.LeitorCgvn;
import br.dev.deolho.fundo.companhia.governanca.LeitorFca;
import br.dev.deolho.fundo.companhia.governanca.LeitorFre;
import br.dev.deolho.fundo.companhia.governanca.LeitorRecompra;
import br.dev.deolho.fundo.companhia.governanca.LeitorVlmo;
import br.dev.deolho.fundo.companhia.governanca.PraticaCgvn;
import br.dev.deolho.fundo.companhia.governanca.ProgramaRecompra;
import br.dev.deolho.fundo.companhia.governanca.RemuneracaoOrgao;
import br.dev.deolho.fundo.companhia.governanca.TransacaoParteRelacionada;
import br.dev.deolho.fundo.companhia.governanca.ValorMobiliario;
import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Lê os ZIPs da CVM usados na governança (FRE, FCA, CGVN e VLMO anuais e o arquivo de recompras) e entrega ao domínio
 * ({@code companhia.governanca}) o texto já decodificado. Aqui ficam o ZIP, os limites e a decodificação; o que entra e
 * o que é descartado (CPF, nome de pessoa física, descrição de movimento) é regra do domínio.
 */
@Component
class GovernancaCvm {
    /** Em dez/2026 o maior ZIP do FRE tinha 8,5 MB comprimido e 57 MB expandido; o do CGVN, 4,6 MB e 18 MB. */
    static final int LIMITE_ZIP = 64 * 1024 * 1024;

    static final int LIMITE_EXPANDIDO = 512 * 1024 * 1024;

    record LoteFre(
            int ano,
            Indice indice,
            List<TransacaoParteRelacionada> transacoes,
            List<RemuneracaoOrgao> remuneracoes,
            List<Auditor> auditores,
            URI fonte,
            String sha256,
            Instant coleta) {}

    record LoteFca(int ano, Indice indice, List<ValorMobiliario> valores, URI fonte, String sha256, Instant coleta) {}

    record LoteCgvn(int ano, Indice indice, List<PraticaCgvn> praticas, URI fonte, String sha256, Instant coleta) {}

    record LoteVlmo(int ano, Indice indice, List<GrupoVlmo> grupos, URI fonte, String sha256, Instant coleta) {}

    record LoteRecompra(List<ProgramaRecompra> programas, URI fonte, String sha256, Instant coleta) {}

    static URI fonte(Formulario formulario, int ano) {
        return URI.create(
                "https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/" + formulario + "/DADOS/" + formulario.zip(ano));
    }

    static final URI FONTE_RECOMPRA =
            URI.create("https://dados.cvm.gov.br/dados/CIA_ABERTA/EVENTOS/RECOMPRA_ACOES/DADOS/" + LeitorRecompra.ZIP);

    private static Map<String, String> abrir(byte[] zip, Set<String> nomes) throws IOException {
        if (zip.length > LIMITE_ZIP) throw new IOException("ZIP acima do limite");
        var entradas = CsvCvm.entradas(zip, nomes, LIMITE_EXPANDIDO);
        var textos = new java.util.HashMap<String, String>();
        for (var nome : nomes) {
            var bytes = entradas.get(nome);
            if (bytes == null) throw new IOException("CSV não localizado: " + nome);
            textos.put(nome, CsvCvm.texto(bytes));
        }
        return textos;
    }

    private static Set<String> nomes(String... nomes) {
        return new LinkedHashSet<>(List.of(nomes));
    }

    LoteFre lerFre(byte[] zip, int ano, Set<String> cnpjs, Instant coleta) throws IOException {
        var f = Formulario.FRE;
        var indice = f.indice(ano);
        var transacao = f.arquivo(LeitorFre.TRANSACAO, ano);
        var remuneracao = f.arquivo(LeitorFre.REMUNERACAO, ano);
        var auditor = f.arquivo(LeitorFre.AUDITOR, ano);
        var t = abrir(zip, nomes(indice, transacao, remuneracao, auditor));
        try {
            return new LoteFre(
                    ano,
                    Indice.ler(f, indice, t.get(indice), cnpjs),
                    LeitorFre.transacoes(transacao, t.get(transacao), cnpjs),
                    LeitorFre.remuneracoes(remuneracao, t.get(remuneracao), cnpjs),
                    LeitorFre.auditores(auditor, t.get(auditor), cnpjs),
                    fonte(f, ano),
                    CsvCvm.sha256(zip),
                    coleta);
        } catch (IllegalArgumentException e) {
            throw new IOException("FRE " + ano + " inválido: " + e.getMessage(), e);
        }
    }

    LoteFca lerFca(byte[] zip, int ano, Set<String> cnpjs, Instant coleta) throws IOException {
        var f = Formulario.FCA;
        var indice = f.indice(ano);
        var valores = f.arquivo(LeitorFca.VALOR_MOBILIARIO, ano);
        var t = abrir(zip, nomes(indice, valores));
        try {
            return new LoteFca(
                    ano,
                    Indice.ler(f, indice, t.get(indice), cnpjs),
                    LeitorFca.valoresMobiliarios(valores, t.get(valores), cnpjs),
                    fonte(f, ano),
                    CsvCvm.sha256(zip),
                    coleta);
        } catch (IllegalArgumentException e) {
            throw new IOException("FCA " + ano + " inválido: " + e.getMessage(), e);
        }
    }

    LoteCgvn lerCgvn(byte[] zip, int ano, Set<String> cnpjs, Instant coleta) throws IOException {
        var f = Formulario.CGVN;
        var indice = f.indice(ano);
        var praticas = f.arquivo(LeitorCgvn.PRATICAS, ano);
        var t = abrir(zip, nomes(indice, praticas));
        try {
            return new LoteCgvn(
                    ano,
                    Indice.ler(f, indice, t.get(indice), cnpjs),
                    LeitorCgvn.praticas(praticas, t.get(praticas), cnpjs),
                    fonte(f, ano),
                    CsvCvm.sha256(zip),
                    coleta);
        } catch (IllegalArgumentException e) {
            throw new IOException("CGVN " + ano + " inválido: " + e.getMessage(), e);
        }
    }

    LoteVlmo lerVlmo(byte[] zip, int ano, Set<String> cnpjs, Instant coleta) throws IOException {
        var f = Formulario.VLMO;
        var indice = f.indice(ano);
        var consolidado = f.arquivo(LeitorVlmo.CONSOLIDADO, ano);
        var t = abrir(zip, nomes(indice, consolidado));
        try {
            return new LoteVlmo(
                    ano,
                    Indice.ler(f, indice, t.get(indice), cnpjs),
                    AgregadorVlmo.agrupar(LeitorVlmo.movimentos(consolidado, t.get(consolidado), cnpjs)),
                    fonte(f, ano),
                    CsvCvm.sha256(zip),
                    coleta);
        } catch (IllegalArgumentException e) {
            throw new IOException("VLMO " + ano + " inválido: " + e.getMessage(), e);
        }
    }

    LoteRecompra lerRecompra(byte[] zip, Set<String> cnpjs, Instant coleta) throws IOException {
        var t = abrir(zip, nomes(LeitorRecompra.PROGRAMAS, LeitorRecompra.QUANTIDADES));
        try {
            return new LoteRecompra(
                    LeitorRecompra.ler(t.get(LeitorRecompra.PROGRAMAS), t.get(LeitorRecompra.QUANTIDADES), cnpjs),
                    FONTE_RECOMPRA,
                    CsvCvm.sha256(zip),
                    coleta);
        } catch (IllegalArgumentException e) {
            throw new IOException("Recompras inválidas: " + e.getMessage(), e);
        }
    }
}
