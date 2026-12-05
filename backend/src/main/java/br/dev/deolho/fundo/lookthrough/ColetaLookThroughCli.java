package br.dev.deolho.fundo.lookthrough;

import br.dev.deolho.fundo.carteira.lookthrough.LeitorCarteiraInvestida;
import br.dev.deolho.fundo.carteira.lookthrough.LookThrough;
import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.ClienteFundosNet;
import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import br.dev.deolho.fundo.fundosnet.PropriedadesFundosNet;
import br.dev.deolho.fundo.fundosnet.Tempo;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.Duration;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import org.springframework.util.unit.DataSize;

/**
 * Linha de comando da coleta para o <i>look-through</i>, sem Spring e sem banco. Usa o mesmo
 * {@code ClienteFundosNet} do coletor da Fase 2, com os padrões de ritmo de {@code docs/fontes.md}.
 *
 * <pre>
 * cdas    DIR CNPJ_RAIZ AAAA-MM[,AAAA-MM...] NIVEIS VALOR_MINIMO   CDAs da raiz e dos fundos investidos
 * listar  DIR CNPJ                                                 listagem (guardada) de um fundo
 * baixar  DIR CNPJ ID [ID...]                                      documentos da listagem do fundo, por id
 * </pre>
 *
 * Como reproduzir: {@code docs/lookthrough.md}.
 */
public final class ColetaLookThroughCli {
    private ColetaLookThroughCli() {}

    public static void main(String[] args) throws IOException, InterruptedException {
        if (args.length < 3) {
            System.err.println(
                    "uso: cdas DIR CNPJ AAAA-MM[,...] NIVEIS VALOR_MINIMO | listar DIR CNPJ | baixar DIR CNPJ ID...");
            System.exit(2);
        }
        var arquivo = new ArquivoLocalFundosNet(Path.of(args[1]), fonteReal());
        var cnpj = args[2];
        switch (args[0]) {
            case "cdas" -> {
                var competencias =
                        Arrays.stream(args[3].split(",")).map(YearMonth::parse).toList();
                var resumo = new ColetorLookThrough(arquivo, new LeitorCarteiraInvestida(), System.out::println)
                        .coletar(
                                cnpj,
                                competencias,
                                Integer.parseInt(args[4]),
                                new BigDecimal(args[5]),
                                LookThrough.Parametros.PADRAO.toleranciaSaldoPl());
                System.out.println("CDAs por fundo: " + resumo.cdas());
                System.out.println("Sem CDA ativa: " + resumo.semCda());
                System.out.println("Abaixo do mínimo: " + resumo.abaixoDoMinimo());
                System.out.println("Downloads: " + resumo.downloads() + "; listagens: " + resumo.listagens());
            }
            case "listar" -> {
                for (var d : arquivo.documentos(cnpj))
                    System.out.println(d.id() + "\t" + d.categoria() + "\t" + d.tipo() + "\t" + d.dataReferenciaTexto()
                            + "\t" + d.dataEntrega() + "\tv" + d.versao() + "\t" + d.status());
            }
            case "baixar" -> {
                var documentos = arquivo.documentos(cnpj);
                for (var id : List.of(args).subList(3, args.length)) {
                    var documento = documentos.stream()
                            .filter(d -> d.id() == Long.parseLong(id))
                            .findFirst()
                            .orElseThrow(() ->
                                    new IllegalArgumentException("id " + id + " não está na listagem de " + cnpj));
                    var r = arquivo.guardar(cnpj, documento);
                    System.out.println(r.id() + "\t" + r.tipo() + "\t" + r.dataReferencia() + "\t" + r.arquivo() + "\t"
                            + r.sha256());
                }
            }
            default -> throw new IllegalArgumentException("comando desconhecido: " + args[0]);
        }
    }

    private static ArquivoLocalFundosNet.Fonte fonteReal() {
        // Os mesmos padrões de PropriedadesFundosNet (@DefaultValue), aqui sem o Spring para ligá-los
        var propriedades = new PropriedadesFundosNet(
                URI.create("https://fnet.bmfbovespa.com.br/fnet"),
                Duration.ofMillis(1500),
                4,
                Duration.ofSeconds(2),
                100,
                Duration.ofSeconds(60),
                DataSize.ofMegabytes(20));
        var http = HttpClient.newBuilder()
                .connectTimeout(propriedades.timeout())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        var cliente = new ClienteFundosNet(propriedades, http, Tempo.SISTEMA);
        return new ArquivoLocalFundosNet.Fonte() {
            @Override
            public List<DocumentoListado> listar(String cnpj) throws IOException, InterruptedException {
                return cliente.listar(cnpj);
            }

            @Override
            public ArquivoBaixado baixar(long id) throws IOException, InterruptedException {
                return cliente.baixar(id);
            }
        };
    }
}
