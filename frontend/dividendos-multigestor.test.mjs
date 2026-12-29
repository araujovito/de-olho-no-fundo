import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { validarDistribuicao } from './app/componentes/papel/distribuicao.mjs';
import DistribuicaoMensal from './app/componentes/papel/DistribuicaoMensal.mjs';
import { validarResultadoTrimestral } from './app/componentes/papel/resultado-trimestral.mjs';

const perfis = JSON.parse(readFileSync(new URL('../backend/src/main/resources/dividendos/multigestor-2026.json', import.meta.url)));
function serie(ticker) {
  const p = perfis[ticker];
  return { ticker, baseResultado: p.baseResultado, de: '2026-06', ate: '2026-09',
    competenciasSemDados: ['2026-06', '2026-07', '2026-08', '2026-09'].filter(m => !p.meses.some(d => d.competencia === m)),
    meses: p.meses.map(d => {
      // Jackson lê os decimais da fonte e serializa números; o teste não converte ausência em zero.
      const publicado = { ...d };
      for (const k of ['resultado', 'distribuicao', 'saldoResultadoPublicadoPorCota', 'pagamentoReportadoPorCota',
        'receitaExtraordinariaReais', 'ganhoCapitalCreditoReais', 'ganhoCapitalFiiReais'])
        publicado[k] = d[k] === null ? null : Number(d[k]);
      const cobertura = publicado.resultado === null ? null : publicado.resultado / publicado.distribuicao;
      return { competencia: d.competencia, demonstrativoGestor: { publicado, cobertura, diferenca: cobertura === null ? null : publicado.resultado - publicado.distribuicao },
        lacunas: ['SEM_CAIXA_OPERACIONAL_DFC', 'SEM_EVENTO_DE_PAGAMENTO_VERIFICADO'] };
    }) };
}
const render = (ticker, dados = serie(ticker)) => renderToStaticMarkup(h(DistribuicaoMensal, { ticker, dados, modo: 'api' }));

test('recortes com unidade, fonte, competência e lacunas; RECR apenas distribuição prevista', () => {
  for (const ticker of Object.keys(perfis)) {
    const r = validarDistribuicao(serie(ticker), ticker, 'api');
    assert.equal(r.estado, 'com-dados');
    assert.equal(r.multigestor, true);
    assert.ok(r.meses.every(m => m.demonstrativo && m.fonte.url.startsWith('https://fnet.bmfbovespa.com.br/')));
    const html = render(ticker);
    assert.match(html, /Saldo de resultado publicado não é saldo bancário/);
    assert.match(html, /SEM_|sem evento de pagamento verificado|Sem evento de pagamento verificado/);
  }
  const p = validarDistribuicao(serie('PCIP11'), 'PCIP11', 'api').meses[0];
  assert.equal(p.demonstrativo.extraordinario, -1125945);
  assert.equal(p.demonstrativo.dataPagamento, '2026-07-15');
  assert.equal(p.demonstrativo.pagamentoPorCota, 1.07);
  const m = validarDistribuicao(serie('MCCI11'), 'MCCI11', 'api').meses[0];
  assert.equal(m.demonstrativo.dataReferenciaDocumento, '2026-10-28');
  assert.equal(m.demonstrativo.ganhoCapitalCredito, null);
  const i = validarDistribuicao(serie('IRIM11'), 'IRIM11', 'api');
  assert.equal(i.base, 'cota');
  assert.equal(i.meses[0].cobertura, 0.88);
  const recr = validarDistribuicao(serie('RECR11'), 'RECR11', 'api').meses[0];
  assert.equal(recr.resultado, null);
  assert.equal(recr.cobertura, null);
  assert.match(render('RECR11'), /Distribuição prevista, sem confirmação de pagamento/);
  assert.match(render('RECR11'), /não calculada pela fonte/);
});

test('recusa fonte adulterada e não aceita cobertura para distribuição prevista', () => {
  let d = serie('RECR11');
  d.meses[0].demonstrativoGestor.cobertura = 100;
  assert.equal(validarDistribuicao(d, 'RECR11', 'api').meses[0].cobertura, null);
  d.meses[0].demonstrativoGestor.publicado.fonte.urlContexto = 'https://example.invalid/contexto';
  assert.equal(validarDistribuicao(d, 'RECR11', 'api').estado, 'sem-serie');
  d = serie('PCIP11');
  d.meses[0].demonstrativoGestor.publicado.fonte.sha256 = 'x';
  assert.equal(validarDistribuicao(d, 'PCIP11', 'api').descartados, 1);
});

test('resultado trimestral contestado não expõe o valor antigo', () => {
  const t = validarResultadoTrimestral({ ticker: 'PCIP11', unidade: 'BRL', trimestres: [{
    dataReferencia: '2026-09-30', versao: 1, situacao: 'FONTE_TRIMESTRAL_CONTESTADA',
    valores: { resultadoContabilTrimestralReais: 9999 }, fonte: { url: 'https://dados.cvm.gov.br/' },
  }] }, 'PCIP11', 'api');
  assert.equal(t.estado, 'sem-resultado');
  assert.equal(t.lacunas[0].situacao, 'FONTE_TRIMESTRAL_CONTESTADA');
  assert.equal(t.lacunas[0].valores, undefined);
});

test('MXRF: fonte de cotas contestada mantém rubricas históricas, mas cobertura fica nula', () => {
  const ticker = 'MXRF11', competencia = '2026-06';
  const dados = { ticker, baseResultado: 'RESULTADO_FINANCEIRO_GERENCIAL_REPORTADO', de: competencia, ate: competencia,
    competenciasSemDados: [], meses: [{
      competencia, declaradoNoRelatorio: { competencia, resultadoFinanceiroReais: 50484717,
        distribuicaoTabelaReais: 46026953, fonteRelatorio: { url: 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1277999', paginaResultado: 4 } },
      coberturaFinanceira: 1.1, diferencaFinanceiraReais: 4457764, lacunas: ['FONTE_COTAS_CVM_CONTESTADA'],
    }] };
  const m = validarDistribuicao(dados, ticker, 'api').meses[0];
  assert.equal(m.resultado, 50484717);
  assert.equal(m.cobertura, null);
  assert.equal(m.diferenca, null);
  assert.match(render(ticker, dados), /cálculos derivados suspensos/);
});

test('base herdada ou desconhecida não pode ser interpretada como base de distribuição', () => {
  for (const baseResultado of ['constructor', 'toString', '__proto__', 'DESCONHECIDA']) {
    const dados = { ...serie('PCIP11'), baseResultado };
    assert.deepEqual(validarDistribuicao(dados, 'PCIP11', 'api'), { estado: 'invalido', motivo: 'base' });
  }
});
