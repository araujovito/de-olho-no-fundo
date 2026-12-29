// Comparador de FIIs de papel: lógica pura (app/fundos-papel/comparar.mjs) e os gráficos Comparar*.
// Tickers fixos só existem aqui, no teste: o código da tela não cita fundo nenhum (último teste).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { amostraFiisPapel } from './scripts/amostras-fiis-papel.mjs';
import { MAXIMO_COMPARADOS, composicaoPorTipo, metricasDoFundo, paginaComparador, selecaoDoComparador } from './app/papel-metricas.mjs';
import { GRUPOS, LACUNAS_DO_INFORME, TIPOS_COM_TEXTURA, DEMAIS_TIPOS, apontamentosDoGrupo, avisoDeCompetencias, barrasDaMetrica, carteirasDosFundos, celula,
  composicaoEntreFundos, concentracaoDosFundos, informeSemPosicoes, lacunasDoFundo, linhasDoGrupo, referenciaDoGrupo, semOFundo } from './app/fundos-papel/comparar.mjs';
import { CompararBarras } from './app/graficos/papel/CompararBarras.mjs';
import { CompararComposicao } from './app/graficos/papel/CompararComposicao.mjs';
import { CompararConcentracao } from './app/graficos/papel/CompararConcentracao.mjs';
import { TEXTO_APERTADO, TEXTO_ESTREITO, COMPACTO, LARGO, PONTO_APERTADO, tamanhoMaximo } from './app/graficos/figura.mjs';

const fundo = ticker => {
  const ficha = amostraFiisPapel('/api/fundos/papel/' + ticker);
  return { ticker, disponivel: true, ficha, metricas: metricasDoFundo(ficha), lacunas: lacunasDoFundo(ficha.lacunas), nome: ficha.nome };
};
const fora = ticker => ({ ticker, disponivel: false, ficha: null, metricas: null, nome: null });
const QUATRO = ['KNCR11', 'MXRF11', 'KNSC11', 'FICT11'].map(fundo);
const linha = (grupo, chave) => grupo.linhas.find(l => l.chave === chave);
const cel = (grupo, chave, f) => celula(grupo, linha(grupo, chave), f);

test('grupos: as métricas pedidas, cada grupo com a sua data, e os cálculos marcados', () => {
  assert.deepEqual(GRUPOS.mensal.linhas.map(l => l.chave), ['patrimonioLiquido', 'valorAtivo', 'numeroCotistas',
    'valorPatrimonialCota', 'patrimonioPorCotista', 'ativoSobrePatrimonio']);
  assert.deepEqual(GRUPOS.trimestral.linhas.map(l => l.chave), ['posicoes', 'valorTotal', 'posicoesCredito', 'fracaoCredito',
    'fracaoCreditoSemCodigo', 'maiorPosicao', 'cincoMaiores', 'dezMaiores']);
  assert.deepEqual(GRUPOS.mensal.linhas.filter(l => l.calculo).map(l => l.chave), ['patrimonioPorCotista', 'ativoSobrePatrimonio']);
  assert.match(linha(GRUPOS.mensal, 'valorPatrimonialCota').nota, /não é preço de bolsa/);
  for (const l of GRUPOS.trimestral.linhas.filter(x => x.faixa)) assert.match(l.nota, /soma das posições/);
});

test('célula: valor formatado em pt-BR', () => {
  const k = QUATRO[0];
  assert.deepEqual(cel(GRUPOS.mensal, 'patrimonioLiquido', k), { estado: 'valor', texto: 'R$ 1.685,00 mi', motivo: null });
  assert.equal(cel(GRUPOS.mensal, 'numeroCotistas', k).texto, '60.350');
  assert.equal(cel(GRUPOS.mensal, 'valorPatrimonialCota', k).texto, 'R$ 101,37');
  assert.equal(cel(GRUPOS.mensal, 'patrimonioPorCotista', k).texto, 'R$ 27.920,46');
  assert.equal(cel(GRUPOS.mensal, 'ativoSobrePatrimonio', k).texto, '101,0%');
  assert.equal(cel(GRUPOS.trimestral, 'posicoes', k).texto, '12');
  assert.equal(cel(GRUPOS.trimestral, 'dezMaiores', k).texto, '96,9%');
});

test('célula: "não divulgado", "não se aplica" (com motivo), "sem informe" e "indisponível" são estados diferentes', () => {
  const [, mxrf, knsc, fict] = QUATRO;
  assert.deepEqual(cel(GRUPOS.mensal, 'valorAtivo', fict), { estado: 'nao-divulgado', texto: 'não divulgado', motivo: null });
  assert.deepEqual(cel(GRUPOS.trimestral, 'dezMaiores', mxrf),
    { estado: 'nao-se-aplica', texto: 'não se aplica', motivo: 'a carteira tem 8 posições' });
  assert.equal(cel(GRUPOS.trimestral, 'cincoMaiores', fict).estado, 'nao-se-aplica');
  assert.equal(cel(GRUPOS.trimestral, 'maiorPosicao', fict).estado, 'valor');
  assert.deepEqual(cel(GRUPOS.trimestral, 'posicoes', knsc), { estado: 'sem-informe', texto: 'sem informe trimestral', motivo: null });
  assert.equal(cel(GRUPOS.mensal, 'patrimonioLiquido', knsc).estado, 'valor');
  assert.deepEqual(cel(GRUPOS.mensal, 'patrimonioLiquido', fora('KNCR11')), { estado: 'indisponivel', texto: 'indisponível agora', motivo: null });
  // nunca zero nem traço no lugar da falta
  for (const g of Object.values(GRUPOS)) for (const l of linhasDoGrupo(g, [...QUATRO, fora('MCCI11')])) for (const c of l.celulas)
    if (c.estado !== 'valor') assert.doesNotMatch(c.texto, /^(0|–|-)?$/);
});

test('célula: carteira sem CRI/CRA e informe sem posições não viram "não divulgado"', () => {
  const m = { ticker: 'ABCD11', disponivel: true, metricas: metricasDoFundo({ ticker: 'ABCD11', mensal: null,
    trimestral: { dataReferencia: '2026-09-30', versao: 1, posicoes: 1, valorTotal: 10 }, ativos: [{ ordem: 1, tipo: 'LCI', valor: 10 }] }) };
  assert.equal(cel(GRUPOS.trimestral, 'fracaoCreditoSemCodigo', m).motivo, 'sem posição de CRI/CRA');
  assert.equal(cel(GRUPOS.trimestral, 'cincoMaiores', m).motivo, 'a carteira tem 1 posição');
  const vazio = { ticker: 'ABCD11', disponivel: true, metricas: metricasDoFundo({ ticker: 'ABCD11', mensal: null,
    trimestral: { dataReferencia: '2026-09-30', versao: 1, posicoes: 0, valorTotal: 0 }, ativos: [] }) };
  assert.equal(cel(GRUPOS.trimestral, 'maiorPosicao', vazio).motivo, 'informe sem posições');
  assert.equal(cel(GRUPOS.trimestral, 'fracaoCredito', vazio).estado, 'nao-se-aplica');
  assert.equal(cel(GRUPOS.trimestral, 'posicoes', vazio).texto, '0');
});

test('lacunas da API: cada código do contrato vira frase no grupo do seu informe; o desconhecido é dito como não reconhecido', () => {
  assert.deepEqual(Object.keys(LACUNAS_DO_INFORME).sort(),
    ['FONTE_MENSAL_CONTESTADA', 'FONTE_TRIMESTRAL_CONTESTADA', 'INFORME_TRIMESTRAL_SEM_POSICOES', 'SEM_INFORME_MENSAL_IMPORTADO', 'SEM_INFORME_TRIMESTRAL_IMPORTADO'], 'o enum Lacuna de CatalogoFiiPapel.java');
  assert.deepEqual(lacunasDoFundo([]), []);
  assert.equal(lacunasDoFundo(undefined), null, 'campo ausente não é "nenhuma lacuna"');
  assert.equal(lacunasDoFundo('SEM_INFORME_MENSAL_IMPORTADO'), null);
  assert.deepEqual(lacunasDoFundo(['SEM_INFORME_MENSAL_IMPORTADO', 'LACUNA_NOVA', 'LACUNA_NOVA', 7, null, '<b>']), [
    { codigo: 'SEM_INFORME_MENSAL_IMPORTADO', grupo: 'mensal', reconhecida: true, frase: 'nenhum informe mensal importado' },
    { codigo: 'LACUNA_NOVA', grupo: null, reconhecida: false, frase: 'lacuna não reconhecida pela tela (LACUNA_NOVA)' },
    // item sem formato de código não some (a tela não pode dizer "nenhuma lacuna" tendo recebido uma) nem é repetido na tela
    { codigo: 'nao-reconhecida-2', grupo: null, reconhecida: false, frase: 'lacuna não reconhecida pela tela' }]);
  const com = lacunas => ({ ticker: 'ABCD11', disponivel: true, lacunas: lacunasDoFundo(lacunas), metricas: metricasDoFundo({ ticker: 'ABCD11', mensal: null, trimestral: null }) });
  const de = (grupo, f) => apontamentosDoGrupo(grupo, [f])[0];
  const f = com(['SEM_INFORME_MENSAL_IMPORTADO', 'INFORME_TRIMESTRAL_SEM_POSICOES', 'LACUNA_NOVA']);
  // a lacuna de um informe não aparece na tabela do outro; a desconhecida aparece nas duas, porque a tela não sabe de qual é
  assert.deepEqual(de(GRUPOS.mensal, f), { ticker: 'ABCD11', estado: 'lacunas',
    frases: ['nenhum informe mensal importado', 'lacuna não reconhecida pela tela (LACUNA_NOVA)'] });
  assert.deepEqual(de(GRUPOS.trimestral, f).frases,
    ['informe importado sem linhas de posição: isso não prova carteira vazia', 'lacuna não reconhecida pela tela (LACUNA_NOVA)']);
  assert.deepEqual(de(GRUPOS.mensal, com(['SEM_INFORME_TRIMESTRAL_IMPORTADO'])), { ticker: 'ABCD11', estado: 'nenhuma', frases: ['nenhuma lacuna apontada'] });
  assert.equal(de(GRUPOS.mensal, com(undefined)).estado, 'sem-campo');
  assert.deepEqual(de(GRUPOS.trimestral, fora('ABCD11')), { ticker: 'ABCD11', estado: 'indisponivel', frases: ['indisponível agora'] });
  // na amostra: o fundo sem carteira traz a lacuna do trimestral, e só na tabela da carteira
  const [, , knsc] = QUATRO;
  assert.deepEqual(de(GRUPOS.trimestral, knsc).frases, ['nenhum informe trimestral importado']);
  assert.equal(de(GRUPOS.mensal, knsc).estado, 'nenhuma');
});

test('informe sem posições: vale o que a API diz em lacunas, e a contagem zero quando o campo não vem', () => {
  const ficha = { ticker: 'ABCD11', mensal: null, trimestral: { dataReferencia: '2026-09-30', versao: 1, posicoes: 3, valorTotal: 30 },
    ativos: [1, 2, 3].map(ordem => ({ ordem, tipo: 'CRI', valor: 10, codigoTitulo: 'X' + ordem })) };
  const com = (lacunas, f = ficha) => ({ ticker: 'ABCD11', disponivel: true, ficha: f, lacunas: lacunasDoFundo(lacunas), metricas: metricasDoFundo(f) });
  assert.equal(informeSemPosicoes(com([])), false);
  assert.equal(cel(GRUPOS.trimestral, 'maiorPosicao', com([])).estado, 'valor');
  // a API aponta a lacuna: as contas do site sobre a carteira não se aplicam, mesmo com contagem diferente de zero
  const apontado = com(['INFORME_TRIMESTRAL_SEM_POSICOES']);
  assert.equal(informeSemPosicoes(apontado), true);
  assert.deepEqual(cel(GRUPOS.trimestral, 'maiorPosicao', apontado), { estado: 'nao-se-aplica', texto: 'não se aplica', motivo: 'informe sem posições' });
  assert.equal(cel(GRUPOS.trimestral, 'posicoes', apontado).motivo, 'informe sem posições: não prova carteira vazia');
  const aviso = avisoDeCompetencias(GRUPOS.trimestral, [apontado]);
  assert.equal(carteirasDosFundos([apontado], aviso, composicaoPorTipo)[0].composicao, null, 'nenhuma barra de composição para o informe apontado');
  assert.equal(concentracaoDosFundos([apontado], aviso)[0].faixas.every(x => x.estado === 'nao-se-aplica'), true);
  // sem o campo (ou sem o código), a contagem zero diz o mesmo
  const zero = { ...ficha, trimestral: { ...ficha.trimestral, posicoes: 0, valorTotal: 0 }, ativos: [] };
  assert.equal(informeSemPosicoes(com(undefined, zero)), true);
  assert.equal(informeSemPosicoes(com([], zero)), true);
  assert.equal(informeSemPosicoes(com(undefined)), false);
  assert.equal(informeSemPosicoes(fora('ABCD11')), false);
});

test('linhas: uma célula por fundo, na ordem pedida', () => {
  const linhas = linhasDoGrupo(GRUPOS.mensal, QUATRO);
  assert.equal(linhas.length, 6);
  for (const l of linhas) assert.deepEqual(l.celulas.map(c => c.ticker), ['KNCR11', 'MXRF11', 'KNSC11', 'FICT11']);
});

test('data de referência: a mais comum; no empate, a mais recente', () => {
  assert.equal(referenciaDoGrupo(['2026-11-01', '2026-10-01', '2026-11-01']), '2026-11-01');
  assert.equal(referenciaDoGrupo(['2026-10-01', '2026-10-01', '2026-11-01']), '2026-10-01');
  assert.equal(referenciaDoGrupo(['2026-10-01', '2026-11-01']), '2026-11-01');
  assert.equal(referenciaDoGrupo([null, undefined]), null);
});

test('aviso de competências: diferentes no mensal, com cada fundo e a sua data, e quem fica marcado', () => {
  const a = avisoDeCompetencias(GRUPOS.mensal, QUATRO);
  assert.equal(a.iguais, false);
  assert.equal(a.texto, 'Competências diferentes: KNCR11 11/2026, MXRF11 11/2026, KNSC11 11/2026, FICT11 10/2026. Os valores não são do mesmo mês.');
  assert.deepEqual(a.fora, ['FICT11']);
  assert.equal(a.referencia, '2026-11-01');
  assert.equal(a.datas.FICT11, '10/2026');
});

test('aviso de competências: iguais; ausência de informe; ficha indisponível', () => {
  const dois = avisoDeCompetencias(GRUPOS.mensal, QUATRO.slice(0, 2));
  assert.deepEqual([dois.iguais, dois.texto, dois.fora], [true, 'Mesma competência: 11/2026.', []]);
  assert.equal(avisoDeCompetencias(GRUPOS.trimestral, QUATRO.slice(0, 2)).texto, 'Mesma competência: 30/09/2026.');
  const t = avisoDeCompetencias(GRUPOS.trimestral, QUATRO);
  assert.equal(t.iguais, false);
  assert.equal(t.texto, 'KNSC11 sem informe trimestral importado. Os demais são da mesma competência: 30/09/2026.');
  assert.deepEqual([t.fora, t.ausentes], [[], ['KNSC11']]);
  const so = avisoDeCompetencias(GRUPOS.trimestral, [QUATRO[0], QUATRO[2]]);
  assert.equal(so.texto, 'KNSC11 sem informe trimestral importado. Só KNCR11 tem o informe trimestral, de 30/09/2026.');
  const ind = avisoDeCompetencias(GRUPOS.mensal, [QUATRO[0], fora('MXRF11')]);
  assert.equal(ind.iguais, false);
  assert.match(ind.texto, /MXRF11 com dados indisponíveis agora\./);
  assert.deepEqual(ind.indisponiveis, ['MXRF11']);
  assert.equal(avisoDeCompetencias(GRUPOS.trimestral, [QUATRO[2], fora('MXRF11')]).texto,
    'KNSC11 sem informe trimestral importado. MXRF11 com dados indisponíveis agora.');
});

test('barras: valor só onde há número; fundo de outra data marcado; sem dado fica com a palavra', () => {
  const a = avisoDeCompetencias(GRUPOS.mensal, QUATRO);
  const pl = barrasDaMetrica(GRUPOS.mensal, 'patrimonioLiquido', QUATRO, a);
  assert.deepEqual(pl.map(b => b.valor), [1685e6, 722e6, 512e6, 390e6]);
  assert.deepEqual(pl.map(b => b.outra), [false, false, false, true]);
  const ativo = barrasDaMetrica(GRUPOS.mensal, 'valorAtivo', QUATRO, a);
  assert.deepEqual([ativo[3].valor, ativo[3].texto], [null, 'não divulgado']);
});

test('concentração: três faixas por fundo; faixa maior que a carteira não se aplica; sem informe não tem faixa', () => {
  const c = concentracaoDosFundos(QUATRO, avisoDeCompetencias(GRUPOS.trimestral, QUATRO));
  assert.deepEqual(c[0].faixas.map(f => f.n), [1, 5, 10]);
  assert.deepEqual(c[1].faixas.map(f => f.estado), ['valor', 'valor', 'nao-se-aplica']);
  assert.deepEqual([c[2].estado, c[2].texto, c[2].faixas], ['sem-informe', 'sem informe trimestral', []]);
  assert.deepEqual(c[3].faixas.map(f => f.valor === null), [false, true, true]);
});

test('composição: mesmos tipos, na mesma ordem, em todos os fundos; categorias derivadas dos dados', () => {
  const a = avisoDeCompetencias(GRUPOS.trimestral, QUATRO);
  const c = composicaoEntreFundos(carteirasDosFundos(QUATRO, a, composicaoPorTipo));
  assert.equal(c.tipos[0], 'CRI/CRA');
  assert.equal(c.tipos.length, new Set(QUATRO.flatMap(f => f.ficha.ativos.map(x => x.tipo ?? 'Tipo não informado'))).size);
  assert.equal(c.comTextura.length, Math.min(TIPOS_COM_TEXTURA, c.tipos.length));
  const com = c.fundos.filter(f => f.estado === 'valor');
  assert.equal(com.length, 3);
  for (const f of com) {
    assert.deepEqual(f.partes.map(p => p.tipo), c.tipos);
    assert.ok(Math.abs(f.partes.reduce((s, p) => s + p.fracao, 0) - 1) < 1e-9);
    assert.ok(Math.abs(f.barra.reduce((s, p) => s + p.fracao, 0) - 1) < 1e-9);
    assert.deepEqual(f.barra.map(p => p.tipo), [...c.comTextura, ...(c.demais.length ? [DEMAIS_TIPOS] : [])]);
  }
  assert.deepEqual([c.fundos[2].estado, c.fundos[2].texto, c.fundos[2].barra], ['sem-informe', 'sem informe trimestral', []]);
  // tipo novo, nunca visto: entra sozinho, sem mudança de código
  const novo = composicaoEntreFundos([{ ticker: 'ABCD11', estado: 'valor', composicao: composicaoPorTipo([
    { ordem: 1, tipo: 'Tipo inventado no teste', valor: 3 }, { ordem: 2, tipo: 'CRI', valor: 1 }]) }]);
  assert.deepEqual(novo.tipos, ['Tipo inventado no teste', 'CRI']);
  assert.equal(composicaoEntreFundos([{ ticker: 'ABCD11', estado: 'valor', composicao: null }]).fundos[0].texto, 'informe sem posições');
});

test('seleção: cinco pedidos viram quatro comparados e um excedente; inexistente é recusado; remoção preserva a ordem', () => {
  const catalogo = ['AAAA11', 'BBBB11', 'CCCC11', 'DDDD11', 'EEEE11'].map(ticker => ({ ticker }));
  const s = selecaoDoComparador('EEEE11,AAAA11,BBBB11,CCCC11,DDDD11,ZZZZ11,<script>alert(1)</script>', catalogo);
  assert.equal(s.escolhidos.length, MAXIMO_COMPARADOS);
  assert.deepEqual(s.escolhidos, ['EEEE11', 'AAAA11', 'BBBB11', 'CCCC11']);
  assert.deepEqual(s.excedentes, ['DDDD11']);
  assert.deepEqual(s.recusados, ['ZZZZ11', '<SCRIPT>ALER']);
  assert.deepEqual(selecaoDoComparador(['AAAA11', 'BBBB11'], catalogo).escolhidos, ['AAAA11', 'BBBB11']);
  assert.equal(paginaComparador(semOFundo(s.escolhidos, 'AAAA11')), '/fundos-papel/comparar?fundos=EEEE11,BBBB11,CCCC11');
});

const fonte = h('p', { className: 'linha-fonte' }, 'Fonte de teste');
function graficos(fundos) {
  const m = avisoDeCompetencias(GRUPOS.mensal, fundos), t = avisoDeCompetencias(GRUPOS.trimestral, fundos);
  return {
    barras: h(CompararBarras, { titulo: 'Patrimônio líquido de cada fundo', metrica: 'patrimônio líquido', unidadeEixo: 'R$ milhões',
      eixo: v => String(v / 1e6), itens: barrasDaMetrica(GRUPOS.mensal, 'patrimonioLiquido', fundos, m), fonte }),
    // ativo total: o campo que o informe mensal pode trazer vazio (é o que falta no fundo novo da amostra)
    cota: h(CompararBarras, { titulo: 'Ativo total', metrica: 'ativo total', unidadeEixo: 'R$ milhões',
      eixo: v => String(v / 1e6), itens: barrasDaMetrica(GRUPOS.mensal, 'valorAtivo', fundos, m), fonte }),
    composicao: h(CompararComposicao, { titulo: 'Composição da carteira por tipo de ativo', fonte,
      dados: composicaoEntreFundos(carteirasDosFundos(fundos, t, composicaoPorTipo)) }),
    concentracao: h(CompararConcentracao, { titulo: 'Concentração nas maiores posições', fonte, itens: concentracaoDosFundos(fundos, t) }),
  };
}

for (const n of [2, 3, 4]) for (const [nome, el] of Object.entries(graficos(QUATRO.slice(4 - n)))) {
  test(`gráfico ${nome} com ${n} fundos: figura acessível, duas versões, tabela equivalente, só tokens`, () => {
    const html = renderToStaticMarkup(el);
    assert.match(html, /^<figure class="gf"/);
    const svgs = html.match(/<svg [^>]*>/g) ?? [];
    assert.equal(svgs.length, 2);
    for (const svg of svgs) {
      const [, t, d] = svg.match(/aria-labelledby="([^" ]+) ([^"]+)"/);
      assert.match(html, new RegExp(`<title id="${t}">[^<]+</title>`));
      assert.match(html, new RegExp(`<desc id="${d}">[^<]{20,}</desc>`));
      assert.doesNotMatch(svg, /NaN|undefined|Infinity/);
    }
    assert.doesNotMatch(html, /NaN|undefined|Infinity/);
    assert.match(html, /<details><summary>Ver os números em tabela<\/summary>/);
    assert.match(html, /<p class="linha-fonte">Fonte de teste<\/p><\/figure>$/);
    assert.doesNotMatch(html, /#[0-9a-fA-F]{3,8}\b(?![-\w])/);
    assert.doesNotMatch(html, /rgb\(|hsl\(|\b(red|green|crimson|tomato)\b|gradient|filter=|shadow|animation|transition/i);
    const permitidas = ['--cor-superficie', '--cor-texto', '--cor-texto-2', '--cor-filete', '--cor-dado-1', '--cor-neutro',
      '--cor-dado-fundo', '--cor-marca', '--fonte-sans', '--tam-12', '--tam-13', '--tam-15', '--gf-tam-12', '--gf-tam-13', '--gf-tam-15'];
    for (const v of new Set(html.match(/var\(--[a-z0-9-]+/g))) assert.ok(permitidas.includes(v.slice(4)), 'variável fora da lista: ' + v);
    // todo fundo aparece no desenho e na tabela, mesmo sem dado
    for (const f of QUATRO.slice(4 - n)) assert.ok(html.split('>' + f.ticker + '<').length - 1 >= 3, f.ticker + ' no desenho e na tabela');
  });
}

test('gráficos: fundo sem dado fica com a palavra e sem barra; outra competência leva hachura e a data escrita', () => {
  const g = graficos(QUATRO);
  const barras = renderToStaticMarkup(g.barras);
  assert.equal((barras.match(/data-marca="fundo"/g) ?? []).length, 8, 'quatro barras em cada versão');
  assert.match(barras, /fill="url\(#[^"]+-o\)"/);
  assert.match(barras, />10\/2026, outra competência</);
  const cota = renderToStaticMarkup(g.cota);
  assert.equal((cota.match(/data-marca="fundo"/g) ?? []).length, 6, 'o fundo sem ativo total não tem barra');
  assert.match(cota, />não divulgado</);
  const comp = renderToStaticMarkup(g.composicao);
  assert.match(comp, />sem informe trimestral</);
  assert.match(comp, /sem posição deste tipo/);
  const conc = renderToStaticMarkup(g.concentracao);
  assert.match(conc, /não se aplica \(a carteira tem 4 posições\)/);
  assert.match(conc, /não por devedor/);
});

test('texto dos gráficos: os tamanhos de tela estreita e de coluna apertada dão 12 px ou mais depois da escala do SVG', () => {
  // tela de 320 px: o contêiner da figura tem 288 px e a versão compacta (COMPACTO unidades) encolhe até lá
  for (const [tam, maior] of Object.entries(TEXTO_ESTREITO)) {
    assert.ok(maior * 288 / COMPACTO >= 12, `texto de ${tam} a 320 px`);
    assert.ok(maior >= Number(tam));
    assert.equal(tamanhoMaximo(Number(tam), COMPACTO), maior);
  }
  // versão larga num contêiner entre PONTO_APERTADO e LARGO
  for (const [tam, maior] of Object.entries(TEXTO_APERTADO)) {
    assert.ok(maior * PONTO_APERTADO / LARGO >= 12, `texto de ${tam} na coluna apertada`);
    assert.equal(tamanhoMaximo(Number(tam), LARGO), maior);
  }
  assert.equal(tamanhoMaximo(17, LARGO), 17, 'tamanho sem regra fica como está');
  const barras = renderToStaticMarkup(graficos(QUATRO).barras);
  assert.match(barras, /<figure class="gf" data-grafico="compararbarras" data-estreito="">/);
  assert.match(barras, /@container \(max-width:339px\)\{\.gf\[data-estreito\] svg\{--gf-tam-12:14\.5px;--gf-tam-13:15px;--gf-tam-15:16px\}\}/);
  assert.match(barras, /@container \(min-width:640px\) and \(max-width:719px\)\{\.gf\[data-estreito\] svg\{--gf-tam-12:13\.5px/);
});

test('gráfico de barras compacto: a data do fundo de outra competência fica numa linha própria, sob a barra', () => {
  const barras = renderToStaticMarkup(graficos(QUATRO).barras);
  const compacta = barras.slice(barras.indexOf('class="gf-c"'));
  const texto = (svg, conteudo) => new RegExp('<text x="([\\d.]+)" y="([\\d.]+)"[^>]*>' + conteudo + '</text>').exec(svg);
  const codigo = texto(compacta, 'FICT11'), data = texto(compacta, '10/2026, outra competência');
  assert.ok(codigo && data);
  assert.equal(data[1], '0', 'começa na margem, e não ao lado do código');
  assert.ok(Number(data[2]) - Number(codigo[2]) >= 30, 'duas linhas abaixo do código');
  // e o fundo seguinte não existe aqui (é o último); os anteriores, sem a marca, ocupam 48 unidades cada
  const y = t => Number(texto(compacta, t)[2]);
  assert.equal(y('MXRF11') - y('KNCR11'), 48);
  assert.equal(y('FICT11') - y('KNSC11'), 48);
});

test('nenhum ticker literal no código do comparador: a tela só conhece o que a API serve', () => {
  const pasta = new URL('./app/graficos/papel/', import.meta.url);
  const arquivos = [new URL('./app/fundos-papel/comparar/page.jsx', import.meta.url), new URL('./app/fundos-papel/comparar/tabela.jsx', import.meta.url),
    new URL('./app/fundos-papel/comparar.mjs', import.meta.url), new URL('./app/fundos-papel/comparar.css', import.meta.url),
    ...readdirSync(pasta).filter(n => n.startsWith('Comparar')).map(n => new URL(n, pasta))];
  assert.ok(arquivos.length >= 7);
  // o formato geral de ticker do projeto (tickerValido de app/fundos-papel.mjs), e não só os terminados em 11
  for (const a of arquivos) assert.doesNotMatch(readFileSync(a, 'utf8'), /\b[A-Z]{4}\d{2}\b/, 'ticker literal em ' + a.pathname);
});

test('fonte contestada do catálogo não participa de células, gráficos de barras ou composição comparativa', () => {
  const f = structuredClone(QUATRO[0]);
  f.ficha.lacunas.push('FONTE_MENSAL_CONTESTADA', 'FONTE_TRIMESTRAL_CONTESTADA');
  f.lacunas = lacunasDoFundo(f.ficha.lacunas);
  assert.equal(cel(GRUPOS.mensal, 'patrimonioLiquido', f).texto, 'fonte contestada');
  assert.equal(cel(GRUPOS.trimestral, 'valorTotal', f).texto, 'fonte contestada');
  const aviso = avisoDeCompetencias(GRUPOS.trimestral, [f, QUATRO[1]]);
  assert.equal(barrasDaMetrica(GRUPOS.trimestral, 'valorTotal', [f], aviso)[0].valor, null);
  assert.equal(carteirasDosFundos([f], aviso, composicaoPorTipo)[0].composicao, null);
  assert.deepEqual(concentracaoDosFundos([f], aviso)[0].faixas, []);
  assert.equal(cel(GRUPOS.mensal, 'patrimonioLiquido', QUATRO[0]).estado, 'valor');
});
