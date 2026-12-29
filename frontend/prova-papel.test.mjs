// Ensaios adversariais: respostas artificiais no DTO real. O recorte documental opcional usa a auditoria local
// original, mas os estados de classe/lastro usados no ensaio são fictícios, não uma avaliação dos títulos.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { createHash } from 'node:crypto';
import { createElement as h } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { validarRadar } from './app/componentes/papel/radar.mjs';
import { validarEventos, conferirEvento } from './app/componentes/papel/eventos.mjs';
import { validarConciliacaoDaCompetencia } from './app/componentes/papel/conciliacao-competencia.mjs';
import { validarConciliacao } from './app/componentes/papel/conciliacao.mjs';
import EventosCredito from './app/componentes/papel/EventosCredito.mjs';
import { amostraPecasPapel } from './scripts/amostras-fiis-papel-pecas.mjs';
import { amostraPecas2 } from './scripts/amostras-papel-pecas2.mjs';
import { amostraFiisPapel } from './scripts/amostras-fiis-papel.mjs';

const url = t => '/api/fundos/papel/' + t;
const ficha = t => structuredClone(amostraFiisPapel(url(t)));
const radar = t => structuredClone(amostraPecasPapel(url(t) + '/radar-credito'));
const eventos = t => structuredClone(amostraPecas2(url(t) + '/radar-credito/eventos'));
const conciliacao = (t, m) => structuredClone(amostraPecas2(url(t) + '/conciliacao/' + m));
const geral = t => structuredClone(amostraPecasPapel(url(t) + '/conciliacao'));
const mudar = (d, fn) => { const c = structuredClone(d); fn(c); return c; };
const KN = 'KNCR11', MX = 'MXRF11';
const ler = d => validarRadar(d, KN, 'api', ficha(KN));

test('radar: mesmos lotes e valores, documentação de identidade e fonte obrigatória', () => {
  const d = radar(KN);
  assert.equal(ler(d).estado, 'com-dados');
  for (const fn of [
    x => { x.cobertura.valorCriCra += 1e7; },
    x => { x.cobertura.valorLigado += 1e7; },
    x => { x.cobertura.fracaoValorLigado = 1; },
    x => { x.posicoes[0].evidencia = null; },
    x => { x.posicoes[0].evidencia.cnpjEmissora = '02773542000122'; },
    x => { x.posicoes[0].evidencia.serie = '99'; },
    x => { x.posicoes[0].evidencia.registroGeral = 0; },
    x => { x.posicoes[0].evidencia.classe.registroCsv = null; },
    x => { x.posicoes[0].registroCsv = null; },
    x => { x.posicoes[0].emissor += ' 26A1234567'; },
    x => { x.posicoes[0].codigo = 'CRA099000F4'; },
    x => { x.posicoes[0].tipoInforme = 'CRA'; },
    x => { x.fonteFii.arquivoSha256 = null; },
    x => { x.fonteCri.arquivoSha256 = null; },
    x => { x.fonteCri.competencia = '2026-09-30'; },
    x => { x.dataReferenciaSolicitada = '2026-06-30'; },
    x => { x.cnpjClasse = '35864448000138'; },
    x => { x.fonteFii.versao += 1; },
    x => { x.fonteFii.arquivoSha256 = 'c'.repeat(64); },
  ]) assert.equal(ler(mudar(d, fn)).estado, 'invalido');
  const lacuna = mudar(d, x => { for (const p of x.posicoes.filter(p => !p.evidencia)) p.tipoInforme = null; });
  assert.equal(ler(lacuna).estado, 'com-dados', 'DTO atual deixa tipoInforme nulo sem evidência');
});

test('radar: contradição entre estado e campos não vira carimbo favorável; denominador zero não vira 0%', () => {
  const p = ler(mudar(radar(KN), d => {
    d.posicoes[0].evidencia.classe.situacaoDeclarada = 'Em atraso';
    d.posicoes[0].evidencia.lastro.parcelasAtraso = 100;
  })).posicoes[0];
  assert.equal(p.evidencia.classe.estado, 'NAO_VERIFICADO');
  assert.equal(p.evidencia.lastro.estado, 'NAO_VERIFICADO');
  const vazio = mudar(radar(KN), d => {
    d.posicoes = [];
    d.cobertura = { posicoesCriCra: 0, posicoesLigadas: 0, valorCriCra: 0, valorLigado: 0, fracaoValorLigado: 0 };
  });
  assert.equal(ler(vazio).estado, 'invalido');
  vazio.cobertura.fracaoValorLigado = null;
  assert.equal(ler(vazio).cobertura.fracao, null);
});

test('eventos: documentos e identidade precisam de ID, SHA, competência e registros CSV consistentes', () => {
  const e = eventos(KN).eventos[1].evento;
  assert.ok(conferirEvento(e));
  for (const fn of [
    x => { x.evidencia.documentoId += 1; },
    x => { x.evidencia.sha256 = null; },
    x => { x.evidencia.pagina = 0; },
    x => { x.evidencia.coletadoEm = null; },
    x => { x.provaIdentidade.sha256 = 'abc'; },
    x => { x.provaIdentidade.registroClasse = 1; },
    x => { x.provaIdentidade.competencia = '2026-09-30'; },
    x => { x.provaIdentidade.url = x.provaIdentidade.url.replace(/CRI/gi, m => m === 'CRI' ? 'CRA' : 'cra'); },
    x => { x.ativo.serie = '0'; },
    x => { x.ativo.certificado = null; },
  ]) assert.equal(conferirEvento(mudar(e, fn)), null);
});

test('eventos: somente os registros do título ligados no radar; prova histórica de outro mês permanece válida', () => {
  const d = eventos(KN), r = ler(radar(KN)), f = ficha(KN);
  const lerEventos = x => validarEventos(x, KN, 'api', f, r);
  const ok = lerEventos(d);
  assert.equal(ok.estado, 'com-dados');
  assert.equal(ok.descartados, 1, 'a prova de CRA sozinha não vincula à carteira sem lote confirmado');
  assert.deepEqual(ok.datados.map(e => e.id), [3, 2]);
  assert.equal(ok.ocultos[0].id, 1);
  const html = renderToStaticMarkup(h(EventosCredito, { ticker: KN, dados: d, modo: 'api', ficha: f, radar: r }));
  assert.doesNotMatch(html, /data-evento="4"/);
  assert.match(html, /data-evento="3"/);
  for (const fn of [
    x => { x.eventos[1].posicoesTrimestrais[0].registroCsv += 1; },
    x => { x.eventos[1].posicoesTrimestrais[0].valorFii += 1e6; },
    x => { x.eventos[1].evento.ativo.certificado = 'OUTRO-CERTIFICADO'; },
    x => { x.eventos[1].evento.provaIdentidade.sha256 = 'f'.repeat(64); },
    x => { x.eventos[1].evento.provaIdentidade.registroClasse += 1; },
    x => { x.eventos[1].posicoesTrimestrais.push(x.eventos[1].posicoesTrimestrais[0]); },
  ]) assert.equal(lerEventos(mudar(d, fn)).descartados, 2);
  const historico = mudar(d, x => {
    Object.assign(x.eventos[1].evento.provaIdentidade, { competencia: '2026-06-01', sha256: 'f'.repeat(64), registroGeral: 2, registroClasse: 3 });
  });
  assert.equal(lerEventos(historico).descartados, 1, 'número de registro é específico do ZIP daquela competência');
  assert.equal(lerEventos(mudar(d, x => { x.fontePosicoes.versao += 1; })).motivo, 'fonte-da-ficha');
  assert.equal(lerEventos(mudar(d, x => { x.cobertura.posicoesLigadas += 1; })).motivo, 'cobertura');
});

test('conciliação: soma e mapas da mesma unidade, hash e versão da fonte; zero não é percentual de cobertura', () => {
  const d = conciliacao(MX, '2026-06');
  const f = ficha(MX);
  f.trimestral.dataReferencia = '2026-06-30';
  const lerMes = x => validarConciliacaoDaCompetencia(x, MX, '2026-06', 'api', f);
  assert.equal(lerMes(d).estado, 'com-dados');
  for (const fn of [
    x => { x.resumo.valorInformePorEstadoReais.sem_linha_relatorio += 1e7; },
    x => { delete x.resumo.valorInformePorEstadoReais.chave_fii_incompleta; },
    x => { x.resumo.valorInformePorEstadoReais.sem_linha_relatorio = -1; },
    x => { Object.assign(x.resumo, { totalInformeReais: 0, valorInformeLigadoReais: 0, valorInformeSemVinculoReais: 0, fracaoInformeLigada: 0 }); },
    x => { x.resumo.relatorio.documentoId += 1; },
    x => { x.resumo.informe.versao += 1; },
    x => { x.resumo.informe.sha256 = 'f'.repeat(64); },
  ]) assert.equal(lerMes(mudar(d, fn)).estado, 'invalido');
  assert.equal(validarConciliacaoDaCompetencia(d, MX, '2026-06', 'api', ficha(MX)).motivo, 'fonte-da-ficha', 'junho não é fonte da ficha de setembro');
  assert.equal(validarConciliacao(mudar(geral(KN), x => { x.resumo.informe.conteudoSha256 = 'f'.repeat(64); }), KN, 'api', ficha(KN)).motivo, 'fonte-da-ficha');
});

// Converte um recorte do JSON auditado em DTO de ensaio. As identidades, registros e valores de FII vêm da auditoria;
// estados de classe e lastro são nulos/não verificados, não inferidos do recorte.
test('MXRF11: JFL 38506 permanece sem vínculo; Riza 38594 e 38488 são séries/linhas distintas', { skip: !process.env.FUNDO_FIXTURE_MXRF_AUDIT }, () => {
  const bytes = readFileSync(process.env.FUNDO_FIXTURE_MXRF_AUDIT), aud = JSON.parse(bytes);
  const ids = [38506, 38594, 38488], pos = ids.map(n => aud.posicoes.find(p => p.registro_fii === n));
  assert.equal(pos[0].estado, 'colisao_registro');
  assert.deepEqual(pos[0].codigos_registro.sort(), ['23F2356215', '23I1696564']);
  assert.equal(pos[0].codigo_associado, null);
  assert.deepEqual(pos.slice(1).map(p => [p.chave[2], p.codigo_associado, p.provas_registro[0].registro_classe]),
    [[1, '24F2269312', 27467], [2, '24F2269311', 27468]]);
  const snapshot = createHash('sha256').update(bytes).digest('hex'), d = radar(MX), f = ficha(MX);
  const r = conciliacao(MX, '2026-06').resumo;
  const source = { ...r, conteudoSha256: snapshot, informe: { ...r.informe, competencia: aud.data_referencia_fii, sha256: aud.sha256.fii },
    relatorio: { ...r.relatorio, url: 'https://fnet.bmfbovespa.com.br/fnet/publico/visualizarDocumento?id=' + aud.id_relatorio,
      documentoId: aud.id_relatorio, competencia: aud.data_referencia_fii, sha256: aud.sha256.pdf },
    cadastroCri: { ...r.cadastroCri, competencia: aud.competencia_registro, sha256: aud.sha256.cri } };
  f.trimestral.arquivoSha256 = aud.sha256.fii;
  d.fonteFii.arquivoSha256 = aud.sha256.fii;
  d.fonteCri.arquivoSha256 = aud.sha256.cri;
  d.posicoes = pos.map((p, i) => {
    const prova = p.provas_registro[0], linha = p.linhas_relatorio[0], [cnpj, em, serie] = p.chave;
    return { ordem: i + 1, registroCsv: p.registro_fii, codigo: p.codigo_associado, tipo: 'CRI/CRA', emissor: 'Emissor do informe sem código',
      cnpjEmissor: cnpj, emissao: String(em), serie: String(serie), valorFii: Number(p.valor_fii_reais),
      vinculo: prova ? 'CONFIRMADO_CODIGO_CHAVE' : 'SEM_CODIGO_DIRETO', tipoInforme: prova ? 'CRI' : null,
      evidencia: prova ? { cnpjEmissora: cnpj, certificado: prova.certificado, emissao: String(em), serie: String(serie), versao: prova.versao,
        dataEntrega: '2026-10-20', registroGeral: prova.registro_geral, classe: { registroCsv: prova.registro_classe, estado: 'NAO_VERIFICADO', situacaoDeclarada: null },
        lastro: { estado: 'NAO_VERIFICADO' } } : null,
      conciliacaoRevisada: prova ? { codigo: p.codigo_associado, snapshotSha256: snapshot, relatorioUrl: source.relatorio.url + '#page=' + linha.pagina,
        pagina: linha.pagina, linha: linha.linha, registrosClasseCri: [prova.registro_classe] } : null };
  });
  const total = d.posicoes.reduce((s, p) => s + p.valorFii, 0), ligado = d.posicoes.slice(1).reduce((s, p) => s + p.valorFii, 0);
  d.cobertura = { posicoesCriCra: 3, posicoesLigadas: 2, valorCriCra: total, valorLigado: ligado, fracaoValorLigado: Math.round(ligado / total * 1e8) / 1e8 };
  const revisada = { estado: 'com-dados', resumo: source }, ok = validarRadar(d, MX, 'api', f, revisada);
  assert.equal(ok.estado, 'com-dados');
  assert.deepEqual(ok.ligadas.map(p => p.registroCsv), [38594, 38488]);
  assert.deepEqual(ok.semVinculo.map(p => [p.registroCsv, p.codigo]), [[38506, null]]);
  const snapshotTrocado = mudar(d, x => { x.posicoes[1].conciliacaoRevisada.snapshotSha256 = 'a'.repeat(64); });
  assert.equal(validarRadar(snapshotTrocado, MX, 'api', f, revisada).estado, 'invalido');
  const registroTrocado = mudar(d, x => { x.posicoes[1].conciliacaoRevisada.registrosClasseCri = [27468]; });
  assert.equal(validarRadar(registroTrocado, MX, 'api', f, revisada).estado, 'invalido');
  assert.equal(validarRadar(d, MX, 'api', f, { estado: 'sem-resumo' }).estado, 'invalido');

  const ev = eventos(KN);
  ev.ticker = MX; ev.fontePosicoes = d.fonteFii; ev.cobertura = d.cobertura;
  const template = ev.eventos[1].evento;
  ev.totalEventos = 2; ev.totalPaginas = 1;
  const correspondencia = (p, indice) => ({
    evento: { ...template, id: indice, ativo: { codigo: p.codigo, tipo: 'CRI', cnpjEmissora: p.cnpjEmissor,
      certificado: p.evidencia.certificado, emissao: p.emissao, serie: p.serie },
      provaIdentidade: { competencia: aud.competencia_registro, url: d.fonteCri.fonteUrl, sha256: aud.sha256.cri,
        registroGeral: p.evidencia.registroGeral, registroClasse: p.evidencia.classe.registroCsv } },
    posicoesTrimestrais: [{ ordem: p.ordem, registroCsv: p.registroCsv, valorFii: p.valorFii }]
  });
  const certa = correspondencia(d.posicoes[1], 1);
  const falsa = mudar(correspondencia(d.posicoes[2], 2), l => { l.posicoesTrimestrais = certa.posicoesTrimestrais; });
  ev.eventos = [certa, falsa];
  const filtrada = validarEventos(ev, MX, 'api', f, ok);
  assert.equal(filtrada.estado, 'com-dados');
  assert.deepEqual(filtrada.datados.map(e => e.id), [1]);
  assert.equal(filtrada.descartados, 1);
  // JFL: comunicado por ativo com identidade própria NÃO comprova ligação com lote sem código.
  const jfl = mudar(certa, l => {
    l.evento.ativo = { codigo: '23I1696564', tipo: 'CRI', cnpjEmissora: '02773542000122', certificado: 'TESTE-JFL', emissao: '174', serie: '1' };
    l.posicoesTrimestrais = [{ ordem: 1, registroCsv: 38506, valorFii: d.posicoes[0].valorFii }];
  });
  ev.eventos = [jfl]; ev.totalEventos = 1;
  const sem = validarEventos(ev, MX, 'api', f, ok);
  assert.equal(sem.estado, 'sem-eventos'); assert.equal(sem.haNaoExibidos, true);
  ev.eventos = []; ev.totalEventos = 0; ev.totalPaginas = 0;
  const vazio = validarEventos(ev, MX, 'api', f, ok);
  assert.equal(vazio.estado, 'sem-eventos'); assert.equal(vazio.haNaoExibidos, false, 'resposta legítima do backend: evento por ativo não aparece no fundo');
});
