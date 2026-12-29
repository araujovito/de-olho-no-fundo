package br.dev.deolho.fundo;

import static br.dev.deolho.fundo.RadarCreditoFiiPapel.*;
import static org.assertj.core.api.Assertions.*;

import br.dev.deolho.fundo.InformeCriCvm.Tipo;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

class RadarCreditoFiiPapelTest {
    static final String CODIGO = "26A1234567", CNPJ = "02773542000122";
    static final String CRA = "CRA020001P7";
    static final LocalDate MES = LocalDate.parse("2026-09-01");
    static final Instant COLETA = Instant.parse("2026-12-28T18:00:00Z");
    static final BigDecimal Z = BigDecimal.ZERO, UM = BigDecimal.ONE;

    static byte[] zip(boolean duplicado, boolean orfao) throws Exception {
        String h = "CNPJ_Emissora;Codigo_Identificacao_Certificado;Data_Referencia;Versao;";
        String k = CNPJ + ";TESTE;2026-09-01;";
        return SerieFiiAmostra.zip(Map.of(
                InformeCriCvm.arquivo("geral", 2026),
                        bytes(h + "Data_Entrega;Numero_Emissao\n" + k + "1;2026-10-01;2\n" + k + "2;2026-11-01;2\n"
                                + (duplicado ? k + "2;2026-11-01;2\n" : "")),
                InformeCriCvm.arquivo("classe", 2026),
                        bytes(h + "Codigo_CETIP;Codigo_ISIN;Numero_Serie;Classe;Situacao\n" + k
                                + "1;26B1234567;ISIN-ANTIGO;1;Sênior;Adimplente\n" + k + (orfao ? "3" : "2") + ";"
                                + CODIGO + ";ISIN-TESTE;1;Sênior;Em atraso\n"),
                InformeCriCvm.arquivo("ativo_passivo", 2026),
                        bytes(h
                                + "Creditos;Creditos_A_Vencer_Sem_Parcelas_Atraso;Creditos_A_Vencer_Com_Parcelas_Atraso;Creditos_Vencidos;Reducao_Valor_Recuperacao\n"
                                + k + "2;100;80;15;5;2\n"),
                InformeCriCvm.arquivo("creditos", 2026), bytes(h + "Parcelas_Atraso;Nao_Pagos\n" + k + "2;10;5\n")));
    }

    static byte[] zipCra() throws Exception {
        String h = "CNPJ_Emissora;Codigo_Identificacao_Certificado;Data_Referencia;Versao;";
        String k = CNPJ + ";TESTE-CRA;2026-09-01;1;";
        return SerieFiiAmostra.zip(Map.of(
                Tipo.CRA.arquivo("geral", 2026), bytes(h + "Data_Entrega;Numero_Emissao\n" + k + "2026-10-01;10\n"),
                Tipo.CRA.arquivo("classe", 2026),
                        bytes(h + "Codigo_CETIP;Codigo_ISIN;Numero_Serie;Classe;Situacao\n" + k + CRA
                                + ";ISIN-TESTE;1;Sênior;Em atraso\n"),
                Tipo.CRA.arquivo("ativo_passivo", 2026),
                        bytes(h
                                + "Direitos_Creditorios;Creditos_A_Vencer_Sem_Parcelas_Atraso;Creditos_A_Vencer_Com_Parcelas_Atraso;Creditos_Vencidos;Reducao_Valor_Recuperacao\n"
                                + k + "100;80;15;5;2\n"),
                Tipo.CRA.arquivo("direitos_creditorios", 2026),
                        bytes(h + "Parcelas_Atraso;Nao_Pagos\n" + k + "10;5\n")));
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void selecionaUnicamenteVersaoGeralVigente() throws Exception {
        var lote = new InformeCriCvm().ler(zip(false, false), MES, COLETA);
        assertThat(lote.emissoes()).hasSize(1);
        assertThat(lote.emissoes().getFirst().geral().versao()).isEqualTo(2);
        assertThat(lote.classes()).extracting(InformeCriCvm.Classe::codigo).containsExactly(CODIGO);
        assertThat(lote.classes().getFirst().registro()).isEqualTo(3);
        assertThat(lote.emissoes().getFirst().ativoPassivo().vencidos()).isEqualByComparingTo("5");
        assertThat(lote.emissoes().getFirst().creditos().naoPagos()).isEqualByComparingTo("5");
        assertThatThrownBy(() -> new InformeCriCvm().ler(zip(true, false), MES, COLETA))
                .hasMessageContaining("duplicada");
        assertThatThrownBy(() -> new InformeCriCvm().ler(zip(false, true), MES, COLETA))
                .hasMessageContaining("mesma versão");
        assertThatThrownBy(() -> new InformeCriCvm().ler(zip(false, false), MES.plusMonths(1), COLETA))
                .hasMessageContaining("sem documentos");
    }

    @Test
    void preservaSeparacaoDeEscoposEAusenciaDeDados() {
        assertThat(estadoClasse("Em atraso")).isEqualTo(EstadoClasse.EM_ATRASO_DECLARADO);
        assertThat(estadoClasse("Adimplente")).isEqualTo(EstadoClasse.ADIMPLENTE_DECLARADO);
        assertThat(estadoClasse(null)).isEqualTo(EstadoClasse.NAO_VERIFICADO);
        assertThat(estadoLastro(UM.add(UM), UM, UM, Z, UM, Z)).isEqualTo(EstadoLastro.SINAL_DECLARADO);
        assertThat(estadoLastro(UM, UM, Z, Z, UM, Z)).isEqualTo(EstadoLastro.NAO_VERIFICADO_DIVERGENCIA);
        assertThat(estadoLastro(UM, UM, Z, Z, Z, Z)).isEqualTo(EstadoLastro.SEM_SINAL_NOS_CAMPOS);
        assertThat(estadoLastro(UM, UM, UM, Z, UM, Z)).isEqualTo(EstadoLastro.NAO_VERIFICADO_DIVERGENCIA);
        assertThat(estadoLastro(Z, Z, Z, Z, Z, Z)).isEqualTo(EstadoLastro.NAO_VERIFICADO);
        assertThat(estadoLastro(UM, UM, null, Z, Z, Z)).isEqualTo(EstadoLastro.NAO_VERIFICADO);
        assertThat(estadoLastro(UM, UM, UM.negate(), Z, Z, Z)).isEqualTo(EstadoLastro.NAO_VERIFICADO);
    }

    @Test
    void exigeCodigoDiretoEIdentidadeCompletaSemEscolherEntreColisoes() {
        var e = new Evidencia(CNPJ, "TESTE", "2", "1", 2, MES, 2, null, null);
        var r = new Registro(CODIGO, e);
        var map = Map.of(CODIGO, List.of(r));
        var a = new Ativo(1, 2, CODIGO, "CRI", "Emissor - " + CODIGO, CNPJ, "02", "1", UM);
        assertThat(associar(a, Tipo.CRI, true, map).vinculo()).isEqualTo(Vinculo.CONFIRMADO_CODIGO_CHAVE);
        assertThat(associar(a, Tipo.CRI, false, map).vinculo()).isEqualTo(Vinculo.SEM_LOTE_CRI);
        assertThat(associar(a, Tipo.CRI, true, Map.of()).vinculo()).isEqualTo(Vinculo.SEM_REGISTRO_CRI);
        assertThat(associar(a, Tipo.CRI, true, Map.of(CODIGO, List.of(r, r))).vinculo())
                .isEqualTo(Vinculo.CODIGO_AMBIGUO);
        assertThat(associar(new Ativo(1, 2, CODIGO, "CRI", "Emissor", CNPJ, "2", "1", UM), Tipo.CRI, true, map)
                        .vinculo())
                .isEqualTo(Vinculo.SEM_CODIGO_DIRETO);
        assertThat(associar(
                                new Ativo(1, 2, CODIGO, "CRI", "Emissor " + CODIGO, CNPJ, "2", "0", UM),
                                Tipo.CRI,
                                true,
                                map)
                        .vinculo())
                .isEqualTo(Vinculo.IDENTIDADE_DIVERGENTE);
        assertThat(associar(
                                new Ativo(1, 2, CODIGO, "CRI", "Emissor " + CODIGO, "00000000000000", "2", "1", UM),
                                Tipo.CRI,
                                true,
                                map)
                        .evidencia())
                .isNull();
    }

    @Test
    void preservaUniversoEFormatoDeCra() throws Exception {
        var lote = new InformeCriCvm().ler(Tipo.CRA, zipCra(), MES, COLETA);
        assertThat(lote.tipo()).isEqualTo(Tipo.CRA);
        assertThat(lote.fonte()).isEqualTo(Tipo.CRA.fonte(2026));
        assertThat(lote.emissoes().getFirst().ativoPassivo().creditos()).isEqualByComparingTo("100");
        assertThat(lote.emissoes().getFirst().creditos().naoPagos()).isEqualByComparingTo("5");
        assertThatThrownBy(() -> new InformeCriCvm().ler(Tipo.CRI, zipCra(), MES, COLETA))
                .hasMessageContaining("Faltam CSVs");
        assertThatThrownBy(() -> new InformeCriCvm().ler(Tipo.CRA, zip(false, false), MES, COLETA))
                .hasMessageContaining("Faltam CSVs");

        var a = new Ativo(1, 2, CRA, "CRI/CRA", "Emissor - " + CRA, CNPJ, "10", "1", UM);
        var b = new Ativo(1, 2, CRA, "CRI", "Emissor - " + CRA, CNPJ, "10", "1", UM);
        var e = new Evidencia(CNPJ, "CRA-TESTE", "10", "1", 1, MES, 2, null, null);
        var r = new Registro(CRA, e);
        var map = Map.of(CRA, List.of(r));
        assertThat(associar(a, Tipo.CRA, true, map).tipoInforme()).isEqualTo(Tipo.CRA);
        assertThat(associar(a, Tipo.CRA, false, map).vinculo()).isEqualTo(Vinculo.SEM_LOTE_CRA);
        assertThat(associar(a, Tipo.CRA, true, Map.of()).vinculo()).isEqualTo(Vinculo.SEM_REGISTRO_CRA);
        assertThat(associar(a, Tipo.CRA, true, Map.of(CRA, List.of(r, r))).vinculo())
                .isEqualTo(Vinculo.CODIGO_AMBIGUO);
        assertThat(associar(a, Tipo.CRI, true, map).vinculo()).isEqualTo(Vinculo.IDENTIDADE_DIVERGENTE);
        assertThat(associar(b, Tipo.CRA, true, map).vinculo()).isEqualTo(Vinculo.IDENTIDADE_DIVERGENTE);
    }

    @Test
    void exigeOptInECompetenciaDelimitada() {
        assertThatThrownBy(() -> ImportarRadarCri.Pedido.ler(new DefaultApplicationArguments(), MES))
                .hasMessageContaining("explicitamente");
        assertThatThrownBy(() -> ImportarRadarCri.Pedido.ler(
                        new DefaultApplicationArguments("--radar-cri.competencia=2026-10"), MES))
                .hasMessageContaining("fora");
        assertThat(ImportarRadarCri.Pedido.ler(new DefaultApplicationArguments("--radar-cri.competencia=2026-09"), MES)
                        .competencia())
                .isEqualTo(MES);
    }
}
