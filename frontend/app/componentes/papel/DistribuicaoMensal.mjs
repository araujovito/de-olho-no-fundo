// Resultado e distribuição mês a mês de um FII de papel, sobre a resposta de
// GET /api/v1/fundos/papel/{ticker}/dividendos. Tabela, não gráfico: a série validada tem poucos meses e cada linha
// precisa do documento ao lado. A cobertura é a que o backend calculou; quando ele não a sustenta, a célula diz isso.
import { h, EstadoSemDados, NaoDivulgado, TabelaPeca } from './comum.mjs';
import { dia, mes, plural, porcento, reais, reaisPorCota, textosComuns } from './fontes.mjs';
import { validarDistribuicao } from './distribuicao.mjs';

const lista = competencias => competencias.map(mes).join(', ');

function textos(r) {
  if (r.estado === 'sem-serie') return { carimbo: 'Sem série validada', paragrafos: [
    'Não há mês com resultado e distribuição validados para este fundo entre ' + mes(r.de) + ' e ' + mes(r.ate) + '.',
    'Nenhum resultado, distribuição ou cobertura é exibido, e nada foi estimado.',
    'A falta da série não diz que o fundo deixou de distribuir.'] };
  if (r.estado === 'nao-disponivel') return { carimbo: 'Sem acompanhamento', paragrafos: [
    'O acompanhamento de resultado e distribuição não está disponível para este fundo.', 'Nada foi estimado.'] };
  return textosComuns(r.estado);
}

function Documento({ fonte }) {
  const partes = [fonte.pagina && 'página ' + fonte.pagina, fonte.versao && 'versão ' + fonte.versao,
    fonte.dataEntrega && 'entregue em ' + dia(fonte.dataEntrega)].filter(Boolean).join(', ');
  return h('span', null, h('a', { href: fonte.url, rel: 'noopener noreferrer' }, 'relatório do gestor'), partes ? h('small', null, partes) : null);
}

/** @param {{ ticker: string, dados?: object|null, modo?: 'api'|'ausente'|'erro'|'sem-api' }} props */
const SITUACAO_DISTRIBUICAO = Object.freeze({
  PAGAMENTO_REPORTADO_GESTOR: 'Pagamento informado pelo gestor',
  DISTRIBUICAO_REPORTADA_GESTOR: 'Distribuição reportada pelo gestor',
  DISTRIBUICAO_TABELA: 'Distribuição na tabela do gestor',
  DISTRIBUICAO_PREVISTA: 'Distribuição prevista, sem confirmação de pagamento',
});

function DetalhesGestor({ meses }) {
  const porCota = n => n === null ? h(NaoDivulgado) : reaisPorCota(n);
  const valor = n => n === null ? h(NaoDivulgado) : reais(n);
  return h('div', null,
    h('h3', null, 'Composição e situação da distribuição'),
    h('p', { className: 'legenda' }, 'Saldo de resultado publicado não é saldo bancário. ',
      'Ganhos de capital e receita extraordinária são rubricas do gestor, não uma medida de resultado recorrente. ',
      'Não calculamos resultado recorrente sem a decomposição completa.'),
    meses.map(m => {
      const d = m.demonstrativo;
      return h('details', { key: m.competencia },
        h('summary', null, mes(m.competencia), ' · ', SITUACAO_DISTRIBUICAO[d.situacao]),
        h('dl', null,
          h('dt', null, 'Saldo de resultado publicado (R$ por cota)'), h('dd', null, porCota(d.saldo)),
          h('dt', null, 'Receita extraordinária (R$)'), h('dd', null, valor(d.extraordinario)),
          h('dt', null, 'Ganho de capital de crédito (R$)'), h('dd', null, valor(d.ganhoCapitalCredito)),
          h('dt', null, 'Ganho de capital de fundos imobiliários (R$)'), h('dd', null, valor(d.ganhoCapitalFii)),
          h('dt', null, 'Pagamento reportado pelo gestor'), h('dd', null,
            d.dataPagamento ? h('span', null, porCota(d.pagamentoPorCota), ' em ', dia(d.dataPagamento)) : h(NaoDivulgado)),
          h('dt', null, 'Referência do documento'), h('dd', null, dia(d.dataReferenciaDocumento))),
        d.nota ? h('p', null, d.nota) : null,
        h('p', null, h('a', { href: d.urlContexto, rel: 'noopener noreferrer' }, 'Contexto no documento, página ' + d.paginaContexto)),
        h('p', { className: 'linha-fonte' }, 'SHA-256: ', h('code', null, d.sha256)));
    }));
}

export default function DistribuicaoMensal({ ticker, dados = null, modo }) {
  const r = validarDistribuicao(dados, ticker, modo);
  if (r.estado !== 'com-dados') return h(EstadoSemDados, { estado: r.estado, textos: textos(r) });
  const porCota = r.base === 'cota';
  const valor = v => v === null ? h(NaoDivulgado) : (porCota ? reaisPorCota(v) : reais(v));
  const unidade = porCota ? 'R$ por cota' : 'R$';
  const cobertura = m => (m.cobertura === null ? h(NaoDivulgado, null, 'não calculada pela fonte') : porcento(m.cobertura));
  return h('div', { className: 'peca-dividendo', 'data-estado': r.estado },
    h('p', null, plural(r.meses.length, 'mês', 'meses'), ' com número e documento, de ', mes(r.de), ' a ', mes(r.ate), '. ',
      'A base é o ', r.rotuloDaBase, '.'),
    h('p', { className: 'legenda' }, 'Cobertura é o resultado dividido pela distribuição do mesmo mês, quando comparáveis. ',
      'Ela descreve o mês publicado; não é rendimento, preço de bolsa nem previsão. ',
      'Resultado do gestor não é lucro contábil nem caixa.'),
    h(TabelaPeca, { legenda: 'Resultado e distribuição de ' + ticker + ', por mês (' + unidade + ')',
      colunas: [{ titulo: 'Mês' }, { titulo: 'Resultado (' + unidade + ')', numero: true }, { titulo: 'Distribuição (' + unidade + ')', numero: true },
        { titulo: 'Cobertura', numero: true }, ...(porCota && !r.multigestor ? [{ titulo: 'Reserva publicada (R$ por cota)', numero: true }] : []), { titulo: 'Documento' }],
      // distribuição que vale só para um grupo de cotistas leva a ressalva na própria célula, não só na lista de lacunas
      linhas: r.meses.map(m => [h('time', { dateTime: m.competencia }, mes(m.competencia)), valor(m.resultado),
        m.demonstrativo ? h('span', null, valor(m.distribuicao), h('small', null, SITUACAO_DISTRIBUICAO[m.demonstrativo.situacao])) : m.restrita ? h('span', null, valor(m.distribuicao), h('small', null, 'só para um grupo de cotistas')) : valor(m.distribuicao), cobertura(m),
        ...(porCota && !r.multigestor ? [m.reserva === null ? h(NaoDivulgado) : reaisPorCota(m.reserva)] : []), h(Documento, { fonte: m.fonte })]) }),
    r.multigestor ? h(DetalhesGestor, { meses: r.meses }) : null,
    h('h3', null, 'O que a fonte diz que falta'),
    // uma lacuna por item: numa frase só, a lista de um mês passa do limite de leitura do site (30 palavras)
    h('dl', { className: 'peca-lacunas-mes' }, r.meses.map(m => h('div', { key: m.competencia },
      h('dt', null, h('time', { dateTime: m.competencia }, mes(m.competencia))),
      m.lacunas.length ? m.lacunas.map(l => h('dd', { key: l.codigo }, l.frase.charAt(0).toUpperCase() + l.frase.slice(1) + '.'))
        : h('dd', null, 'Nenhuma lacuna informada.')))),
    r.semDados.length ? h('p', { className: 'legenda' }, 'Meses do intervalo sem fonte validada: ', lista(r.semDados), '. Eles não aparecem como zero.') : null,
    r.descartados ? h('p', { className: 'legenda' }, plural(r.descartados, 'mês veio', 'meses vieram'), ' sem documento oficial ou sem os dois números e ',
      r.descartados === 1 ? 'não é mostrado.' : 'não são mostrados.') : null,
    h('p', { className: 'nota-rodape' }, 'A cobertura não é recalculada aqui. Mês sem cobertura fica sem cobertura; não é tratado como zero.'));
}
