// Ficha de um CRA por código (docs/evidencias-credito.md, "Ficha do CRA da Copagri"). Junta o que documentos públicos dizem do título pelo código com
// o que a API serve por competência (relatório gerencial e CDA ligada pela conciliação).
//
// Três estados ficam separados e nenhum é deduzido de outro:
//   - inadimplência: só quando uma fonte escreve que o ativo está inadimplente;
//   - vencimento: a data que a fonte informa (vencer não é pagar nem deixar de pagar);
//   - liquidação: confirmada só por fonte que registre o pagamento; vencido sem essa fonte = "não confirmada".
// A provisão só é atribuída ao título quando a nota a individualiza por código. Valores ausentes ficam null
// ("não informado"), nunca 0. Nenhum valor da CDA fica neste arquivo: ele vem da API, que aplica o sigilo da V12.
import { conciliarEvidencia } from './evidencia.mjs';

const FNET = 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=';
const fonte = (documentoId, pagina) => FNET + documentoId + '#page=' + pagina;

const DF = Object.freeze({ documento: 'Demonstração financeira do RURA11', documentoId: 1329258, dataBase: '2026-06-30' });
const FATO_OPEA = Object.freeze({ documento: 'Fato relevante da Opea Securitizadora', documentoId: 1353804, data: '2026-10-16' });

const copagri = Object.freeze({
  codigo: 'CRA022007KK',
  // Nome da linha no Relatório Gerencial. A ligação dessa linha ao título é da conciliação, não do código.
  chaveDevedor: 'copagri',
  emissora: Object.freeze({
    nome: 'Opea Securitizadora S.A.', cnpj: '02773542000122',
    fonte: fonte(FATO_OPEA.documentoId, 1), documento: FATO_OPEA.documento, documentoId: FATO_OPEA.documentoId, data: FATO_OPEA.data,
  }),
  emissaoSerie: Object.freeze({
    emissao: 55, serie: 'Série única',
    fonte: fonte(FATO_OPEA.documentoId, 1), documento: FATO_OPEA.documento, documentoId: FATO_OPEA.documentoId, data: FATO_OPEA.data,
    ressalva: 'O número da emissão não identifica o título sozinho: a Opea também chama de 55ª emissão um CRA herdado ' +
      'por incorporação da True Securitizadora (CRA023004S9, Fundos.NET 1368420). A chave desta ficha é o código.',
  }),
  devedoraAtual: Object.freeze({
    texto: 'Grupo Safras, atual denominação social de Copagri Comercial Paranaense Agrícola S.A.',
    fonte: fonte(FATO_OPEA.documentoId, 1), documento: FATO_OPEA.documento, documentoId: FATO_OPEA.documentoId, data: FATO_OPEA.data,
  }),
  aquisicao: Object.freeze({
    emitidoEm: '2022-11-07', taxa: 'CDI + 5,50%', nota: 29,
    fonte: fonte(DF.documentoId, 28), documento: DF.documento, documentoId: DF.documentoId, dataBase: DF.dataBase,
  }),
  // Coluna comparativa da mesma DF (30/06/2025), mesma linha 29.
  valoresAnteriores: Object.freeze([
    Object.freeze({ dataBase: '2025-06-30', valor: 12_305_000, fonte: fonte(DF.documentoId, 23), documento: DF.documento,
      documentoId: DF.documentoId, observacao: 'Coluna 2025 da DF de 30/06/2026, posição 29' }),
  ]),
  eventos: Object.freeze([
    Object.freeze({
      tipo: 'INADIMPLENCIA', dataBase: DF.dataBase, item: 'Nota 21 (b.4)',
      texto: 'O ativo encontra-se inadimplente e o devedor ingressou com pedido de recuperação judicial.',
      fonte: fonte(DF.documentoId, 62), documento: DF.documento, documentoId: DF.documentoId,
    }),
    Object.freeze({
      tipo: 'RECUPERACAO_JUDICIAL', data: FATO_OPEA.data, item: 'Fato relevante (IF CRA022007KK)',
      texto: 'A emissora informa que acompanha a recuperação judicial do Grupo Safras, processo nº ' +
        '1007134-62.2025.8.11.0015, 4ª Vara Cível da Comarca de Sinop/MT, e que o administrador judicial reconheceu ' +
        'a extraconcursalidade do crédito da Opea em relação à Safras Agroindústria S.A., mantida a concursalidade ' +
        'em relação aos avalistas.',
      fonte: fonte(FATO_OPEA.documentoId, 1), documento: FATO_OPEA.documento, documentoId: FATO_OPEA.documentoId,
    }),
  ]),
  // Nenhum documento revisado registra o pagamento do título. Lista vazia = sem confirmação, não "não pagou".
  liquidacoes: Object.freeze([]),
  provisao: Object.freeze({
    item: 'Nota 21 (b)', dataBase: DF.dataBase, totalDaNota: 48_160_000,
    codigos: Object.freeze(['CRA023006BT', 'CRA024002S4', 'CRA0240058Y', 'CRA022007KK']),
    valoresPorCodigo: null,
    fonte: fonte(DF.documentoId, 61), documento: DF.documento, documentoId: DF.documentoId,
  }),
  // O que foi lido procurando pagamento ou atraso deste título, até a data da revisão.
  revisao: Object.freeze({
    em: '2026-12-07',
    documentos: Object.freeze([
      'DF do RURA11 de 30/06/2026 (Fundos.NET 1329258)',
      'Fato relevante da Opea de 16/10/2026 (Fundos.NET 1353804)',
      'Relatórios gerenciais do RURA11 de 12/2025, 03, 06, 09 e 10/2026 (1082759, 1164713, 1244447, 1350030, 1385016)',
      'Comunicados ao mercado do RURA11 de 11/2026 (1388915, 1392657)',
    ]),
  }),
});

const fichas = Object.freeze({ [copagri.codigo]: copagri });

export function fichaDoCodigo(codigo) {
  if (typeof codigo !== 'string') return null;
  return fichas[codigo.trim().toUpperCase()] ?? null;
}

/** Instrumento como a DF de 30/06/2026 o registra, com garantia da nota pelo mesmo número de posição. */
export function instrumento(ficha) {
  const r = conciliarEvidencia(ficha.codigo, DF.dataBase);
  return r.estado === 'DOCUMENTADO_NA_DF' ? { linha: r.linha, garantia: r.garantia } : { linha: null, garantia: null };
}

/** (a) Inadimplência: só a que uma fonte escreve. Vencimento, provisão ou silêncio não contam. */
export function inadimplencia(ficha) {
  const fontes = ficha.eventos.filter(e => e.tipo === 'INADIMPLENCIA');
  return fontes.length
    ? { estado: 'DOCUMENTADA', rotulo: 'Inadimplência documentada', fontes }
    : { estado: 'NAO_INFORMADA', rotulo: 'Não informado', fontes: [] };
}

/** (b) Vencimento informado. Fontes com datas diferentes não escolhem uma. */
export function vencimento(ficha, base = instrumento(ficha)) {
  const linha = base.linha;
  if (!linha?.vencimento) return { estado: 'NAO_INFORMADO', rotulo: 'Não informado', data: null, fontes: [] };
  return { estado: 'INFORMADO', rotulo: 'Vencimento informado', data: linha.vencimento,
    fontes: [{ documento: DF.documento, documentoId: DF.documentoId, dataBase: linha.dataBase, item: 'Posição ' + linha.nota, fonte: linha.fonte }] };
}

/**
 * (c) Liquidação. Depende só do vencimento, da data de consulta e de fontes que registrem pagamento.
 * hoje: 'AAAA-MM-DD'.
 */
export function liquidacao(ficha, hoje, venc = vencimento(ficha)) {
  if (ficha.liquidacoes.length) {
    return { estado: 'CONFIRMADA', rotulo: 'Liquidação confirmada', fontes: ficha.liquidacoes };
  }
  if (venc.estado !== 'INFORMADO') {
    return { estado: 'SEM_VENCIMENTO', rotulo: 'Não informado', fontes: [] };
  }
  if (!/^\d{4}-\d{2}-\d{2}$/.test(hoje ?? '') || hoje <= venc.data) {
    return { estado: 'A_VENCER', rotulo: 'Ainda não venceu na data da consulta', fontes: [] };
  }
  return { estado: 'NAO_CONFIRMADA', rotulo: 'Liquidação não confirmada', vencidoEm: venc.data,
    revisadoEm: ficha.revisao.em, documentosRevisados: ficha.revisao.documentos, fontes: [] };
}

/** Provisão atribuível ao código. null é "não atribuível/não informado"; nunca vira 0 nem fração do total. */
export function provisaoAtribuivel(ficha) {
  const p = ficha.provisao;
  if (!p) return { estado: 'NAO_INFORMADA', rotulo: 'Não informado', valor: null };
  if (!p.codigos.includes(ficha.codigo)) {
    return { estado: 'SEM_PROVISAO_ATRIBUIVEL', rotulo: 'A nota não cita o código: não há provisão atribuível', valor: null, nota: p };
  }
  const individual = p.valoresPorCodigo?.[ficha.codigo];
  if (Number.isFinite(individual)) {
    return { estado: 'INDIVIDUALIZADA', rotulo: 'Provisão individualizada', valor: individual, nota: p };
  }
  return { estado: 'NAO_INDIVIDUALIZADA', rotulo: 'Código citado, valor não individualizado', valor: null,
    totalDaNota: p.totalDaNota, quantidadeDeCodigos: p.codigos.length, nota: p };
}

const fimDoMes = competencia => {
  const [a, m] = competencia.split('-').map(Number);
  return new Date(Date.UTC(a, m, 0)).toISOString().slice(0, 10);
};

/**
 * Histórico por data-base. exposicoes: [{ competencia, modo, exposicao }], uma por relatório aceito, como a página
 * consultou na API. Competência sem resposta vira "não servido" (pode ser sigilo, ausência ou falha), sem valor.
 * Cada linha diz como se liga ao título: POR_CODIGO (a fonte imprime o código), NOME_NO_RELATORIO (linha do relatório
 * com o nome do devedor) ou PROVAVEL (posição da CDA ligada pela conciliação, com a confiança do motor).
 */
export function historico(ficha, exposicoes = [], base = instrumento(ficha)) {
  const linhas = [];
  for (const v of ficha.valoresAnteriores) {
    linhas.push({ dataBase: v.dataBase, origem: 'DF', vinculo: 'POR_CODIGO', valor: v.valor, valorMilhoes: null,
      fonte: v.fonte, documentoId: v.documentoId, detalhe: v.observacao });
  }
  if (base.linha) {
    linhas.push({ dataBase: base.linha.dataBase, origem: 'DF', vinculo: 'POR_CODIGO', valor: base.linha.valor,
      valorMilhoes: null, fonte: base.linha.fonte, documentoId: DF.documentoId, detalhe: 'Posição ' + base.linha.nota });
  }
  for (const item of exposicoes) {
    const dataBase = /^\d{4}-\d{2}$/.test(item?.competencia ?? '') ? fimDoMes(item.competencia) : null;
    if (!dataBase) continue;
    if (item.modo !== 'api' || !item.exposicao) {
      linhas.push({ dataBase, origem: 'API', vinculo: 'NAO_SERVIDO', valor: null, valorMilhoes: null, fonte: null,
        detalhe: 'Competência não servida pela API (sem conciliação liberada, sigilo ou falha de consulta)' });
      continue;
    }
    const devedor = item.exposicao.devedores?.find(d => d.chave === ficha.chaveDevedor);
    if (!devedor) {
      linhas.push({ dataBase, origem: 'RELATORIO', vinculo: 'NAO_SERVIDO', valor: null, valorMilhoes: null,
        fonte: item.exposicao.relatorio?.url ?? null, documentoId: item.exposicao.relatorio?.documentoId ?? null,
        detalhe: 'Sem linha com este devedor no relatório servido' });
      continue;
    }
    for (const l of devedor.linhas) {
      linhas.push({ dataBase, origem: 'RELATORIO', vinculo: 'NOME_NO_RELATORIO', valor: null,
        valorMilhoes: Number.isFinite(l.valorMilhoes) ? l.valorMilhoes : null,
        taxa: Number.isFinite(l.taxa) ? l.taxa : null, indexador: l.indexador ?? null, ordem: l.ordem ?? null,
        documentoId: l.origem?.documentoId ?? null,
        fonte: l.origem?.documentoId ? FNET + l.origem.documentoId + (l.origem.pagina ? '#page=' + l.origem.pagina : '') : null,
        detalhe: 'Linha ' + (l.ordem ?? '?') + (l.origem?.pagina ? ', p. ' + l.origem.pagina : '') });
    }
    // Só a CDA da mesma competência: a de outro trimestre já aparece na própria data-base.
    if (!item.exposicao.ligacao?.mesmoMes) continue;
    for (const a of devedor.ativosNaCda ?? []) {
      if (a.competenciaCda !== item.competencia || !a.posicao) continue;
      const mesmoTitulo = a.posicao.emissorDeclarado?.cnpj === ficha.emissora.cnpj
        && a.posicao.vencimento === base.linha?.vencimento;
      linhas.push({ dataBase, origem: 'CDA', vinculo: mesmoTitulo ? 'PROVAVEL' : 'DEVEDOR_SEM_TITULO',
        valor: Number.isFinite(a.posicao.valor) ? a.posicao.valor : null, valorMilhoes: null,
        confianca: a.confianca ?? null, etapa: a.etapa ?? null, etapaDescricao: a.etapaDescricao ?? null,
        remuneracao: a.posicao.remuneracao ?? null, vencimentoNaCda: a.posicao.vencimento ?? null,
        documentoId: a.posicao.documentoId ?? null, fonte: a.posicao.url ?? null,
        detalhe: a.posicao.caminhoXml ?? '' });
    }
  }
  const ordemOrigem = { DF: 0, CDA: 1, RELATORIO: 2, API: 3 };
  return linhas.sort((x, y) => x.dataBase.localeCompare(y.dataBase) || ordemOrigem[x.origem] - ordemOrigem[y.origem]);
}

/** Data de hoje em Brasília, 'AAAA-MM-DD'. */
export function hojeEmBrasilia(agora = new Date()) {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo' }).format(agora);
}
