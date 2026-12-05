// Formatação e proveniência usadas pelos componentes compartilhados (docs/design/sistema.md). Só apresenta: nenhum
// número é recalculado aqui. Ausente vira "–" ou "não informada", nunca zero.

const FNET = 'https://fnet.bmfbovespa.com.br/fnet/publico/';
const ODBL = 'https://opendatacommons.org/licenses/odbl/1-0/';
const formatos = new Map();
function formato(casas) {
  if (!formatos.has(casas)) formatos.set(casas, new Intl.NumberFormat('pt-BR',
    { minimumFractionDigits: casas, maximumFractionDigits: casas }));
  return formatos.get(casas);
}
const dataPt = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', year: 'numeric', timeZone: 'America/Sao_Paulo' });

/** Número pt-BR com casas fixas: (1637.5, 1) → "1.637,5"; ausente → "–". */
export function numeroFixo(valor, casas) {
  return Number.isFinite(valor) ? formato(casas).format(valor) : '–';
}

/** Casas decimais que o valor traz (até `maximo`): 20.17 → 2; 83.8 → 1; 100 → 0. */
export function casasDe(valor, maximo = 2) {
  if (!Number.isFinite(valor)) return 0;
  const texto = valor.toFixed(maximo).replace(/0+$/, '');
  const ponto = texto.indexOf('.');
  return ponto < 0 ? 0 : texto.length - ponto - 1;
}

/**
 * Mesma precisão em toda a coluna, sem perder casa de nenhum valor: a coluna usa o maior número de casas presente,
 * entre `minimo` e `maximo`. [83.8, 5.1, 20.17] → 2 casas para todos.
 */
export function casasDaColuna(valores, { minimo = 0, maximo = 2 } = {}) {
  return Math.max(minimo, ...valores.filter(Number.isFinite).map(v => casasDe(v, maximo)));
}

/** Formata a coluna inteira com a mesma precisão (ver casasDaColuna). */
export function formatarColuna(valores, opcoes) {
  const casas = casasDaColuna(valores, opcoes);
  return valores.map(v => numeroFixo(v, casas));
}

/** "2026-09" ou "2026-09-01" → "09/2026"; outro formato → "não informada". */
export function competencia(valor) {
  const m = typeof valor === 'string' && /^(\d{4})-(0[1-9]|1[0-2])(-\d{2})?$/.exec(valor);
  return m ? m[2] + '/' + m[1] : 'não informada';
}

/** Data ISO em dd/mm/aaaa. Data sem hora ("2026-11-12") não passa por fuso; data e hora usam o de São Paulo. */
export function dataCurta(valor) {
  if (typeof valor !== 'string') return 'não informada';
  if (/^\d{4}-\d{2}-\d{2}$/.test(valor)) return valor.split('-').reverse().join('/');
  const ms = Date.parse(valor);
  return Number.isNaN(ms) ? 'não informada' : dataPt.format(new Date(ms));
}

/** Id do documento num link do Fundos.NET (exibirDocumento?id=… ou downloadDocumento?id=…); outro link → null. */
export function idDoDocumento(url) {
  if (typeof url !== 'string' || !url.startsWith(FNET)) return null;
  const id = Number(new URL(url).searchParams.get('id'));
  return Number.isSafeInteger(id) && id > 0 ? id : null;
}

/** A licença que vale para o dado, pelo endereço da fonte. */
export function licencaDaFonte(url) {
  if (typeof url === 'string' && url.startsWith('https://dados.cvm.gov.br/')) {
    return { texto: 'ODbL 1.0 (Portal de Dados Abertos da CVM)', href: ODBL };
  }
  if (typeof url === 'string' && url.startsWith(FNET)) {
    return { texto: 'documento do Fundos.NET, não redistribuído', href: null };
  }
  return null;
}

/**
 * Partes da linha de fonte, na ordem do padrão de proveniência (briefing, Our World in Data):
 * Fonte (documento, id no Fundos.NET, link) · Competência · Coletado em · Licença [· Próximo documento esperado].
 * Parte sem dado não entra; sem documento, não há linha (número sem fonte não é mostrado como se tivesse).
 */
export function montarLinhaDeFonte({ documento, url, id, origem, competencia: comp, coletadoEm, licenca, proximo } = {}) {
  if (!documento) return [];
  const doc = Number.isSafeInteger(id) && id > 0 ? id : idDoDocumento(url);
  const partes = [{
    chave: 'fonte', rotulo: 'Fonte', texto: documento + (comp ? ' ' + competencia(comp) : ''), href: url ?? null,
    detalhe: doc ? (origem ?? 'Fundos.NET') + ', documento' : origem ?? null, id: doc,
  }];
  if (comp) partes.push({ chave: 'competencia', rotulo: 'Competência', texto: competencia(comp) });
  if (coletadoEm) partes.push({ chave: 'coleta', rotulo: 'Coletado em', texto: dataCurta(coletadoEm) });
  const lic = licenca ?? licencaDaFonte(url);
  if (lic) partes.push({ chave: 'licenca', rotulo: 'Licença', texto: lic.texto, href: lic.href ?? null });
  if (proximo) partes.push({ chave: 'proximo', rotulo: 'Próximo documento esperado', texto: proximo });
  return partes;
}

/** Retângulo da linha no PDF em pontos, arredondado: "x 16–524 · y 167–171"; sem as quatro medidas → null. */
export function posicaoPdf(o) {
  if (!o || ![o.x0, o.y0, o.x1, o.y1].every(Number.isFinite)) return null;
  const n = Math.round;
  return `x ${n(o.x0)}–${n(o.x1)} · y ${n(o.y0)}–${n(o.y1)} (pontos do PDF)`;
}

/** PDF no Fundos.NET aberto na página: o arquivo continua lá, não passa pelo site. */
export function linkNaPagina(documentoId, pagina) {
  if (!Number.isSafeInteger(documentoId) || documentoId <= 0) return null;
  return FNET + 'downloadDocumento?id=' + documentoId + (Number.isSafeInteger(pagina) && pagina > 0 ? '#page=' + pagina : '');
}

const CONFIANCA = { ALTA: 'alta', MEDIA: 'média', BAIXA: 'baixa' };

/**
 * Campos do painel "ver origem", na ordem em que o leitor confere: documento, id, página, linha, posição, nó do XML,
 * etapa, confiança, coleta, SHA-256. Campo ausente não aparece. `mono` marca o que se confere caractere a caractere.
 */
export function camposDaOrigem(o = {}) {
  const campos = [];
  const add = (rotulo, valor, extra = {}) => {
    if (valor !== null && valor !== undefined && valor !== '') campos.push({ rotulo, valor: String(valor), ...extra });
  };
  add('Documento', o.documento ? o.documento + (o.competencia ? ' ' + competencia(o.competencia) : '') : null);
  add('Id no Fundos.NET', Number.isSafeInteger(o.documentoId) && o.documentoId > 0 ? o.documentoId : null, { mono: true });
  add('Página', Number.isSafeInteger(o.pagina) ? o.pagina : null);
  add('Linha', Number.isSafeInteger(o.linha) ? o.linha : null);
  add('Posição na página', posicaoPdf(o.retangulo));
  add('Nó do XML', o.caminhoXml, { mono: true });
  add('Etapa da ligação', o.etapa);
  add('Confiança', o.confianca ? CONFIANCA[String(o.confianca).toUpperCase()] ?? String(o.confianca).toLowerCase() : null);
  add('Coletado em', o.coletadoEm ? dataCurta(o.coletadoEm) : null);
  add('SHA-256', o.sha256, { mono: true });
  return campos;
}

/** Link que o painel oferece: a página do PDF quando há página; senão, o documento. */
export function linkDaOrigem(o = {}) {
  if (o.url) return o.url;
  return linkNaPagina(o.documentoId, o.pagina) ?? null;
}
