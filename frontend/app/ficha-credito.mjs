// Ficha de um título de crédito por código (docs/evidencias-credito.md). A base é a resposta de /api/credito/{codigo}:
// a linha da demonstração financeira (DF) pelo código impresso, a nota do mesmo número, os itens de provisão que citam
// o código, a posição provável da CDA (regra da API sobre a conciliação liberada, com o sigilo da V12) e a linha do
// relatório gerencial que a conciliação ligou a essa posição. Nenhum valor da DF ou da CDA fica neste arquivo.
//
// Três estados ficam separados e nenhum é deduzido de outro:
//   - inadimplência: só quando uma fonte escreve que o ativo está inadimplente;
//   - vencimento: a data que a fonte informa (vencer não é pagar nem deixar de pagar);
//   - liquidação: confirmada só por fonte que registre o pagamento; vencido sem essa fonte = "não confirmada".
// A provisão só é atribuída ao título quando a nota a individualiza por código; o percentual aparece só quando a nota
// o imprime. Valores ausentes ficam null ("não informado"), nunca 0.
//
// O complemento curado guarda só o que vem de outros documentos (fato relevante da emissora, revisão de documentos).

const FNET = 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=';
const fonte = (documentoId, pagina) => FNET + documentoId + (pagina ? '#page=' + pagina : '');
const CODIGO = /^[0-9A-Z]{8,14}$/;

const FATO_OPEA = Object.freeze({ documento: 'Fato relevante da Opea Securitizadora', documentoId: 1353804, data: '2026-10-16' });
const doFato = Object.freeze({ fonte: fonte(FATO_OPEA.documentoId, 1), documento: FATO_OPEA.documento,
  documentoId: FATO_OPEA.documentoId, data: FATO_OPEA.data });

/** O que outros documentos dizem do título, por código. Só leitura humana, com a fonte. */
export const complementos = Object.freeze({
  CRA022007KK: Object.freeze({
    emissora: Object.freeze({ nome: 'Opea Securitizadora S.A.', cnpj: '02773542000122', ...doFato }),
    emissaoSerie: Object.freeze({
      emissao: 55, serie: 'Série única', ...doFato,
      ressalva: 'O número da emissão não identifica o título sozinho: a Opea também chama de 55ª emissão um CRA herdado ' +
        'por incorporação da True Securitizadora (CRA023004S9, Fundos.NET 1368420). A chave desta ficha é o código.',
    }),
    devedoraAtual: Object.freeze({
      texto: 'Grupo Safras, atual denominação social de Copagri Comercial Paranaense Agrícola S.A.', ...doFato,
    }),
    eventos: Object.freeze([
      Object.freeze({
        tipo: 'RECUPERACAO_JUDICIAL', data: FATO_OPEA.data, item: 'Fato relevante (IF CRA022007KK)',
        texto: 'A emissora informa que acompanha a recuperação judicial do Grupo Safras, processo nº ' +
          '1007134-62.2025.8.11.0015, 4ª Vara Cível da Comarca de Sinop/MT. Segundo ela, o administrador judicial reconheceu ' +
          'a extraconcursalidade do crédito da Opea em relação à Safras Agroindústria S.A., mantida a concursalidade ' +
          'em relação aos avalistas.',
        ...doFato,
      }),
    ]),
    // Nenhum documento revisado registra o pagamento do título. Lista vazia = sem confirmação, não "não pagou".
    liquidacoes: Object.freeze([]),
    revisao: Object.freeze({
      em: '2026-12-07',
      documentos: Object.freeze([
        'Fato relevante da Opea de 16/10/2026 (Fundos.NET 1353804)',
        'Relatórios gerenciais do RURA11 de 12/2025, 03, 06, 09 e 10/2026 (1082759, 1164713, 1244447, 1350030, 1385016)',
        'Comunicados ao mercado do RURA11 de 11/2026 (1388915, 1392657)',
      ]),
    }),
  }),
});

export const normalizarCodigo = codigo => typeof codigo === 'string' ? codigo.trim().toUpperCase() : '';
export const codigoValido = codigo => CODIGO.test(normalizarCodigo(codigo));

const data = v => typeof v === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(v);
const pagina = o => o && Number.isInteger(o.documentoId) && Number.isInteger(o.pagina);

/**
 * A nota do título, ou null quando a DF não tem nota com o número. A API manda null nesse caso; uma resposta antiga
 * mandava um objeto com origem e texto nulos (garantia NOTA_NAO_LOCALIZADA), que também é "nota não localizada".
 */
const notaLocalizada = n => n?.origem ? n : null;

/** A resposta de /api/credito/{codigo} tem o que a página mostra (cada linha da DF com documento e página). */
export function fichaValida(f) {
  return !!f && CODIGO.test(f.codigo ?? '') && Array.isArray(f.demonstracoes) && f.demonstracoes.length > 0
    && Array.isArray(f.provisoes) && Array.isArray(f.cda) && Array.isArray(f.relatorio)
    && f.demonstracoes.every(d => data(d.dataBase) && pagina(d.origem) && Array.isArray(d.valores)
      && (!notaLocalizada(d.nota) || pagina(d.nota.origem) && Array.isArray(d.nota.garantias)))
    && f.provisoes.every(p => data(p.dataBase) && pagina(p.origem) && Array.isArray(p.codigosCitados));
}

/** A resposta de /api/credito: uma linha por título da DF mais recente que o traz. */
export function listaValida(l) {
  return !!l && Array.isArray(l.demonstracoes) && Array.isArray(l.titulos)
    && l.titulos.every(t => CODIGO.test(t.codigo ?? '') && data(t.dataBase) && Number.isInteger(t.documentoId));
}

/**
 * Para onde a consulta da carteira leva quem quer a ficha de um código. resposta: a de consultar('/api/credito').
 * A ficha só existe para código que uma DF importada traz; sem a DF ela é 404. Então o link para /credito/{codigo}
 * aparece só quando a lista confirma o código. Sem confirmação, o link vai para a lista, com o motivo:
 *   - FICHA: a lista traz o código;
 *   - SEM_FICHA: a lista respondeu e não traz o código (DF não importada ou código fora dela);
 *   - NAO_CONFIRMADA: a lista não pôde ser consultada (sem API, erro, 404 ou resposta fora do formato).
 * O 404 ('ausente') não é "lista vazia": GET /api/credito responde 200 com a lista vazia quando não há DF importada,
 * então 404 nele quer dizer que a rota não existe (API antiga, roteamento), e nada foi confirmado sobre o código.
 */
export function linkDaFicha(codigo, resposta) {
  const lista = resposta?.modo === 'api' && listaValida(resposta.dados) ? resposta.dados : null;
  if (!lista) return { estado: 'NAO_CONFIRMADA', href: '/credito' };
  return lista.titulos.some(t => t.codigo === codigo)
    ? { estado: 'FICHA', href: '/credito/' + codigo }
    : { estado: 'SEM_FICHA', href: '/credito' };
}

/** Ficha da página: a resposta da API, as DFs da mais recente para a mais antiga, e o complemento do código. */
export function montarFicha(api) {
  const demonstracoes = [...api.demonstracoes].sort((a, b) => b.dataBase.localeCompare(a.dataBase));
  return { ...api, demonstracoes, complemento: complementos[api.codigo] ?? null };
}

const linkDe = o => o?.documentoId ? fonte(o.documentoId, o.pagina) : null;
const nomeDf = d => 'DF de ' + d.dataBase.split('-').reverse().join('/');

export const NOTA_NAO_LOCALIZADA = 'Nota não localizada';

/**
 * Instrumento como a DF mais recente o registra, com a nota de mesmo número. nota null = a DF não tem nota com esse
 * número ("nota não localizada"), o que não é nota sem garantia.
 */
export function instrumento(ficha) {
  const df = ficha.demonstracoes[0] ?? null;
  if (!df) return { linha: null, nota: null };
  const atual = df.valores.find(v => v.exercicio === df.dataBase) ?? null;
  const nota = notaLocalizada(df.nota);
  return {
    linha: { ...df, valor: Number.isFinite(atual?.valor) ? atual.valor : null, impresso: atual?.impresso ?? null,
      fonte: linkDe(df.origem), documentoId: df.origem.documentoId },
    nota: nota ? { ...nota, fonte: linkDe(nota.origem) } : null,
  };
}

// A nota escreve que o ativo está inadimplente; "não está inadimplente" não conta.
const INADIMPLENTE = /(?<!não )(?:encontra-se|está|esta|estão|encontram-se) inadimplentes?\b/i;

/** (a) Inadimplência: só a que uma fonte escreve. Vencimento, provisão ou silêncio não contam. */
export function inadimplencia(ficha) {
  const fontes = [];
  for (const p of ficha.provisoes) {
    const s = p.subitem;
    const texto = s?.texto ?? p.texto;
    if (!INADIMPLENTE.test(texto)) continue;
    fontes.push({ dataBase: p.dataBase, item: 'Nota ' + p.nota + ' (' + (s?.rotulo ?? p.item) + ')', texto,
      fonte: linkDe(s?.origem ?? p.origem), documentoId: p.documentoId, documento: 'DF' });
  }
  for (const e of ficha.complemento?.eventos ?? []) if (e.tipo === 'INADIMPLENCIA') fontes.push(e);
  return fontes.length
    ? { estado: 'DOCUMENTADA', rotulo: 'Inadimplência documentada', fontes }
    : { estado: 'NAO_INFORMADA', rotulo: 'Não informado', fontes: [] };
}

/** (b) Vencimento informado. DFs com datas diferentes não escolhem uma. */
export function vencimento(ficha) {
  const fontes = ficha.demonstracoes.filter(d => data(d.vencimento)).map(d => ({ data: d.vencimento,
    documento: nomeDf(d), documentoId: d.origem.documentoId, dataBase: d.dataBase,
    item: 'Linha ' + d.numero + ' da nota ' + d.secao, fonte: linkDe(d.origem) }));
  if (!fontes.length) return { estado: 'NAO_INFORMADO', rotulo: 'Não informado', data: null, fontes: [] };
  const datas = new Set(fontes.map(f => f.data));
  if (datas.size > 1) return { estado: 'DIVERGENTE', rotulo: 'Datas diferentes entre as demonstrações', data: null, fontes };
  return { estado: 'INFORMADO', rotulo: 'Vencimento informado', data: fontes[0].data, fontes };
}

/**
 * (c) Liquidação. Depende só do vencimento, da data de consulta e de fontes que registrem pagamento.
 * hoje: 'AAAA-MM-DD'.
 */
export function liquidacao(ficha, hoje, venc = vencimento(ficha)) {
  const pagas = ficha.complemento?.liquidacoes ?? [];
  if (pagas.length) return { estado: 'CONFIRMADA', rotulo: 'Liquidação confirmada', fontes: pagas };
  if (venc.estado !== 'INFORMADO') return { estado: 'SEM_VENCIMENTO', rotulo: 'Não informado', fontes: [] };
  if (!data(hoje) || hoje <= venc.data) {
    return { estado: 'A_VENCER', rotulo: 'Ainda não venceu na data da consulta', fontes: [] };
  }
  const documentos = [
    ...ficha.demonstracoes.map(d => nomeDf(d) + ' (Fundos.NET ' + d.origem.documentoId + ')'),
    ...(ficha.complemento?.revisao.documentos ?? []),
  ];
  return { estado: 'NAO_CONFIRMADA', rotulo: 'Liquidação não confirmada', vencidoEm: venc.data,
    revisadoEm: ficha.complemento?.revisao.em ?? null, documentosRevisados: documentos, fontes: [] };
}

/**
 * Provisão atribuível ao código, pela DF mais recente. null é "não atribuível/não informado"; nunca vira 0 nem fração
 * do total. O percentual impresso na nota acompanha, sem virar valor.
 */
export function provisaoAtribuivel(ficha) {
  const df = ficha.demonstracoes[0];
  if (!df) return { estado: 'NAO_INFORMADA', rotulo: 'Não informado', valor: null };
  const p = ficha.provisoes.find(x => x.dataBase === df.dataBase);
  if (!p) {
    return { estado: 'SEM_PROVISAO_ATRIBUIVEL', rotulo: 'A nota de provisões não cita o código', valor: null,
      dataBase: df.dataBase };
  }
  const percentual = Number.isFinite(p.subitem?.percentual) ? p.subitem.percentual
    : Number.isFinite(p.percentualDoItem) && p.codigosCitados.length === 1 ? p.percentualDoItem : null;
  const percentualImpresso = percentual === null ? null : (p.subitem?.percentualImpresso ?? p.percentualDoItemImpresso);
  const nota = { ...p, item: 'Nota ' + p.nota + ' (' + p.item + ')', fonte: linkDe(p.origem),
    totalDaNota: Number.isFinite(p.totalMil) ? p.totalMil * 1000 : null };
  if (p.codigosCitados.length === 1 && nota.totalDaNota !== null) {
    return { estado: 'INDIVIDUALIZADA', rotulo: 'Provisão individualizada', valor: nota.totalDaNota, percentual,
      percentualImpresso, nota };
  }
  return { estado: 'NAO_INDIVIDUALIZADA', rotulo: 'Código citado, valor não individualizado', valor: null,
    totalDaNota: nota.totalDaNota, quantidadeDeCodigos: p.codigosCitados.length, percentual, percentualImpresso, nota };
}

/** Fatos que as fontes escrevem do título: o subitem da nota de provisões que o cita e os eventos curados. */
export function fatos(ficha) {
  const daNota = ficha.provisoes.filter(p => p.subitem).map(p => ({ tipo: 'NOTA_DE_PROVISAO', dataBase: p.dataBase,
    item: 'Nota ' + p.nota + ' (' + p.subitem.rotulo + ')', texto: p.subitem.texto, fonte: linkDe(p.subitem.origem),
    documentoId: p.documentoId, documento: 'Demonstração financeira' }));
  return [...daNota, ...(ficha.complemento?.eventos ?? [])];
}

const fimDoMes = competencia => {
  const [a, m] = competencia.split('-').map(Number);
  return new Date(Date.UTC(a, m, 0)).toISOString().slice(0, 10);
};

const motivosCda = {
  AMBIGUO: n => n + ' posições de crédito com o mesmo vencimento e emissor: nenhuma é escolhida',
  SEM_POSICAO: () => 'Nenhuma posição de crédito com o mesmo vencimento e emissor',
  FORA_DA_CARTEIRA_NA_DF: () => 'A DF imprime "-" nesta data-base: sem posição para ligar',
  SEM_ANCORA: () => 'Sem posição ligada na data-base da DF: nada para comparar neste mês',
};

/**
 * Histórico por data-base. Cada linha diz como se liga ao título: POR_CODIGO (a DF imprime o código), PROVAVEL
 * (posição da CDA pela regra da API, com a confiança do par na conciliação), NOME_NO_RELATORIO (linha do relatório
 * ligada a essa posição) ou NAO_SERVIDO (sem vínculo, sem relatório ou sem linha). Nada é somado nem substituído.
 */
export function historico(ficha) {
  const linhas = [];
  for (const d of ficha.demonstracoes) {
    for (const v of d.valores) {
      linhas.push({ dataBase: v.exercicio, origem: 'DF', vinculo: 'POR_CODIGO',
        valor: Number.isFinite(v.valor) ? v.valor : null, valorMilhoes: null, impresso: v.impresso,
        fonte: linkDe(d.origem), documentoId: d.origem.documentoId,
        detalhe: nomeDf(d) + ', linha ' + d.numero + (v.exercicio === d.dataBase ? '' : ' (coluna comparativa)')
          + (v.impresso === '-' ? ': impresso "-"' : '') });
    }
  }
  for (const c of ficha.cda) {
    const dataBase = fimDoMes(c.competencia);
    if (c.vinculo !== 'PROVAVEL' || !c.posicao) {
      linhas.push({ dataBase, origem: 'CDA', vinculo: 'NAO_SERVIDO', valor: null, valorMilhoes: null,
        fonte: c.cda?.url ?? null, documentoId: c.cda?.documentoId ?? null,
        detalhe: (motivosCda[c.estado] ?? (() => 'Sem vínculo'))(c.candidatos) });
      continue;
    }
    const p = c.posicao;
    linhas.push({ dataBase, origem: 'CDA', vinculo: 'PROVAVEL', valor: Number.isFinite(p.valor) ? p.valor : null,
      valorMilhoes: null, confianca: c.par?.confianca ?? null, etapa: c.par?.etapa ?? null,
      concordanciaHistorico: c.par?.concordanciaHistorico ?? null, motivoHistorico: c.par?.motivoHistorico ?? null,
      remuneracao: p.remuneracao ?? null, vencimentoNaCda: p.vencimento ?? null,
      fonte: p.url ?? null, documentoId: p.documentoId ?? null, detalhe: p.caminhoXml ?? '' });
  }
  for (const r of ficha.relatorio) {
    for (const ponto of r.pontos ?? []) {
      if (ponto.situacao === 'SEM_RELATORIO') continue;
      const dataBase = fimDoMes(ponto.competencia);
      if (ponto.situacao !== 'PRESENTE') {
        linhas.push({ dataBase, origem: 'RELATORIO', vinculo: 'NAO_SERVIDO', valor: null, valorMilhoes: null,
          fonte: ponto.relatorio?.url ?? null, documentoId: ponto.relatorio?.documentoId ?? null,
          detalhe: ponto.motivo ?? 'Sem linha com este devedor no relatório' });
        continue;
      }
      for (const l of ponto.linhas ?? []) {
        linhas.push({ dataBase, origem: 'RELATORIO', vinculo: 'NOME_NO_RELATORIO', valor: null,
          valorMilhoes: Number.isFinite(l.valorMilhoes) ? l.valorMilhoes : null,
          taxa: Number.isFinite(l.taxa) ? l.taxa : null, indexador: l.indexador ?? null,
          documentoId: l.origem?.documentoId ?? null, fonte: linkDe(l.origem),
          detalhe: r.nome + ', linha ' + (l.ordem ?? '?') + (l.origem?.pagina ? ', p. ' + l.origem.pagina : '') });
      }
    }
  }
  const ordemOrigem = { DF: 0, CDA: 1, RELATORIO: 2 };
  return linhas.sort((x, y) => x.dataBase.localeCompare(y.dataBase) || ordemOrigem[x.origem] - ordemOrigem[y.origem]);
}

/** Data de hoje em Brasília, 'AAAA-MM-DD'. */
export function hojeEmBrasilia(agora = new Date()) {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo' }).format(agora);
}
