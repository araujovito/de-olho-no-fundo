package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class VigenciaSecuritizacaoTest {
    private static final LocalDate MES = LocalDate.of(2026, 9, 1);
    private static final InformeCriCvm.Chave CHAVE = new InformeCriCvm.Chave("02773542000122", "CERT");

    @Test
    void recorteIgnoraOrdemOrdinalEEscalaMasPreservaDuplicatasNuloEZero() {
        var a = lote(1, "1.000", true, List.of(classe(2, "A"), classe(3, "B")));
        var b = lote(50, "1.0", true, List.of(classe(80, "B"), classe(70, "A")));
        assertThat(RecorteSecuritizacao.hash(a)).isEqualTo(RecorteSecuritizacao.hash(b));
        assertThat(RecorteSecuritizacao.hash(
                        lote(1, "1", true, List.of(classe(2, "A"), classe(3, "B"), classe(4, "B")))))
                .isNotEqualTo(RecorteSecuritizacao.hash(a));
        assertThat(RecorteSecuritizacao.hash(lote(1, null, true, List.of(classe(2, "A")))))
                .isNotEqualTo(RecorteSecuritizacao.hash(lote(1, "0", true, List.of(classe(2, "A")))));
        assertThat(RecorteSecuritizacao.hash(lote(1, null, true, List.of(classe(2, "A")))))
                .isNotEqualTo(RecorteSecuritizacao.hash(lote(1, null, false, List.of(classe(2, "A")))));
    }

    private InformeCriCvm.Lote lote(int registro, String valor, boolean aba, List<InformeCriCvm.Classe> classes) {
        var g = new InformeCriCvm.Geral(CHAVE, 1, MES.plusDays(20), "1", registro);
        var ap = aba
                ? new InformeCriCvm.AtivoPassivo(
                        registro, valor == null ? null : new BigDecimal(valor), null, null, null, null)
                : null;
        return new InformeCriCvm.Lote(
                InformeCriCvm.Tipo.CRI,
                MES,
                InformeCriCvm.fonte(2026),
                "a".repeat(64),
                Instant.EPOCH,
                List.of(new InformeCriCvm.Emissao(g, ap, null)),
                classes);
    }

    private InformeCriCvm.Classe classe(int registro, String codigo) {
        return new InformeCriCvm.Classe(CHAVE, registro, codigo, null, "1", "Sênior", null);
    }
}
