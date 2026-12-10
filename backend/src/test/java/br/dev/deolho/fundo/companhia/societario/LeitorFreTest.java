package br.dev.deolho.fundo.companhia.societario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LeitorFreTest {
    static final String ITAUSA = CamadaFunda.ITAUSA;
    static final String CABECALHO_POSICAO =
            "CNPJ_Companhia;Data_Referencia;Versao;ID_Documento;Nome_Companhia;ID_Acionista;Acionista;"
                    + "Tipo_Pessoa_Acionista;CPF_CNPJ_Acionista;ID_Acionista_Relacionado;Acionista_Relacionado;"
                    + "Tipo_Pessoa_Acionista_Relacionado;CPF_CNPJ_Acionista_Relacionado;"
                    + "Quantidade_Acao_Ordinaria_Circulacao;Percentual_Acao_Ordinaria_Circulacao;"
                    + "Quantidade_Acao_Preferencial_Circulacao;Percentual_Acao_Preferencial_Circulacao;"
                    + "Quantidade_Total_Acoes_Circulacao;Percentual_Total_Acoes_Circulacao;Nacionalidade;Sigla_UF;"
                    + "Residente_Exterior;Representante_Legal;Tipo_Pessoa_Representante_Legal;"
                    + "CPF_CNPJ_Representante_legal;Data_Composicao_Capital_Social;Data_Ultima_Alteracao;"
                    + "Acionista_Controlador;Participante_Acordo_Acionistas\r\n";

    /** Uma linha de posição acionária da Itaúsa, documento 1. */
    static String posicao(
            long id,
            String nome,
            String tipo,
            String doc,
            String pai,
            String on,
            String pctOn,
            String total,
            String pctTotal,
            String controlador) {
        return "61.532.644/0001-15;2026-12-31;2;1;ITAÚSA S.A.;" + id + ";" + nome + ";" + tipo + ";" + doc + ";" + pai
                + ";;;;" + on + ";" + pctOn + ";0;0.000000;" + total + ";" + pctTotal
                + ";Brasil;SP;N;Fulano Representante;PF;111.222.333-96;2026-04-30;2026-05-01;" + controlador
                + ";N\r\n";
    }

    static LeitorFre.Leitura lerPosicoes(String corpo) {
        var leitura = new LeitorFre.Leitura();
        LeitorFre.lerPosicoes(leitura, "pos.csv", CABECALHO_POSICAO + corpo, Set.of(ITAUSA));
        return leitura;
    }

    @Test
    void pessoaFisicaSoEntraSomadaPorNivelSemNomeNemCpf() {
        var leitura = lerPosicoes(posicao(
                        10, "Banco X S.A.", "PJ", "60.872.504/0001-23", "", "100", "10.000000", "100", "10.000000", "S")
                + posicao(11, "MARIA DA SILVA", "PF", "123.456.789-09", "", "30", "3.000000", "40", "4.000000", "S")
                + posicao(12, "JOÃO SOUZA", "PF", "987.654.321-00", "", "20", "2.000000", "25", "2.500000", "N")
                + posicao(13, "ANA COSTA", "PF", "111.444.777-35", "10", "5", "50.000000", "5", "50.000000", "S")
                + posicao(14, "Outros", "", "", "", "800", "80.000000", "800", "80.000000", "N"));
        var posicoes = leitura.posicoes();
        assertThat(posicoes).extracting(PosicaoAcionaria::chave).containsExactly("A10", "A14", "PF:diretos", "PF:10");
        var diretos = posicoes.get(2);
        assertThat(diretos.tipo()).isEqualTo(TipoAcionista.PESSOAS_FISICAS);
        assertThat(diretos.nome()).isNull();
        assertThat(diretos.pessoas()).isEqualTo(2);
        assertThat(diretos.quantidadeOrdinarias()).isEqualByComparingTo("50");
        assertThat(diretos.percentualOrdinarias()).isEqualByComparingTo("5");
        assertThat(diretos.percentualTotal()).isEqualByComparingTo("6.5");
        assertThat(diretos.controladores()).isEqualTo(1);
        assertThat(diretos.linhas()).containsExactly(3, 4);
        assertThat(diretos.dataUltimaAlteracao()).isNull();
        assertThat(posicoes.get(3).idPai()).isEqualTo(10L);
        assertThat(posicoes.get(1).tipo()).isEqualTo(TipoAcionista.OUTROS);
        var pj = posicoes.getFirst();
        assertThat(pj.cnpj()).isEqualTo("60872504000123");
        assertThat(pj.nome()).isEqualTo("Banco X S.A.");
        var tudo = posicoes.toString();
        assertThat(tudo).doesNotContain("MARIA", "JOÃO", "ANA", "Fulano", "123.456.789", "987.654.321");
        assertThat(TipoAcionista.CPF.matcher(tudo).find()).isFalse();
    }

    @Test
    void somaFicaNulaSeUmaPessoaNaoInformouONumero() {
        var leitura = lerPosicoes(posicao(11, "A", "PF", "", "", "30", "3.000000", "", "", "N")
                + posicao(12, "B", "PF", "", "", "20", "2.000000", "25", "2.500000", "N"));
        var pf = leitura.posicoes().getFirst();
        assertThat(pf.quantidadeOrdinarias()).isEqualByComparingTo("50");
        assertThat(pf.quantidadeTotal()).isNull();
        assertThat(pf.percentualTotal()).isNull();
    }

    @Test
    void oQueEstaAbaixoDeUmaPessoaFisicaNaoEntraESoEContado() {
        var leitura = lerPosicoes(posicao(11, "MARIA", "PF", "123.456.789-09", "", "30", "3.0", "30", "3.0", "N")
                + posicao(
                        12, "Holding da Maria Ltda.", "PJ", "11.222.333/0001-81", "11", "1", "100.0", "1", "100.0", "N")
                + posicao(13, "Outros", "", "", "12", "0", "0.0", "0", "0.0", "N"));
        assertThat(leitura.posicoes()).extracting(PosicaoAcionaria::chave).containsExactly("PF:diretos");
        assertThat(leitura.linhasAbaixoDePessoaFisica()).containsEntry(1L, 2);
    }

    @Test
    void documentoComOnzeDigitosOuNomeComCpfViraPessoaFisicaMesmoMarcadoComoPj() {
        assertThat(TipoAcionista.classificar("PJ", "12345678909", "X")).isEqualTo(TipoAcionista.PESSOAS_FISICAS);
        assertThat(TipoAcionista.classificar("PJ", "", "JOSÉ 123.456.789-09 ME"))
                .isEqualTo(TipoAcionista.PESSOAS_FISICAS);
        assertThat(TipoAcionista.classificar("PJ", "60.872.504/0001-23", "Itaú"))
                .isEqualTo(TipoAcionista.PJ);
        assertThat(TipoAcionista.classificar("PJ", "", "BlackRock, Inc.")).isEqualTo(TipoAcionista.PJ);
        assertThat(TipoAcionista.classificar("", "", "Ações Tesouraria")).isEqualTo(TipoAcionista.TESOURARIA);
        assertThat(TipoAcionista.classificar("", "", "OUTROS")).isEqualTo(TipoAcionista.OUTROS);
        assertThat(TipoAcionista.classificar("", "", "Fulano")).isNull();
        assertThat(TipoAcionista.classificar("XX", "", "Outros")).isNull();
        assertThat(TipoAcionista.classificar("", "60.872.504/0001-23", "Outros"))
                .isNull();
        assertThat(TipoAcionista.classificar(null, null, null)).isNull();
        // 14 dígitos com CPF no meio não é CPF
        assertThat(TipoAcionista.classificar("PJ", "60872504000123", "Itaú")).isEqualTo(TipoAcionista.PJ);
    }

    @Test
    void pjComDocumentoQueNaoEhCnpjValidoFicaSemCnpj() {
        var leitura = lerPosicoes(posicao(10, "BlackRock, Inc.", "PJ", "", "", "0", "0.0", "1", "3.5", "N")
                + posicao(11, "Fundo Y", "PJ", "11.111.111/1111-11", "", "0", "0.0", "1", "1.0", "N"));
        assertThat(leitura.posicoes()).extracting(PosicaoAcionaria::cnpj).containsExactly(null, null);
    }

    @Test
    void linhaSemTipoReconhecidoRecusaODocumentoInteiro() {
        var leitura =
                lerPosicoes(posicao(10, "Banco X S.A.", "PJ", "60.872.504/0001-23", "", "1", "1.0", "1", "1.0", "N")
                        + posicao(11, "Fulano Sem Tipo", "", "", "", "1", "1.0", "1", "1.0", "N"));
        assertThat(leitura.recusas()).containsKey(1L);
        assertThat(leitura.recusas().get(1L)).contains("linha 3", "tipo de acionista");
        var m = MontagemFre.montar(List.of(entrega(1)), leitura);
        assertThat(m.documentos()).isEmpty();
        assertThat(m.recusas()).extracting(MontagemFre.Recusa::idDocumento).containsExactly(1L);
    }

    static EntregaFre entrega(long id) {
        return new EntregaFre(
                ITAUSA,
                java.time.LocalDate.of(2026, 12, 31),
                2,
                "ITAÚSA S.A.",
                "007617",
                "FRE WEB",
                id,
                java.time.LocalDate.of(2026, 7, 3),
                "http://www.rad.cvm.gov.br/x?NumeroSequencialDocumento=" + id,
                "fre_cia_aberta_2026.csv",
                2);
    }

    static final String CABECALHO_PARTICIPACAO =
            "CNPJ_Companhia;Data_Referencia;Versao;ID_Documento;Nome_Companhia;ID_Sociedade;Razao_Social;CNPJ;"
                    + "Tipo_Sociedade;Descricao_Atividades;Pais_Sede;UF_Sede;Municipio_Sede;Participacao_Emissor;"
                    + "Possui_Registro_CVM;Codigo_CVM;Razao_Aquisicao_Manutencao;Data_Valor_Mercado;"
                    + "Data_Valor_Contabil;Valor_Mercado;Valor_Contabil\r\n";

    @Test
    void participacaoGuardaOPercentualComoVeioEOCnpjSoQuandoValido() {
        var texto = CABECALHO_PARTICIPACAO
                + "61.532.644/0001-15;2026-12-31;2;1;ITAÚSA S.A.;930824;AEGEA;08827501000158;;;;;;13.27000000;;;;;;;\r\n"
                + "61.532.644/0001-15;2026-12-31;2;1;ITAÚSA S.A.;930830;ITH ZUX CAYMAN;00000000000000;;;;;;100.00000000;;;;;;;\r\n"
                + "61.532.644/0001-15;2026-12-31;2;1;ITAÚSA S.A.;930831;SEM PERCENTUAL;NA;;;;;;;;;;;;;\r\n"
                + "60.872.504/0001-23;2026-12-31;5;9;ITAU;1;OUTRA;04676564000108;;;;;;1.0;;;;;;;\r\n";
        var leitura = new LeitorFre.Leitura();
        LeitorFre.lerParticipacoes(leitura, "p.csv", texto, Set.of(ITAUSA));
        var p = leitura.participacoes();
        assertThat(p).hasSize(3);
        assertThat(p.get(0).cnpjSociedade()).isEqualTo("08827501000158");
        assertThat(p.get(0).percentual()).isEqualTo(new BigDecimal("13.27000000"));
        assertThat(p.get(0).linha()).isEqualTo(2);
        assertThat(p.get(1).cnpjSociedade()).isNull();
        assertThat(p.get(1).documentoInformado()).isEqualTo("00000000000000");
        assertThat(p.get(2).percentual()).isNull();
        assertThat(p.get(2).documentoInformado()).isEqualTo("NA");
        assertThat(CamadaFunda.cnpjs(p)).containsExactlyInAnyOrder(ITAUSA, "08827501000158");
    }

    @Test
    void numeroInvalidoRecusaODocumento() {
        var texto = CABECALHO_PARTICIPACAO
                + "61.532.644/0001-15;2026-12-31;2;1;ITAÚSA S.A.;1;AEGEA;08827501000158;;;;;;13,27;;;;;;;\r\n";
        var leitura = new LeitorFre.Leitura();
        LeitorFre.lerParticipacoes(leitura, "p.csv", texto, Set.of(ITAUSA));
        assertThat(leitura.recusas().get(1L)).contains("número inválido");
    }

    @Test
    void indiceComTodasAsVersoesEDocumentoRepetidoRecusaOArquivo() {
        var cabecalho = "CNPJ_CIA;DT_REFER;VERSAO;DENOM_CIA;CD_CVM;CATEG_DOC;ID_DOC;DT_RECEB;LINK_DOC\r\n";
        var linha1 = "61.532.644/0001-15;2026-12-31;1;ITAÚSA S.A.;007617;FRE WEB;158624;2026-05-29;"
                + "http://www.rad.cvm.gov.br/x?NumeroSequencialDocumento=158624\r\n";
        var linha2 = "61.532.644/0001-15;2026-12-31;2;ITAÚSA S.A.;007617;FRE WEB;159348;2026-07-03;"
                + "http://www.rad.cvm.gov.br/x?NumeroSequencialDocumento=159348\r\n";
        var outra = "00.000.000/0001-91;2026-12-31;1;BB;001023;FRE WEB;1;2026-05-29;http://x\r\n";
        var entregas = LeitorFre.lerIndice("i.csv", cabecalho + linha1 + linha2 + outra, Set.of(ITAUSA));
        assertThat(entregas).extracting(EntregaFre::versao).containsExactly(1, 2);
        assertThat(entregas.get(1).dataEntrega()).isEqualTo(java.time.LocalDate.of(2026, 7, 3));
        assertThat(entregas.get(1).linha()).isEqualTo(3);
        assertThatThrownBy(() -> LeitorFre.lerIndice("i.csv", cabecalho + linha1 + linha1, Set.of(ITAUSA)))
                .hasMessageContaining("documento repetido");
        assertThatThrownBy(() -> LeitorFre.lerIndice(
                        "i.csv", cabecalho + linha1.replace("http://www", "ftp://www"), Set.of(ITAUSA)))
                .hasMessageContaining("link");
        assertThatThrownBy(() -> LeitorFre.arquivo("remuneracao_total_orgao", 2026))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(LeitorFre.arquivo("capital_social", 2026)).isEqualTo("fre_cia_aberta_capital_social_2026.csv");
        assertThat(LeitorFre.indice(2026)).isEqualTo("fre_cia_aberta_2026.csv");
    }

    @Test
    void montagemRecusaDocumentoSemIndiceOuComVersaoDiferente() {
        var texto = CABECALHO_PARTICIPACAO
                + "61.532.644/0001-15;2026-12-31;2;1;ITAÚSA S.A.;1;AEGEA;08827501000158;;;;;;13.27;;;;;;;\r\n"
                + "61.532.644/0001-15;2026-12-31;3;2;ITAÚSA S.A.;1;AEGEA;08827501000158;;;;;;13.27;;;;;;;\r\n"
                + "61.532.644/0001-15;2026-12-31;9;3;ITAÚSA S.A.;1;AEGEA;08827501000158;;;;;;13.27;;;;;;;\r\n"
                + "61.532.644/0001-15;2026-12-31;2;1;ITAÚSA S.A.;2;IUPAR;04676564000108;;;;;;66.53;;;;;;;\r\n";
        var leitura = new LeitorFre.Leitura();
        LeitorFre.lerParticipacoes(leitura, "p.csv", texto, Set.of(ITAUSA));
        var m = MontagemFre.montar(List.of(entrega(1), entrega(2)), leitura);
        assertThat(m.documentos()).hasSize(1);
        assertThat(m.documentos().getFirst().participacoes()).hasSize(2);
        assertThat(m.recusas())
                .extracting(MontagemFre.Recusa::idDocumento, MontagemFre.Recusa::motivo)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(
                                2L, "companhia, data de referência ou versão diferentes das do índice"),
                        org.assertj.core.groups.Tuple.tuple(3L, "documento sem linha no índice"));
    }

    @Test
    void conteudoNaoDependeDaOrdemNemDaLinhaENemDaEscritaDoNumero() {
        var a = CABECALHO_PARTICIPACAO
                + "61.532.644/0001-15;2026-12-31;2;1;ITAÚSA S.A.;1;AEGEA;08827501000158;;;;;;13.27;;;;;;;\r\n"
                + "61.532.644/0001-15;2026-12-31;2;1;ITAÚSA S.A.;2;IUPAR;04676564000108;;;;;;66.53;;;;;;;\r\n";
        var b = CABECALHO_PARTICIPACAO
                + "61.532.644/0001-15;2026-12-31;2;1;ITAÚSA S.A.;2;IUPAR;04676564000108;;;;;;66.5300;;;;;;;\r\n"
                + "61.532.644/0001-15;2026-12-31;2;1;ITAÚSA S.A.;1;AEGEA;08827501000158;;;;;;13.27;;;;;;;\r\n";
        var c = a.replace("13.27", "13.28");
        assertThat(conteudo(a)).isEqualTo(conteudo(b)).isNotEqualTo(conteudo(c));
    }

    private static String conteudo(String texto) {
        var leitura = new LeitorFre.Leitura();
        LeitorFre.lerParticipacoes(leitura, "p.csv", texto, Set.of(ITAUSA));
        return MontagemFre.montar(List.of(entrega(1)), leitura)
                .documentos()
                .getFirst()
                .conteudo();
    }
}
