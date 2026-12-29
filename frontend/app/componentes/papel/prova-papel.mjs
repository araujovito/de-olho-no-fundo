// Invariantes de identidade e fontes das consultas documentais. Conferência de dados, não classificação de risco.
import { dataValida, instanteValido, sha256Valido, textoOuNulo, urlDe } from './fontes.mjs';
export const registroValido = v => Number.isSafeInteger(v) && v >= 2;
export const positivo = v => Number.isSafeInteger(v) && v > 0;
export const tipoCodigo = v => typeof v === 'string' && /^\d{2}[A-L]\d{7}$/.test(v) ? 'CRI'
  : typeof v === 'string' && /^CRA[0-9A-Z]{8}$/.test(v) ? 'CRA' : null;
export const numeroIdentico = (a, b) => typeof a === 'string' && typeof b === 'string'
  && /^[0-9]{1,30}$/.test(a) && /^[0-9]{1,30}$/.test(b) && BigInt(a) > 0n && BigInt(a) === BigInt(b);
export const codigoDireto = p => {
  if (!tipoCodigo(p.codigo) || typeof p.emissor !== 'string') return false;
  const codigos = [...p.emissor.matchAll(/(?<![0-9A-Z])(\d{2}[A-L]\d{7}|CRA[0-9A-Z]{8})(?![0-9A-Z])/g)];
  return codigos.length === 1 && codigos[0][1] === p.codigo;
};
export const reaisIguais = (a, b) => Number.isFinite(a) && Number.isFinite(b)
  && Math.abs(a - b) <= Math.max(0.01, 8 * Number.EPSILON * Math.max(Math.abs(a), Math.abs(b)));
export function somaReais(valores) {
  let total = 0, erro = 0;
  for (const v of valores) { const y = v - erro, t = total + y; erro = (t - total) - y; total = t; }
  return total;
}
export function fonteTrimestral(f) {
  const url = urlDe(f?.fonteUrl, 'dados.cvm.gov.br');
  if (!url || !dataValida(f.dataReferencia) || !positivo(f.versao) || !dataValida(f.dataEntrega)
    || f.dataEntrega < f.dataReferencia || !sha256Valido(f.arquivoSha256) || !instanteValido(f.coletadoEm)
    || !textoOuNulo(f.arquivosCsv)) return null;
  return { url, dataReferencia: f.dataReferencia, versao: f.versao, dataEntrega: f.dataEntrega,
    sha256: f.arquivoSha256, coletadoEm: f.coletadoEm, arquivosCsv: f.arquivosCsv };
}
// Compara a mesma entidade (o informe trimestral), mesmo em consultas HTTP distintas.
export const mesmaFonteFicha = (f, ficha, ticker) => !ficha || ficha.ticker === ticker && (
  f == null ? ficha.trimestral == null : ficha.trimestral != null && f.dataReferencia === ficha.trimestral.dataReferencia
  && f.versao === ficha.trimestral.versao && f.sha256 === ficha.trimestral.arquivoSha256
  && f.url === urlDe(ficha.trimestral.fonteUrl, 'dados.cvm.gov.br'));
export const fonteMes = (url, tipo, competencia) => {
  const u = urlDe(url, 'dados.cvm.gov.br');
  if (!u || !dataValida(competencia) || !competencia.endsWith('-01') || !['CRI', 'CRA'].includes(tipo)) return null;
  const esperado = '/dados/SECURIT/DOC/INF_MENSAL_' + tipo + '/DADOS/inf_mensal_' + tipo.toLowerCase() + '_' + competencia.slice(0, 4) + '.zip';
  return new URL(u).pathname === esperado ? u : null;
};
export function documentoFnet(url, documentoId) {
  const u = urlDe(url, 'fnet.bmfbovespa.com.br');
  if (!u || !positivo(documentoId)) return null;
  const ids = new URL(u).searchParams.getAll('id');
  return ids.length === 1 && /^[0-9]+$/.test(ids[0]) && Number(ids[0]) === documentoId ? u : null;
}
export const semFragmento = url => { const u = new URL(url); u.hash = ''; return u.href; };
export const textoFonteDiferente = () => ({ carimbo: 'Informe diferente do exibido na ficha', paragrafos: [
  'A consulta retornou dados de outra referência ou versão da carteira exibida.',
  'Isso pode ocorrer se o informe for atualizado entre as consultas. Nenhum número foi combinado. Atualize a página para conferir novamente.'] });
