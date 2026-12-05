package br.dev.deolho.fundo.carteira.cda;

import br.dev.deolho.fundo.carteira.DocumentoRecusado;
import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.carteira.cda.PosicaoCda.*;
import br.dev.deolho.fundo.fundosnet.DocumentoGuardado;
import br.dev.deolho.fundo.fundosnet.ProcessadorDocumento;
import br.dev.deolho.fundo.fundosnet.TipoColetado;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lê uma CDA guardada, confere a leitura e grava a carteira, as posições e as verificações.
 *
 * <p>Tudo numa transação: ou a carteira entra inteira com as verificações que a aprovaram, ou entram só as
 * verificações que explicam a recusa. Nunca meia carteira.
 */
@Component
public class ProcessadorCda implements ProcessadorDocumento {
    private final LeitorCda leitor;
    private final JdbcTemplate banco;

    public ProcessadorCda(LeitorCda leitor, JdbcTemplate banco) {
        this.leitor = leitor;
        this.banco = banco;
    }

    @Override
    public TipoColetado tipo() {
        return TipoColetado.CDA;
    }

    @Override
    public boolean processado(long documentoId) {
        return Boolean.TRUE.equals(banco.queryForObject(
                "select exists(select 1 from carteira_cda where documento_id=?)", Boolean.class, documentoId));
    }

    @Override
    @Transactional
    public Processamento processar(DocumentoGuardado documento) {
        // Trava o documento: duas importações ao mesmo tempo não gravam a mesma carteira duas vezes
        banco.queryForObject("select id from documento_fundosnet where id=? for update", Long.class, documento.id());
        if (processado(documento.id())) return Processamento.aceito(0, "já importada por outra execução");

        var nome = "Fundos.NET id " + documento.id();
        var verificacoes = new ArrayList<Verificacao>();
        CarteiraCda cda = null;
        try {
            cda = leitor.ler(documento.conteudo(), nome);
            verificacoes.add(Verificacao.bloqueante(
                    "leitura-cda", true, "XML urn:cda lido: " + cda.posicoes().size() + " posições"));
            verificacoes.addAll(cda.verificar(documento.cnpjFundo()));
            verificacoes.add(competenciaDaListagem(cda, documento));
        } catch (DocumentoRecusado e) {
            verificacoes.add(Verificacao.bloqueante("leitura-cda", false, e.getMessage()));
        }

        // Uma tentativa anterior recusada deixou verificações; elas são substituídas pelas desta leitura
        banco.update("delete from verificacao_documento where documento_id=?", documento.id());
        var agora = OffsetDateTime.ofInstant(Instant.now(), ZoneOffset.UTC);
        banco.batchUpdate(
                """
                insert into verificacao_documento(documento_id,regra,gravidade,aprovada,detalhe,verificado_em)
                values (?,?,?,?,?,?)
                """,
                verificacoes.stream()
                        .map(v -> new Object[] {
                            documento.id(), v.regra(), v.gravidade().name(), v.aprovada(), v.detalhe(), agora
                        })
                        .toList());

        try {
            Verificacao.exigir(nome, verificacoes);
        } catch (DocumentoRecusado e) {
            return Processamento.recusado(e.getMessage());
        }

        banco.update(
                """
                insert into carteira_cda(documento_id,cnpj_fundo,competencia,gerado_em,patrimonio_liquido,importado_em)
                values (?,?,?,?,?,?)
                """,
                documento.id(),
                cda.cnpjFundo(),
                cda.competencia().atDay(1),
                cda.geradoEm(),
                cda.patrimonioLiquido(),
                agora);
        banco.batchUpdate(
                """
                insert into posicao_cda(documento_id,ordem,bloco,caminho_xml,codigo_tipo_ativo,codigo_tipo_aplicacao,
                    codigo_selic,descricao,emissor_cnpj,emissor_nome,cnpj_fundo_investido,vencimento,remuneracao,
                    indexador,percentual_indexador,spread,taxa_pre,registrado_cetip,empresa_ligada,
                    dias_confidencialidade,quantidade,valor,natureza)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                cda.posicoes().stream().map(p -> linha(documento.id(), p)).toList());
        var informativas = verificacoes.stream()
                .filter(v -> !v.aprovada())
                .map(Verificacao::regra)
                .toList();
        return Processamento.aceito(
                cda.posicoes().size(),
                "competência " + cda.competencia() + ", PL " + cda.patrimonioLiquido()
                        + (informativas.isEmpty() ? "" : ", divergências informativas " + informativas));
    }

    /**
     * A competência no XML precisa ser a da listagem do Fundos.NET. Se não for, o documento foi entregue com o
     * rótulo errado ou o arquivo não é o que se pensa; nos dois casos a carteira iria para o mês errado.
     */
    private static Verificacao competenciaDaListagem(CarteiraCda cda, DocumentoGuardado documento) {
        if (documento.competencia() == null)
            return Verificacao.informativa(
                    "competencia-da-listagem",
                    false,
                    "a listagem não informa competência; a do XML é " + cda.competencia());
        return Verificacao.bloqueante(
                "competencia-da-listagem",
                cda.competencia().equals(documento.competencia()),
                "XML de " + cda.competencia() + ", listagem do Fundos.NET de " + documento.competencia());
    }

    private static Object[] linha(long documentoId, PosicaoCda posicao) {
        String bloco, selic = null, descricao = null, fundoInvestido = null;
        String remuneracao = null, indexador = null;
        Integer tipoAtivo = null;
        Parte emissor = null;
        LocalDate vencimento = null;
        BigDecimal percentual = null, spread = null, taxaPre = null;
        Boolean cetip = null;
        var natureza = Natureza.ATIVO;
        switch (posicao) {
            case TituloPublico t -> {
                bloco = "TIT_PUB";
                selic = t.codigoSelic();
                vencimento = t.vencimento();
            }
            case CreditoPrivado c -> {
                bloco = "TIT_AGRO_CRED_PRIV";
                tipoAtivo = c.tipoAtivo();
                emissor = c.emissor();
                vencimento = c.vencimento();
                cetip = c.registradoNaCetip();
                switch (c.remuneracao()) {
                    case Remuneracao.PosFixada f -> {
                        remuneracao = "POS_FIXADA";
                        indexador = f.indexador();
                        percentual = f.percentualIndexador();
                        spread = f.spread();
                    }
                    case Remuneracao.PreFixada f -> {
                        remuneracao = "PRE_FIXADA";
                        taxaPre = f.taxa();
                    }
                    case Remuneracao.NaoInformada n -> remuneracao = "NAO_INFORMADA";
                }
            }
            case CotaDeFundo c -> {
                bloco = "COTAS";
                fundoInvestido = c.cnpjFundo();
            }
            case OutroAtivo o -> {
                // DEMAIS_N_CODIF, DEMAIS_CODIF ou DEP_PRAZO_TIT_IF: o bloco de origem está no caminho
                bloco = o.caminho()
                        .substring("LISTA_ATIV/".length(), o.caminho().indexOf('['));
                tipoAtivo = o.tipoAtivo();
                descricao = o.descricao();
                emissor = o.emissor().orElse(null);
                natureza = o.natureza();
            }
        }
        var aplicacao = posicao.aplicacao();
        return new Object[] {
            documentoId,
            posicao.ordem(),
            bloco,
            posicao.caminho(),
            tipoAtivo,
            aplicacao.tipoAplicacao(),
            selic,
            descricao,
            emissor == null ? null : emissor.cnpj(),
            emissor == null ? null : emissor.nome(),
            fundoInvestido,
            vencimento,
            remuneracao,
            indexador,
            percentual,
            spread,
            taxaPre,
            cetip,
            aplicacao.empresaLigada(),
            aplicacao.diasConfidencialidade(),
            aplicacao.quantidade(),
            posicao.valor(),
            natureza.name()
        };
    }
}
