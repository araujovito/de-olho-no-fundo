package br.dev.deolho.fundo.companhia.governanca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.junit.jupiter.api.Test;

class EscopoTest {
    static Escopo recurso() throws IOException {
        try (var in = EscopoTest.class.getResourceAsStream("/" + Escopo.RECURSO)) {
            return Escopo.ler(new String(Objects.requireNonNull(in).readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @Test
    void camadaFundaComAsSeteEntidades() throws IOException {
        var escopo = recurso();
        assertThat(escopo.cnpjs())
                .containsExactly(
                        "61532644000115",
                        "60872504000123",
                        "08827501000158",
                        "02846056000197",
                        "61079117000105",
                        "97837181000147",
                        "04992714000184");
        var itausa = escopo.entidade("61.532.644/0001-15").orElseThrow();
        assertThat(itausa.nome()).isEqualTo("Itaúsa S.A.");
        assertThat(itausa.papel()).isEqualTo("holding");
        assertThat(itausa.motivo()).contains("ITSA3").contains("ITSA4");
        assertThat(escopo.entidade("8827501000158").orElseThrow().motivo()).contains("balcão");
        assertThat(escopo.entidade("33000167000101")).isEmpty();
        assertThatThrownBy(() -> escopo.entidade("123")).hasMessageContaining("CNPJ inválido");
    }

    @Test
    void linhasInvalidas() {
        assertThatThrownBy(() -> Escopo.ler("cnpj;nome;papel;motivo\n")).hasMessageContaining("vazio");
        assertThatThrownBy(() -> Escopo.ler("61532644000115;a;b\n")).hasMessageContaining("Linha 1 do escopo sem 4");
        assertThatThrownBy(() -> Escopo.ler("# x\n123;a;b;c\n")).hasMessageContaining("Linha 2 do escopo com CNPJ");
        assertThatThrownBy(() -> Escopo.ler("61532644000115;a;b;c\n61.532.644/0001-15;a;b;c\n"))
                .hasMessageContaining("CNPJ repetido");
        var um = Escopo.ler("\n# comentário\n 61532644000115 ; Itaúsa ; holding ; motivo \n");
        assertThat(um.entidades().getFirst())
                .isEqualTo(new Escopo.Entidade("61532644000115", "Itaúsa", "holding", "motivo"));
    }
}
