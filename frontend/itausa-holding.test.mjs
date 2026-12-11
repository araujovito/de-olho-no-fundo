// Páginas da holding (/itausa, /itausa/cadeia, /itausa/conciliacoes, /itausa/soma-das-partes, /itausa/proventos): a
// leitura das respostas reais da API (scripts/amostras/itausa-*.json) e a transcrição do quadro de competência.
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import test from 'node:test';
import {
  achatar, ancoraDe, cadeiaValida, cnpjFormatado, conciliacoesValidas, dataValida, datasBaseDasLinhas, descreverOrigem,
  efetivaNoIntervalo, gruposDeConciliacao, historicoQueMudou, linhasDaCadeia, linhasDoDiagrama, linkComPagina, mesmaFonte,
  partesDaSoma, pesoNoValorLiquido, proventosEmCaixa, resumoDosEstados, rotuloDaComparacao, rotuloPeloArquivo, somaConfere,
  quadroNaData, conciliacaoNoPeriodo, somaValida, textoDoEstado, tituloDe, valorEmTexto,
} from './app/itausa/holding-dados.mjs';
import { geometriaDoDiagrama } from './app/itausa/holding-diagrama.mjs';
import { COMPETENCIA, ORIGEM_COMPETENCIA, conferirCompetencia } from './app/itausa/holding-competencia.mjs';

const amostra = nome => JSON.parse(readFileSync(new URL('./scripts/amostras/' + nome + '.json', import.meta.url), 'utf8'));
const fre = amostra('itausa-i1-fre-61532644000115');
const motor = amostra('itausa-i3-motor-61532644000115');
const CONC = motor['/api/holdings/61532644000115/conciliacoes?periodo=2026-09-30'];
const SOMA_OUT = motor['/api/holdings/61532644000115/soma-das-partes?data=2026-10-30'];
const SOMA_SET = motor['/api/holdings/61532644000115/soma-das-partes?data=2026-09-30'];

test('ausente nunca vira zero: o texto diz o estado e guarda o motivo', () => {
  assert.deepEqual(valorEmTexto({ valor: null, unidade: 'R$ milhões', estado: 'nao-localizado', motivo: 'sem ITR' }),
    { texto: 'Não localizado', ausente: true, motivo: 'sem ITR' });
  assert.equal(valorEmTexto({ valor: null, estado: 'nao-se-aplica' }).texto, 'Não se aplica');
  assert.equal(valorEmTexto(null).texto, 'Não informado');
  assert.equal(valorEmTexto(undefined).ausente, true);
  for (const n of [null, undefined, { valor: NaN }, { valor: 'x' }]) assert.doesNotMatch(valorEmTexto(n).texto, /\d/);
  // zero informado é zero, não ausência
  assert.equal(valorEmTexto({ valor: 0, unidade: 'R$ milhões', estado: 'calculado' }).texto, 'R$ 0 mi');
  assert.equal(valorEmTexto({ valor: -16000.1, unidade: 'R$ milhões', estado: 'calculado' }).texto, '−R$ 16.000,1 mi');
  assert.equal(valorEmTexto({ valor: -5, unidade: 'BRL', estado: 'informado' }).texto, '−R$ 5');
  assert.equal(valorEmTexto({ valor: 13.981, unidade: '%', estado: 'informado' }).texto, '13,981%');
  assert.equal(valorEmTexto({ valor: 0.71, unidade: 'p.p.', estado: 'calculado' }).texto, '0,71 p.p.');
});

test('origem: documento, versão, entrega, linha ou página, SHA-256 e link; o RI leva o rótulo gerencial', () => {
  const o = CONC.conciliacoes.find(c => c.tipo === 'proventos-recebidos').etapas[1].valor.origem;
  const d = descreverOrigem(o);
  assert.ok(d.gerencial);
  assert.match(d.texto, /^gerencial, RI · documento 162174, versão 1 · entregue em 09\/11\/2026 · página 29 · SHA-256 [0-9a-f]{8}…$/);
  assert.match(d.href, /NumeroSequencialDocumento=162174#page=29$/);
  // a fase I1 não manda rótulo: vem do nome do arquivo
  const f = descreverOrigem(fre.cadeia.participacoes[0].percentual.origem);
  assert.match(f.texto, /^CVM, FRE · documento 159348, versão 2 · entregue em 03\/07\/2026 · linha 173 de fre_cia_aberta_participacao_sociedade_2026\.csv/);
  assert.equal(rotuloPeloArquivo('itr_cia_aberta_2026.zip/itr_cia_aberta_DRE_ind_2026.csv'), 'CVM, ITR');
  assert.equal(descreverOrigem(null), null);
  assert.equal(descreverOrigem({}), null);
  assert.equal(linkComPagina({ url: 'javascript:alert(1)', pagina: 2 }), null);
  // origem igual à comum (mesmo documento, arquivo e SHA-256): só a linha, com o link do documento
  const comum = fre.cadeia.participacoes[0].percentual.origem;
  const outra = fre.cadeia.participacoes[1].percentual.origem;
  assert.ok(mesmaFonte(outra, comum));
  assert.deepEqual(descreverOrigem(outra, comum), { texto: 'linha 174', href: outra.url, gerencial: false, curta: true });
  assert.equal(mesmaFonte({ ...outra, sha256: 'outro' }, comum), false);
});

test('cadeia: as 11 sociedades do FRE vigente, direta separada de indireta, com a versão e a data', () => {
  const c = fre.cadeia;
  assert.ok(cadeiaValida(c));
  assert.equal(cadeiaValida({ participacoes: [] }), false);
  assert.deepEqual([c.vigente.versao, c.vigente.documento, c.vigente.entregaEm], [2, 159348, '2026-07-03']);
  const linhas = linhasDaCadeia(c);
  assert.equal(linhas.length, 11);
  const itau = linhas.find(l => l.sociedade.cnpj === '60872504000123');
  assert.equal(itau.direta.valor, 37.52);
  assert.equal(itau.naInvestida.valor, 19.975);
  assert.deepEqual(itau.indiretas.map(i => [i.via, i.efetiva.valor, i.efetiva.estado]), [[['IUPAR'], 17.5279938, 'calculado']]);
  // ordem do maior percentual declarado para o menor
  const pcts = linhas.map(l => l.direta.valor);
  assert.deepEqual(pcts, [...pcts].sort((a, b) => b - a));
  const ith = linhas.find(l => /ZUX/.test(l.sociedade.nome));
  assert.equal(ith.sociedade.cnpj, null);
  assert.equal(cnpjFormatado(ith.sociedade.cnpj), null);
  assert.equal(cnpjFormatado('61532644000115'), '61.532.644/0001-15');
});

test('propriedade: toda participação efetiva da árvore fica entre 0 e 100% e é o produto dos percentuais do caminho', () => {
  // sociedade de nível 1 também alcançada por outro caminho (o Itaú, pela IUPAR): o primeiro elo dos caminhos que
  // descem por ela é a posição direta que ela informa, não o declarado (que já inclui a parte indireta)
  const eloAbaixo = p => {
    const s = fre.cadeia.porSociedade.find(x => x.sociedade.cnpj === p.sociedade.cnpj && x.sociedade.nome === p.sociedade.nome);
    return s?.diretaNaPosicaoDaInvestida && s.indiretas.length && p.participacoes.length
      ? s.diretaNaPosicaoDaInvestida.valor : p.percentual.valor;
  };
  const verificar = (lista, produto) => {
    let n = 0;
    for (const p of lista) {
      const aqui = produto === null ? eloAbaixo(p) : produto * p.percentual.valor / 100;
      if (p.efetiva) {
        assert.ok(efetivaNoIntervalo(p.efetiva), p.sociedade.nome);
        assert.equal(p.efetiva.estado, 'calculado');
        assert.ok(Math.abs(p.efetiva.valor - aqui) < 1e-6, `${p.sociedade.nome}: ${p.efetiva.valor} × ${aqui}`);
        n++;
      }
      n += verificar(p.participacoes, aqui);
    }
    return n;
  };
  assert.ok(verificar(fre.cadeia.participacoes, null) > 150);
  // um neto do Itaú pelos dois caminhos soma o total da nota (37,52%), e não 55%
  const veiculos = fre.cadeia.porSociedade.find(x => x.sociedade.cnpj === '61190658000106');
  const soma = veiculos.indiretas.reduce((t, i) => t + i.efetiva.valor, 0);
  assert.ok(Math.abs(soma - 37.5029938) < 1e-6, String(soma));
  assert.equal(efetivaNoIntervalo({ valor: 100.01 }), false);
  assert.equal(efetivaNoIntervalo({ valor: -0.01 }), false);
  assert.equal(efetivaNoIntervalo({ valor: null }), false);
});

test('diagrama: uma linha por sociedade e os dois caminhos indiretos logo abaixo da intermediária', () => {
  const linhas = linhasDoDiagrama(fre.cadeia);
  assert.equal(linhas.filter(l => l.tipo === 'direta').length, 11);
  const ind = linhas.filter(l => l.tipo === 'indireta');
  assert.deepEqual(ind.map(l => [l.nome, l.via, l.percentual.valor]),
    [['Itaú Unibanco Holding', 'IUPAR', 26.346], ['Águas do Rio Investimentos', 'Aegea', 49.81]]);
  for (const l of ind) assert.equal(linhas[linhas.indexOf(l) - 1].nome, l.via);
  const g = geometriaDoDiagrama(fre.cadeia);
  assert.equal(g.itens.length, 13);
  assert.match(g.descricao, /por meio de IUPAR: 26,346% no elo · 17,53% indireta \(cálculo\)/);
  assert.ok(g.itens.every((it, i) => i === 0 || it.y > g.itens[i - 1].y), 'linhas em ordem, sem sobrepor');
  assert.ok(g.itens.filter(i => i.barra !== undefined && i.barra !== null).every(i => i.barra > 0 && i.barra <= g.larguraBarra));
  // texto mais longo cabe na largura do desenho (13 px por caractere × 0,6 de largura média)
  for (const i of g.itens) assert.ok(i.xNome + i.texto.length * 13 * 0.6 < g.largura, i.texto);
});

test('Águas do Rio: o cálculo mantém as duas fontes, alerta sobre entregas distintas e não soma o declarado', () => {
  const linhas = linhasDaCadeia(fre.cadeia);
  const aguas = linhas.find(l => l.sociedade.cnpj === '50875903000194');
  const [ind] = aguas.indiretas;
  assert.equal(aguas.direta.valor, 2.56);
  assert.equal(aguas.conferencia, null, 'não há posição direta independente para somar');
  assert.equal(ind.efetiva.valor, 6.609787);
  assert.match(ind.efetiva.formula, /13,27% × 49,81%/);
  assert.equal(ind.entregasDistintas, true);
  assert.deepEqual(ind.entregas, ['2026-07-03', '2026-11-17']);
  assert.deepEqual(ind.elos.map(e => [e.numero.valor, e.numero.origem.documento, e.numero.origem.entregaEm]), [
    [13.27, 159348, '2026-07-03'], [49.81, 162748, '2026-11-17'],
  ]);
  const aegea = linhas.find(l => l.sociedade.cnpj === '08827501000158');
  const abaixo = aegea.abaixo.find(x => x.sociedade.cnpj === aguas.sociedade.cnpj);
  assert.deepEqual(abaixo.entregas, ind.entregas);
  assert.equal(abaixo.efetiva.valor, ind.efetiva.valor);
  const itau = linhas.find(l => l.sociedade.cnpj === '60872504000123');
  assert.equal(itau.indiretas[0].efetiva.valor, 17.5279938, 'preserva o cálculo pela IUPAR');
  assert.equal(itau.abaixo[0].elos[0].numero.valor, 19.975, 'preserva a posição direta na fonte da investida');
  assert.equal(itau.abaixo[0].elos[0].numero.origem.documento, 161946);
  const g = geometriaDoDiagrama(fre.cadeia);
  const linha = g.itens.find(x => x.tipo === 'indireta' && x.sociedade.cnpj === aguas.sociedade.cnpj);
  assert.equal(linha.ressalva, 'Entregas distintas');
  assert.match(g.descricao, /Águas do Rio Investimentos também por meio de Aegea: .*6,61% indireta .*Entregas distintas; data-base comum não confirmada/);
});

test('uma única data de entrega conhecida não confirma uma data-base comum', () => {
  const c = structuredClone(fre.cadeia);
  const aegea = c.participacoes.find(l => l.sociedade.cnpj === '08827501000158');
  const elo = aegea.participacoes.find(l => l.sociedade.cnpj === '50875903000194');
  for (const entregaEm of ['2026-07-03', null]) {
    elo.percentual.origem.entregaEm = entregaEm;
    const aguas = linhasDaCadeia(c).find(l => l.sociedade.cnpj === '50875903000194');
    const [ind] = aguas.indiretas;
    assert.deepEqual(ind.entregas, ['2026-07-03']);
    assert.equal(ind.entregasDistintas, false);
    assert.equal(ind.efetiva.valor, 6.609787);
    assert.equal(aguas.conferencia, null);
    const g = geometriaDoDiagrama(c);
    assert.doesNotMatch(g.itens.find(x => x.via === 'Aegea').ressalva ?? '', /data-base comum/);
  }
});

test('histórico: a Aegea muda entre as versões do FRE, cada versão guardada', () => {
  const aegea = historicoQueMudou(fre.participacoes).find(h => h.sociedade.cnpj === '08827501000158');
  assert.deepEqual(aegea.pontos.map(p => p.percentual.valor), [12.88, 12.82, 12.82, 13.27]);
  assert.equal(new Set(aegea.pontos.map(p => p.versao.documento)).size, 4);
});

test('nenhum CPF chega à página: documento de pessoa (11 dígitos) não aparece em nome nem em documento informado', () => {
  const cpf = /(?<!\d)\d{3}\.?\d{3}\.?\d{3}-?\d{2}(?!\d)/;
  for (const x of achatar(fre.cadeia.participacoes)) {
    assert.doesNotMatch(x.sociedade?.nome ?? '', cpf);
    assert.doesNotMatch(String(x.sociedade?.documentoInformado ?? ''), /^\d{11}$/);
  }
});

test('conciliações: 30 comparações em três grupos, resumo igual à contagem, redação neutra dos estados', () => {
  assert.ok(conciliacoesValidas(CONC));
  const grupos = gruposDeConciliacao(CONC);
  assert.deepEqual(grupos.map(g => [g.tipo, g.itens.length]), [['participacao', 17], ['equivalencia', 11], ['proventos', 2]]);
  const resumo = resumoDosEstados(CONC);
  assert.ok(resumo.every(e => e.n === e.contadas));
  assert.equal(resumo.reduce((a, e) => a + e.n, 0), 30);
  assert.equal(resumoDosEstados({ resumo: {}, conciliacoes: [] })[0].n, null, 'contagem ausente não vira zero');
  for (const [estado] of resumo.map(e => [e.estado])) assert.doesNotMatch(textoDoEstado(estado), /erro|incorret|fraude|suspeit/i);
  assert.equal(rotuloDaComparacao('nota-x-ri-2026-10-30'), 'Nota explicativa × relatório do RI de 30/10/2026');
  assert.equal(rotuloDaComparacao('fre-x-nota'), 'FRE × nota explicativa');
  assert.equal(rotuloDaComparacao('cvm-x-ri'), 'CVM × relatório do RI');
  const ancoras = CONC.conciliacoes.map(ancoraDe);
  assert.equal(new Set(ancoras).size, 30);
  assert.ok(ancoras.every(a => /^[a-z0-9-]+$/.test(a)));
  const aegea = CONC.conciliacoes.find(c => ancoraDe(c) === 'participacao-aegea-fre-x-nota');
  assert.equal(tituloDe(aegea), 'Aegea Saneamento e Participações: FRE × nota explicativa');
  assert.equal(aegea.estado, 'divergente-com-causa-declarada');
});

test('proventos em caixa: os dois lados da DFC e do RI, recebido e pago separados', () => {
  const { recebidos, pagos } = proventosEmCaixa(CONC);
  assert.deepEqual([recebidos.etapas[0].valor.valor, recebidos.etapas[1].valor.valor, recebidos.diferenca.valor], [5503, 5564, 61]);
  assert.equal(recebidos.estado, 'divergente-sem-causa');
  assert.deepEqual([pagos.etapas[0].valor.valor, pagos.etapas[1].valor.valor, pagos.estado], [-3330, -3330, 'conciliado']);
  assert.deepEqual(proventosEmCaixa({}), { recebidos: null, pagos: null });
});

test('competência: transcrição do quadro da página 30, parcelas somam os totais impressos e traço não é zero', () => {
  assert.deepEqual(conferirCompetencia(), [{ coluna: '9M26', total: true, naoFinanceiro: true },
    { coluna: '9M25', total: true, naoFinanceiro: true }]);
  assert.deepEqual([COMPETENCIA.recebidos.total[0].valor, COMPETENCIA.pagos.total[0].valor], [4345, 3469]);
  const tracos = COMPETENCIA.recebidos.linhas.flatMap(l => l.parcelas ?? []).flatMap(p => p.valores).filter(v => v.valor === null);
  assert.equal(tracos.length, 6);
  assert.ok(tracos.every(v => v.estado === 'nao-localizado' && v.motivo === 'o documento imprime traço'));
  assert.equal(ORIGEM_COMPETENCIA.rotulo, 'gerencial, RI');
  assert.equal(ORIGEM_COMPETENCIA.pagina, 30);
  assert.match(ORIGEM_COMPETENCIA.sha256, /^[0-9a-f]{64}$/);
  // um número trocado na transcrição reprova a autoverificação
  const errada = structuredClone(COMPETENCIA);
  errada.recebidos.linhas[0].valores[0].valor = 3103;
  assert.equal(conferirCompetencia(errada)[0].total, false);
});

test('soma das partes: linhas do mesmo quadro, soma refeita igual à da API, peso é cálculo', () => {
  for (const s of [SOMA_OUT, SOMA_SET]) {
    assert.ok(somaValida(s));
    assert.equal(somaConfere(s), true);
    const pesos = partesDaSoma(s).map(e => pesoNoValorLiquido(e, s));
    assert.ok(pesos.every(p => p.estado === 'calculado'));
    assert.ok(Math.abs(pesos.reduce((a, p) => a + p.valor, 0) - 100) < 1e-9);
  }
  assert.equal(SOMA_OUT.valorLiquido.valor, 174734);
  assert.equal(SOMA_OUT.desconto.valor, 20.15);
  assert.equal(SOMA_SET.desconto.valor, 17.87);
  assert.deepEqual(datasBaseDasLinhas(SOMA_OUT), ['2026-09-30', '2026-10-30']);
  assert.deepEqual(datasBaseDasLinhas(SOMA_SET), ['2026-09-30']);
  assert.equal(partesDaSoma(SOMA_OUT).length, 8);
  assert.equal(pesoNoValorLiquido({ valor: { valor: null } }, SOMA_OUT).valor, null);
  assert.equal(somaConfere({ entradas: [{ tipo: 'investida', valor: { valor: null } }], valorLiquido: { valor: 1 } }), null);
  // o rótulo do RI em toda linha de entrada
  for (const e of partesDaSoma(SOMA_OUT)) assert.equal(e.valor.origem.rotulo, 'gerencial, RI');
});

test('datas vindas da URL: só AAAA-MM-DD passa', () => {
  assert.equal(dataValida('2026-09-30'), '2026-09-30');
  for (const x of ['2026-9-30', '2026-02-30', '2026-13-01', '30/09/2026', "2026-09-30'", null, ['2026-09-30']]) assert.equal(dataValida(x), null);
});

test('consultas com data explícita não reaproveitam uma resposta de outro período', () => {
  assert.equal(quadroNaData({ modo: 'api', dados: { data: '2026-10-30', entradas: [], valorLiquido: {} } },
    '2026-09-30').modo, 'ausente');
  assert.equal(conciliacaoNoPeriodo({ modo: 'api', dados: CONC }, '2026-12-31').modo, 'ausente');
  assert.equal(conciliacaoNoPeriodo({ modo: 'api', dados: {} }, null).modo, 'erro');
  assert.equal(conciliacaoNoPeriodo({ modo: 'api', dados: CONC }, null).dados, CONC);
});
