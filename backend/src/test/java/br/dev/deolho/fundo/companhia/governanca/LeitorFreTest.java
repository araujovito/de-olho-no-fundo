package br.dev.deolho.fundo.companhia.governanca;

import static br.dev.deolho.fundo.companhia.governanca.RecorteGovernanca.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LeitorFreTest {
    private static final String TRANSACOES = Formulario.FRE.arquivo(LeitorFre.TRANSACAO, 2026);
    private static final String REMUNERACAO = Formulario.FRE.arquivo(LeitorFre.REMUNERACAO, 2026);
    private static final String AUDITOR = Formulario.FRE.arquivo(LeitorFre.AUDITOR, 2026);

    @Test
    void trintaTransacoesDaItausaNaVersao2() {
        var todas = LeitorFre.transacoes(TRANSACOES, texto(TRANSACOES), PEDIDAS);
        var itausa = todas.stream().filter(t -> t.chave().cnpj().equals(ITAUSA)).toList();
        assertThat(itausa).hasSize(30);
        assertThat(itausa)
                .allMatch(t -> t.chave().equals(new Chave(Formulario.FRE, ITAUSA, LocalDate.of(2026, 12, 31), 2)));
        assertThat(itausa).noneMatch(TransacaoParteRelacionada::parteOmitida);
        assertThat(todas.stream().filter(t -> t.chave().cnpj().equals(DEXCO))).hasSize(18);
        // a linha de outra companhia fica de fora
        assertThat(todas).hasSize(48);
    }

    @Test
    void camposComoVieramESaldoLidoDoTexto() {
        var itausa = LeitorFre.transacoes(TRANSACOES, texto(TRANSACOES), Set.of(ITAUSA));
        var aval = itausa.stream()
                .filter(t -> "Dexco S.A.".equals(t.parte()) && "Avai".equals(t.objeto()))
                .findFirst()
                .orElseThrow();
        assertThat(aval.relacao()).isEqualTo("Controlada");
        assertThat(aval.dataTransacao()).isEqualTo(LocalDate.of(2021, 3, 31));
        assertThat(aval.montante()).isEqualByComparingTo("555934000.00");
        assertThat(aval.saldoInformado()).isEqualTo("372.476.000,00");
        assertThat(aval.saldo()).isEqualByComparingTo("372476000.00");
        assertThat(aval.interesse()).isEqualByComparingTo("372476000.00");
        assertThat(aval.posicao()).isEqualTo("Devedor");
        assertThat(aval.natureza()).startsWith("Aval de 67% de empréstimo junto ao BNDES");
        assertThat(aval.arquivo()).isEqualTo(TRANSACOES);
        assertThat(aval.conteudo()).contains("Dexco S.A.").doesNotContain(TRANSACOES);
        // taxa de juros só onde a companhia escreveu
        var nota = itausa.stream()
                .filter(t -> t.objeto() != null && t.objeto().startsWith("Nota comercial"))
                .findFirst()
                .orElseThrow();
        assertThat(nota.taxaJuros()).isEqualTo("CDI + 0,40% a.a");
        assertThat(nota.saldo()).isEqualByComparingTo("100512000.00");
    }

    @Test
    void parteSemMarcaDePessoaJuridicaFicaOmitidaComOsTextos() {
        var dexco = LeitorFre.transacoes(TRANSACOES, texto(TRANSACOES), Set.of(DEXCO));
        var omitidas =
                dexco.stream().filter(TransacaoParteRelacionada::parteOmitida).toList();
        assertThat(omitidas).hasSize(1);
        var t = omitidas.getFirst();
        assertThat(t.parte()).isNull();
        assertThat(t.relacao()).isEqualTo("Membro do Conselho de Administração");
        assertThat(t.montante()).isEqualByComparingTo("230010000.00");
        assertThat(t.saldo()).isEqualByComparingTo("183459000.00");
        assertThat(t.interesseInformado()).isEqualTo("Não há");
        assertThat(t.interesse()).isNull();
        assertThat(t.objeto()).isNull();
        assertThat(t.natureza()).isNull();
        assertThat(t.garantia()).isNull();
        assertThat(t.duracao()).isNull();
        assertThat(t.emprestimo()).isNull();
        assertThat(t.rescisao()).isNull();
        assertThat(t.taxaJuros()).isNull();
        assertThat(t.especificacaoPosicao()).isNull();
        assertThat(t.toString()).doesNotContain("PESSOA FISICA");
        assertThat(dexco.stream().map(Object::toString)).noneMatch(s -> s.contains("PESSOA FISICA"));
    }

    @Test
    void marcadoPjNoFre2023ContinuaOmitido() {
        var nome = Formulario.FRE.arquivo(LeitorFre.TRANSACAO, 2023);
        var lidas = LeitorFre.transacoes(nome, texto(nome), Set.of(DEXCO));
        assertThat(lidas).hasSize(1);
        assertThat(lidas.getFirst().parteOmitida()).isTrue();
        assertThat(lidas.getFirst().toString()).doesNotContain("PESSOA FISICA");
    }

    @Test
    void remuneracaoPorOrgaoEExercicio() {
        var linhas = LeitorFre.remuneracoes(REMUNERACAO, texto(REMUNERACAO), Set.of(ITAUSA));
        assertThat(linhas).hasSize(12);
        var diretoria2025 = linhas.stream()
                .filter(l -> l.orgao().equals("Diretoria Estatutária")
                        && l.fimExercicio().equals(LocalDate.of(2025, 12, 31)))
                .findFirst()
                .orElseThrow();
        assertThat(diretoria2025.inicioExercicio()).isEqualTo(LocalDate.of(2025, 1, 1));
        assertThat(diretoria2025.numeroMembros()).isEqualByComparingTo("7");
        assertThat(diretoria2025.totalOrgao()).isEqualByComparingTo("40584715");
        assertThat(diretoria2025.totalCompanhia()).isEqualByComparingTo("51469626");
        assertThat(diretoria2025.salario()).isEqualByComparingTo("14896873");
        assertThat(diretoria2025.beneficios()).isEqualByComparingTo("2144662");
        assertThat(diretoria2025.participacaoResultados()).isEqualByComparingTo("14890284");
        assertThat(diretoria2025.posEmprego()).isEqualByComparingTo("853012");
        assertThat(diretoria2025.baseadaEmAcoes()).isEqualByComparingTo("7799884");
        assertThat(diretoria2025.bonus()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(diretoria2025.observacao()).startsWith("Média anual calculada");
        var conselho2023 = linhas.stream()
                .filter(l -> l.orgao().equals("Conselho de Administração")
                        && l.fimExercicio().getYear() == 2023)
                .findFirst()
                .orElseThrow();
        assertThat(conselho2023.numeroMembros()).isEqualByComparingTo("8.67");
        assertThat(conselho2023.participacaoComites()).isEqualByComparingTo("1500000");
        assertThat(conselho2023.conteudo())
                .contains("Conselho de Administração")
                .contains("8.67");
    }

    @Test
    void auditorSemCpf() {
        var auditores = LeitorFre.auditores(AUDITOR, texto(AUDITOR), PEDIDAS);
        assertThat(auditores).hasSize(3);
        var bdo = auditores.stream()
                .filter(a -> a.chave().cnpj().equals(ITAUSA))
                .findFirst()
                .orElseThrow();
        assertThat(bdo.nome()).isEqualTo("BDO RCS Auditores Independentes - Sociedade Simples Limitada");
        assertThat(bdo.nomeOmitido()).isFalse();
        assertThat(bdo.cnpjAuditor()).isEqualTo("54276936000179");
        assertThat(bdo.codigoCvm()).isEqualTo("010324");
        assertThat(bdo.tipoOrigem()).isEqualTo("Nacional");
        assertThat(bdo.inicioContratacao()).isEqualTo(LocalDate.of(2025, 4, 28));
        assertThat(bdo.fimContratacao()).isNull();
        assertThat(bdo.inicioPrestacao()).isEqualTo(LocalDate.of(2025, 1, 1));
        assertThat(bdo.remuneracao()).contains("R$ 282 mil");
        assertThat(bdo.justificativaSubstituicao()).isEqualTo("Não houve.");
        assertThat(bdo.conteudo()).contains("54276936000179");
    }

    private static final String CABECALHO_AUDITOR =
            "CNPJ_Companhia;Data_Referencia;Versao;ID_Documento;Nome_Companhia;ID_Auditor;Auditor;CPF_Auditor;CNPJ_Auditor;Codigo_CVM_Auditor;Tipo_Origem_Auditor;Data_Inicio_Contratacao;Data_Fim_Contratacao;Data_Inicio_Prestacao_Servico;Servico_Contratado;Remuneracao_Auditor;Justificativa_Substituicao;Razao_Apresentada\r\n";

    @Test
    void auditorPessoaFisicaNaoTemNomeNemCpf() {
        // linha montada no formato do arquivo: auditor pessoa física, com CPF e sem CNPJ (nenhum caso real na camada)
        var texto = CABECALHO_AUDITOR
                + "61.532.644/0001-15;2026-12-31;2;159348;ITAÚSA S.A.;1;Fulano de Tal;123.456.789-09;;000001;Nacional;2025-01-01;;;Auditoria;Texto;;\r\n";
        var lido = LeitorFre.auditores("a.csv", texto, Set.of(ITAUSA)).getFirst();
        assertThat(lido.nome()).isNull();
        assertThat(lido.nomeOmitido()).isTrue();
        assertThat(lido.cnpjAuditor()).isNull();
        assertThat(lido.toString()).doesNotContain("123.456.789-09").doesNotContain("12345678909");
        // CNPJ válido mas nome sem marca: omitido também
        var semMarca = CABECALHO_AUDITOR
                + "61.532.644/0001-15;2026-12-31;2;159348;ITAÚSA S.A.;1;Fulano de Tal;;54276936000179;000001;Nacional;;;;;;;\r\n";
        assertThat(LeitorFre.auditores("a.csv", semMarca, Set.of(ITAUSA))
                        .getFirst()
                        .nomeOmitido())
                .isTrue();
    }

    @Test
    void remuneracaoSemOrgaoOuComNumeroInvalidoRecusa() {
        var cabecalho = texto(REMUNERACAO).lines().findFirst().orElseThrow();
        var linha = texto(REMUNERACAO)
                .lines()
                .filter(l -> l.startsWith("61.532.644/0001-15"))
                .findFirst()
                .orElseThrow();
        var semOrgao = linha.replace("Conselho de Administração", "")
                .replace("Diretoria Estatutária", "")
                .replace("Conselho Fiscal", "");
        assertThatThrownBy(() -> LeitorFre.remuneracoes("r.csv", cabecalho + "\r\n" + semOrgao, Set.of(ITAUSA)))
                .hasMessageContaining("Linha 2 de r.csv")
                .hasMessageContaining("sem órgão");
        var invalido = linha.replaceFirst(";46355136.00;", ";46.355.136,00;");
        assertThatThrownBy(() -> LeitorFre.remuneracoes("r.csv", cabecalho + "\r\n" + invalido, Set.of(ITAUSA)))
                .hasMessageContaining("número inválido");
    }
}
