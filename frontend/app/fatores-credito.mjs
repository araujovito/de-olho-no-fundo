import { consultar } from './api.mjs';
import { ESTADOS } from './dossie.mjs';

export const DESTAQUES = ['enso-roni', 'pink-ureia', 'pink-dap', 'pink-brent'];
const texto = v => typeof v === 'string' && v.trim().length > 0;
const url = v => typeof v === 'string' && /^https:\/\//.test(v);
const inteiro = n => Number.isSafeInteger(n) && n >= 0;
const dataIso = /^\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])$/;
const referencia = v => typeof v === 'string' && dataIso.test(v)
  && new Date(v + 'T00:00:00Z').toISOString().slice(0, 10) === v;
const codigo = /^[a-z0-9-]+$/;
const estadoPorRotulo = new Map([
  ['exposto', ESTADOS[0]], ['não exposto pela regra', ESTADOS[1]], ['não dá para saber', ESTADOS[2]],
]);

export function catalogoValido(d) {
  return !!d && Array.isArray(d.series) && Array.isArray(d.lacunas)
    && new Set(d.series.map(s => s?.codigo)).size === d.series.length
    && d.series.every(s => texto(s?.codigo) && codigo.test(s.codigo) && texto(s.nome) && inteiro(s.pontos)
      && texto(s.fonte?.nome) && url(s.fonte?.pagina) && texto(s.licenca?.nome) && url(s.licenca?.url)
      && (!s.pontos || (referencia(s.ultimaReferencia) && texto(s.ultimoPeriodo))))
    && d.lacunas.every(l => texto(l?.assunto) && texto(l.motivo));
}

function pontoValido(p) {
  return !!p && Number.isFinite(p.valor) && referencia(p.referencia) && texto(p.periodo)
    && p.recorte === '' && inteiro(p.versao) && p.versao > 0
    && url(p.documento?.url) && texto(p.documento.licenca)
    && /^\d{4}-\d{2}-\d{2}T/.test(p.documento.coletadoEm)
    && /^[a-f0-9]{64}$/i.test(p.documento.sha256);
}

function mesOrdinal(ref) {
  return Number(ref.slice(0, 4)) * 12 + Number(ref.slice(5, 7));
}

function desde(ultima) {
  const d = new Date(ultima + 'T00:00:00Z');
  d.setUTCDate(1);
  d.setUTCMonth(d.getUTCMonth() - 2);
  return d.toISOString().slice(0, 7);
}

export function resumirPontos(s, resposta) {
  if (!Array.isArray(resposta?.pontos) || resposta.serie?.codigo !== s.codigo
      || !resposta.pontos.every(pontoValido)) return { estado: 'erro' };
  const obs = [...resposta.pontos].sort((a, b) => b.referencia.localeCompare(a.referencia));
  if (new Set(obs.map(p => p.referencia)).size !== obs.length) return { estado: 'erro' };
  const [ultimo, anterior] = obs;
  if (!ultimo) return { estado: 'sem-dados' };
  if (ultimo.referencia !== s.ultimaReferencia) return { estado: 'erro' };
  const mesesSeguidos = anterior && mesOrdinal(ultimo.referencia) - mesOrdinal(anterior.referencia) === 1;
  return { estado: 'disponivel', ultimo, anterior,
    variacao: s.codigo.startsWith('pink-') && mesesSeguidos && anterior.valor > 0
      ? (ultimo.valor / anterior.valor - 1) * 100 : null };
}

/** Um catálogo mais quatro séries curtas. Sem preço estático ou calendário presumido. */
export async function carregarFatoresCredito(ler = consultar) {
  const r = await ler('/api/fatores');
  if (r.modo !== 'api' || !catalogoValido(r.dados)) return { catalogo: null, destaques: [] };
  const catalogo = r.dados;
  const destaques = await Promise.all(DESTAQUES.map(async c => {
    const serie = catalogo.series.find(s => s.codigo === c);
    if (!serie) return { codigo: c, estado: 'fora-catalogo' };
    if (!serie.pontos) return { codigo: c, serie, estado: 'sem-dados' };
    const p = await ler('/api/fatores/' + c + '?desde=' + desde(serie.ultimaReferencia));
    return { codigo: c, serie, ...(p.modo === 'api' ? resumirPontos(serie, p.dados) : { estado: 'erro' }) };
  }));
  return { catalogo, destaques };
}

/** Só agrupa as classificações da matriz. Ausência de atributo não vira não exposição. */
export function resumirMatriz(d) {
  if (!Array.isArray(d?.fatores) || !d.fatores.length || !Array.isArray(d.devedores) || !d.devedores.length
    || !d.fatores.every(f => texto(f?.codigo) && codigo.test(f.codigo) && texto(f.nome))
    || new Set(d.fatores.map(f => f.codigo)).size !== d.fatores.length
    || !d.devedores.every(p => /^[a-z0-9]{1,200}$/.test(p?.chave ?? '') && texto(p.nome)
      && referencia(p.exposicao?.competencia + '-01') && Number.isFinite(p.exposicao?.valorMilhoesSoma))
    || new Set(d.devedores.map(p => p.chave)).size !== d.devedores.length) return null;
  const competencias = new Set(d.devedores.map(p => p.exposicao.competencia));
  if (competencias.size !== 1) return null;
  const devedores = [...d.devedores].sort((a, b) => b.exposicao.valorMilhoesSoma - a.exposicao.valorMilhoesSoma
    || a.chave.localeCompare(b.chave));
  return { competencia: [...competencias][0], total: devedores.length,
    linhas: d.fatores.map(({ codigo, nome }) => {
      const expostos = [];
      let semVinculo = 0, semEvidencia = 0;
      for (const p of devedores) {
        const estado = estadoPorRotulo.get(p.fatores?.[codigo]);
        if (estado === 'exposto') expostos.push(p);
        else if (estado === 'nao_exposto') semVinculo++;
        else semEvidencia++;
      }
      return { codigo, nome, quantidade: expostos.length, semVinculo, semEvidencia, maiores: expostos.slice(0, 3) };
    }) };
}

export async function carregarMatrizCredito(ler = consultar) {
  const r = await ler('/api/devedores');
  return r.modo === 'api' ? resumirMatriz(r.dados) : null;
}
