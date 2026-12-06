package br.dev.deolho.fundo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.companhia.EntregaDfp;
import br.dev.deolho.fundo.companhia.LinhaDfp;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CompanhiasCvmTest {
    private static final Instant COLETA = Instant.parse("2026-12-06T13:00:00Z");
    private final CompanhiasCvm leitor = new CompanhiasCvm();

    @Test
    void cadastroDoRecorte() throws Exception {
        var bytes = CompanhiasAmostra.cadastro();
        var lote = leitor.lerCadastro(bytes, COLETA);
        assertThat(lote.universo()).hasSize(7);
        assertThat(lote.linhasNoCadastro()).isEqualTo(13);
        assertThat(lote.fonte()).isEqualTo(CompanhiasCvm.FONTE_CADASTRO);
        assertThat(lote.sha256()).isEqualTo(CsvCvm.sha256(bytes));
    }

    @Test
    void cadastroSemNinguemNoCriterioOuDefeituosoFalha() {
        var cabecalho = "CNPJ_CIA;DENOM_SOCIAL;CD_CVM;SETOR_ATIV;SIT;CATEG_REG;TP_MERC\r\n";
        var cancelada = (cabecalho + "33.000.167/0001-01;X;1;;CANCELADA;Categoria A;BOLSA\r\n").getBytes();
        assertThatThrownBy(() -> leitor.lerCadastro(cancelada, COLETA))
                .hasMessage("Nenhuma companhia satisfaz o critério do universo");
        var quebrado = (cabecalho + "1;2\r\n").getBytes();
        assertThatThrownBy(() -> leitor.lerCadastro(quebrado, COLETA))
                .hasMessageStartingWith("Cadastro de companhias inválido: Linha 2");
    }

    @Test
    void dfpDoRecorteComIndiceEDemonstracoes() throws Exception {
        var zip = CompanhiasAmostra.dfp(2025);
        var universo = Set.of(
                CompanhiasAmostra.PETROBRAS, CompanhiasAmostra.BRADESCO, CompanhiasAmostra.TIM, "59588111000103");
        var lote = leitor.lerDfp(zip, 2025, universo, COLETA);
        assertThat(lote.fonte())
                .isEqualTo(
                        URI.create("https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/DFP/DADOS/dfp_cia_aberta_2025.zip"));
        assertThat(lote.sha256()).isEqualTo(CsvCvm.sha256(zip));
        assertThat(lote.camadas())
                .extracting(c -> c.cnpj())
                .containsExactly(CompanhiasAmostra.TIM, CompanhiasAmostra.PETROBRAS, CompanhiasAmostra.BRADESCO);
        // o Votorantim tem duas linhas no índice para a mesma versão: recusado, sem camada
        assertThat(lote.recusas()).singleElement().satisfies(r -> {
            assertThat(r.chave().cnpj()).isEqualTo("59588111000103");
            assertThat(r.motivo()).startsWith("O índice tem 2 documentos para a mesma versão");
        });
        assertThat(lote.entregas()).extracting(EntregaDfp::cnpj).doesNotContain("59588111000103");
    }

    @Test
    void zipSemUmCsvOuComCsvDuplicadoFalha() throws Exception {
        var arquivos = CompanhiasAmostra.arquivosDfp(2025);
        arquivos.remove("dfp_cia_aberta_DRE_ind_2025.csv");
        var semDre = CompanhiasAmostra.zip(arquivos);
        assertThatThrownBy(() -> leitor.lerDfp(semDre, 2025, Set.of(), COLETA))
                .hasMessage("CSV não localizado: dfp_cia_aberta_DRE_ind_2025.csv");
        var semIndice = CompanhiasAmostra.arquivosDfp(2025);
        semIndice.remove("dfp_cia_aberta_2025.csv");
        assertThatThrownBy(() -> leitor.lerDfp(CompanhiasAmostra.zip(semIndice), 2025, Set.of(), COLETA))
                .hasMessage("CSV não localizado: dfp_cia_aberta_2025.csv");
        assertThatThrownBy(() -> leitor.lerDfp(CompanhiasAmostra.dfp(2025), 2024, Set.of(), COLETA))
                .hasMessageStartingWith("CSV não localizado");
        var invalido = CompanhiasAmostra.arquivosDfp(2025);
        invalido.put("dfp_cia_aberta_BPA_con_2025.csv", "CNPJ_CIA\r\nx\r\n".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> leitor.lerDfp(CompanhiasAmostra.zip(invalido), 2025, Set.of(), COLETA))
                .hasMessageStartingWith("DFP 2025 inválida: Cabeçalho de dfp_cia_aberta_BPA_con_2025.csv");
    }

    @Test
    void itrDoRecorteComUmaCamadaPorTrimestreNaVersaoDasDemonstracoes() throws Exception {
        var zip = CompanhiasAmostra.itr(2025);
        var universo = Set.of(CompanhiasAmostra.PETROBRAS, CompanhiasAmostra.BRADESCO, CompanhiasAmostra.TIM);
        var lote = leitor.lerItr(zip, 2025, universo, COLETA);
        assertThat(lote.fonte())
                .isEqualTo(
                        URI.create("https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/ITR/DADOS/itr_cia_aberta_2025.zip"));
        assertThat(lote.sha256()).isEqualTo(CsvCvm.sha256(zip));
        assertThat(lote.ano()).isEqualTo(2025);
        assertThat(lote.coleta()).isEqualTo(COLETA);
        assertThat(lote.recusas()).isEmpty();
        // o índice tem 11 entregas (duas versões do 2º trimestre da Petrobras e duas do 1º da TIM)
        assertThat(lote.entregas()).hasSize(11);
        assertThat(lote.camadas())
                .extracting(c -> c.camada().cnpj() + " " + c.camada().dataReferencia() + " v"
                        + c.camada().versao())
                .containsExactly(
                        "02421421000111 2025-09-30 v1",
                        "33000167000101 2025-03-31 v1",
                        "33000167000101 2025-06-30 v2",
                        "33000167000101 2025-09-30 v1",
                        "60746948000112 2025-09-30 v1");
    }

    @Test
    void itrSemUmCsvOuComCsvDefeituosoFalha() throws Exception {
        var arquivos = CompanhiasAmostra.arquivosItr(2025);
        arquivos.remove("itr_cia_aberta_BPP_con_2025.csv");
        assertThatThrownBy(() -> leitor.lerItr(CompanhiasAmostra.zip(arquivos), 2025, Set.of(), COLETA))
                .hasMessage("CSV não localizado: itr_cia_aberta_BPP_con_2025.csv");
        var invalido = CompanhiasAmostra.arquivosItr(2025);
        invalido.put("itr_cia_aberta_DRE_con_2025.csv", "CNPJ_CIA\r\nx\r\n".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> leitor.lerItr(CompanhiasAmostra.zip(invalido), 2025, Set.of(), COLETA))
                .hasMessageStartingWith("ITR 2025 inválido: Cabeçalho de itr_cia_aberta_DRE_con_2025.csv");
        // o ZIP da DFP não serve como ITR
        assertThatThrownBy(() -> leitor.lerItr(CompanhiasAmostra.dfp(2025), 2025, Set.of(), COLETA))
                .hasMessage("CSV não localizado: itr_cia_aberta_2025.csv");
    }

    @Test
    void ipeDoRecorteSoComOUniverso() throws Exception {
        var zip = CompanhiasAmostra.ipe(2025);
        var universo = Set.of(CompanhiasAmostra.PETROBRAS, CompanhiasAmostra.BRADESCO, CompanhiasAmostra.TIM);
        var lote = leitor.lerIpe(zip, 2025, universo, COLETA);
        assertThat(lote.fonte())
                .isEqualTo(
                        URI.create("https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/IPE/DADOS/ipe_cia_aberta_2025.zip"));
        assertThat(lote.sha256()).isEqualTo(CsvCvm.sha256(zip));
        assertThat(lote.documentos()).hasSize(15);
        assertThat(lote.ano()).isEqualTo(2025);
    }

    @Test
    void ipeSemOCsvComCsvDuplicadoOuDefeituosoFalha() throws Exception {
        var outroAno = CompanhiasAmostra.ipe(2025);
        assertThatThrownBy(() -> leitor.lerIpe(outroAno, 2024, Set.of(), COLETA))
                .hasMessage("CSV não localizado: ipe_cia_aberta_2024.csv");
        var cabecalho = "CNPJ_Companhia;Nome_Companhia\r\n".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> leitor.lerIpe(
                        CompanhiasAmostra.zip(java.util.Map.of("ipe_cia_aberta_2025.csv", cabecalho)),
                        2025,
                        Set.of(),
                        COLETA))
                .hasMessageStartingWith("IPE 2025 inválido: Cabeçalho de ipe_cia_aberta_2025.csv");
        var bytes = new java.io.ByteArrayOutputStream();
        try (var zip = new java.util.zip.ZipOutputStream(bytes)) {
            for (int i = 0; i < 2; i++) {
                zip.putNextEntry(new java.util.zip.ZipEntry(i == 0 ? "ipe_cia_aberta_2025.csv" : "outro/../x.csv"));
                zip.write(CompanhiasAmostra.recorte("ipe_cia_aberta_2025.csv"));
                zip.closeEntry();
            }
        }
        // um CSV com outro nome é ignorado
        assertThat(leitor.lerIpe(bytes.toByteArray(), 2025, Set.of(), COLETA).documentos())
                .isEmpty();
    }

    @Test
    void demonstracaoSemIndiceERecusada() {
        var linha = new LinhaDfp(
                "b.csv",
                2,
                br.dev.deolho.fundo.companhia.Demonstracao.BPA,
                br.dev.deolho.fundo.companhia.Base.CONSOLIDADO,
                "1",
                LocalDate.of(2025, 12, 31),
                3,
                "1",
                "Ativo Total",
                java.math.BigDecimal.ONE,
                br.dev.deolho.fundo.companhia.Escala.MIL,
                true);
        var lote =
                CompanhiasCvm.montar(2025, List.of(), List.of(linha), URI.create("http://x"), "0".repeat(64), COLETA);
        assertThat(lote.camadas()).isEmpty();
        assertThat(lote.recusas()).singleElement().satisfies(r -> {
            assertThat(r.chave()).isEqualTo(new EntregaDfp.Chave("1", LocalDate.of(2025, 12, 31), 3));
            assertThat(r.motivo()).isEqualTo("Demonstrações sem linha correspondente no índice.");
        });
    }
}
