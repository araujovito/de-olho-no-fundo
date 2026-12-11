package br.dev.deolho.fundo;

import br.dev.deolho.fundo.companhia.societario.CamadaFunda;
import br.dev.deolho.fundo.companhia.societario.DocumentoFre;
import br.dev.deolho.fundo.companhia.societario.EntregaFre;
import br.dev.deolho.fundo.companhia.societario.LeitorFre;
import br.dev.deolho.fundo.companhia.societario.MontagemFre;
import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Lê o ZIP anual do FRE da CVM ({@code fre_cia_aberta_AAAA.zip}) e entrega as entregas do índice e os documentos com
 * conteúdo da cadeia societária. Aqui ficam o ZIP, os limites e a decodificação; a leitura das colunas, a regra de
 * pessoa física e a montagem por documento estão em {@code companhia.societario}.
 *
 * <p>Quem entra: as companhias do universo e a camada funda Itaúsa, que é lida do próprio arquivo (a Itaúsa e as
 * sociedades com CNPJ em que ela declara participação naquele ano).
 */
@Component
class FreCvm {
    /** Em dez/2026 o maior ZIP (2025) tinha 8,5 MB comprimido; o maior CSV usado (posição acionária), 7,6 MB. */
    static final int LIMITE_ZIP = 64 * 1024 * 1024;
    /** O ZIP expandido inteiro (todas as 38 tabelas) passava pouco de 60 MB. */
    static final int LIMITE_EXPANDIDO = 1024 * 1024 * 1024;

    record LoteFre(
            int ano,
            List<EntregaFre> entregas,
            List<DocumentoFre> documentos,
            List<MontagemFre.Recusa> recusas,
            Set<String> universo,
            Set<String> camadaFunda,
            URI fonte,
            String sha256,
            Instant coleta) {}

    static URI fonte(int ano) {
        return URI.create("https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/FRE/DADOS/fre_cia_aberta_" + ano + ".zip");
    }

    LoteFre ler(byte[] zip, int ano, Set<String> universo, Instant coleta) throws IOException {
        if (zip.length > LIMITE_ZIP) throw new IOException("ZIP acima do limite");
        var nomes = new HashSet<String>();
        nomes.add(LeitorFre.indice(ano));
        for (var t : LeitorFre.TABELAS) nomes.add(LeitorFre.arquivo(t, ano));
        var entradas = CsvCvm.entradas(zip, nomes, LIMITE_EXPANDIDO);
        for (var n : nomes) if (!entradas.containsKey(n)) throw new IOException("CSV não localizado: " + n);
        try {
            var participacoesNome = LeitorFre.arquivo("participacao_sociedade", ano);
            var participacoesTexto = CsvCvm.texto(entradas.get(participacoesNome));
            var daItausa = new LeitorFre.Leitura();
            LeitorFre.lerParticipacoes(daItausa, participacoesNome, participacoesTexto, Set.of(CamadaFunda.ITAUSA));
            var camadaFunda = CamadaFunda.cnpjs(daItausa.participacoes());
            var cnpjs = new HashSet<>(universo);
            cnpjs.addAll(camadaFunda);

            var entregas = LeitorFre.lerIndice(
                    LeitorFre.indice(ano), CsvCvm.texto(entradas.get(LeitorFre.indice(ano))), cnpjs);
            var leitura = new LeitorFre.Leitura();
            LeitorFre.lerParticipacoes(leitura, participacoesNome, participacoesTexto, cnpjs);
            var posicao = LeitorFre.arquivo("posicao_acionaria", ano);
            LeitorFre.lerPosicoes(leitura, posicao, CsvCvm.texto(entradas.get(posicao)), cnpjs);
            var capital = LeitorFre.arquivo("capital_social", ano);
            LeitorFre.lerCapitais(leitura, capital, CsvCvm.texto(entradas.get(capital)), cnpjs);
            var classe = LeitorFre.arquivo("capital_social_classe_acao", ano);
            LeitorFre.lerClasses(leitura, classe, CsvCvm.texto(entradas.get(classe)), cnpjs);
            var distribuicao = LeitorFre.arquivo("distribuicao_capital", ano);
            LeitorFre.lerDistribuicoes(leitura, distribuicao, CsvCvm.texto(entradas.get(distribuicao)), cnpjs);
            var m = MontagemFre.montar(entregas, leitura);
            return new LoteFre(
                    ano,
                    m.entregas(),
                    m.documentos(),
                    m.recusas(),
                    Set.copyOf(universo),
                    camadaFunda,
                    fonte(ano),
                    CsvCvm.sha256(zip),
                    coleta);
        } catch (IllegalArgumentException e) {
            throw new IOException("FRE " + ano + " inválido: " + e.getMessage(), e);
        }
    }
}
