// Única origem editorial e serviço do acervo, usado tanto pela página quanto pelos GETs.
import dados from '../dados/evidencias-credito.v1.json' with { type: 'json' };
import { criarRepositorioEvidencias } from './acervo-evidencias.mjs';

export const repositorioEvidencias = criarRepositorioEvidencias(dados);
export const acervoRastreio = ticker => repositorioEvidencias.consulta(ticker);

export function caminhoRastreio(ticker, cnpjClasse) {
  return typeof cnpjClasse==='string' && repositorioEvidencias.consulta(ticker,undefined,cnpjClasse).status===200
    ? '/fundos-papel/'+ticker+'/rastreio' : null;
}

/** UI aceita código em minúsculas como conveniência, mas usa o mesmo contrato exato depois de normalizar. */
export function selecionarRastreio(ticker,parametro) {
  const acervo=acervoRastreio(ticker);
  if(acervo.status!==200) return acervo;
  if(parametro===undefined) {
    const codigo=acervo.corpo.relatos[0]?.codigo;
    return codigo===undefined ? {status:404,corpo:{estado:'sem-registro',fundo:acervo.corpo.fundo,codigo:''}} : repositorioEvidencias.consulta(ticker,codigo);
  }
  const codigo=typeof parametro==='string'?parametro.trim().toUpperCase():parametro;
  return repositorioEvidencias.consulta(ticker,codigo);
}

export function respostaEvidencias(request,ticker,codigo,repositorio=repositorioEvidencias) {
  const params=new URL(request.url).searchParams;
  const cnpjs=params.getAll('cnpjClasse');
  const invalida=cnpjs.length>1 || [...params.keys()].some(k=>k!=='cnpjClasse');
  const r=invalida?{status:400,corpo:{estado:'entrada-invalida'}}:repositorio.consulta(ticker,codigo,cnpjs[0]);
  return Response.json(r.corpo,{status:r.status,headers:{'Cache-Control':'no-store'}});
}
