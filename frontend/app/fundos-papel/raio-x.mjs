// V2: recorte editorial de posições independentes. V1 continua com contrato próprio.
import dados from '../dados/raio-x-credito.v2.json' with {type:'json'};
import { fundoPapel } from '../fundos-papel.mjs';
const exato=(x,ks)=>x!==null && typeof x==='object' && !Array.isArray(x) && Object.keys(x).length===ks.length && ks.every(k=>Object.hasOwn(x,k));
const texto=x=>typeof x==='string' && x.length>0 && x.length<=1000 && x.trim()===x && !/[\u0000-\u001f\u007f]/.test(x);
const codigo=x=>typeof x==='string' && /^[A-Z0-9]{10}$/.test(x);
const dia=x=>typeof x==='string' && /^\d{4}-\d{2}-\d{2}$/.test(x) && Number.isFinite(Date.parse(x)) && new Date(x).toISOString().slice(0,10)===x;
const mes=x=>typeof x==='string' && /^\d{4}-(0[1-9]|1[0-2])$/.test(x);
const inteiro=x=>Number.isSafeInteger(x)&&x>0;
const exigir=(b)=>{if(!b)throw new Error('Acervo v2 inconsistente')};
const congelar=x=>{if(x&&typeof x==='object'){Object.values(x).forEach(congelar);Object.freeze(x)}return x};
function fonteValida(f,p,tipo,limite){
  return exato(f,['documento','pagina','localizador','ticker','cnpjClasse','codigo','periodo','tipo'])
    && inteiro(f.documento)&&inteiro(f.pagina)&&inteiro(f.localizador)
    && f.ticker===p.ticker&&f.cnpjClasse===p.cnpjClasse&&f.codigo===p.codigo&&f.tipo===tipo
    && (tipo==='relatorio-gerencial'?mes(f.periodo)&&f.periodo<=limite.slice(0,7):dia(f.periodo)&&f.periodo<=limite);
}
export const urlDocumento=f=>'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id='+f.documento+'#page='+f.pagina;
export function validarRaioX(entrada){
 const d=structuredClone(entrada);
 exigir(exato(d,['versaoContrato','versaoAcervo','origem','conferidoEm','posicoes'])&&d.versaoContrato===2&&d.origem==='EDITORIAL_MANUAL'&&dia(d.conferidoEm)&&typeof d.versaoAcervo==='string'&&d.versaoAcervo.startsWith(d.conferidoEm+'.')&&/^\d{4}-\d{2}-\d{2}\.[1-9]\d*$/.test(d.versaoAcervo)&&Array.isArray(d.posicoes)&&d.posicoes.length>0&&d.posicoes.length<=1000);
 const chaves=new Set(), titulos=new Map(), linhas=new Set();
 for(const p of d.posicoes){
   exigir(exato(p,['ticker','cnpjClasse','codigo','instrumento','devedor','observacoes'])&&typeof p.cnpjClasse==='string'&&fundoPapel(p.ticker)?.cnpjClasse===p.cnpjClasse&&codigo(p.codigo)&&!chaves.has(p.cnpjClasse+'/'+p.codigo));
   chaves.add(p.cnpjClasse+'/'+p.codigo);
   const i=p.instrumento;
   exigir(exato(i,['emissao','emitidoEm','vencimento','fonte'])&&texto(i.emissao)&&dia(i.emitidoEm)&&dia(i.vencimento)&&i.emitidoEm<i.vencimento&&fonteValida(i.fonte,p,'nota-explicativa',d.conferidoEm)&&i.emitidoEm<=i.fonte.periodo);
   const identidade=JSON.stringify([i.emissao,i.emitidoEm,i.vencimento]);
   exigir(!titulos.has(p.codigo)||titulos.get(p.codigo)===identidade);titulos.set(p.codigo,identidade);
   exigir(Array.isArray(p.observacoes)&&p.observacoes.length>0&&p.observacoes.length<=100);
   const periodos=new Set();
   for(const o of p.observacoes){
     exigir(exato(o,['rotulo','emissor','valor','unidade','percentual','denominador','fonte'])&&texto(o.rotulo)&&texto(o.emissor)&&Number.isFinite(o.valor)&&o.valor>=0&&o.valor<=Number.MAX_SAFE_INTEGER/1e6);
     const f=o.fonte, df=f?.tipo==='demonstracao-financeira';
     exigir(fonteValida(f,p,df?'demonstracao-financeira':'relatorio-gerencial',d.conferidoEm)&&!periodos.has(f.tipo+'/'+f.periodo));
     exigir(df?o.unidade==='BRL_MIL'&&Number.isSafeInteger(o.valor)&&o.percentual===null&&o.denominador===null:o.unidade==='BRL_MILHOES'&&Math.abs(o.valor*10-Math.round(o.valor*10))<1e-7&&Number.isFinite(o.percentual)&&o.percentual>=0&&o.percentual<=100&&Math.abs(o.percentual*10-Math.round(o.percentual*10))<1e-7&&o.denominador==='CARTEIRA_CONFORME_GESTOR');
     const linha=[f.documento,f.pagina,f.localizador].join('/');
     exigir(!linhas.has(linha));linhas.add(linha);periodos.add(f.tipo+'/'+f.periodo);
   }
   exigir(p.observacoes.some(o=>o.fonte.tipo==='demonstracao-financeira'&&o.fonte.periodo===i.fonte.periodo&&o.fonte.documento===i.fonte.documento&&o.fonte.localizador===i.fonte.localizador));
   const v=p.devedor;
   exigir(exato(v,['estado','nome','descricao','fonte'])&&texto(v.descricao));
   if(v.estado==='devedor-documentado') exigir(texto(v.nome)&&fonteValida(v.fonte,p,'nota-explicativa',d.conferidoEm)&&JSON.stringify(v.fonte)===JSON.stringify(i.fonte));
   else if(v.estado==='identificacao-gerencial') exigir(texto(v.nome)&&v.fonte===null&&p.observacoes.some(o=>o.fonte.tipo==='relatorio-gerencial'&&o.rotulo===v.nome));
   else exigir(v.estado==='nao-verificado'&&v.nome===null&&v.fonte===null);
 }
 return congelar(d);
}
export function criarRaioX(entrada){
 let d;try{d=validarRaioX(entrada)}catch{d=null}
 return Object.freeze({consulta(c,ticker,cnpjClasse){
   if(!d)return {status:503,corpo:{estado:'indisponivel'}};
   const meta={versaoContrato:d.versaoContrato,versaoAcervo:d.versaoAcervo,origem:d.origem,conferidoEm:d.conferidoEm};
   if((c!==undefined&&!codigo(c))||(ticker!==undefined&&(typeof ticker!=='string'||!/^[A-Z]{4}\d{2}$/.test(ticker)))||(cnpjClasse!==undefined&&(ticker===undefined||typeof cnpjClasse!=='string'||!/^\d{14}$/.test(cnpjClasse))))return {status:400,corpo:{estado:'entrada-invalida',...meta}};
   const escopo=d.posicoes.filter(p=>(ticker===undefined||p.ticker===ticker)&&(cnpjClasse===undefined||p.cnpjClasse===cnpjClasse));
   if(ticker!==undefined&&escopo.length===0)return {status:404,corpo:{estado:'fora-escopo',...meta}};
   if(c===undefined)return {status:200,corpo:{estado:'documentado',...meta,codigos:[...new Set(escopo.map(p=>p.codigo))]}};
   const posicoes=escopo.filter(p=>p.codigo===c);
   return posicoes.length?{status:200,corpo:{estado:'documentado',...meta,codigo:c,posicoes}}:{status:404,corpo:{estado:'sem-registro',...meta,codigo:c}};
 }});
}
export const raioX=criarRaioX(dados);
export function respostaRaioX(request,c){
 const params=new URL(request.url).searchParams;
 const tickers=params.getAll('ticker'),cnpjs=params.getAll('cnpjClasse');
 const r=tickers.length>1||cnpjs.length>1||[...params.keys()].some(k=>!['ticker','cnpjClasse'].includes(k))?{status:400,corpo:{estado:'entrada-invalida'}}:raioX.consulta(c,tickers[0],cnpjs[0]);
 return Response.json(r.corpo,{status:r.status,headers:{'Cache-Control':'no-store'}});
}
