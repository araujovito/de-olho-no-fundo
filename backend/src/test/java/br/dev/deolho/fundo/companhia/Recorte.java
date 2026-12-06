package br.dev.deolho.fundo.companhia;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/** Os recortes reais da CVM em src/test/resources/cvm-cia (ver o README de lá), já decodificados. */
final class Recorte {
    static final String PETROBRAS = "33000167000101";
    static final String BRADESCO = "60746948000112";
    static final String IRB = "33376989000191";
    static final String TIM = "02421421000111";
    static final String BELORA = "52805925000103";
    static final String BANESE = "13009717000146";
    static final String AERIS = "12528708000107";
    static final Set<String> UNIVERSO = Set.of(PETROBRAS, BRADESCO, IRB, TIM, BELORA, BANESE, AERIS);

    private Recorte() {}

    static String texto(String nome) {
        try (var in = Recorte.class.getResourceAsStream("/cvm-cia/" + nome)) {
            return new String(Objects.requireNonNull(in, nome).readAllBytes(), Charset.forName("windows-1252"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** As seis demonstrações do ano, filtradas para o universo do recorte. */
    static List<LinhaDfp> linhas(int ano) {
        return Stream.of(Demonstracao.values())
                .flatMap(d -> Stream.of(Base.values()).flatMap(b -> {
                    var nome = d.arquivo(b, ano);
                    return LeitorDfp.lerDemonstracao(nome, texto(nome), d, b, UNIVERSO).stream();
                }))
                .toList();
    }

    static CamadaLarga camada(int ano, String cnpj) {
        var linhas = linhas(ano).stream().filter(l -> l.cnpj().equals(cnpj)).toList();
        var primeira = linhas.getFirst();
        return ExtratorCamadaLarga.extrair(
                cnpj,
                primeira.dataReferencia(),
                primeira.versao(),
                linhas.stream().filter(l -> l.base() == Base.CONSOLIDADO).toList(),
                linhas.stream().filter(l -> l.base() == Base.INDIVIDUAL).toList());
    }

    /** As seis demonstrações do ITR do ano, filtradas para o universo do recorte. */
    static List<LinhaDfp> linhasItr(int ano) {
        return Stream.of(Demonstracao.values())
                .flatMap(d -> Stream.of(Base.values()).flatMap(b -> {
                    var nome = Formulario.ITR.arquivo(d, b, ano);
                    return LeitorDfp.lerDemonstracao(Formulario.ITR, nome, texto(nome), d, b, UNIVERSO).stream();
                }))
                .toList();
    }

    static CamadaTrimestral trimestre(String cnpj, LocalDate referencia) {
        var linhas = linhasItr(referencia.getYear()).stream()
                .filter(l -> l.cnpj().equals(cnpj) && l.dataReferencia().equals(referencia))
                .toList();
        return ExtratorTrimestre.extrair(
                cnpj,
                referencia,
                linhas.getFirst().versao(),
                linhas.stream().filter(l -> l.base() == Base.CONSOLIDADO).toList(),
                linhas.stream().filter(l -> l.base() == Base.INDIVIDUAL).toList());
    }
}
