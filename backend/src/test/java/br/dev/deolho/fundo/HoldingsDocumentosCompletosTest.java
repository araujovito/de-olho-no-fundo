package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;

import br.dev.deolho.fundo.holding.Conciliacao;
import br.dev.deolho.fundo.holding.Importacao;
import br.dev.deolho.fundo.holding.MotorHolding;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * O motor sobre os arquivos completos, fora do repositório: {@code HOLDING_DADOS} aponta para a pasta com
 * {@code cvm-cia/} (ZIPs da CVM) e {@code itausa/itr-2026-09-30-doc162174-v1.zip} (pacote do ITR). Confere que o
 * recorte de teste não esconde nada que o arquivo inteiro tem (outra linha da mesma conta, coluna a mais no FRE).
 */
@EnabledIfEnvironmentVariable(named = "HOLDING_DADOS", matches = ".+")
class HoldingsDocumentosCompletosTest {

    @Test
    void mesmosNumerosQueORecorte() throws Exception {
        var dados = Path.of(System.getenv("HOLDING_DADOS"));
        var pacote = dados.resolve("itausa/itr-2026-09-30-doc162174-v1.zip");
        var fontes = new HoldingsCvm()
                .fontes(
                        Files.readAllBytes(dados.resolve("cvm-cia/itr_cia_aberta_2026.zip")),
                        Files.readAllBytes(dados.resolve("cvm-cia/fre_cia_aberta_2026.zip")),
                        Files.readAllBytes(pacote),
                        pacote.getFileName().toString());
        assertThat(fontes.shaItr()).isEqualTo("0722205f10db5bb9017ac844dcfb09ab1a3811f957ed62d678750f00807bd500");
        assertThat(fontes.shaPdf()).isEqualTo("e3e44d50561d6e7d88f1429bd3fe99c26dbe65ad066313f16e4f42fff7acae1f");
        var lote = Importacao.montar(fontes);
        var conciliacoes = MotorHolding.conciliar(lote.insumos());
        assertThat(lote.verificacoes()).allMatch(v -> v.aprovada(), "todas as regras aprovadas");
        assertThat(conciliacoes.stream().map(c -> c.tipo() + "/" + c.investida() + "/" + c.estado()))
                .contains(
                        "EQUIVALENCIA/aegea/DIVERGENTE_COM_CAUSA_DECLARADA",
                        "EQUIVALENCIA/itau-unibanco/CONCILIADO",
                        "PROVENTOS_RECEBIDOS/null/DIVERGENTE_SEM_CAUSA",
                        "PROVENTOS_PAGOS/null/CONCILIADO");
        assertThat(conciliacoes)
                .filteredOn(c -> c.estado() == Conciliacao.Estado.DIVERGENTE_COM_CAUSA_DECLARADA)
                .allMatch(c -> !c.causas().isEmpty());
    }
}
