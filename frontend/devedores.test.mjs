import { test } from 'node:test';
import assert from 'node:assert/strict';
import { milhoes, pontos, competencia, linkPagina, linkDocumento, trecho, ordenar, maiores, concentracaoConfere,
  emissores, divergenciasDoDevedor, montarLinhaDoTempo, exposicaoValida, normalizarExposicao, chaveValida, posicaoNoPdf,
  situacaoNoMes } from './app/devedores.mjs';

const origem = (pagina, documentoId = 1350030) => ({ documentoId, pagina, x0: 16.392, y0: 408.07, x1: 523.92, y1: 411.55,
  url: 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=' + documentoId });
const devedor = (chave, valorMilhoes, percentualPl, ordem, extra = {}) => ({ chave, nome: chave.toUpperCase(),
  valorMilhoes, percentualPl, linhas: [{ ordem, origem: origem(11) }], ativosNaCda: [], ...extra });

test('formata R$ mi e %PL como o relatório imprime, sem inventar zero', () => {
  assert.equal(milhoes(19.4), 'R$ 19,4 mi');
  assert.equal(milhoes(1645.13), 'R$ 1.645,13 mi');
  assert.equal(pontos(1.7), '1,7%');
  assert.equal(pontos(20.23), '20,23%');
  assert.equal(milhoes(null), 'Não informado');
  assert.equal(pontos(undefined), 'Não informado');
  assert.equal(competencia('2026-09'), '09/2026');
  assert.equal(competencia('2026-13'), 'Não informada');
});

test('o número abre o PDF oficial na página da linha e descreve o retângulo', () => {
  assert.equal(linkPagina(origem(11)), 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1350030#page=11');
  assert.equal(linkPagina({ ...origem(11), documentoId: '1350030' }), null);
  assert.equal(linkPagina({ ...origem(0) }), 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1350030');
  assert.equal(linkDocumento(1348746), 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1348746');
  assert.equal(linkDocumento(-1), null);
  assert.equal(trecho(origem(11)), 'página 11, retângulo x 16–524, y 408–412 (pontos do PDF)');
  assert.equal(trecho(null), 'Página não informada');
  assert.equal(posicaoNoPdf(origem(11)), 'x 16–524 · y 408–412');
  assert.equal(posicaoNoPdf({ pagina: 11 }), '');
});

test('ordena do maior para o menor, empate pelo nome, e soma o top 5 e o top 10 impressos', () => {
  const lista = [devedor('c', 10, 0.6, 3), devedor('a', 50, 3.0, 1), devedor('b', 10, 0.6, 2),
    ...Array.from({ length: 9 }, (_, i) => devedor('x' + i, 5 - i * 0.1, 0.3, 10 + i))];
  assert.deepEqual(ordenar(lista).slice(0, 3).map(d => d.chave), ['a', 'b', 'c']);
  const top5 = maiores(lista, 5);
  assert.deepEqual(top5.devedores.map(d => d.chave), ['a', 'b', 'c', 'x0', 'x1']);
  assert.equal(top5.valorMilhoes, 79.9);
  assert.equal(top5.percentualPl, 4.8);
  assert.equal(maiores(lista, 10).devedores.length, 10);
  assert.equal(maiores(lista.slice(0, 2), 5).devedores.length, 2);
  assert.ok(concentracaoConfere({ maiores: 5, valorMilhoes: 79.9 }, lista));
  assert.equal(concentracaoConfere({ maiores: 5, valorMilhoes: 81 }, lista), false);
  assert.equal(lista[0].chave, 'c', 'ordenar não altera a lista recebida');
});

test('securitizadora/emissor vem da CDA, sem repetir, e não substitui o devedor', () => {
  const d = devedor('leal', 19.4, 1.7, 24, { ativosNaCda: [
    { securitizadora: { cnpj: '02773542000122', nome: 'OPEA SECURITIZADORA S.A.' } },
    { securitizadora: null, posicao: { emissorDeclarado: { cnpj: '02773542000122', nome: 'OPEA SECURITIZADORA S.A.' } } },
    { securitizadora: null, posicao: { emissorDeclarado: null } }] });
  assert.deepEqual(emissores(d), ['OPEA SECURITIZADORA S.A.']);
  assert.equal(d.nome, 'LEAL');
  assert.deepEqual(emissores(devedor('z', 1, 0.1, 1)), []);
});

test('selo só liga a divergência às linhas do devedor na mesma competência', () => {
  const leal = devedor('leal', 19.4, 1.7, 24);
  const livro = { competencia: '2026-09', divergencias: [
    { ordem: 8, tipo: 'VALOR_DIVERGE', relatorio: { linhas: [{ ordem: 24 }] } },
    { ordem: 9, tipo: 'TAXA_DIVERGE', relatorio: { linhas: [{ ordem: 25 }] } },
    { ordem: 10, tipo: 'LINHAS_SOMADAS', relatorio: { linhas: [{ ordem: 30 }, { ordem: 24 }] } }] };
  assert.deepEqual(divergenciasDoDevedor(livro, leal, '2026-09').map(d => d.ordem), [8, 10]);
  assert.deepEqual(divergenciasDoDevedor(livro, leal, '2026-10'), [], 'linha 24 de outubro não é a de setembro');
  assert.deepEqual(divergenciasDoDevedor(null, leal, '2026-09'), []);
});

test('linha do tempo agrupa meses sem relatório, marca entrada e saída da API e não trata ausência como zero', () => {
  const p = (c, situacao, extra = {}) => ({ competencia: c, situacao, valorMilhoes: null, percentualPl: null,
    linhas: [], relatorio: null, motivo: null, ...extra });
  const resposta = {
    pontos: [
      p('2026-01', 'SEM_RELATORIO', { motivo: 'sem relatório guardado' }),
      p('2025-12', 'PRESENTE', { valorMilhoes: 23.3, percentualPl: 1.4 }),
      p('2026-02', 'SEM_RELATORIO', { motivo: 'sem relatório guardado' }),
      p('2026-03', 'PRESENTE', { valorMilhoes: 24.7, percentualPl: 1.5 }),
      p('2026-04', 'AUSENTE'),
      p('2026-05', 'AUSENTE'),
      p('2026-06', 'PRESENTE', { valorMilhoes: 23.0, percentualPl: 1.6 }),
    ],
    periodos: [
      { entrada: '2025-12', entradaObservada: false, saida: '2026-04' },
      { entrada: '2026-06', entradaObservada: true, ausenteAntesEm: '2026-05', saida: null },
    ],
    provisao: null,
  };
  const itens = montarLinhaDoTempo(resposta);
  assert.deepEqual(itens.map(i => [i.situacao, i.de, i.ate, i.marco]), [
    ['PRESENTE', '2025-12', '2025-12', 'desde-o-inicio'],
    ['SEM_RELATORIO', '2026-01', '2026-02', null],
    ['PRESENTE', '2026-03', '2026-03', null],
    ['AUSENTE', '2026-04', '2026-04', 'saida'],
    ['AUSENTE', '2026-05', '2026-05', null],
    ['PRESENTE', '2026-06', '2026-06', 'entrada'],
  ]);
  assert.equal(itens[1].meses, 2);
  assert.deepEqual(itens.map(situacaoNoMes), ['No primeiro relatório lido', 'Sem relatório aceito', 'No relatório',
    'Saída', 'Fora do relatório', 'Entrada']);
  assert.equal(itens[3].valorMilhoes, undefined);
  assert.deepEqual(montarLinhaDoTempo(null), []);
});

test('exposição sem documento, com chave repetida ou valor nulo não vai para a tela', () => {
  const r = { competencia: '2026-09', relatorio: { documentoId: 1350030 }, devedores: [devedor('a', 1, 0.1, 1)] };
  assert.ok(exposicaoValida(r));
  assert.equal(exposicaoValida({ ...r, relatorio: null }), false);
  assert.equal(exposicaoValida({ ...r, devedores: [devedor('a', 1, 0.1, 1), devedor('a', 2, 0.1, 2)] }), false);
  assert.equal(exposicaoValida({ ...r, devedores: [devedor('a', null, 0.1, 1)] }), false);
  assert.equal(exposicaoValida({ ...r, devedores: [{ ...devedor('a', 1, 0.1, 1), linhas: [] }] }), false);
  assert.ok(chaveValida('leal'));
  assert.equal(chaveValida('../x'), false);
});

test('ligação sem conciliação liberada (só o aviso, campos nulos) vira ligacao null; a completa fica', () => {
  const vazia = { competenciaCda: null, mesmoMes: false, versaoConciliacao: 0, cda: null, aviso: 'sem conciliação' };
  const completa = { competenciaCda: '2026-09', mesmoMes: false, versaoConciliacao: 2,
    cda: { documentoId: 1348746, url: 'https://fnet.bmfbovespa.com.br/x' }, aviso: 'sem CDA' };
  const r = { competencia: '2026-10', ligacao: vazia, devedores: [] };
  assert.equal(normalizarExposicao(r).ligacao, null);
  assert.equal(normalizarExposicao(r).competencia, '2026-10');
  assert.equal(normalizarExposicao({ ...r, ligacao: completa }).ligacao, completa);
  assert.equal(normalizarExposicao({ ...r, ligacao: { ...completa, cda: null } }).ligacao, null);
  assert.equal(normalizarExposicao({ ...r, ligacao: null }).ligacao, null);
  assert.equal(normalizarExposicao(null), null);
});
