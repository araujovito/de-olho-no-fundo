package br.dev.deolho.fundo.companhia.governanca;

import static br.dev.deolho.fundo.companhia.governanca.RecorteGovernanca.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LeitorCgvnTest {
    private static final String PRATICAS = Formulario.CGVN.arquivo(LeitorCgvn.PRATICAS, 2026);

    @Test
    void itausaCom54PraticasEAExplicacaoComoVeio() {
        var praticas = LeitorCgvn.praticas(PRATICAS, texto(PRATICAS), Set.of(ITAUSA));
        assertThat(praticas).hasSize(54);
        assertThat(praticas)
                .allMatch(p -> p.chave().equals(new Chave(Formulario.CGVN, ITAUSA, LocalDate.of(2026, 12, 31), 1)));
        assertThat(ResumoCgvn.contar(praticas))
                .containsEntry(Adocao.ADOTADA, 40)
                .containsEntry(Adocao.PARCIAL, 4)
                .containsEntry(Adocao.NAO_ADOTADA, 4)
                .containsEntry(Adocao.NAO_SE_APLICA, 6)
                .containsEntry(Adocao.NAO_INFORMADA, 0);
        var acordo = praticas.stream()
                .filter(p -> p.item().equals("1.2.1"))
                .findFirst()
                .orElseThrow();
        assertThat(acordo.capitulo()).isEqualTo("Acionistas");
        assertThat(acordo.principio()).isEqualTo("Acordos de Acionistas");
        assertThat(acordo.praticaRecomendada()).startsWith("Os acordos de acionistas não devem vincular");
        assertThat(acordo.adotadaInformada()).isEqualTo("Parcialmente");
        assertThat(acordo.adocao()).isEqualTo(Adocao.PARCIAL);
        assertThat(acordo.explicacao())
                .startsWith("Conforme descrito no item 1.13 do Formulário de Referência")
                .contains("# #");
        assertThat(acordo.arquivo()).isEqualTo(PRATICAS);
        assertThat(acordo.conteudo()).contains("1.2.1").contains("Parcialmente");
    }

    @Test
    void dexcoEOutraCompanhiaFora() {
        var todas = LeitorCgvn.praticas(PRATICAS, texto(PRATICAS), PEDIDAS);
        assertThat(todas).hasSize(108);
        assertThat(ResumoCgvn.contar(todas.stream()
                        .filter(p -> p.chave().cnpj().equals(DEXCO))
                        .toList()))
                .containsEntry(Adocao.ADOTADA, 45)
                .containsEntry(Adocao.PARCIAL, 3)
                .containsEntry(Adocao.NAO_ADOTADA, 0)
                .containsEntry(Adocao.NAO_SE_APLICA, 6);
    }

    @Test
    void respostasDaCvm() {
        assertThat(Adocao.daCvm("Sim")).isEqualTo(Adocao.ADOTADA);
        assertThat(Adocao.daCvm(" Não ")).isEqualTo(Adocao.NAO_ADOTADA);
        assertThat(Adocao.daCvm("Não se Aplica")).isEqualTo(Adocao.NAO_SE_APLICA);
        assertThat(Adocao.daCvm("")).isEqualTo(Adocao.NAO_INFORMADA);
        assertThat(Adocao.daCvm(null)).isEqualTo(Adocao.NAO_INFORMADA);
        assertThatThrownBy(() -> Adocao.daCvm("Talvez")).hasMessageContaining("desconhecida");
    }

    @Test
    void praticaSemItemRecusa() {
        var cabecalho = texto(PRATICAS).lines().findFirst().orElseThrow();
        var linha = "61.532.644/0001-15;2026-12-31;1;ITAÚSA S.A.;159892;;Acionistas;P;R;Sim;";
        assertThatThrownBy(() -> LeitorCgvn.praticas("p.csv", cabecalho + "\r\n" + linha, Set.of(ITAUSA)))
                .hasMessageContaining("sem item");
    }
}
