// Conciliação documental de um FII de papel numa competência, sobre a resposta de
// GET /api/fundos/papel/{ticker}/conciliacao/{competencia}: resumo REVISADO da associação entre o informe trimestral,
// o relatório do gestor e o cadastro mensal de CRI daquele mês. Peça irmã de ConciliacaoCarteira (resumo da maior
// data, em outro formato). A situação de revisão é palavra em carimbo; fora de "revisado", nenhum número (nunca zero).
// Informe em reais e relatório em milhões de reais ficam em blocos separados e não são comparados.
import { h, EstadoSemDados, Linha, NaoDivulgado, Proporcao, Proveniencia, Situacao, TabelaPeca } from './comum.mjs';
import { dia, diaDoInstante, inteiro, mes, porcento, reais, reaisEmMilhoes } from './fontes.mjs';
import { LIMITE_DA_LIGACAO } from './conciliacao.mjs';
import { O_QUE_E_NA_COMPETENCIA, textosDaConciliacaoDaCompetencia, validarConciliacaoDaCompetencia } from './conciliacao-competencia.mjs';

/**
 * @param {{ ticker: string, competencia: string, dados?: object|null, modo?: 'api'|'ausente'|'erro'|'sem-api', nivel?: 3|4 }} props
 *   `competencia` é o mês pedido ("AAAA-MM"); `dados` é a resposta do endpoint; `modo` é o de consultar()
 *   (app/api.mjs). `nivel` é o nível dos subtítulos internos (3 num caderno próprio, 4 sob um h3).
 */
export default function ConciliacaoCompetencia({ ticker, competencia, dados = null, modo, nivel = 3, ficha }) {
  const r = validarConciliacaoDaCompetencia(dados, ticker, competencia, modo, ficha);
  if (r.estado !== 'com-dados') return h(EstadoSemDados, { estado: r.estado, textos: textosDaConciliacaoDaCompetencia(r), textura: r.textura,
    intro: O_QUE_E_NA_COMPETENCIA });
  const c = r.resumo, H = 'h' + nivel;
  return h('div', { className: 'peca-conciliacao peca-conciliacao-mes', 'data-estado': r.estado },
    h('p', { className: 'peca-intro' }, O_QUE_E_NA_COMPETENCIA, ' Aqui a ligação exige a mesma chave nos três documentos: emissora, emissão e série. ',
      'Os três são o informe trimestral, o relatório do gestor e o cadastro mensal dos certificados de recebíveis imobiliários (CRI).'),
    h('div', { className: 'peca-conciliacao-corpo' },
      h('div', { className: 'peca-conciliacao-medida' },
        h('p', null, h(Situacao, { textura: r.textura }, r.rotulo)),
        h('p', { className: 'peca-data' }, 'Competência (mês a que os números se referem): ', h('time', { dateTime: r.competencia }, mes(r.competencia)),
          '. Data de referência: ', h('time', { dateTime: r.dataReferencia }, dia(r.dataReferencia)),
          '. Revisado em ', h('time', { dateTime: c.revisadoEm }, diaDoInstante(c.revisadoEm)), '.'),
        h('p', { className: 'peca-numero-grande' }, porcento(c.fracaoInformeLigada)),
        h('p', { className: 'peca-denominador' }, 'do valor em CRI e em certificados de recebíveis do agronegócio (CRA) do informe trimestral ',
          'está ligado sem ambiguidade a uma linha do relatório.'),
        h(Proporcao, { fracao: c.fracaoInformeLigada, ligada: 'ligado sem ambiguidade', resto: 'sem vínculo' }),
        h('p', { className: 'peca-limite' }, LIMITE_DA_LIGACAO, ' A cobertura mede identificação documental, não risco.')),
      h('div', { className: 'peca-conciliacao-numeros' },
        h('p', { className: 'peca-rotulo' }, 'No informe trimestral, em reais'),
        h('dl', { className: 'pontilhada' },
          h(Linha, { rotulo: 'Total em CRI e CRA', valor: reais(c.totalInformeReais) }),
          h(Linha, { rotulo: 'Valor ligado', valor: reais(c.valorInformeLigadoReais) }),
          h(Linha, { rotulo: 'Valor sem vínculo', valor: reais(c.valorInformeSemVinculoReais) }),
          h(Linha, { rotulo: 'Lotes no informe', valor: inteiro(c.lotesInforme) }),
          h(Linha, { rotulo: 'Lotes ligados', valor: inteiro(c.lotesLigados) }),
          h(Linha, { rotulo: 'Lotes sem vínculo', valor: inteiro(c.lotesSemVinculo) })),
        h('p', { className: 'peca-rotulo' }, 'No relatório do gestor'),
        h('dl', { className: 'pontilhada' },
          h(Linha, { rotulo: 'Total impresso no relatório', valor: reaisEmMilhoes(c.totalRelatorioMilhoes) }),
          h(Linha, { rotulo: 'Linhas de título', valor: inteiro(c.linhasRelatorio) }),
          h(Linha, { rotulo: 'Linhas sem vínculo', valor: inteiro(c.linhasRelatorioSemVinculo) })),
        h('p', { className: 'legenda' }, 'O relatório publica o total em milhões de reais e o informe, em reais. Os totais não são somados nem comparados aqui.'))),
    h(H, null, 'Lotes do informe, por estado da ligação'),
    h('p', { className: 'legenda' }, 'Lote é cada linha de título no informe trimestral. O estado descreve o que a comparação dos documentos encontrou, não a causa. ',
      'Só o primeiro estado é ligação; os demais são lacunas ou divergências, e continuam à vista.'),
    h(TabelaPeca, { legenda: 'Lotes do informe trimestral por estado da ligação, com o valor no informe',
      colunas: [{ titulo: 'Estado da ligação' }, { titulo: 'Lotes', numero: true }, { titulo: 'Valor no informe (R$)', numero: true }],
      linhas: c.estados.map(e => [e.rotulo, inteiro(e.lotes), e.valor === null ? h(NaoDivulgado, null, 'valor não informado') : reais(e.valor)]) }),
    h('ul', { className: 'peca-fontes-lista' },
      h(Proveniencia, { rotulo: 'Informe trimestral', titulo: 'arquivo de ' + r.dataReferencia.slice(0, 4), origem: 'Portal de Dados Abertos da CVM', fonte: c.informe }),
      h(Proveniencia, { rotulo: 'Relatório do gestor', titulo: 'relatório de ' + mes(r.competencia), origem: 'Fundos.NET', fonte: c.relatorio }),
      h(Proveniencia, { rotulo: 'Cadastro mensal de CRI', titulo: 'informes mensais de CRI de ' + mes(r.competencia), origem: 'Portal de Dados Abertos da CVM',
        fonte: c.cadastroCri }),
      h('li', { className: 'linha-fonte peca-fonte' }, 'Resultado conferido na revisão:',
        h('span', { className: 'peca-sha' }, ' SHA-256 ', h('code', null, c.conteudoSha256)))),
    h('p', { className: 'nota-rodape' }, 'A fração é sobre o valor em CRI e CRA do informe, que não é o patrimônio líquido do fundo. ',
      'Lote sem vínculo não mede perda nem atraso. ',
      'O detalhe de cada posição e o parecer da revisão não são publicados pela fonte.'));
}
