package br.dev.deolho.fundo.alerta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.dev.deolho.fundo.fundosnet.ArquivoBaixado;
import br.dev.deolho.fundo.fundosnet.ClienteFundosNet;
import br.dev.deolho.fundo.fundosnet.DocumentoListado;
import br.dev.deolho.fundo.fundosnet.Formato;
import br.dev.deolho.fundo.fundosnet.OrigemFundosNet;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CoberturaDaRodadaTest {
    private static final String CODIGO = "CRA999999ZZ";
    private static final OrigemFundosNet FUNDO = OrigemFundosNet.fundo("11111111000111");
    private static final OrigemFundosNet EMISSORA =
            new OrigemFundosNet(OrigemFundosNet.Tipo.EMISSORA, "22222222000122");
    private static final OrigemFundosNet CERTIFICADO = new OrigemFundosNet(OrigemFundosNet.Tipo.CERTIFICADO, "777");
    private static final OffsetDateTime ENTREGA = OffsetDateTime.parse("2026-12-20T10:00-03:00");

    private static ListaDeAcompanhamento.Origem origem(OrigemFundosNet origem) {
        return new ListaDeAcompanhamento.Origem(origem, null, "Fonte fictícia");
    }

    private static DocumentoListado doc(long id) {
        return new DocumentoListado(id, "Comunicado", "", null, null, ENTREGA, 1, "AC", null);
    }

    private static ArquivoBaixado arquivo(long id, Formato formato, String conteudo) {
        return new ArquivoBaixado(
                id,
                URI.create("https://exemplo.invalid/" + id),
                conteudo.getBytes(StandardCharsets.UTF_8),
                formato,
                "hash-ficticio",
                Instant.EPOCH);
    }

    @Test
    void alertaValidoNaoOcultaListagemFalhaPdfIlegivelOuLimiteEProximoCicloContinuaParcial() throws Exception {
        var cliente = mock(ClienteFundosNet.class);
        var gravados = mock(AlertasGravados.class);
        var lista = new ListaDeAcompanhamento(
                "critério fictício",
                List.of(new ListaDeAcompanhamento.Codigo(
                        CODIGO,
                        "Emissão fictícia",
                        Set.of(ListaDeAcompanhamento.Criterio.VENCIDO_SEM_LIQUIDACAO_CONFIRMADA),
                        URI.create("https://exemplo.invalid/fonte"),
                        LocalDate.parse("2026-12-01"),
                        List.of(origem(FUNDO), origem(EMISSORA), origem(CERTIFICADO)))));
        var verificador =
                new VerificadorDeAlertas(cliente, gravados, lista, new ConfiguracaoAlertas.Propriedades(null, 2));
        var ilegivel = new HashSet<Long>();
        var verificados = new HashMap<Long, Set<String>>();
        when(gravados.verificados(anyCollection())).thenAnswer(call -> {
            var ids = call.<Collection<Long>>getArgument(0);
            var resultado = new HashMap<Long, Set<String>>();
            for (var id : ids) if (verificados.containsKey(id)) resultado.put(id, Set.copyOf(verificados.get(id)));
            return resultado;
        });
        when(gravados.ilegivel(anyLong())).thenAnswer(call -> ilegivel.contains(call.<Long>getArgument(0)));
        when(gravados.texto(anyLong())).thenReturn(Optional.empty());
        doAnswer(call -> {
                    ilegivel.add(call.<DocumentoListado>getArgument(1).id());
                    return null;
                })
                .when(gravados)
                .gravarIlegivel(any(), any(), any(), anyString());
        when(gravados.gravarVerificacao(anyLong(), anyString(), any(), any())).thenAnswer(call -> verificados
                .computeIfAbsent(call.<Long>getArgument(0), id -> new HashSet<>())
                .add(call.<String>getArgument(1)));

        when(cliente.listar(FUNDO)).thenReturn(List.of(doc(101), doc(102), doc(103)));
        when(cliente.listar(EMISSORA)).thenReturn(List.of());
        when(cliente.listar(CERTIFICADO))
                .thenThrow(new IOException("listagem indisponível"))
                .thenReturn(List.of());
        when(cliente.baixar(101)).thenReturn(arquivo(101, Formato.PDF, "%PDF-inválido"));
        when(cliente.baixar(102)).thenReturn(arquivo(102, Formato.XML, "<titulo>" + CODIGO + "</titulo>"));
        when(cliente.baixar(103)).thenReturn(arquivo(103, Formato.XML, "<titulo>sem menção</titulo>"));

        var a = verificador.verificar();
        assertThat(a.origens()).isEqualTo(3);
        assertThat(a.origensListadas()).isEqualTo(2);
        assertThat(a.alertasNovos()).isEqualTo(1);
        assertThat(a.adiados()).isEqualTo(1);
        assertThat(a.falhas()).isEqualTo(2);
        assertThat(a.pendenciasConhecidas()).isEqualTo(2);
        assertThat(a.coberturaParcial()).isTrue();

        var b = verificador.verificar();
        assertThat(b.origensListadas()).isEqualTo(3);
        assertThat(b.alertasNovos()).isZero();
        assertThat(b.falhas()).isZero();
        assertThat(b.ilegiveis()).isEqualTo(1);
        assertThat(b.pendenciasConhecidas()).isEqualTo(1);
        assertThat(b.coberturaParcial()).isTrue();
        verify(cliente, times(1)).baixar(101);

        // Simula revisão manual que autoriza retentar o documento após obter os bytes legíveis.
        ilegivel.remove(101L);
        when(cliente.baixar(101)).thenReturn(arquivo(101, Formato.XML, "<titulo>sem menção</titulo>"));
        var c = verificador.verificar();
        assertThat(c.origensListadas()).isEqualTo(3);
        assertThat(c.falhas()).isZero();
        assertThat(c.pendenciasConhecidas()).isZero();
        assertThat(c.coberturaParcial()).isFalse();
        assertThat(verificador.verificar().coberturaParcial()).isFalse();
    }

    @Test
    void limiteSemErroNovoAindaDeixaCoberturaParcial() {
        var resumo = new VerificadorDeAlertas.Resumo(3, 4, 4, 2, 0, 2, 0, 0, 2, 1, 0, 3);
        assertThat(resumo.comFalhas()).isFalse();
        assertThat(resumo.pendenciasConhecidas()).isEqualTo(2);
        assertThat(resumo.coberturaParcial()).isTrue();
    }
}
