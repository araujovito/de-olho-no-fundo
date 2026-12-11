package br.dev.deolho.fundo.companhia.governanca;

import static br.dev.deolho.fundo.companhia.governanca.RecorteGovernanca.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RecompraEClassesTest {
    private static List<ProgramaRecompra> programas(Set<String> cnpjs) {
        return LeitorRecompra.ler(texto(LeitorRecompra.PROGRAMAS), texto(LeitorRecompra.QUANTIDADES), cnpjs);
    }

    @Test
    void programasDaItausaComQuantidadeAusenteNula() {
        var itausa = programas(Set.of(ITAUSA));
        assertThat(itausa).hasSize(21);
        var p1680 =
                itausa.stream().filter(p -> p.idPrograma() == 1680).findFirst().orElseThrow();
        assertThat(p1680.cnpj()).isEqualTo(ITAUSA);
        assertThat(p1680.dataDeliberacao()).isEqualTo(LocalDate.of(2023, 5, 15));
        assertThat(p1680.dataFinalPrazo()).isEqualTo(LocalDate.of(2024, 11, 16));
        assertThat(p1680.situacao()).isEqualTo("Encerrado");
        assertThat(p1680.tipoOperacao()).isEqualTo("Compra");
        assertThat(p1680.motivo()).isEqualTo("PARA PERMANÊNCIA EM TESOURARIA E POSTERIOR ALIENAÇÃO OU CANCELAMENTO");
        assertThat(p1680.finalidade()).isEqualTo("AS AÇÕES PODERÃO SER CANCELADAS.");
        assertThat(p1680.quantidadeOrdinarias()).isNull();
        assertThat(p1680.quantidadePreferenciais()).isEqualByComparingTo("10000000");
        assertThat(p1680.quantidades()).hasSize(1);
        var q = p1680.quantidades().getFirst();
        assertThat(q.especie()).isEqualTo("PREFERENCIAIS");
        assertThat(q.classe()).isNull();
        assertThat(q.emCirculacao()).isEqualByComparingTo("5227297232");
        assertThat(q.programa()).isEqualByComparingTo("10000000");
        assertThat(q.arquivo()).isEqualTo(LeitorRecompra.QUANTIDADES);
        assertThat(p1680.conteudo()).contains("1680").contains("5227297232");
        // o programa mais antigo não tem tipo de operação nem motivo: ficam nulos
        var p242 =
                itausa.stream().filter(p -> p.idPrograma() == 242).findFirst().orElseThrow();
        assertThat(p242.tipoOperacao()).isNull();
        assertThat(p242.motivo()).isNull();
        assertThat(p242.quantidadeOrdinarias()).isEqualByComparingTo("5000000");
    }

    @Test
    void outraCompanhiaForaEProgramaRepetidoRecusa() {
        assertThat(programas(PEDIDAS)).allMatch(p -> PEDIDAS.contains(p.cnpj()));
        var programas = texto(LeitorRecompra.PROGRAMAS);
        var repetido = programas + programas.lines().skip(1).findFirst().orElseThrow() + "\r\n";
        assertThatThrownBy(() -> LeitorRecompra.ler(repetido, texto(LeitorRecompra.QUANTIDADES), PEDIDAS))
                .hasMessageContaining("programa repetido");
    }

    @Test
    void classesPeloFca() {
        var nome = Formulario.FCA.arquivo(LeitorFca.VALOR_MOBILIARIO, 2026);
        var valores = LeitorFca.valoresMobiliarios(nome, texto(nome), Set.of(ITAUSA));
        assertThat(valores).hasSize(3);
        assertThat(Classes.daClasse("ON", valores).orElseThrow().codigoNegociacao())
                .isEqualTo("ITSA3");
        assertThat(Classes.daClasse("PN", valores).orElseThrow().codigoNegociacao())
                .isEqualTo("ITSA4");
        assertThat(Classes.daClasse("PNA", valores)).isEmpty();
        assertThat(Classes.daClasse(null, valores)).isEmpty();
        var on = Classes.daClasse("ON", valores).orElseThrow();
        assertThat(on.especie()).isEqualTo(ValorMobiliario.ORDINARIAS);
        assertThat(on.mercado()).isEqualTo("Bolsa");
        assertThat(on.segmento()).isEqualTo("Nível 1 de Governança Corporativa");
        assertThat(on.inicioNegociacao()).isEqualTo(LocalDate.of(2001, 6, 26));
        assertThat(on.fimNegociacao()).isNull();
        assertThat(on.chave().formulario()).isEqualTo(Formulario.FCA);
        assertThat(on.conteudo()).contains("ITSA3");
        var debenture = valores.stream()
                .filter(v -> v.especie().equals("Debêntures"))
                .findFirst()
                .orElseThrow();
        assertThat(debenture.classe()).isNull();
        assertThat(debenture.codigoNegociacao()).isNull();
        // duas linhas com a mesma classe: sem código
        assertThat(Classes.daClasse("ON", List.of(on, on))).isEmpty();
    }

    @Test
    void classeDaPreferencialComSigla() {
        var pna = new ValorMobiliario(null, ValorMobiliario.PREFERENCIAIS, "PNA", "X5", null, null, null, null, "f", 2);
        assertThat(pna.classe()).isEqualTo("PNA");
        assertThat(Classes.daClasse("PNA", List.of(pna))).contains(pna);
    }

    @Test
    void classeDaRecompra() {
        assertThat(Classes.daRecompra("ORDINÁRIAS", null)).isEqualTo("ON");
        assertThat(Classes.daRecompra("ORDINÁRIAS", "")).isEqualTo("ON");
        assertThat(Classes.daRecompra("PREFERENCIAIS", "")).isEqualTo("PN");
        assertThat(Classes.daRecompra("PREFERENCIAIS", null)).isEqualTo("PN");
        assertThat(Classes.daRecompra("PREFERENCIAIS", "A")).isEqualTo("PNA");
        assertThat(Classes.daRecompra("PREFERENCIAIS", "PNB")).isEqualTo("PNB");
        assertThat(Classes.daRecompra("PREFERENCIAIS", "units")).isNull();
        assertThat(Classes.daRecompra("ORDINÁRIAS", "units")).isNull();
        assertThat(Classes.daRecompra(null, null)).isNull();
        assertThat(Classes.daRecompra("OUTRA", "")).isNull();
    }
}
