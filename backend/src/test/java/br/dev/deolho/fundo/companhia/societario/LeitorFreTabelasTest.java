package br.dev.deolho.fundo.companhia.societario;

import static br.dev.deolho.fundo.companhia.societario.LeitorFreTest.ITAUSA;
import static br.dev.deolho.fundo.companhia.societario.LeitorFreTest.entrega;
import static br.dev.deolho.fundo.companhia.societario.LeitorFreTest.lerPosicoes;
import static br.dev.deolho.fundo.companhia.societario.LeitorFreTest.posicao;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Capital social, classes, distribuição do capital e os casos de borda da leitura e da montagem. */
class LeitorFreTabelasTest {
    static final String CAPITAL =
            "CNPJ_Companhia;Data_Referencia;Versao;ID_Documento;Nome_Companhia;ID_Capital_Social;Tipo_Capital;"
                    + "Data_Autorizacao_Aprovacao;Valor_Capital;Prazo_Integralizacao;Quantidade_Acoes_Ordinarias;"
                    + "Quantidade_Acoes_Preferenciais;Quantidade_Total_Acoes\r\n"
                    + "61.532.644/0001-15;2026-12-31;2;1;ITAÚSA S.A.;10;Capital Integralizado;2026-04-30;"
                    + "92975000000.00;;4049065660;6912312880;10961378540\r\n"
                    + "61.532.644/0001-15;2026-12-31;2;1;ITAÚSA S.A.;11;Capital Autorizado;;;;;;\r\n";
    static final String CLASSE = "CNPJ_Companhia;Data_Referencia;Versao;ID_Documento;Nome_Companhia;ID_Capital_Social;"
            + "Tipo_Classe_Acao_Preferencial;Quantidade_Acoes\r\n"
            + "61.532.644/0001-15;2026-12-31;2;1;ITAÚSA S.A.;10;Preferencial Classe A;100\r\n";
    static final String DISTRIBUICAO =
            "CNPJ_Companhia;Data_Referencia;Versao;ID_Documento;Nome_Companhia;Quantidade_Acionistas_PF;"
                    + "Quantidade_Acionistas_PJ;Quantidade_Acionistas_Investidores_Institucionais;"
                    + "Quantidade_Acoes_Ordinarias_Circulacao;Percentual_Acoes_Ordinarias_Circulacao;"
                    + "Quantidade_Acoes_Preferenciais_Circulacao;Percentual_Acoes_Preferenciais_Circulacao;"
                    + "Quantidade_Total_Acoes_Circulacao;Percentual_Total_Acoes_Circulacao;Data_Ultima_Assembleia\r\n";
    static final String LINHA_DISTRIBUICAO =
            "61.532.644/0001-15;2026-12-31;2;1;ITAÚSA S.A.;900000;3000;;1000;10.5;2000;20.25;3000;15.0;2026-04-30\r\n";

    static LeitorFre.Leitura completa(String distribuicao) {
        var l = new LeitorFre.Leitura();
        LeitorFre.lerCapitais(l, "c.csv", CAPITAL, Set.of(ITAUSA));
        LeitorFre.lerClasses(l, "k.csv", CLASSE, Set.of(ITAUSA));
        LeitorFre.lerDistribuicoes(l, "d.csv", DISTRIBUICAO + distribuicao, Set.of(ITAUSA));
        return l;
    }

    @Test
    void capitalClassesEDistribuicaoComoVieram() {
        var l = completa(LINHA_DISTRIBUICAO);
        var capitais = l.capitais();
        assertThat(capitais).hasSize(2);
        var c = capitais.getFirst();
        assertThat(c.idCapitalSocial()).isEqualTo(10);
        assertThat(c.tipoCapital()).isEqualTo("Capital Integralizado");
        assertThat(c.dataAutorizacao()).isEqualTo(LocalDate.of(2026, 4, 30));
        assertThat(c.valor()).isEqualTo(new BigDecimal("92975000000.00"));
        assertThat(c.prazoIntegralizacao()).isNull();
        assertThat(c.quantidadeTotal()).isEqualByComparingTo("10961378540");
        assertThat(c.linha()).isEqualTo(2);
        var vazio = capitais.get(1);
        assertThat(vazio.dataAutorizacao()).isNull();
        assertThat(vazio.valor()).isNull();
        assertThat(vazio.quantidadeOrdinarias()).isNull();
        assertThat(l.classes()).singleElement().satisfies(k -> {
            assertThat(k.classe()).isEqualTo("Preferencial Classe A");
            assertThat(k.quantidade()).isEqualByComparingTo("100");
            assertThat(k.idCapitalSocial()).isEqualTo(10);
        });
        var d = l.distribuicoes().getFirst();
        assertThat(d.acionistasPessoaFisica()).isEqualTo(900000L);
        assertThat(d.acionistasPessoaJuridica()).isEqualTo(3000L);
        assertThat(d.investidoresInstitucionais()).isNull();
        assertThat(d.percentualPreferenciaisCirculacao()).isEqualByComparingTo("20.25");
        assertThat(d.dataUltimaAssembleia()).isEqualTo(LocalDate.of(2026, 4, 30));
        var m = MontagemFre.montar(List.of(entrega(1)), l);
        var doc = m.documentos().getFirst();
        assertThat(doc.capitais()).hasSize(2);
        assertThat(doc.classes()).hasSize(1);
        assertThat(doc.distribuicao()).isEqualTo(d);
        assertThat(doc.linhasAbaixoDePessoaFisica()).isZero();
    }

    @Test
    void conteudoMudaQuandoQualquerTabelaMuda() {
        var base = conteudo(CAPITAL, CLASSE, LINHA_DISTRIBUICAO, "");
        assertThat(conteudo(CAPITAL.replace("92975000000.00", "1.00"), CLASSE, LINHA_DISTRIBUICAO, ""))
                .isNotEqualTo(base);
        assertThat(conteudo(CAPITAL, CLASSE.replace(";100", ";101"), LINHA_DISTRIBUICAO, ""))
                .isNotEqualTo(base);
        assertThat(conteudo(CAPITAL, CLASSE, LINHA_DISTRIBUICAO.replace("900000", "900001"), ""))
                .isNotEqualTo(base);
        var comPosicao = conteudo(
                CAPITAL,
                CLASSE,
                LINHA_DISTRIBUICAO,
                posicao(10, "Banco X S.A.", "PJ", "60.872.504/0001-23", "", "1", "1.0", "1", "1.0", "S"));
        assertThat(comPosicao).isNotEqualTo(base);
        assertThat(conteudo(
                        CAPITAL,
                        CLASSE,
                        LINHA_DISTRIBUICAO,
                        posicao(10, "Banco X S.A.", "PJ", "60.872.504/0001-23", "", "1", "1.0", "1", "1.0", "N")))
                .isNotEqualTo(comPosicao);
        assertThat(base).contains("D|900000|3000|null|1000|10.5|2000|20.25|3000|15|2026-04-30");
        assertThat(conteudo(CAPITAL, CLASSE, "", "")).contains("D|null");
    }

    private static String conteudo(String capital, String classe, String distribuicao, String posicoes) {
        var l = new LeitorFre.Leitura();
        LeitorFre.lerCapitais(l, "c.csv", capital, Set.of(ITAUSA));
        LeitorFre.lerClasses(l, "k.csv", classe, Set.of(ITAUSA));
        LeitorFre.lerDistribuicoes(l, "d.csv", DISTRIBUICAO + distribuicao, Set.of(ITAUSA));
        LeitorFre.lerPosicoes(l, "p.csv", LeitorFreTest.CABECALHO_POSICAO + posicoes, Set.of(ITAUSA));
        return MontagemFre.montar(List.of(entrega(1)), l)
                .documentos()
                .getFirst()
                .conteudo();
    }

    @Test
    void duasLinhasDeDistribuicaoRecusamODocumento() {
        var m = MontagemFre.montar(List.of(entrega(1)), completa(LINHA_DISTRIBUICAO + LINHA_DISTRIBUICAO));
        assertThat(m.documentos()).isEmpty();
        assertThat(m.recusas().getFirst().motivo()).isEqualTo("2 linhas de distribuição do capital");
    }

    @Test
    void documentoComChaveDiferenteEntreArquivosEhRecusado() {
        var l = new LeitorFre.Leitura();
        LeitorFre.lerCapitais(l, "c.csv", CAPITAL, Set.of(ITAUSA));
        LeitorFre.lerClasses(l, "k.csv", CLASSE.replace(";2;1;", ";3;1;"), Set.of(ITAUSA));
        assertThat(l.recusas().get(1L)).contains("linha 2 de k.csv", "outra companhia, data ou versão");
        assertThat(l.chaves().get(1L).versao()).isEqualTo(2);
        // linhas seguintes do documento recusado não entram
        LeitorFre.lerDistribuicoes(l, "d.csv", DISTRIBUICAO + LINHA_DISTRIBUICAO, Set.of(ITAUSA));
        assertThat(l.distribuicoes()).isEmpty();
    }

    @Test
    void linhaDeOutraCompanhiaOuComCnpjInvalidoEhIgnoradaEDocumentoInvalidoFalha() {
        var l = new LeitorFre.Leitura();
        LeitorFre.lerClasses(
                l,
                "k.csv",
                CLASSE + "XX;2026-12-31;2;1;?;10;Preferencial Classe B;1\r\n"
                        + "60.872.504/0001-23;2026-12-31;2;7;ITAU;10;Preferencial Classe B;1\r\n",
                Set.of(ITAUSA));
        assertThat(l.classes()).hasSize(1);
        assertThat(l.chaves()).containsOnlyKeys(1L);
        assertThatThrownBy(() -> LeitorFre.lerClasses(
                        new LeitorFre.Leitura(), "k.csv", CLASSE.replace(";2;1;ITAÚSA", ";2;x;ITAÚSA"), Set.of(ITAUSA)))
                .hasMessageContaining("Linha 2 de k.csv: documento inválido");
        var dataRuim = new LeitorFre.Leitura();
        LeitorFre.lerCapitais(dataRuim, "c.csv", CAPITAL.replace("2026-04-30", "30/04/2026"), Set.of(ITAUSA));
        assertThat(dataRuim.recusas().get(1L)).isEqualTo("linha 2 de c.csv: número ou data inválidos");
    }

    @Test
    void indiceRecusaVersaoOuDocumentoZero() {
        var cabecalho = "CNPJ_CIA;DT_REFER;VERSAO;DENOM_CIA;CD_CVM;CATEG_DOC;ID_DOC;DT_RECEB;LINK_DOC\r\n";
        var boa = "61.532.644/0001-15;2026-12-31;1;ITAÚSA S.A.;007617;FRE WEB;5;2026-05-29;https://x\r\n";
        assertThat(LeitorFre.lerIndice("i.csv", cabecalho + boa, Set.of(ITAUSA)))
                .hasSize(1);
        assertThatThrownBy(
                        () -> LeitorFre.lerIndice("i.csv", cabecalho + boa.replace(";1;ITA", ";0;ITA"), Set.of(ITAUSA)))
                .hasMessageContaining("versão");
        assertThatThrownBy(() -> LeitorFre.lerIndice("i.csv", cabecalho + boa.replace(";5;", ";0;"), Set.of(ITAUSA)))
                .hasMessageContaining("documento");
    }

    @Test
    void entregasSaemOrdenadasPorCompanhiaDataEVersao() {
        var e2 = entrega(2);
        var e1 = new EntregaFre(
                ITAUSA,
                LocalDate.of(2026, 12, 31),
                1,
                "ITAÚSA S.A.",
                "007617",
                "FRE WEB",
                1,
                LocalDate.of(2026, 5, 29),
                "http://x",
                "i.csv",
                2);
        var m = MontagemFre.montar(List.of(e2, e1), new LeitorFre.Leitura());
        assertThat(m.entregas()).extracting(EntregaFre::idDocumento).containsExactly(1L, 2L);
        assertThat(m.documentos()).isEmpty();
    }

    @Test
    void pessoaFisicaJaChegaSemNomeDataNemDocumentoNaLinhaBruta() {
        var l = lerPosicoes(posicao(11, "MARIA", "PF", "123.456.789-09", "", "30", "3.0", "30", "3.0", "S")
                + posicao(12, "Banco X S.A.", "PJ", "60.872.504/0001-23", "", "1", "1.0", "1", "1.0", "S"));
        var brutas = l.brutas();
        var pf = brutas.getFirst();
        assertThat(pf.nome()).isNull();
        assertThat(pf.cnpj()).isNull();
        assertThat(pf.dataComposicaoCapital()).isNull();
        assertThat(pf.dataUltimaAlteracao()).isNull();
        assertThat(pf.controlador()).isTrue();
        assertThat(pf.participanteAcordo()).isFalse();
        var pj = brutas.get(1);
        assertThat(pj.nome()).isEqualTo("Banco X S.A.");
        assertThat(pj.dataComposicaoCapital()).isEqualTo(LocalDate.of(2026, 4, 30));
        assertThat(pj.dataUltimaAlteracao()).isEqualTo(LocalDate.of(2026, 5, 1));
        var posicoes = l.posicoes();
        assertThat(posicoes.getFirst().controladores()).isEqualTo(1);
        assertThat(posicoes.getFirst().participantesAcordo()).isZero();
        assertThat(posicoes.getFirst().dataComposicaoCapital()).isEqualTo(LocalDate.of(2026, 4, 30));
        var acordo = lerPosicoes(
                        posicao(12, "Banco X S.A.", "PJ", "60.872.504/0001-23", "", "1", "1.0", "1", "1.0", "N")
                                .replace(";N\r\n", ";S\r\n"))
                .posicoes()
                .getFirst();
        assertThat(acordo.participantesAcordo()).isEqualTo(1);
        assertThat(acordo.controladores()).isZero();
    }

    @Test
    void acionistaDeCimaInexistenteOuCicloNosIdentificadores() {
        // 20 aponta para 99, que não existe: a linha fica, com o pai como veio
        var orfa = lerPosicoes(posicao(20, "Fundo Y", "PJ", "", "99", "1", "1.0", "1", "1.0", "N"));
        assertThat(orfa.posicoes()).singleElement().satisfies(p -> assertThat(p.idPai())
                .isEqualTo(99L));
        assertThat(orfa.linhasAbaixoDePessoaFisica()).containsEntry(1L, 0);
        // 30 e 31 apontam um para o outro: descartadas, sem laço infinito
        var ciclo = lerPosicoes(posicao(30, "A Ltda.", "PJ", "", "31", "1", "1.0", "1", "1.0", "N")
                + posicao(31, "B Ltda.", "PJ", "", "30", "1", "1.0", "1", "1.0", "N")
                + posicao(32, "C Ltda.", "PJ", "", "", "1", "1.0", "1", "1.0", "N"));
        assertThat(ciclo.posicoes()).extracting(PosicaoAcionaria::chave).containsExactly("A32");
        assertThat(ciclo.linhasAbaixoDePessoaFisica()).containsEntry(1L, 2);
    }

    @Test
    void agregadoDePessoasFisicasNaoAceitaNomeNemIdentificador() {
        assertThatThrownBy(() -> posicaoAgregada(TipoAcionista.PESSOAS_FISICAS, "MARIA", null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> posicaoAgregada(TipoAcionista.PJ, null, 1L, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> posicaoAgregada(TipoAcionista.PESSOAS_FISICAS, null, 1L, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> posicaoAgregada(TipoAcionista.PESSOAS_FISICAS, null, null, "60872504000123"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(posicaoAgregada(TipoAcionista.PESSOAS_FISICAS, null, null, null)
                        .pessoas())
                .isEqualTo(2);
        assertThat(posicaoAgregada(TipoAcionista.PJ, "X", 1L, "60872504000123").nome())
                .isEqualTo("X");
    }

    private static PosicaoAcionaria posicaoAgregada(TipoAcionista tipo, String nome, Long id, String cnpj) {
        return new PosicaoAcionaria(
                1,
                "k",
                id,
                null,
                tipo,
                nome,
                cnpj,
                2,
                null,
                null,
                null,
                null,
                null,
                null,
                0,
                0,
                null,
                null,
                "p.csv",
                List.of(2));
    }

    @Test
    void participacaoComCamposOpcionais() {
        var texto = LeitorFreTest.CABECALHO_PARTICIPACAO
                + "61.532.644/0001-15;2026-12-31;2;1;ITAÚSA S.A.;1;X;08827501000158;Controlada;;Brasil;SP;São Paulo;"
                + "13.27;S;021610;;2026-06-30;2026-06-30;1000.50;900.25\r\n";
        var l = new LeitorFre.Leitura();
        LeitorFre.lerParticipacoes(l, "p.csv", texto, Set.of(ITAUSA));
        var p = l.participacoes().getFirst();
        assertThat(p.tipoSociedade()).isEqualTo("Controlada");
        assertThat(p.paisSede()).isEqualTo("Brasil");
        assertThat(p.ufSede()).isEqualTo("SP");
        assertThat(p.municipioSede()).isEqualTo("São Paulo");
        assertThat(p.possuiRegistroCvm()).isEqualTo("S");
        assertThat(p.codigoCvm()).isEqualTo("021610");
        assertThat(p.dataValorMercado()).isEqualTo(LocalDate.of(2026, 6, 30));
        assertThat(p.valorMercado()).isEqualByComparingTo("1000.50");
        assertThat(p.dataValorContabil()).isEqualTo(LocalDate.of(2026, 6, 30));
        assertThat(p.valorContabil()).isEqualByComparingTo("900.25");
        assertThat(p.idSociedade()).isEqualTo(1);
        assertThat(p.cnpjCompanhia()).isEqualTo(ITAUSA);
        assertThat(p.conteudo()).contains("|1000.5|").contains("|900.25");
        var semTipo = new LeitorFre.Leitura();
        LeitorFre.lerParticipacoes(semTipo, "p.csv", texto.replace(";Controlada;", ";;"), Set.of(ITAUSA));
        assertThat(semTipo.participacoes().getFirst().tipoSociedade()).isNull();
    }

    @Test
    void numerosComoACvmEscreve() {
        assertThat(Numeros.ler("")).isNull();
        assertThat(Numeros.ler(null)).isNull();
        assertThat(Numeros.ler(" 12.50 ")).isEqualTo(new BigDecimal("12.50"));
        assertThat(Numeros.ler("-3")).isEqualByComparingTo("-3");
        assertThatThrownBy(() -> Numeros.ler("1.234,5")).hasMessage("número inválido");
        assertThat(Numeros.texto(new BigDecimal("12.50"))).isEqualTo("12.5");
        assertThat(Numeros.texto(new BigDecimal("100"))).isEqualTo("100");
        assertThat(Numeros.texto(null)).isEqualTo("null");
        assertThat(Numeros.inteiro(" ")).isNull();
        assertThat(Numeros.inteiro("42")).isEqualTo(42L);
    }
}
