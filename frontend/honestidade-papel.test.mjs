// Casos de borda apontados na revisão independente de honestidade dos dados: o que a tela escreve quando o número
// existe só por falta de outro dado (zero que não é medida) ou quando a conta do site não tem base.
import test from 'node:test';
import assert from 'node:assert/strict';
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { amostraFiisPapel } from './scripts/amostras-fiis-papel.mjs';
import { amostraPecasPapel } from './scripts/amostras-fiis-papel-pecas.mjs';
import { metricasDoFundo } from './app/papel-metricas.mjs';
import { tipoCredito } from './app/fundos-papel.mjs';
import { GRUPOS, celula } from './app/fundos-papel/comparar.mjs';
import { verbeteDoFundo } from './app/fundos-papel/catalogo.mjs';
import { faixasDeConcentracao } from './app/fundos-papel/ficha.mjs';
import RadarCredito from './app/componentes/papel/RadarCredito.mjs';

const texto = html => html.replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ');
const kncr = () => structuredClone(amostraFiisPapel('/api/fundos/papel/KNCR11'));
const linha = (grupo, chave) => GRUPOS[grupo].linhas.find(l => l.chave === chave);
const noComparador = (fundo, grupo, chave) => celula(GRUPOS[grupo], linha(grupo, chave), { ticker: fundo.ticker, disponivel: true, metricas: metricasDoFundo(fundo) });

test('radar sem os informes de CRI do mês: nem percentual, nem barra, nem "dois documentos"', () => {
  const dados = structuredClone(amostraPecasPapel('/api/fundos/papel/HCTR11/radar-credito'));
  assert.equal(dados.fonteCri, null, 'a amostra deste fundo é o caso sem lote de CRI');
  assert.equal(dados.cobertura.fracaoValorLigado, 0, 'a fonte manda zero, não nulo');
  const html = renderToStaticMarkup(h(RadarCredito, { ticker: 'HCTR11', dados, modo: 'api' }));
  assert.match(texto(html), /não medida\s+Os informes de CRI do mês não foram importados/);
  assert.match(texto(html), /nenhuma posição foi conferida/);
  assert.doesNotMatch(texto(html), /0,00\s?%/);
  assert.doesNotMatch(html, /peca-proporcao/);
  assert.doesNotMatch(texto(html), /Os dois documentos são do mesmo mês/);
});

test('radar com lote de CRI continua mostrando a cobertura medida', () => {
  const dados = amostraPecasPapel('/api/fundos/papel/KNCR11/radar-credito');
  const html = renderToStaticMarkup(h(RadarCredito, { ticker: 'KNCR11', dados, modo: 'api' }));
  assert.match(html, /peca-proporcao/);
  assert.match(texto(html), /Os dois documentos são do mesmo mês/);
});

test('informe trimestral sem posições: o zero sai com ressalva e as contas do site não se aplicam', () => {
  const f = kncr();
  f.trimestral = { ...f.trimestral, posicoes: 0, valorTotal: 0, ativos: [] };
  const posicoes = noComparador(f, 'trimestral', 'posicoes');
  assert.deepEqual([posicoes.estado, posicoes.texto], ['valor', '0']);
  assert.match(posicoes.motivo, /não prova carteira vazia/);
  assert.match(noComparador(f, 'trimestral', 'valorTotal').motivo, /não prova carteira vazia/);
  for (const chave of ['posicoesCredito', 'fracaoCredito', 'maiorPosicao'])
    assert.equal(noComparador(f, 'trimestral', chave).estado, 'nao-se-aplica', chave);
  const { ativos, ...resumo } = f.trimestral;
  const verbete = verbeteDoFundo({ ...f, trimestral: resumo }, true);
  const item = verbete.grupos.find(g => g.tipo === 'trimestral').itens.find(i => i.rotulo === 'Posições declaradas');
  assert.match(item.nota, /não prova carteira vazia/);
});

test('conta do site sem base é "não calculado", nunca "não divulgado"', () => {
  const f = kncr();
  f.mensal = { ...f.mensal, numeroCotistas: 0, valorAtivo: null };
  for (const chave of ['patrimonioPorCotista', 'ativoSobrePatrimonio']) {
    const c = noComparador(f, 'mensal', chave);
    assert.deepEqual([c.estado, c.texto], ['nao-se-aplica', 'não calculado'], chave);
    assert.ok(c.motivo);
  }
  assert.equal(noComparador(f, 'mensal', 'numeroCotistas').texto, '0', 'zero declarado continua sendo zero');
  assert.equal(noComparador(f, 'mensal', 'valorAtivo').estado, 'nao-divulgado', 'campo do informe que veio nulo');
});

test('faixa de concentração sem número: o motivo distingue carteira pequena de soma não positiva', () => {
  const sem = { n: 10, valor: null, fracao: null };
  assert.match(faixasDeConcentracao({ posicoes: 4, faixas: [sem] })[0].motivo, /não se aplica \(carteira com 4 posições\)/);
  assert.match(faixasDeConcentracao({ posicoes: 12, faixas: [sem] })[0].motivo, /não calculado \(a soma das posições não é positiva\)/);
});

test('tipo de crédito não depende de maiúsculas nem de espaços, como no backend', () => {
  for (const t of ['CRI', 'cri', ' Cra ', 'CRI/CRA']) assert.equal(tipoCredito(t), true, t);
  for (const t of ['LCI', 'FII', '', null, undefined]) assert.equal(tipoCredito(t), false, String(t));
});
