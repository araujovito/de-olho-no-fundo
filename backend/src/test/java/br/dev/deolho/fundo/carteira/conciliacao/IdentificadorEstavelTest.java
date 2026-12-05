package br.dev.deolho.fundo.carteira.conciliacao;

import br.dev.deolho.fundo.carteira.cda.PosicaoCda.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** A chave que liga a mesma posição da CDA entre trimestres, e a descrição que vai para o livro de divergências. */
class IdentificadorEstavelTest {
    private static final Parte OPEA = new Parte("02773542000122", "OPEA SECURITIZADORA S.A.");
    private static final LocalDate VENCIMENTO = LocalDate.of(2026, 11, 18);

    private static CreditoPrivado credito(Remuneracao remuneracao) {
        return new CreditoPrivado(1, "LISTA_ATIV/TIT_AGRO_CRED_PRIV[1]", 36, OPEA, VENCIMENTO, remuneracao, true,
                BigDecimal.TEN, null);
    }

    private static OutroAtivo outro(String descricao, Optional<Parte> emissor) {
        return new OutroAtivo(1, "LISTA_ATIV/DEMAIS_N_CODIF[1]", 51, descricao, emissor, Natureza.ATIVO, BigDecimal.TEN, null);
    }

    @Test
    void cotaPeloCnpjDoFundo() {
        assertThat(IdentificadorEstavel.de(new CotaDeFundo(4, "LISTA_ATIV/COTAS[4]", "52908543000105", BigDecimal.TEN, null)))
                .contains(new IdentificadorEstavel("cota|52908543000105", "cotas do fundo CNPJ 52908543000105"));
    }

    @Test
    void creditoPosFixadoSemOSpreadEComOPercentualSemZerosAMais() {
        var junho = IdentificadorEstavel.de(credito(new Remuneracao.PosFixada("DI", new BigDecimal("100.00"), new BigDecimal("6.5"))));
        var setembro = IdentificadorEstavel.de(credito(new Remuneracao.PosFixada("DI", new BigDecimal("100"), new BigDecimal("13"))));
        assertThat(junho).contains(new IdentificadorEstavel("credito|02773542000122|2026-11-18|DI 100%",
                "título do emissor CNPJ 02773542000122, vencimento 2026-11-18, DI 100%"));
        assertThat(setembro).isEqualTo(junho);
        assertThat(IdentificadorEstavel.de(credito(new Remuneracao.PosFixada("DI", new BigDecimal("106.50"), BigDecimal.ZERO))))
                .map(IdentificadorEstavel::chave).contains("credito|02773542000122|2026-11-18|DI 106.5%");
    }

    @Test
    void creditoPreFixadoESemRemuneracao() {
        assertThat(IdentificadorEstavel.de(credito(new Remuneracao.PreFixada(new BigDecimal("12")))))
                .map(IdentificadorEstavel::chave).contains("credito|02773542000122|2026-11-18|pré");
        assertThat(IdentificadorEstavel.de(credito(new Remuneracao.NaoInformada())))
                .map(IdentificadorEstavel::chave).contains("credito|02773542000122|2026-11-18|sem remuneração");
    }

    @Test
    void outroAtivoIgnoraAcentoTrocadoPorEspaco() {
        var comAcento = IdentificadorEstavel.de(outro("CRA SECURITIZAÇÃO 1ª série", Optional.of(OPEA)));
        var semAcento = IdentificadorEstavel.de(outro("cra securitiza  o 1  s rie", Optional.of(OPEA)));
        assertThat(comAcento).contains(new IdentificadorEstavel("outro|02773542000122|51|CRASECURITIZAO1SRIE",
                "título do emissor CNPJ 02773542000122 (CRA SECURITIZAÇÃO 1ª série)"));
        assertThat(semAcento.map(IdentificadorEstavel::chave)).isEqualTo(comAcento.map(IdentificadorEstavel::chave));
        assertThat(IdentificadorEstavel.de(outro(null, Optional.of(OPEA)))).map(IdentificadorEstavel::chave)
                .contains("outro|02773542000122|51|");
    }

    @Test
    void semEmissorOuTituloPublicoNaoTemIdentificador() {
        assertThat(IdentificadorEstavel.de(outro("Valores a pagar", Optional.empty()))).isEmpty();
        assertThat(IdentificadorEstavel.de(new TituloPublico(1, "LISTA_ATIV/TIT_PUB[1]", "760199",
                LocalDate.of(2027, 5, 15), BigDecimal.TEN, null))).isEmpty();
    }
}
