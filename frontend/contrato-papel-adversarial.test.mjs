// Respostas deliberadamente adulteradas, exclusivamente para teste de contrato. Nada aqui é dado de investimento.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { validarRadar, textosDoRadar } from './app/componentes/papel/radar.mjs';
import { validarConciliacao, textosDaConciliacao } from './app/componentes/papel/conciliacao.mjs';
import { amostraPecasPapel } from './scripts/amostras-fiis-papel-pecas.mjs';
import { amostraFiisPapel } from './scripts/amostras-fiis-papel.mjs';

const TICKER = 'KNCR11';
const path = '/api/fundos/papel/' + TICKER;
const ficha = () => structuredClone(amostraFiisPapel(path));
const radar = () => structuredClone(amostraPecasPapel(path + '/radar-credito'));
const conciliacao = () => structuredClone(amostraPecasPapel(path + '/conciliacao'));
const lerRadar = d => validarRadar(d, TICKER, 'api', ficha());
const lerConciliacao = d => validarConciliacao(d, TICKER, 'api', ficha());
const mudar = (base, fn) => { const d = base(); fn(d); return d; };

test('radar: recusa totais ou fração que contradizem os lotes, mesmo com contagens corretas', () => {
  assert.equal(lerRadar(radar()).estado, 'com-dados');
  for (const fn of [
    d => { d.cobertura.valorLigado += 2e8; },
    d => { d.cobertura.valorCriCra += 1e9; },
    d => { d.cobertura.fracaoValorLigado = 1; },
    d => { d.posicoes[0].valorFii += 1e9; },
  ]) assert.equal(lerRadar(mudar(radar, fn)).estado, 'invalido');
  const comNegativo = mudar(radar, d => {
    const antigo = d.posicoes[0].valorFii;
    d.posicoes[0].valorFii = -1;
    d.cobertura.valorCriCra -= antigo + 1;
    d.cobertura.valorLigado -= antigo + 1;
    d.cobertura.fracaoValorLigado = d.cobertura.valorLigado / d.cobertura.valorCriCra;
  });
  assert.equal(lerRadar(comNegativo).estado, 'invalido', 'o DTO não calcula fração quando há posição negativa');
  comNegativo.cobertura.fracaoValorLigado = null;
  assert.equal(lerRadar(comNegativo).cobertura.fracao, null, 'valor negativo real permitido, sem fração');
});

test('radar: vínculo confirmado requer evidência da própria identidade, código e registros de origem', () => {
  for (const fn of [
    d => { d.posicoes[0].evidencia = null; },
    d => { d.posicoes[0].evidencia.cnpjEmissora = '02773542000122'; },
    d => { d.posicoes[0].evidencia.emissao = '987654'; },
    d => { d.posicoes[0].evidencia.serie = '02'; },
    d => { d.posicoes[0].emissor = 'sem código direto'; },
    d => { d.posicoes[0].emissor += ' 26A1234567'; },
    d => { d.posicoes[0].registroCsv = null; },
    d => { d.posicoes[0].evidencia.classe.registroCsv = 0; },
    d => { d.posicoes[0].evidencia.registroGeral = 1; },
    d => { d.posicoes[0].evidencia.versao = 0; },
    d => { d.posicoes[0].evidencia.dataEntrega = '2026-08-31'; },
    d => { d.posicoes[0].tipo = 'CRA'; },
  ]) assert.equal(lerRadar(mudar(radar, fn)).estado, 'invalido');
  const comZero = mudar(radar, d => { d.posicoes[0].evidencia.serie = '001'; });
  assert.equal(lerRadar(comZero).estado, 'com-dados', 'série positiva compare como o BigInteger do backend');
});

test('radar: fontes exigem prova de versão, coleta, hash e competência do mês', () => {
  for (const fn of [
    d => { d.fonteCri.arquivoSha256 = null; },
    d => { d.fonteCri.coletadoEm = 'ontem'; },
    d => { d.fonteCri.competencia = '2026-09-29'; },
    d => { d.fonteFii.arquivoSha256 = null; },
    d => { d.fonteFii.dataEntrega = '2026-02-29'; },
    d => { d.fonteFii.coletadoEm = null; },
    d => { d.dataReferenciaSolicitada = '2026-08-31'; },
  ]) assert.equal(lerRadar(mudar(radar, fn)).estado, 'invalido');
});

test('radar: consulta deve ser da mesma classe, referência, versão e arquivo do informe da ficha', () => {
  const outro = mudar(radar, d => { d.cnpjClasse = '35864448000138'; });
  assert.equal(lerRadar(outro).motivo, 'outro-fundo');
  for (const fn of [
    d => { d.fonteFii.versao += 1; },
    d => { d.fonteFii.arquivoSha256 = 'e'.repeat(64); },
    d => { d.fonteFii.dataReferencia = '2026-09-29'; },
    d => { d.fonteFii.fonteUrl = 'https://dados.cvm.gov.br/outro.zip'; },
  ]) {
    const r = lerRadar(mudar(radar, fn));
    assert.equal(r.motivo, 'fonte-da-ficha');
    assert.match(textosDoRadar(r).carimbo, /Informe diferente/);
  }
});

test('radar: estado contraditório de classe ou lastro se torna não verificado, não fornece falsa garantia', () => {
  const comContradicao = mudar(radar, d => {
    d.posicoes[0].evidencia.classe.situacaoDeclarada = 'Em atraso';
    d.posicoes[0].evidencia.lastro.parcelasAtraso = 123;
    d.posicoes[1].evidencia.lastro.registroCreditos = null;
  });
  const r = lerRadar(comContradicao);
  assert.equal(r.estado, 'com-dados');
  assert.equal(r.posicoes[0].evidencia.classe.estado, 'NAO_VERIFICADO');
  assert.equal(r.posicoes[0].evidencia.lastro.estado, 'NAO_VERIFICADO');
  assert.equal(r.posicoes[1].evidencia.lastro.estado, 'NAO_VERIFICADO');
  assert.equal(r.posicoes[1].evidencia.lastro.parcelasAtraso, null, 'montante sem registro não exibido');
});

test('conciliação: resumo não combina com outra referência, versão, arquivo ou conteúdo do informe da ficha', () => {
  assert.equal(lerConciliacao(conciliacao()).estado, 'com-dados');
  for (const fn of [
    d => { d.dataReferencia = d.resumo.dataReferencia = '2026-06-30'; },
    d => { d.resumo.informe.versao += 1; },
    d => { d.resumo.informe.sha256 = 'f'.repeat(64); },
    d => { d.resumo.informe.conteudoSha256 = 'f'.repeat(64); },
    d => { d.resumo.informe.url = 'https://dados.cvm.gov.br/outro.zip'; },
  ]) {
    const r = lerConciliacao(mudar(conciliacao, fn));
    assert.equal(r.motivo, 'fonte-da-ficha');
    assert.match(textosDaConciliacao(r).carimbo, /Informe diferente/);
  }
  const revogada = mudar(conciliacao, d => { d.situacao = 'REVOGADO'; });
  assert.equal(lerConciliacao(revogada).estado, 'sem-resumo');
  assert.equal(lerConciliacao(revogada).resumo, undefined);
});

test('conciliação: denominador degenerado ou prova sem hash do conteúdo não é resumo revisado válido', () => {
  for (const fn of [
    d => { delete d.resumo.informe.conteudoSha256; },
    d => { d.resumo.valorLinhasAgrupadasMilhoes = d.resumo.totalRelatorioMilhoes + 1; },
    d => { Object.assign(d.resumo, { totalInformeReais: 0, valorInformeLigadoReais: 0, valorInformeNaoLigadoReais: 0, fracaoInformeLigada: 0.82 }); },
    d => { Object.assign(d.resumo, { totalInformeReais: 0, valorInformeLigadoReais: 0, valorInformeNaoLigadoReais: 0, fracaoInformeLigada: 0 }); },
  ]) assert.equal(lerConciliacao(mudar(conciliacao, fn)).estado, 'invalido');
});

test('a renderização da ficha recusa números de fontes fora da carteira e mostra motivo verificável', async () => {
  const { createElement: h } = await import('react');
  const { renderToStaticMarkup } = await import('react-dom/server');
  const { default: RadarCredito } = await import('./app/componentes/papel/RadarCredito.mjs');
  const { default: ConciliacaoCarteira } = await import('./app/componentes/papel/ConciliacaoCarteira.mjs');
  for (const [Componente, dados] of [
    [RadarCredito, mudar(radar, d => { d.fonteFii.versao += 1; })],
    [ConciliacaoCarteira, mudar(conciliacao, d => { d.resumo.informe.conteudoSha256 = 'f'.repeat(64); })],
  ]) {
    const html = renderToStaticMarkup(h(Componente, { ticker: TICKER, modo: 'api', dados, ficha: ficha() }));
    assert.match(html, /data-estado="invalido"/);
    assert.match(html, /Informe diferente do exibido na ficha/);
    assert.doesNotMatch(html, /R\$|%|<table|href=/, 'número ou fonte divergente não renderizado');
  }
});


test('sem informe de CRI no mês: valor das posições conhecido, cobertura de ligação não medida', async () => {
  const { createElement: h } = await import('react');
  const { renderToStaticMarkup } = await import('react-dom/server');
  const { default: RadarCredito } = await import('./app/componentes/papel/RadarCredito.mjs');
  const ticker = 'PCIP11', caminho = '/api/fundos/papel/' + ticker;
  const dados = amostraPecasPapel(caminho + '/radar-credito');
  const html = renderToStaticMarkup(h(RadarCredito, { ticker, modo: 'api', dados, ficha: amostraFiisPapel(caminho) }));
  assert.match(html, /Valor das posições no fundo/);
  assert.match(html, /não medido/);
  assert.doesNotMatch(html, /Valor com vínculo confirmado<\/span><\/dt><dd>R\$ 0,00/);
  assert.doesNotMatch(html, /peca-proporcao-barra/);
});
