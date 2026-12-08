import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { codigoValido, complementos, fatos, fichaValida, historico, hojeEmBrasilia, inadimplencia, instrumento,
  linkDaFicha, liquidacao, listaValida, montarFicha, normalizarCodigo, NOTA_NAO_LOCALIZADA, provisaoAtribuivel,
  vencimento } from './app/ficha-credito.mjs';

// Respostas reais de /api/credito/{codigo} (CreditoDocumentosOficiaisIT), as mesmas que a API de amostras serve.
const resposta = codigo => JSON.parse(readFileSync(new URL('./scripts/amostras/credito-' + codigo + '.json', import.meta.url)));
const ficha = montarFicha(resposta('CRA022007KK'));
const canal = montarFicha(resposta('CRA024002S4'));
const coruripe = montarFicha(resposta('CRA0190020E'));
const ambiguo = montarFicha(resposta('CRA021005QS'));

test('as amostras passam no validador e o código é normalizado como na API', () => {
  for (const f of [ficha, canal, coruripe, ambiguo]) assert.ok(fichaValida(f), f.codigo);
  assert.ok(listaValida(JSON.parse(readFileSync(new URL('./scripts/amostras/credito.json', import.meta.url)))));
  assert.equal(fichaValida({ ...resposta('CRA022007KK'), demonstracoes: [] }), false);
  assert.equal(fichaValida(null), false);
  assert.equal(listaValida({ demonstracoes: [], titulos: [{ codigo: 'x' }] }), false);
  assert.equal(normalizarCodigo(' cra022007kk '), 'CRA022007KK');
  assert.ok(codigoValido('cra022007kk'));
  assert.equal(codigoValido('CRA-22'), false);
  assert.equal(codigoValido(undefined), false);
});

test('instrumento vem da DF pelo código, com a nota 29 e o complemento do fato relevante', () => {
  const { linha, nota } = instrumento(ficha);
  assert.equal(linha.emissor, 'Opea Securitizadora S.A.');
  assert.equal(linha.devedor, 'Copagri Comercial Paranaesnse Agrícola S.A.');
  assert.equal(linha.valor, 12_305_000);
  assert.equal(linha.impresso, '12.305');
  assert.equal(linha.dataBase, '2026-06-30');
  assert.equal(linha.numero, 29);
  assert.match(linha.fonte, /id=1329258#page=23$/);
  assert.deepEqual(nota.garantias, ['Aval', 'Cessão Fiduciária']);
  assert.equal(nota.emitidoEm, '2022-11-07');
  assert.equal(nota.taxaAquisicao, 'CDI + 5,50%');
  assert.match(nota.fonte, /id=1329258#page=28$/);
  assert.equal(ficha.complemento.emissaoSerie.emissao, 55);
  assert.match(ficha.complemento.emissaoSerie.fonte, /id=1353804#page=1$/);
  assert.equal(canal.complemento, null);
  // "-" na coluna da data-base: valor não informado, não zero
  const c = instrumento(coruripe).linha;
  assert.equal(c.valor, null);
  assert.equal(c.impresso, '-');
});

test('título sem nota com o número: a ficha é válida e a nota fica "não localizada", não vazia nem sem garantia', () => {
  const base = resposta('CRA022007KK');
  const semNota = d => ({ ...base, demonstracoes: base.demonstracoes.map((x, i) => i === 0 ? { ...x, nota: d } : x) });
  // a API manda null; uma API anterior mandava o objeto com origem e texto nulos e garantia NOTA_NAO_LOCALIZADA
  const nula = semNota(null);
  const vazia = semNota({ numero: null, origem: null, texto: null, garantia: 'NOTA_NAO_LOCALIZADA', garantias: [],
    emitidoEm: null, taxaAquisicao: null });
  for (const f of [nula, vazia]) {
    assert.ok(fichaValida(f));
    const { linha, nota } = instrumento(montarFicha(f));
    assert.equal(nota, null);
    assert.equal(linha.numero, 29);
  }
  assert.equal(NOTA_NAO_LOCALIZADA, 'Nota não localizada');
  // nota com origem continua exigindo página e lista de garantias
  assert.equal(fichaValida(semNota({ ...base.demonstracoes[0].nota, origem: { documentoId: 1 } })), false);
  assert.equal(fichaValida(semNota({ ...base.demonstracoes[0].nota, garantias: undefined })), false);
});

test('o link da ficha só vai para /credito/{codigo} quando a lista da API traz o código', () => {
  const lista = JSON.parse(readFileSync(new URL('./scripts/amostras/credito.json', import.meta.url)));
  const api = { modo: 'api', dados: lista };
  assert.deepEqual(linkDaFicha('CRA022007KK', api), { estado: 'FICHA', href: '/credito/CRA022007KK' });
  // a lista respondeu sem o código (DF não importada ou código fora dela): a ficha seria 404
  assert.deepEqual(linkDaFicha('CRA0000000X', api), { estado: 'SEM_FICHA', href: '/credito' });
  assert.deepEqual(linkDaFicha('CRA022007KK', { modo: 'api', dados: { ...lista, titulos: [] } }),
    { estado: 'SEM_FICHA', href: '/credito' });
  // sem como confirmar: leva à lista, não a uma ficha que pode não existir. O 404 da lista (rota ausente) não diz
  // que o código está fora das DFs: a API responde 200 com a lista vazia quando não há DF
  for (const r of [{ modo: 'ausente' }, { modo: 'sem-api' }, { modo: 'erro' }, { modo: 'api', dados: { titulos: 'x' } }, undefined]) {
    assert.deepEqual(linkDaFicha('CRA022007KK', r), { estado: 'NAO_CONFIRMADA', href: '/credito' });
  }
});

test('os três estados são independentes: inadimplência documentada, vencimento informado, liquidação não confirmada', () => {
  const inad = inadimplencia(ficha);
  assert.equal(inad.estado, 'DOCUMENTADA');
  assert.equal(inad.fontes.length, 1);
  assert.match(inad.fontes[0].fonte, /id=1329258#page=62$/);
  assert.equal(inad.fontes[0].item, 'Nota 21 (b.4)');
  assert.match(inad.fontes[0].texto, /encontra-se inadimplente/);

  const venc = vencimento(ficha);
  assert.equal(venc.estado, 'INFORMADO');
  assert.equal(venc.data, '2026-11-18');
  assert.match(venc.fontes[0].fonte, /id=1329258#page=23$/);

  assert.equal(liquidacao(ficha, '2026-11-18').estado, 'A_VENCER');
  assert.equal(liquidacao(ficha, 'ontem').estado, 'A_VENCER');
  const liq = liquidacao(ficha, '2026-12-07');
  assert.equal(liq.estado, 'NAO_CONFIRMADA');
  assert.equal(liq.vencidoEm, '2026-11-18');
  assert.equal(liq.revisadoEm, '2026-12-07');
  assert.match(liq.documentosRevisados[0], /DF de 30\/06\/2026 \(Fundos.NET 1329258\)/);
});

test('recuperação judicial na nota não é inadimplência; provisão também não', () => {
  // CRA024002S4: a nota fala de recuperação judicial e de provisão de 20%, não de inadimplência.
  assert.equal(inadimplencia(canal).estado, 'NAO_INFORMADA');
  assert.match(fatos(canal)[0].texto, /recuperação judicial/);
  assert.equal(fatos(canal)[0].item, 'Nota 21 (b.2)');
  const negada = structuredClone(ficha);
  negada.provisoes[0].subitem.texto = 'O ativo não está inadimplente.';
  assert.equal(inadimplencia(negada).estado, 'NAO_INFORMADA');
});

test('nenhum estado é deduzido de outro', () => {
  const semNota = { ...ficha, provisoes: [] };
  assert.equal(inadimplencia(semNota).estado, 'NAO_INFORMADA');
  assert.equal(liquidacao(semNota, '2026-12-07').estado, 'NAO_CONFIRMADA');
  // Pagamento documentado confirma a liquidação sem apagar a inadimplência registrada na data-base.
  const pago = { ...ficha, complemento: { ...ficha.complemento, liquidacoes: [{ fonte: 'x', documento: 't', documentoId: 1 }] } };
  assert.equal(liquidacao(pago, '2026-12-07').estado, 'CONFIRMADA');
  assert.equal(inadimplencia(pago).estado, 'DOCUMENTADA');
  // Inadimplência de um evento curado também conta, como fonte própria.
  const curada = { ...semNota, complemento: { eventos: [{ tipo: 'INADIMPLENCIA', fonte: 'y', item: 'z' }] } };
  assert.equal(inadimplencia(curada).fontes.length, 1);
  // Sem vencimento não há "não confirmada": não há data para vencer.
  assert.equal(liquidacao(ficha, '2026-12-07', { estado: 'NAO_INFORMADO' }).estado, 'SEM_VENCIMENTO');
  // DFs com vencimentos diferentes não escolhem uma data.
  const outra = structuredClone(ficha.demonstracoes[0]);
  outra.dataBase = '2027-06-30';
  outra.vencimento = '2027-11-18';
  const divergente = montarFicha({ ...resposta('CRA022007KK'), demonstracoes: [ficha.demonstracoes[0], outra] });
  const v = vencimento(divergente);
  assert.equal(v.estado, 'DIVERGENTE');
  assert.equal(v.data, null);
  assert.equal(liquidacao(divergente, '2028-01-01', v).estado, 'SEM_VENCIMENTO');
  assert.equal(instrumento(divergente).linha.dataBase, '2027-06-30');
});

test('provisão não individualizada não é provisão zero nem fração do total', () => {
  const p = provisaoAtribuivel(ficha);
  assert.equal(p.estado, 'NAO_INDIVIDUALIZADA');
  assert.equal(p.valor, null);
  assert.equal(p.totalDaNota, 48_160_000);
  assert.equal(p.quantidadeDeCodigos, 4);
  assert.equal(p.percentual, null);
  assert.deepEqual(p.nota.codigosCitados, ['CRA023006BT', 'CRA024002S4', 'CRA0240058Y', 'CRA022007KK']);
  assert.match(p.nota.fonte, /id=1329258#page=61$/);

  // percentual só quando a nota imprime, sem virar valor
  const c = provisaoAtribuivel(canal);
  assert.equal(c.estado, 'NAO_INDIVIDUALIZADA');
  assert.equal(c.percentual, 20);
  assert.equal(c.percentualImpresso, 'provisão de 20%');
  assert.equal(c.valor, null);

  const naoCitado = provisaoAtribuivel(coruripe);
  assert.equal(naoCitado.estado, 'SEM_PROVISAO_ATRIBUIVEL');
  assert.equal(naoCitado.valor, null);

  const unico = structuredClone(resposta('CRA022007KK'));
  unico.provisoes[0].codigosCitados = ['CRA022007KK'];
  const individual = provisaoAtribuivel(montarFicha(unico));
  assert.equal(individual.estado, 'INDIVIDUALIZADA');
  assert.equal(individual.valor, 48_160_000);

  assert.equal(provisaoAtribuivel({ ...ficha, demonstracoes: [] }).estado, 'NAO_INFORMADA');
});

test('histórico separa código, vínculo provável da CDA e linha do relatório', () => {
  const h = historico(ficha);
  const df = h.filter(l => l.origem === 'DF');
  assert.deepEqual(df.map(l => [l.dataBase, l.vinculo, l.valor]),
    [['2025-06-30', 'POR_CODIGO', 12_305_000], ['2026-06-30', 'POR_CODIGO', 12_305_000]]);
  assert.match(df[0].detalhe, /coluna comparativa/);

  const cda = h.filter(l => l.origem === 'CDA');
  assert.deepEqual(cda.map(l => l.dataBase), ['2025-12-31', '2026-03-31', '2026-06-30', '2026-09-30']);
  // Em set/2026 a quantidade e o spread do título mudaram além da tolerância: o histórico não confirma a
  // continuidade e a confiança desce para média (docs/conciliacao.md, "Atributos do título").
  assert.deepEqual(cda.map(l => l.confianca), ['ALTA', 'ALTA', 'ALTA', 'MEDIA']);
  for (const l of cda) {
    assert.equal(l.vinculo, 'PROVAVEL');
    assert.equal(l.etapa, 2);
    assert.equal(l.vencimentoNaCda, '2026-11-18');
    assert.ok(Number.isFinite(l.valor));
  }
  // o motivo vem da conciliação (V17) e aparece junto da confiança; nos outros trimestres é nulo
  assert.deepEqual(cda.map(l => l.motivoHistorico === null), [true, true, true, false]);
  assert.match(cda.at(-1).motivoHistorico, /quantidade 20\.885 → 102\.119/);
  const rel = h.filter(l => l.origem === 'RELATORIO');
  assert.ok(rel.length >= 4);
  assert.ok(rel.every(l => l.vinculo === 'NOME_NO_RELATORIO' && l.valor === null && Number.isFinite(l.valorMilhoes)));
  assert.match(rel[0].fonte, /#page=\d+$/);
  // meses sem relatório guardado não viram linha
  assert.equal(h.filter(l => l.dataBase === '2026-01-31').length, 0);
  assert.deepEqual(h.map(l => l.dataBase), h.map(l => l.dataBase).sort());
});

test('sem vínculo na CDA fica "não informado", com o motivo e sem valor', () => {
  const amb = historico(ambiguo).filter(l => l.origem === 'CDA');
  assert.equal(amb.find(l => l.dataBase === '2026-06-30').vinculo, 'PROVAVEL');
  const dez = amb.find(l => l.dataBase === '2025-12-31');
  assert.equal(dez.vinculo, 'NAO_SERVIDO');
  assert.equal(dez.valor, null);
  assert.match(dez.detalhe, /^2 posições/);
  const c = historico(coruripe);
  assert.ok(c.filter(l => l.origem === 'CDA').every(l => l.vinculo === 'NAO_SERVIDO' && l.valor === null));
  assert.deepEqual(c.filter(l => l.origem === 'DF').map(l => [l.valor, l.impresso]), [[884_000, '884'], [null, '-']]);
  const ausente = historico(canal).filter(l => l.origem === 'RELATORIO' && l.vinculo === 'NAO_SERVIDO');
  assert.ok(ausente.length >= 1);
  assert.match(ausente[0].detalhe, /não está na tabela/);
});

test('o complemento não guarda valor da DF nem da CDA: tudo isso vem da API', () => {
  const texto = JSON.stringify(complementos);
  assert.doesNotMatch(texto, /12305|12\.305|48160|48_160|TIT_AGRO_CRED_PRIV|1243612|1348746|1329258/);
});

test('data de consulta em Brasília', () => {
  assert.equal(hojeEmBrasilia(new Date('2026-12-08T02:00:00Z')), '2026-12-07');
});
