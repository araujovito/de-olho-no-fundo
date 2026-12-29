// Conciliação de carteira de um FII de papel, sobre a resposta de GET /api/fundos/papel/{ticker}/conciliacao: resumo
// REVISADO da ligação, por código do título, entre o relatório do gestor e a carteira declarada à CVM numa data.
// Barra de proporção com a parte ligada cheia e a parte não ligada hachurada; o aviso da API fica junto das métricas.
// Relatório em milhões de reais e informe em reais: as duas unidades aparecem em blocos separados e não são comparadas.
// Fora de REVISADO, a situação em palavra e nenhum número (nunca zero). 404 é "não disponível para este fundo".
import { h, AvisoDaApi, EstadoSemDados, Linha, NaoDivulgado, Proporcao, Proveniencia, Situacao, TabelaPeca } from './comum.mjs';
import { dia, diaDoInstante, inteiro, plural, porcento, reais, reaisEmMilhoes } from './fontes.mjs';
import { LIMITE_DA_LIGACAO, O_QUE_E, textosDaConciliacao, validarConciliacao } from './conciliacao.mjs';

function Divergencias({ itens }) {
  const tabela = h(TabelaPeca, { legenda: 'Tranches classificadas como divergentes, na ordem do relatório',
    colunas: [{ titulo: 'Ordem no relatório' }, { titulo: 'Código do título' }, { titulo: 'No relatório (R$ milhões)', numero: true },
      { titulo: 'No informe (R$)', numero: true }],
    linhas: itens.map(d => [inteiro(d.ordemRelatorio), h('span', { className: 'mono-dado' }, d.codigo), reaisEmMilhoes(d.relatorioMilhoes), reais(d.informeReais)]) });
  // Lista longa fica recolhida; curta, à vista.
  return itens.length > 12 ? h('details', null, h('summary', null, 'Ver as ' + plural(itens.length, 'tranche divergente', 'tranches divergentes')), tabela) : tabela;
}

/**
 * @param {{ ticker: string, dados?: object|null, modo?: 'api'|'ausente'|'erro'|'sem-api' }} props `dados` é a resposta
 *   do endpoint; `modo` é o de consultar() (app/api.mjs). Sem `modo`, dados nulos valem como 'ausente' (404).
 */
export default function ConciliacaoCarteira({ ticker, dados = null, modo, ficha }) {
  const r = validarConciliacao(dados, ticker, modo, ficha);
  if (r.estado !== 'com-dados') return h(EstadoSemDados, { estado: r.estado, textos: textosDaConciliacao(r), textura: r.textura, intro: O_QUE_E });
  const c = r.resumo;
  return h('div', { className: 'peca-conciliacao', 'data-estado': r.estado },
    h('p', { className: 'peca-intro' }, O_QUE_E, ' A carteira declarada é a do informe trimestral.'),
    h('div', { className: 'peca-conciliacao-corpo' },
      h('div', { className: 'peca-conciliacao-medida' },
        h('p', null, h(Situacao, { textura: r.textura }, r.rotulo)),
        h('p', { className: 'peca-data' }, 'Data de referência: ', h('time', { dateTime: r.dataReferencia }, dia(r.dataReferencia)),
          '. Revisado em ', h('time', { dateTime: c.revisadoEm }, diaDoInstante(c.revisadoEm)), '.'),
        h('p', { className: 'peca-numero-grande' }, porcento(c.fracaoInformeLigada)),
        h('p', { className: 'peca-denominador' }, 'do valor em certificados de recebíveis imobiliários (CRI) e certificados de recebíveis do agronegócio (CRA) ',
          'do informe trimestral está ligado por código a uma linha do relatório.'),
        h(Proporcao, { fracao: c.fracaoInformeLigada }),
        h(AvisoDaApi, null, c.aviso),
        h('p', { className: 'peca-limite' }, LIMITE_DA_LIGACAO, ' Cobertura não é medida de risco.')),
      h('div', { className: 'peca-conciliacao-numeros' },
        h('p', { className: 'peca-rotulo' }, 'No informe trimestral, em reais'),
        h('dl', { className: 'pontilhada' },
          h(Linha, { rotulo: 'Total em CRI e CRA', valor: reais(c.totalInformeReais) }),
          h(Linha, { rotulo: 'Valor ligado por código', valor: reais(c.valorInformeLigadoReais) }),
          h(Linha, { rotulo: 'Valor não ligado', valor: reais(c.valorInformeNaoLigadoReais) }),
          h(Linha, { rotulo: 'Lotes ligados', valor: inteiro(c.lotesLigados) }),
          h(Linha, { rotulo: 'Lotes sem chave (sem código para ligar)', valor: inteiro(c.lotesSemChave) }),
          h(Linha, { rotulo: 'Lotes sem linha (código fora do relatório)', valor: inteiro(c.lotesSemLinha) })),
        h('p', { className: 'peca-rotulo' }, 'No relatório do gestor, em milhões de reais'),
        h('dl', { className: 'pontilhada' },
          h(Linha, { rotulo: 'Total em CRI e CRA', valor: reaisEmMilhoes(c.totalRelatorioMilhoes) }),
          h(Linha, { rotulo: 'Linhas agrupadas (vários títulos numa só)', valor: inteiro(c.linhasAgrupadas) }),
          h(Linha, { rotulo: 'Valor das linhas agrupadas', valor: reaisEmMilhoes(c.valorLinhasAgrupadasMilhoes) })),
        h('p', { className: 'legenda' }, 'As duas fontes usam unidades diferentes. Os totais não são somados nem comparados aqui.'))),
    h('h3', null, 'Tranches por classificação'),
    h('p', { className: 'legenda' }, 'Tranche é cada linha de título no relatório do gestor. A classificação descreve a comparação com o informe, não a causa.'),
    c.tranches.length ? h('dl', { className: 'pontilhada peca-tranches' }, c.tranches.map(t =>
      h(Linha, { key: t.classe ?? 'outra', rotulo: t.rotulo, valor: inteiro(t.tranches) })))
      : h('p', null, h(NaoDivulgado, null, 'nenhuma classificação informada')),
    h('h3', null, 'Tranches divergentes'),
    c.divergencias.length ? h(Divergencias, { itens: c.divergencias })
      : h('p', null, 'Nenhuma tranche classificada como divergente neste resumo. Isso não confirma igualdade de valor nas demais.'),
    c.divergencias.length ? h('p', { className: 'legenda' }, 'O valor do relatório está em milhões de reais e o do informe, em reais. ',
      'Um mesmo código pode ter mais de uma tranche. Divergência documentada não mede perda nem atraso.') : null,
    h('ul', { className: 'peca-fontes-lista' },
      h(Proveniencia, { rotulo: 'Informe trimestral', titulo: 'arquivo de ' + r.dataReferencia.slice(0, 4), origem: 'Portal de Dados Abertos da CVM', fonte: c.informe }),
      h(Proveniencia, { rotulo: 'Relatório do gestor', titulo: 'documento de ' + dia(r.dataReferencia), origem: 'Fundos.NET', fonte: c.relatorio }),
      h('li', { className: 'linha-fonte peca-fonte' }, 'Conciliação: versão ' + c.versaoConciliacao,
        h('span', { className: 'peca-sha' }, ' SHA-256 ', h('code', null, c.conteudoSha256)))),
    h('p', { className: 'nota-rodape' }, 'Lote é cada linha de título no informe trimestral. ',
      'A fração é sobre o valor em CRI e CRA do informe, que não é o patrimônio líquido do fundo. ',
      'Lote sem linha e tranche divergente não medem perda nem atraso.'));
}
