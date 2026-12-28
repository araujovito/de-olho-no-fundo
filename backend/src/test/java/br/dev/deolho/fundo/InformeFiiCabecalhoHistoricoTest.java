package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;

class InformeFiiCabecalhoHistoricoTest {
    private static final String CNPJ = "16706958000132";
    private final InformeFiiCvm leitor = new InformeFiiCvm();

    @Test
    void mapeiaAliasLegadoSemAlterarCnpjCompetenciaVersaoOuOrigem() throws Exception {
        var zip = arquivo(2016, "CNPJ_Fundo", "Nome_Fundo", CNPJ);
        var lote = leitor.lerTrimestralFundo(zip, 2016, Instant.EPOCH, CNPJ);
        assertThat(lote.cnpjClasse()).isEqualTo(CNPJ);
        assertThat(lote.sha256()).isEqualTo(CsvCvm.sha256(zip));
        assertThat(lote.trimestres()).singleElement().satisfies(trimestre -> {
            assertThat(trimestre.dataReferencia()).isEqualTo(LocalDate.of(2016, 12, 31));
            assertThat(trimestre.versao()).isEqualTo(2);
            assertThat(trimestre.nome()).isEqualTo("FII fictício");
            assertThat(trimestre.ativos()).singleElement().satisfies(ativo -> {
                assertThat(ativo.registroCsv()).isEqualTo(2);
                assertThat(ativo.valor()).isEqualByComparingTo("10.50");
            });
        });
    }

    @Test
    void rejeitaIdentidadeAmbiguaEAliasForaDaFaixaValidada() throws Exception {
        var ambiguo = arquivo(2016, "CNPJ_Fundo;CNPJ_Fundo_Classe", "Nome_Fundo", CNPJ + ";" + CNPJ);
        assertThatThrownBy(() -> leitor.lerTrimestralFundo(ambiguo, 2016, Instant.EPOCH, CNPJ))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("ambígua");
        var atualComColunaAntiga = arquivo(2026, "CNPJ_Fundo", "Nome_Fundo", CNPJ);
        assertThatThrownBy(() -> leitor.lerTrimestralFundo(atualComColunaAntiga, 2026, Instant.EPOCH, CNPJ))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("incompatível");
    }

    private static byte[] arquivo(int ano, String colunaCnpj, String colunaNome, String cnpjCsv) throws Exception {
        var geral = (colunaCnpj + ";Data_Referencia;Versao;Data_Entrega;" + colunaNome + "\n" + cnpjCsv + ";" + ano
                + "-12-31;2;" + (ano + 1) + "-02-13;FII fictício\n");
        var ativo = (colunaCnpj + ";Data_Referencia;Versao;Tipo;Emissor;CNPJ_Emissor;Emissao;Serie;"
                + "Codigo_Acao;Nome_Ativo;Data_Vencimento;Quantidade;Valor\n"
                + cnpjCsv + ";" + ano + "-12-31;2;CRI;Emissor fictício;;;;;;;1;10.50\n");
        return SerieFiiAmostra.zip(Map.of(
                "inf_trimestral_fii_geral_" + ano + ".csv", geral.getBytes(StandardCharsets.ISO_8859_1),
                "inf_trimestral_fii_ativo_" + ano + ".csv", ativo.getBytes(StandardCharsets.ISO_8859_1)));
    }
}
