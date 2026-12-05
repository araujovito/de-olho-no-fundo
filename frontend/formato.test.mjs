import { test } from 'node:test';
import assert from 'node:assert/strict';
import { camposDaOrigem, casasDaColuna, casasDe, competencia, dataCurta, formatarColuna, idDoDocumento, licencaDaFonte,
  linkDaOrigem, linkNaPagina, montarLinhaDeFonte, numeroFixo, posicaoPdf } from './app/componentes/formato.mjs';
import { ultimaColeta } from './app/componentes/coleta.mjs';

const FNET = 'https://fnet.bmfbovespa.com.br/fnet/publico/';

test('número com casas fixas em pt-BR; ausente vira traço, nunca zero', () => {
  assert.equal(numeroFixo(1637.5, 1), '1.637,5');
  assert.equal(numeroFixo(20.2, 2), '20,20');
  assert.equal(numeroFixo(null, 1), '–');
  assert.equal(numeroFixo(Number.NaN, 1), '–');
});

test('casas de um valor, sem ruído de ponto flutuante', () => {
  assert.equal(casasDe(83.8), 1);
  assert.equal(casasDe(20.17), 2);
  assert.equal(casasDe(100), 0);
  assert.equal(casasDe(0.1 + 0.2), 1);
  assert.equal(casasDe(1.23456, 2), 2);
});

test('a coluna inteira usa a mesma precisão, a maior presente', () => {
  // A concentração do relatório de 10/2026 misturava 20,17 e 100,0 na mesma coluna.
  assert.deepEqual(formatarColuna([20.17, 33.76, 100]), ['20,17', '33,76', '100,00']);
  assert.deepEqual(formatarColuna([83.8, 5.1, 62], { minimo: 1 }), ['83,8', '5,1', '62,0']);
  assert.equal(casasDaColuna([null, undefined]), 0);
  assert.equal(casasDaColuna([null], { minimo: 1 }), 1);
  assert.deepEqual(formatarColuna([1.5, null]), ['1,5', '–']);
});

test('competência e datas', () => {
  assert.equal(competencia('2026-09'), '09/2026');
  assert.equal(competencia('2026-10-01'), '10/2026');
  assert.equal(competencia('2026-13'), 'não informada');
  assert.equal(competencia(undefined), 'não informada');
  assert.equal(dataCurta('2026-11-12'), '12/11/2026');
  // 02:00 UTC ainda é dia 11 em São Paulo.
  assert.equal(dataCurta('2026-11-12T02:00:00Z'), '11/11/2026');
  assert.equal(dataCurta('ontem'), 'não informada');
  assert.equal(ultimaColeta('2026-11-01T10:00:00Z', null, ['2026-11-20T10:00:00Z']), '20/11/2026');
  assert.equal(ultimaColeta(null), null);
});

test('id do documento só em link do Fundos.NET', () => {
  assert.equal(idDoDocumento(FNET + 'exibirDocumento?id=1379676'), 1379676);
  assert.equal(idDoDocumento(FNET + 'downloadDocumento?id=1385016#page=11'), 1385016);
  assert.equal(idDoDocumento('https://dados.cvm.gov.br/dataset/fi-doc-cda'), null);
  assert.equal(idDoDocumento(FNET + 'exibirDocumento?id=abc'), null);
  assert.equal(idDoDocumento(null), null);
});

test('licença pela fonte: ODbL para o portal da CVM; documento do Fundos.NET não é redistribuído', () => {
  assert.match(licencaDaFonte('https://dados.cvm.gov.br/dados/FI/').texto, /ODbL 1\.0/);
  assert.equal(licencaDaFonte('https://dados.cvm.gov.br/x').href, 'https://opendatacommons.org/licenses/odbl/1-0/');
  assert.match(licencaDaFonte(FNET + 'exibirDocumento?id=1').texto, /não redistribuído/);
  assert.equal(licencaDaFonte('https://exemplo.com'), null);
});

test('linha de fonte na ordem Fonte · Competência · Coletado em · Licença', () => {
  const partes = montarLinhaDeFonte({ documento: 'Relatório Gerencial', url: FNET + 'exibirDocumento?id=1385016',
    competencia: '2026-10', coletadoEm: '2026-11-14T12:00:00Z' });
  assert.deepEqual(partes.map(p => p.chave), ['fonte', 'competencia', 'coleta', 'licenca']);
  assert.equal(partes[0].texto, 'Relatório Gerencial 10/2026');
  assert.equal(partes[0].id, 1385016);
  assert.equal(partes[0].detalhe, 'Fundos.NET, documento');
  assert.equal(partes[1].texto, '10/2026');
  assert.equal(partes[2].texto, '14/11/2026');
  assert.match(partes[3].texto, /Fundos\.NET/);
});

test('linha de fonte: id explícito vence o da URL; parte ausente não entra; sem documento não há linha', () => {
  const partes = montarLinhaDeFonte({ documento: 'CDA', url: FNET + 'exibirDocumento?id=1', id: 1348746 });
  assert.equal(partes[0].id, 1348746);
  assert.deepEqual(partes.map(p => p.chave), ['fonte', 'licenca']);
  assert.deepEqual(montarLinhaDeFonte({ url: FNET + 'exibirDocumento?id=1' }), []);
  assert.deepEqual(montarLinhaDeFonte(), []);
  const cvm = montarLinhaDeFonte({ documento: 'Informe Mensal FIAGRO', origem: 'CVM', url: 'https://dados.cvm.gov.br/x',
    proximo: 'Informe de 11/2026' });
  assert.equal(cvm[0].detalhe, 'CVM');
  assert.equal(cvm[0].id, null);
  assert.deepEqual(cvm.map(p => p.chave), ['fonte', 'licenca', 'proximo']);
});

test('posição da linha no PDF e link na página', () => {
  assert.equal(posicaoPdf({ x0: 16.2, y0: 167.4, x1: 524.1, y1: 171.6 }), 'x 16–524 · y 167–172 (pontos do PDF)');
  assert.equal(posicaoPdf({ x0: 1 }), null);
  assert.equal(linkNaPagina(1385016, 11), FNET + 'downloadDocumento?id=1385016#page=11');
  assert.equal(linkNaPagina(1385016), FNET + 'downloadDocumento?id=1385016');
  assert.equal(linkNaPagina(0, 1), null);
});

test('painel "ver origem": campos na ordem de conferência, ausentes fora, identificadores em mono', () => {
  const campos = camposDaOrigem({ documento: 'Relatório Gerencial', competencia: '2026-10', documentoId: 1385016,
    pagina: 11, linha: 1, retangulo: { x0: 16, y0: 167, x1: 524, y1: 171 }, caminhoXml: 'LISTA_ATIV/COTAS[9]',
    etapa: 3, confianca: 'MEDIA', coletadoEm: '2026-11-14T12:00:00Z', sha256: 'ab'.repeat(32) });
  assert.deepEqual(campos.map(c => c.rotulo), ['Documento', 'Id no Fundos.NET', 'Página', 'Linha', 'Posição na página',
    'Nó do XML', 'Etapa da ligação', 'Confiança', 'Coletado em', 'SHA-256']);
  assert.deepEqual(campos.filter(c => c.mono).map(c => c.rotulo), ['Id no Fundos.NET', 'Nó do XML', 'SHA-256']);
  assert.equal(campos[0].valor, 'Relatório Gerencial 10/2026');
  assert.equal(campos[7].valor, 'média');
  const poucos = camposDaOrigem({ documento: 'CDA', caminhoXml: '' });
  assert.deepEqual(poucos.map(c => c.rotulo), ['Documento']);
  assert.deepEqual(camposDaOrigem(), []);
});

test('link do painel: o da origem, senão a página do PDF', () => {
  assert.equal(linkDaOrigem({ url: 'https://x', documentoId: 1, pagina: 2 }), 'https://x');
  assert.equal(linkDaOrigem({ documentoId: 7, pagina: 2 }), FNET + 'downloadDocumento?id=7#page=2');
  assert.equal(linkDaOrigem({}), null);
});
