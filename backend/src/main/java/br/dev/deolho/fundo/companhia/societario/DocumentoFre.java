package br.dev.deolho.fundo.companhia.societario;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Um FRE com conteúdo: a entrega do índice e as linhas das cinco tabelas que vieram para o seu {@code idDocumento}.
 * Como os CSVs só trazem a versão mais recente de cada companhia e ano, versões anteriores são entregas sem
 * documento, a menos que uma importação anterior as tenha guardado.
 */
public record DocumentoFre(
        EntregaFre entrega,
        List<ParticipacaoDeclarada> participacoes,
        List<PosicaoAcionaria> posicoes,
        List<CapitalSocial> capitais,
        List<CapitalSocial.Classe> classes,
        DistribuicaoCapital distribuicao,
        int linhasAbaixoDePessoaFisica) {

    public DocumentoFre {
        participacoes = List.copyOf(participacoes);
        posicoes = List.copyOf(posicoes);
        capitais = List.copyOf(capitais);
        classes = List.copyOf(classes);
    }

    /**
     * O que decide se uma reimportação do mesmo documento é igual ou conflitante. Arquivo e linha ficam de fora: a CVM
     * regera o ZIP do ano e as linhas mudam de lugar sem o documento mudar. A ordem das linhas também não conta.
     */
    public String conteudo() {
        return Stream.of(
                        "E|" + entrega.cnpj() + "|" + entrega.dataReferencia() + "|" + entrega.versao() + "|"
                                + entrega.idDocumento() + "|" + entrega.dataEntrega() + "|" + entrega.link(),
                        juntar("P", participacoes.stream().map(ParticipacaoDeclarada::conteudo)),
                        juntar("A", posicoes.stream().map(PosicaoAcionaria::conteudo)),
                        juntar("C", capitais.stream().map(CapitalSocial::conteudo)),
                        juntar("K", classes.stream().map(CapitalSocial.Classe::conteudo)),
                        "D|" + (distribuicao == null ? "null" : distribuicao.conteudo()),
                        "F|" + linhasAbaixoDePessoaFisica)
                .collect(Collectors.joining("\n"));
    }

    private static String juntar(String prefixo, Stream<String> linhas) {
        return linhas.sorted(Comparator.naturalOrder())
                .map(l -> prefixo + "|" + l)
                .collect(Collectors.joining("\n"));
    }
}
