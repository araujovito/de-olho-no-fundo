package br.dev.deolho.fundo.dossie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class InformeMensalTest {
    private static InformeMensal informe(long id) {
        return InformeMensal.ler(Recortes.devedores(id + ".xml"));
    }

    private static InformeMensal xml(String corpo) {
        return InformeMensal.ler(("<?xml version=\"1.0\"?><InformeMensalCRA>" + corpo + "</InformeMensalCRA>")
                .getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void agroNorteTemDuasSeriesEOVencidoNaoPagoEhDaEmissao() {
        var i = informe(1394582);
        assertThat(i.competencia()).isEqualTo(LocalDate.of(2026, 10, 31));
        assertThat(i.series()).extracting(InformeMensal.Serie::codigo).containsExactly("CRA0230060P", "CRA0230060Q");
        assertThat(i.serie("CRA0230060P").situacao()).isEqualTo("Adimplente");
        assertThat(i.serie("CRA0230060P").vencimento()).isEqualTo(LocalDate.of(2029, 1, 24));
        assertThat(i.direitosCreditoriosVencidosNaoPagos()).isEqualByComparingTo("90481279.17");
        assertThat(i.valorParcelasEmAtraso()).isEqualByComparingTo("0");
        assertThat(i.trecho("CRA0230060P"))
                .isEqualTo("<CodigoNegociacaoMercadoSec>CRA0230060P</CodigoNegociacaoMercadoSec> … <Situacao>Adimplente"
                        + "</Situacao> … <DirCredVencidosNaoPagos>90481279.17</DirCredVencidosNaoPagos>");
        assertThat(i.notaSeries())
                .isEqualTo("O Informe cobre 2 séries (CRA0230060P, CRA0230060Q); os campos de direitos creditórios são"
                        + " da emissão inteira, não só da série do fundo.");
    }

    @Test
    void copagriEmAtrasoComUmaSerieSemNotaNemVencidoNoTrecho() {
        var i = informe(1396708);
        assertThat(i.serie("CRA022007KK").situacao()).isEqualTo("Em atraso");
        assertThat(i.trecho("CRA022007KK"))
                .isEqualTo("<CodigoNegociacaoMercadoSec>CRA022007KK</CodigoNegociacaoMercadoSec> … <Situacao>Em atraso"
                        + "</Situacao>");
        assertThat(i.notaSeries()).isNull();
        assertThatThrownBy(() -> i.serie("CRA0000000X")).hasMessageContaining("sem a série CRA0000000X");
    }

    @Test
    void camposAusentesFicamNulos() {
        var i = xml("<Competencia>2026-10-31</Competencia><Series><Serie><CodigoNegociacaoMercadoSec>A</"
                + "CodigoNegociacaoMercadoSec><Situacao>Adimplente</Situacao></Serie></Series><DetalhesSeries><Serie>"
                + "<NumeroSerie>1</NumeroSerie></Serie></DetalhesSeries><DirCredVencidosNaoPagos> </"
                + "DirCredVencidosNaoPagos>");
        assertThat(i.series()).hasSize(1);
        assertThat(i.serie("A").vencimento()).isNull();
        assertThat(i.direitosCreditoriosVencidosNaoPagos()).isNull();
        assertThat(i.valorParcelasEmAtraso()).isNull();
        assertThat(i.trecho("A")).doesNotContain("DirCred");
        assertThat(InformeMensal.positivo(null)).isFalse();
        assertThat(InformeMensal.positivo(BigDecimal.ZERO)).isFalse();
        assertThat(InformeMensal.positivo(new BigDecimal("0.01"))).isTrue();
    }

    @Test
    void recusaInformeSemCompetenciaSemSerieOuIlegivel() {
        assertThatThrownBy(() -> xml("<Series/>")).hasMessageContaining("sem <Competencia>");
        assertThatThrownBy(() -> xml("<Competencia>2026-10-31</Competencia><Serie><Situacao>X</Situacao></Serie>"))
                .hasMessageContaining("sem série");
        assertThatThrownBy(() -> InformeMensal.ler("<a>".getBytes(StandardCharsets.UTF_8)))
                .hasMessageContaining("ilegível");
        assertThatThrownBy(() -> InformeMensal.ler(
                        "<!DOCTYPE a [<!ENTITY x \"y\">]><a>&x;</a>".getBytes(StandardCharsets.UTF_8)))
                .hasMessageContaining("ilegível");
    }
}
