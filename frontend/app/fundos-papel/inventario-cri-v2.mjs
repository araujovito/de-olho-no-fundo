// Contrato v2: composição de acervos editoriais, sem misturar competências, unidades ou denominadores.
import {createHash} from 'node:crypto';
import dados from '../dados/inventario-cri-complementar.v2.mjs';
import { inventarioCRI } from './inventario-cri.mjs';
import { fundoPapel } from '../fundos-papel.mjs';
const exato=(o,k)=>o!==null&&typeof o==='object'&&!Array.isArray(o)&&Object.keys(o).length===k.length&&k.every(x=>Object.hasOwn(o,x));
const texto=x=>typeof x==='string'&&x.length>0&&x.length<=500&&!/[\u0000-\u001f\u007f]/.test(x);
const opc=x=>x===null||texto(x);
const codigo=x=>typeof x==='string'&&/^[A-Z0-9]{10}$/.test(x);
const numero=x=>Number.isFinite(x)&&x>=0&&x<=Number.MAX_SAFE_INTEGER;
const inteiro=x=>Number.isSafeInteger(x)&&x>0;
const exigir=x=>{if(!x)throw Error('Acervo complementar inconsistente')};
const canon=x=>Array.isArray(x)?x.map(canon):x!==null&&typeof x==='object'?Object.fromEntries(Object.keys(x).sort().map(k=>[k,canon(x[k])])):typeof x==='number'&&!Number.isInteger(x)?Number(x.toPrecision(12)):x;
const hash=x=>createHash('sha256').update(JSON.stringify(canon(x))).digest('hex');
const congelar=x=>{if(x&&typeof x==='object'){Object.values(x).forEach(congelar);Object.freeze(x)}return x};
// Hashes da transcrição editorial, NÃO hashes do PDF.
// Chaves ordenadas e decimais a 12 algarismos significativos somente no hash:
// diferenças de representação binária JS/compilador não devem suspender o acervo.
const MANIFESTO=Object.freeze({
  "RECR11": {
    "periodo": "2026-11",
    "url": "https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1403733",
    "linhas": 98,
    "digest": "e6a3f0fd5e32fad1fadbc8a318a39a066aba74d4c0244d6e807a00f3800fc2fa"
  },
  "IRIM11": {
    "periodo": "2026-11",
    "url": "https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1409701",
    "linhas": 150,
    "digest": "135c01bc802c23424b16778609231bdc8d2523751d38dc8916538f598894762c"
  },
  "MCCI11": {
    "periodo": "2026-11",
    "url": "https://jivemaua.com.br/api/documents/fundos/mcci11/relatorio-mensal-12-2026.pdf",
    "linhas": 27,
    "digest": "8f3aadc026485c6851c503187ea94befdb3636d89d3ab1116c92270c7c09a765"
  },
  "PCIP11": {
    "periodo": "2026-11",
    "url": "https://filemanager-cdn.mziq.com/published/a49e77b8-0515-486d-80d7-ef7bb0ea4d32/6a4ac2ab-a7ae-4bb1-a5f0-474422fcf85d",
    "linhas": 222,
    "digest": "af0b7f2d5ea15854fe535f270d763a28572b9a0f5491ca8311df0e98205c8c3e"
  },
  "MXRF11": {
    "periodo": "2026-10",
    "url": "https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1399950",
    "linhas": 88,
    "digest": "382ae1a4220361cda63b83021be849bfdd0e2173eb60226cb341e4eb241d2749"
  },
  "HCTR11": {
    "periodo": "2026-10",
    "url": "https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1397571",
    "linhas": 56,
    "digest": "7a645ea109d22b34e53ec2644d29f8a94b23bd7ab9f02ac4f5ddd3d25f08aec8"
  }
});
const IDENTIFICACOES=Object.freeze(['codigo-declarado','multiplos','nao-informado']);
export function identificacao2(l){return l.codigosDeclarados.length===1?'codigo-declarado':l.codigosDeclarados.length>1?'multiplos':'nao-informado'}
function localValido(loc,f,percentual){
 if(!exato(loc,['pagina','linhaPlanilha','ordemPagina','linhaImpressa','celula']))return false;
 if(f.ticker==='PCIP11')return loc.pagina===null&&inteiro(loc.linhaPlanilha)&&loc.linhaPlanilha>=7&&loc.linhaPlanilha<=236&&loc.ordemPagina===null&&loc.linhaImpressa===loc.linhaPlanilha-6&&loc.celula===(percentual?'E':'D')+loc.linhaPlanilha;
 return f.paginas.includes(loc.pagina)&&loc.linhaPlanilha===null&&loc.celula===null&&(inteiro(loc.ordemPagina)||inteiro(loc.linhaImpressa)||(f.ticker==='MCCI11'&&percentual&&loc.pagina>=12&&loc.pagina<=20));
}
export function validarComplementar(entrada){
 const d=structuredClone(entrada);exigir(exato(d,['versaoContrato','fundos'])&&d.versaoContrato===2&&Array.isArray(d.fundos)&&d.fundos.length===Object.keys(MANIFESTO).length);
 const fundos=new Set();
 for(const f of d.fundos){
  const m=MANIFESTO[f?.ticker];exigir(!!m&&exato(f,['ticker','cnpjClasse','periodo','url','paginas','sha256','ressalvas','referenciasSemLinha','linhas'])&&typeof f.cnpjClasse==='string'&&fundoPapel(f.ticker)?.cnpjClasse===f.cnpjClasse&&!fundos.has(f.ticker)&&f.periodo===m.periodo&&f.url===m.url&&Array.isArray(f.paginas)&&f.paginas.every(inteiro)&&Array.isArray(f.ressalvas)&&f.ressalvas.every(texto)&&Array.isArray(f.referenciasSemLinha)&&f.referenciasSemLinha.every(codigo)&&new Set(f.referenciasSemLinha).size===f.referenciasSemLinha.length&&Array.isArray(f.linhas)&&f.linhas.length===m.linhas&&hash(f)===m.digest);
  fundos.add(f.ticker);const locais=new Set(),codigos=new Set();
  for(const [idx,l] of f.linhas.entries()){
   exigir(exato(l,['linha','codigo','codigoOriginal','codigosDeclarados','rotulo','emissor','devedorGerencial','statusGerencial','valor','unidade','metodo','percentual','fracaoOriginal','denominador','localizador','localizadorPercentual'])&&l.linha===idx+1&&texto(l.rotulo)&&opc(l.emissor)&&opc(l.devedorGerencial)&&opc(l.statusGerencial)&&opc(l.codigoOriginal)&&Array.isArray(l.codigosDeclarados)&&l.codigosDeclarados.every(codigo)&&new Set(l.codigosDeclarados).size===l.codigosDeclarados.length&&l.codigosDeclarados.length<=2);
   exigir(l.codigosDeclarados.length===1?l.codigo===l.codigosDeclarados[0]&&l.codigoOriginal===l.codigo:l.codigo===null);
   if(l.codigosDeclarados.length>1)exigir(f.ticker==='MCCI11'&&JSON.stringify(l.codigoOriginal.split('/').map(c=>c.trim()))===JSON.stringify(l.codigosDeclarados));
   for(const c of l.codigosDeclarados){exigir(!codigos.has(c));codigos.add(c)}
   exigir((l.valor===null&&l.unidade===null&&l.metodo===null&&f.ticker==='IRIM11')||(numero(l.valor)&&['BRL','BRL_MILHOES'].includes(l.unidade)&&['MTM','NAO_ESPECIFICADO','VOLUME_DECLARADO','VALOR_MERCADO_DECLARADO'].includes(l.metodo)));
   exigir(numero(l.percentual)&&l.percentual<=100&&['PL','ATIVO_TOTAL'].includes(l.denominador)&&localValido(l.localizador,f,false)&&localValido(l.localizadorPercentual,f,true));
   exigir(f.ticker==='PCIP11'?numero(l.fracaoOriginal)&&Math.abs(l.fracaoOriginal*100-l.percentual)<1e-9:l.fracaoOriginal===null);
   const loc=JSON.stringify(l.localizador);exigir(!locais.has(loc));locais.add(loc);
  }
  exigir(f.referenciasSemLinha.every(c=>!codigos.has(c)));
 }
 return congelar(d);
}
const fonte=(f,loc)=>({url:loc.pagina===null?f.url:f.url+'#page='+loc.pagina,localizador:loc});
export function criarInventarioV2(entrada,base=inventarioCRI){
 let d;try{d=validarComplementar(entrada)}catch{d=null}
 return Object.freeze({consulta({ticker,cnpjClasse,c,identificacao,periodo}={}){
  const b=base.consulta();if(!d||b.status!==200)return {status:503,corpo:{estado:'indisponivel'}};
  const meta={versaoContrato:2,origem:'RELATORIO_GERENCIAL_TRANSCRITO'};
  if((ticker!==undefined&&(typeof ticker!=='string'||!/^[A-Z]{4}\d{2}$/.test(ticker)))||(cnpjClasse!==undefined&&(ticker===undefined||typeof cnpjClasse!=='string'||!/^\d{14}$/.test(cnpjClasse)))||(c!==undefined&&!codigo(c))||(identificacao!==undefined&&!IDENTIFICACOES.includes(identificacao))||(periodo!==undefined&&!['2026-10','2026-11'].includes(periodo)))return {status:400,corpo:{estado:'entrada-invalida',...meta}};
  const cobertura=[...b.corpo.cobertura.map(f=>({...f,periodo:'2026-11',ressalvas:[],referenciasSemLinha:[],codigosEmGrupo:0})),...d.fundos.map(f=>({ticker:f.ticker,cnpjClasse:f.cnpjClasse,periodo:f.periodo,url:f.url,paginas:f.paginas,sha256:f.sha256,ressalvas:f.ressalvas,referenciasSemLinha:f.referenciasSemLinha,totalLinhas:f.linhas.length,codigosDeclarados:f.linhas.filter(l=>identificacao2(l)==='codigo-declarado').length,multiplos:f.linhas.filter(l=>identificacao2(l)==='multiplos').length,semCodigo:f.linhas.filter(l=>identificacao2(l)==='nao-informado').length,codigosEmGrupo:f.linhas.filter(l=>identificacao2(l)==='multiplos').reduce((s,l)=>s+l.codigosDeclarados.length,0)}))];
  if(ticker!==undefined&&!cobertura.some(f=>f.ticker===ticker&&(cnpjClasse===undefined||f.cnpjClasse===cnpjClasse)))return {status:404,corpo:{estado:'fora-escopo',...meta}};
  const antigas=b.corpo.linhas.map(l=>({...l,codigosDeclarados:l.codigo?[l.codigo]:[],metodo:'MTM',statusGerencial:null,devedorGerencial:null,fracaoOriginal:null,fonteValor:{url:l.fonte,localizador:{pagina:l.pagina,linhaImpressa:l.linha}},fontePercentual:{url:l.fonte,localizador:{pagina:l.pagina,linhaImpressa:l.linha}}}));
  const novas=d.fundos.flatMap(f=>f.linhas.map(l=>({...l,ticker:f.ticker,cnpjClasse:f.cnpjClasse,periodo:f.periodo,identificacao:identificacao2(l),fonteValor:fonte(f,l.localizador),fontePercentual:fonte(f,l.localizadorPercentual),evidencia:null})));
  const linhas=[...antigas,...novas].filter(l=>(ticker===undefined||l.ticker===ticker)&&(cnpjClasse===undefined||l.cnpjClasse===cnpjClasse)&&(periodo===undefined||l.periodo===periodo)&&(c===undefined||l.codigosDeclarados.includes(c))&&(identificacao===undefined||l.identificacao===identificacao));
  const referenciasSemLinha=c===undefined?[]:cobertura.filter(f=>(ticker===undefined||f.ticker===ticker)&&(periodo===undefined||f.periodo===periodo)&&f.referenciasSemLinha.includes(c)).map(f=>({ticker:f.ticker,periodo:f.periodo,codigo:c,fonte:f.url}));
  return {status:200,corpo:{estado:linhas.length?'declarado':'sem-registro',...meta,cobertura,linhas,referenciasSemLinha}};
 }});
}
export const inventarioV2=criarInventarioV2(dados);
export function respostaInventarioV2(request){
 const p=new URL(request.url).searchParams,ks=['ticker','cnpjClasse','codigo','identificacao','periodo'];
 const r=[...p.keys()].some(k=>!ks.includes(k)||p.getAll(k).length!==1)?{status:400,corpo:{estado:'entrada-invalida'}}:inventarioV2.consulta({ticker:p.get('ticker')??undefined,cnpjClasse:p.get('cnpjClasse')??undefined,c:p.get('codigo')??undefined,identificacao:p.get('identificacao')??undefined,periodo:p.get('periodo')??undefined});
 return Response.json(r.corpo,{status:r.status,headers:{'Cache-Control':'no-store'}});
}
