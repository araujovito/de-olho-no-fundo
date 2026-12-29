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
  assert.match(texto(html), /não medida\s+Os informes de CRI e de CRA do mês não foram importados/);
  assert.match(texto(html), /nenhuma posição foi conferida/);
  assert.doesNotMatch(texto(html), /0,00\s?%/);
  assert.doesNotMatch(html, /peca-proporcao/);
  assert.doesNotMatch(texto(html), /Os documentos são do mesmo mês/);
});

test('radar com lote de CRI continua mostrando a cobertura medida', () => {
  const dados = amostraPecasPapel('/api/fundos/papel/KNCR11/radar-credito');
  const html = renderToStaticMarkup(h(RadarCredito, { ticker: 'KNCR11', dados, modo: 'api' }));
  assert.match(html, /peca-proporcao/);
  assert.match(texto(html), /Os documentos são do mesmo mês/);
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

// Contrato do radar depois da evolução do backend: CRA cruzado como o CRI, cada um com o seu lote mensal.
test('radar: posição ligada por informe de CRA exige o lote de CRA, e a tela diz de onde veio a declaração', async () => {
  const { validarRadar } = await import('./app/componentes/papel/radar.mjs');
  const dados = structuredClone(amostraPecasPapel('/api/fundos/papel/KNCR11/radar-credito'));
  const ligada = dados.posicoes.find(p => p.vinculo === 'CONFIRMADO_CODIGO_CHAVE');
  ligada.tipoInforme = 'CRA';
  assert.deepEqual(validarRadar(dados, 'KNCR11', 'api'), { estado: 'invalido', motivo: 'ligada-sem-fonte' });
  dados.fonteCra = { ...dados.fonteCri, fonteUrl: dados.fonteCri.fonteUrl.replace(/CRI/gi, m => (m === 'CRI' ? 'CRA' : 'cra')) };
  ligada.conciliacaoRevisada = { codigo: ligada.codigo, snapshotSha256: 'a'.repeat(64),
    relatorioUrl: 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=0', pagina: 7, linha: 12, registrosClasseCri: [3] };
  const r = validarRadar(dados, 'KNCR11', 'api');
  assert.equal(r.estado, 'com-dados');
  assert.equal(r.fonteCra.competencia, '2026-09');
  const html = texto(renderToStaticMarkup(h(RadarCredito, { ticker: 'KNCR11', dados, modo: 'api' })));
  assert.match(html, /Declarações dos CRA Informes mensais de CRA de 09\/2026/);
  assert.match(html, /Informe de CRA\s*código da conciliação revisada \(página 7, linha 12 do relatório\)/);
  assert.match(html, /Informe de CRI/);
});

test('radar: resposta em recorte (paginada ou filtrada) não vira resumo do informe inteiro', async () => {
  const { validarRadar } = await import('./app/componentes/papel/radar.mjs');
  const dados = structuredClone(amostraPecasPapel('/api/fundos/papel/KNCR11/radar-credito'));
  dados.paginacao = { pagina: 1, tamanhoPagina: 50, totalPaginas: 1, totalPosicoes: 40, coberturaFiltrada: dados.cobertura, filtro: {} };
  assert.deepEqual(validarRadar(dados, 'KNCR11', 'api'), { estado: 'invalido', motivo: 'recorte' });
});

test('radar: vínculos e lacuna de CRA do contrato têm texto próprio', async () => {
  const { VINCULOS, LACUNAS } = await import('./app/componentes/papel/radar.mjs');
  for (const v of ['SEM_LOTE_CRA', 'SEM_REGISTRO_CRA']) assert.ok(VINCULOS[v], v);
  assert.equal(VINCULOS.FORA_ESCOPO_CRA, undefined, 'o backend não manda mais este vínculo');
  assert.ok(LACUNAS.SEM_LOTE_CRA_MES_CORRESPONDENTE);
});

// Série mensal de resultado e distribuição, no contrato de /api/v1/fundos/papel/{ticker}/dividendos.
test('distribuição: duas bases que não se misturam; cobertura só a que a fonte calculou', async () => {
  const { validarDistribuicao } = await import('./app/componentes/papel/distribuicao.mjs');
  const { default: DistribuicaoMensal } = await import('./app/componentes/papel/DistribuicaoMensal.mjs');
  const api = t => structuredClone(amostraPecasPapel('/api/v1/fundos/papel/' + t + '/dividendos'));
  const reais = validarDistribuicao(api('MXRF11'), 'MXRF11', 'api');
  assert.deepEqual([reais.estado, reais.base, reais.meses.length], ['com-dados', 'reais', 4]);
  assert.equal(reais.meses[1].cobertura, null, 'mês em que a fonte não sustenta a cobertura continua sem cobertura');
  const html = texto(renderToStaticMarkup(h(DistribuicaoMensal, { ticker: 'MXRF11', dados: api('MXRF11'), modo: 'api' })));
  assert.match(html, /07\/2026 R\$ 42\.000\.000,00 R\$ 46\.500\.000,00 não calculada pela fonte/);
  assert.match(html, /O total distribuído da tabela não bate com o pagamento descrito\./);
  assert.doesNotMatch(html, /por cota/);
  const cota = validarDistribuicao(api('KNCR11'), 'KNCR11', 'api');
  assert.deepEqual([cota.base, cota.meses.length, cota.semDados], ['cota', 3, ['2026-06']]);
  const htmlCota = texto(renderToStaticMarkup(h(DistribuicaoMensal, { ticker: 'KNCR11', dados: api('KNCR11'), modo: 'api' })));
  assert.match(htmlCota, /Meses do intervalo sem fonte validada: 06\/2026\. Eles não aparecem como zero/);
  assert.match(htmlCota, /Reserva publicada/);
});

test('distribuição: sem série, sem fonte ou com base desconhecida, nenhum número aparece', async () => {
  const { validarDistribuicao } = await import('./app/componentes/papel/distribuicao.mjs');
  const { default: DistribuicaoMensal } = await import('./app/componentes/papel/DistribuicaoMensal.mjs');
  const api = t => structuredClone(amostraPecasPapel('/api/v1/fundos/papel/' + t + '/dividendos'));
  assert.equal(validarDistribuicao(api('HCTR11'), 'HCTR11', 'api').estado, 'sem-serie');
  assert.equal(amostraPecasPapel('/api/v1/fundos/papel/FICT11/dividendos'), null);
  for (const [dados, modo] of [[api('HCTR11'), 'api'], [null, 'ausente'], [null, 'erro']]) {
    const html = texto(renderToStaticMarkup(h(DistribuicaoMensal, { ticker: 'HCTR11', dados, modo })));
    assert.doesNotMatch(html.replace(/\d{2}\/\d{4}/g, ''), /\d|R\$|%/, html);
    assert.match(html, /estimado/);
  }
  const semFonte = api('MXRF11');
  for (const m of semFonte.meses) m.declaradoNoRelatorio.fonteRelatorio.url = 'https://exemplo.invalid/x';
  assert.equal(validarDistribuicao(semFonte, 'MXRF11', 'api').estado, 'sem-serie', 'número sem documento oficial não entra');
  const outraBase = api('MXRF11'); outraBase.baseResultado = 'BASE_NOVA';
  assert.deepEqual(validarDistribuicao(outraBase, 'MXRF11', 'api'), { estado: 'invalido', motivo: 'base' });
  assert.equal(validarDistribuicao(api('KNCR11'), 'MXRF11', 'api').estado, 'invalido', 'resposta de outro fundo');
});

test('radar: a situação do fundo vem do campo da API; valor desconhecido não vira estado bom', async () => {
  const dados = structuredClone(amostraPecasPapel('/api/fundos/papel/KNCR11/radar-credito'));
  const render = d => texto(renderToStaticMarkup(h(RadarCredito, { ticker: 'KNCR11', dados: d, modo: 'api' })));
  assert.match(render(dados), /Situação do fundo\s+Não verificado/);
  dados.situacaoFundo = 'ESTADO_NOVO';
  assert.match(render(dados), /Situação do fundo\s+Situação não reconhecida pela tela/);
  assert.match(render(dados), /O radar não conclui nada sobre o fundo/);
});

test('catálogo: a lacuna "informe sem posições" da API vira ressalva no verbete', () => {
  const f = kncr();
  const { ativos, ...trimestral } = { ...f.trimestral };
  const verbete = verbeteDoFundo({ ...f, trimestral, lacunas: ['INFORME_TRIMESTRAL_SEM_POSICOES'] }, true);
  const item = verbete.grupos.find(g => g.tipo === 'trimestral').itens.find(i => i.rotulo === 'Posições declaradas');
  assert.match(item.nota, /não prova carteira vazia/);
  const semLacuna = verbeteDoFundo({ ...f, trimestral, lacunas: [] }, true);
  assert.equal(semLacuna.grupos.find(g => g.tipo === 'trimestral').itens[0].nota, undefined);
});

// Achados da revisão independente de 28/12/2026.
test('lacuna com formato inesperado não some: vira "não reconhecida"', async () => {
  const { validarDistribuicao } = await import('./app/componentes/papel/distribuicao.mjs');
  const { default: DistribuicaoMensal } = await import('./app/componentes/papel/DistribuicaoMensal.mjs');
  const dados = structuredClone(amostraPecasPapel('/api/v1/fundos/papel/MXRF11/dividendos'));
  dados.meses[0].lacunas = ['SEM_CAIXA_DFC_2T', 'texto <b>solto</b>', 42];
  const r = validarDistribuicao(dados, 'MXRF11', 'api');
  assert.deepEqual(r.meses[0].lacunas.map(l => l.frase), ['lacuna não reconhecida pela tela (SEM_CAIXA_DFC_2T)',
    'lacuna não reconhecida pela tela', 'lacuna não reconhecida pela tela']);
  const html = texto(renderToStaticMarkup(h(DistribuicaoMensal, { ticker: 'MXRF11', dados, modo: 'api' })));
  assert.doesNotMatch(html, /Nenhuma lacuna informada|solto/);
  const radar = structuredClone(amostraPecasPapel('/api/fundos/papel/KNCR11/radar-credito'));
  radar.lacunas = ['LACUNA_2027'];
  assert.match(texto(renderToStaticMarkup(h(RadarCredito, { ticker: 'KNCR11', dados: radar, modo: 'api' }))), /Lacuna não reconhecida pela tela, informada pela fonte como LACUNA_2027\./);
});

test('distribuição: a que vale só para um grupo de cotistas leva a ressalva na própria linha', async () => {
  const { default: DistribuicaoMensal } = await import('./app/componentes/papel/DistribuicaoMensal.mjs');
  const dados = structuredClone(amostraPecasPapel('/api/v1/fundos/papel/KNCR11/dividendos'));
  const m = dados.meses.at(-1);
  m.porCotaKinea.publicado.distribuicaoRestritaAoGrupoDaNota = true;
  m.porCotaKinea.coberturaPorCotaPublicada = null; m.porCotaKinea.diferencaPorCotaPublicada = null;
  const html = texto(renderToStaticMarkup(h(DistribuicaoMensal, { ticker: 'KNCR11', dados, modo: 'api' })));
  assert.match(html, /09\/2026 R\$ 1,30 R\$ 1,25\s*só para um grupo de cotistas\s*não calculada pela fonte/);
});

test('distribuição: mês fora do intervalo, de outra competência por dentro ou listado como sem dados é recusado', async () => {
  const { validarDistribuicao } = await import('./app/componentes/papel/distribuicao.mjs');
  const api = () => structuredClone(amostraPecasPapel('/api/v1/fundos/papel/KNCR11/dividendos'));
  const fora = api(); fora.meses[0].competencia = '2031-01'; fora.meses[0].porCotaKinea.publicado.competencia = '2031-01';
  assert.deepEqual([validarDistribuicao(fora, 'KNCR11', 'api').meses.length, validarDistribuicao(fora, 'KNCR11', 'api').descartados], [2, 1]);
  const trocado = api(); trocado.meses[0].porCotaKinea.publicado.competencia = '2025-10';
  assert.equal(validarDistribuicao(trocado, 'KNCR11', 'api').descartados, 1);
  const contraditorio = api(); contraditorio.competenciasSemDados.push(contraditorio.meses[0].competencia);
  assert.deepEqual(validarDistribuicao(contraditorio, 'KNCR11', 'api'), { estado: 'invalido', motivo: 'meses' });
});

test('eventos: todos descartados pela conferência não vira "nenhum evento cadastrado"', async () => {
  const { amostraPecas2 } = await import('./scripts/amostras-papel-pecas2.mjs');
  const { default: EventosCredito } = await import('./app/componentes/papel/EventosCredito.mjs');
  const dados = structuredClone(amostraPecas2('/api/fundos/papel/KNCR11/radar-credito/eventos'));
  for (const e of dados.eventos) e.evento.evidencia.url = 'https://exemplo.invalid/doc';
  const html = texto(renderToStaticMarkup(h(EventosCredito, { ticker: 'KNCR11', dados, modo: 'api' })));
  assert.match(html, /Nenhum evento exibível nesta consulta/);
  assert.doesNotMatch(html, /Nenhum ato ou comunicado está cadastrado/);
});
