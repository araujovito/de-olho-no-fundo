package br.dev.deolho.fundo.lookthrough;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.lookthrough.Carteira;
import br.dev.deolho.fundo.carteira.lookthrough.Carteiras;
import br.dev.deolho.fundo.carteira.lookthrough.LeitorCarteiraInvestida;
import br.dev.deolho.fundo.carteira.lookthrough.ResultadoLookThrough.Motivo;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.time.YearMonth;
import java.util.*;

/**
 * As carteiras guardadas por {@link ArquivoLocalFundosNet}, lidas pelo {@link LeitorCarteiraInvestida}. Não vai à
 * rede: o que não está no diretório é "não coletado".
 *
 * <p>Por fundo e competência vale a CDA ativa de maior versão do manifesto. O motivo de uma falta sai da
 * listagem guardada: sem listagem, o fundo não foi coletado; com listagem e sem CDA ativa da competência, o fundo
 * não a divulgou; com a CDA listada e fora do manifesto, ela não foi baixada.
 */
public final class CarteirasEmDisco implements Carteiras {
    private final ArquivoLocalFundosNet arquivo;
    private final Map<String, List<Carteira>> porFundo = new HashMap<>();
    private final Map<String, String> ilegiveis = new HashMap<>();

    public CarteirasEmDisco(ArquivoLocalFundosNet arquivo) {
        this.arquivo = arquivo;
        var leitor = new LeitorCarteiraInvestida();
        var escolhidos = new TreeMap<String, ArquivoLocalFundosNet.Registro>();
        for (var r : arquivo.registros()) {
            if (!ArquivoLocalFundosNet.TIPO_CDA.equals(r.tipo()) || !"AC".equals(r.status())) continue;
            escolhidos.merge(chave(r.cnpj(), r.competencia()), r, (a, b) -> a.versao() >= b.versao() ? a : b);
        }
        for (var r : escolhidos.values()) {
            try {
                var carteira = leitor.ler(Files.readAllBytes(arquivo.caminho(r)), "Fundos.NET id " + r.id());
                if (!carteira.cnpj().equals(r.cnpj()))
                    throw new DocumentoRecusado(
                            "Fundos.NET id " + r.id(),
                            "a CDA declara o fundo " + carteira.cnpj() + ", listada para " + r.cnpj());
                if (!carteira.competencia().equals(r.competencia()))
                    throw new DocumentoRecusado(
                            "Fundos.NET id " + r.id(),
                            "a CDA declara a competência " + carteira.competencia() + ", listada como "
                                    + r.competencia());
                porFundo.computeIfAbsent(r.cnpj(), k -> new ArrayList<>()).add(carteira);
            } catch (DocumentoRecusado e) {
                ilegiveis.put(chave(r.cnpj(), r.competencia()), e.getMessage());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    private static String chave(String cnpj, YearMonth competencia) {
        return cnpj + "@" + competencia;
    }

    @Override
    public List<Carteira> doFundo(String cnpj) {
        return porFundo.getOrDefault(cnpj, List.of());
    }

    @Override
    public Falta motivoDaFalta(String cnpj, YearMonth competencia) {
        var ilegivel = ilegiveis.get(chave(cnpj, competencia));
        if (ilegivel != null) return new Falta(Motivo.CDA_ILEGIVEL, ilegivel);
        if (!Files.exists(arquivo.raiz().resolve("listagens").resolve(cnpj + ".tsv")))
            return new Falta(
                    Motivo.NAO_COLETADO, cnpj + " fora da coleta (abaixo do valor mínimo ou do último nível coletado)");
        try {
            var documentos = arquivo.documentos(cnpj);
            if (documentos.isEmpty())
                return new Falta(
                        Motivo.CARTEIRA_NAO_DIVULGADA,
                        "o Fundos.NET não lista nenhum documento de " + cnpj
                                + " (fundo fora do Fundos.NET; a carteira, se houver, não está nesta fonte)");
            var cda = ArquivoLocalFundosNet.cdaAtiva(documentos, competencia);
            if (cda.isPresent())
                return new Falta(Motivo.NAO_COLETADO, "CDA id " + cda.get().id() + " listada e não baixada");
            return new Falta(
                    Motivo.CARTEIRA_NAO_DIVULGADA,
                    "a listagem guardada de " + cnpj + " não tem CDA ativa de " + competencia);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    /** A carteira do fundo na competência, se estiver guardada e legível. */
    public Optional<Carteira> carteira(String cnpj, YearMonth competencia) {
        return doFundo(cnpj).stream()
                .filter(c -> c.competencia().equals(competencia))
                .findFirst();
    }
}
