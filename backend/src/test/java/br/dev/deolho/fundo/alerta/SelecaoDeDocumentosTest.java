package br.dev.deolho.fundo.alerta;

import static org.assertj.core.api.Assertions.assertThat;

import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import br.dev.deolho.fundo.fundosnet.OrigemFundosNet;
import java.net.URI;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SelecaoDeDocumentosTest {
    private static final ListaDeAcompanhamento.Origem ORIGEM = new ListaDeAcompanhamento.Origem(
            new OrigemFundosNet(OrigemFundosNet.Tipo.CERTIFICADO, "9082"), "02773542000122", "teste");

    private static ListaDeAcompanhamento.Codigo codigo(String codigo, String desde) {
        return new ListaDeAcompanhamento.Codigo(
                codigo,
                "teste",
                Set.of(ListaDeAcompanhamento.Criterio.VENCIDO_SEM_LIQUIDACAO_CONFIRMADA),
                URI.create("https://exemplo.invalid"),
                LocalDate.parse(desde),
                List.of(ORIGEM));
    }

    private static DocumentoListado doc(long id, String tipo, String entrega, String status) {
        return new DocumentoListado(id, "Categoria", tipo, null, null, OffsetDateTime.parse(entrega), 1, status, null);
    }

    @Test
    void soVersaoAtivaForaDaCdaEAPartirDoDesde() {
        var listados = List.of(
                doc(5, "", "2026-11-25T18:47-03:00", "AC"),
                doc(4, "", "2026-11-19T15:08-03:00", "IC"),
                doc(3, "", "2026-11-19T15:08-03:00", "CC"),
                doc(2, SelecaoDeDocumentos.TIPO_CDA, "2026-12-01T10:00-03:00", "AC"),
                doc(1, "", "2026-10-16T18:47-03:00", "AC"));
        var pendentes = SelecaoDeDocumentos.pendentes(listados, List.of(codigo("CRA022007KK", "2026-11-18")), Map.of());
        assertThat(pendentes).extracting(p -> p.documento().id()).containsExactly(5L);
        assertThat(pendentes.getFirst().codigos()).containsExactly("CRA022007KK");
    }

    @Test
    void oDesdeEhODiaEmBrasiliaEInclusivo() {
        // 18/11 00:30 em Brasília é 03:30 UTC; 17/11 23:30 em Brasília já é 18/11 em UTC e fica de fora
        var listados = List.of(doc(2, "", "2026-11-18T03:30Z", "AC"), doc(1, "", "2026-11-18T02:30Z", "AC"));
        var pendentes = SelecaoDeDocumentos.pendentes(listados, List.of(codigo("CRA022007KK", "2026-11-18")), Map.of());
        assertThat(pendentes).extracting(p -> p.documento().id()).containsExactly(2L);
    }

    @Test
    void parJaVerificadoNaoVoltaECodigoNovoSoNosDocumentosQueFaltam() {
        var listados = List.of(doc(9, "", "2026-12-01T10:00-03:00", "AC"), doc(8, "", "2026-11-20T10:00-03:00", "AC"));
        var codigos = List.of(codigo("CRA022007KK", "2026-11-18"), codigo("CRA023006BT", "2026-11-01"));
        var verificados = Map.of(9L, Set.of("CRA022007KK", "CRA023006BT"), 8L, Set.of("CRA022007KK"));

        var pendentes = SelecaoDeDocumentos.pendentes(listados, codigos, verificados);

        assertThat(pendentes).hasSize(1);
        assertThat(pendentes.getFirst().documento().id()).isEqualTo(8L);
        assertThat(pendentes.getFirst().codigos()).containsExactly("CRA023006BT");
    }

    @Test
    void filaVaiDoIdMaisAntigoAoMaisNovoComOsCodigosEmOrdem() {
        var listados = List.of(
                doc(30, "", "2026-12-01T10:00-03:00", "AC"),
                doc(10, "", "2026-12-03T10:00-03:00", "AC"),
                doc(20, "", "2026-12-02T10:00-03:00", "AC"));
        var codigos = List.of(codigo("CRB000000002", "2026-11-01"), codigo("CRA000000001", "2026-11-01"));
        var pendentes = SelecaoDeDocumentos.pendentes(listados, codigos, Map.of());
        assertThat(pendentes).extracting(p -> p.documento().id()).containsExactly(10L, 20L, 30L);
        assertThat(pendentes.getFirst().codigos()).containsExactly("CRA000000001", "CRB000000002");
    }

    @Test
    void semListadosNadaPendente() {
        assertThat(SelecaoDeDocumentos.pendentes(List.of(), List.of(codigo("CRA022007KK", "2026-11-18")), Map.of()))
                .isEmpty();
    }
}
