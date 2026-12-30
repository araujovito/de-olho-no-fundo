// Transcrição de relatórios gerenciais específicos. Não é importação universal, nem conciliação com CDA.
import dados from '../dados/inventario-cri-novembro-2026.json' with {type:'json'};
import { fundoPapel } from '../fundos-papel.mjs';
import { raioX } from './raio-x.mjs';
import { repositorioEvidencias } from './rastreio.mjs';
const exato=(x,ks)=>x!==null && typeof x==='object'&&!Array.isArray(x)&&Object.keys(x).length===ks.length&&ks.every(k=>Object.hasOwn(x,k));
const texto=x=>typeof x==='string'&&x.length>0&&x.length<=300&&x.trim()===x&&!/[\u0000-\u001f\u007f]/.test(x);
const codigo=x=>typeof x==='string'&&/^[A-Z0-9]{10}$/.test(x);
const decimal=x=>Number.isFinite(x)&&x>=0&&x<=Number.MAX_SAFE_INTEGER/10&&Math.abs(x*10-Math.round(x*10))<1e-7;
const exigir=x=>{if(!x)throw new Error('Inventário editorial inválido')};
const congelar=x=>{if(x&&typeof x==='object'){Object.values(x).forEach(congelar);Object.freeze(x)}return x};
export const IDENTIFICACOES=Object.freeze(['codigo-declarado','multiplos','nao-informado']);
// Controle de completude editorial, preenchido após conferência das páginas do documento.
const MANIFESTO=Object.freeze({
 KNCR11:{"documento":1407672,"linhas":105,"paginas":[7,8,9],"sha256":"6ced9e193a715629f76c626e516262f63650991d2920aa9e820184af826941d4","valorDecimos":97986,"percentualDecimos":771},
 KNSC11:{"documento":1407678,"linhas":89,"paginas":[6,7],"sha256":null,"valorDecimos":18969,"percentualDecimos":878},
 KNUQ11:{"documento":1407684,"linhas":51,"paginas":[7,8],"sha256":"64f21a20037af223ffbeee9600ce86e7d39d04b29ca20d28d4bb58155ecd9883","valorDecimos":22649,"percentualDecimos":883},
});
export function validarInventario(entrada){
 const d=structuredClone(entrada);
 exigir(exato(d,['versaoContrato','competencia','origem','fundos'])&&d.versaoContrato===1&&d.competencia==='2026-11'&&d.origem==='RELATORIO_GERENCIAL_TRANSCRITO'&&Array.isArray(d.fundos)&&d.fundos.length===Object.keys(MANIFESTO).length);
 const vistos=new Set();
 for(const f of d.fundos){
  const m=MANIFESTO[f?.ticker];
  exigir(exato(f,['ticker','cnpjClasse','periodo','documento','sha256','paginas','linhas'])&&!!m&&fundoPapel(f.ticker)?.cnpjClasse===f.cnpjClasse&&!vistos.has(f.ticker)&&f.periodo===d.competencia&&f.documento===m.documento&&f.sha256===m.sha256&&JSON.stringify(f.paginas)===JSON.stringify(m.paginas)&&Array.isArray(f.linhas)&&f.linhas.length===m.linhas);
  vistos.add(f.ticker);let pagina=0;
  for(const [idx,l] of f.linhas.entries()){
   exigir(exato(l,['linha','pagina','codigo','rotulo','emissor','valor','percentual','identificacao','codigoOriginal'])&&l.linha===idx+1&&f.paginas.includes(l.pagina)&&l.pagina>=pagina&&texto(l.rotulo)&&texto(l.emissor)&&decimal(l.valor)&&decimal(l.percentual)&&l.percentual<=100&&IDENTIFICACOES.includes(l.identificacao));
   pagina=l.pagina;
   if(l.identificacao==='codigo-declarado')exigir(codigo(l.codigo)&&l.codigoOriginal===l.codigo);
   else if(l.identificacao==='multiplos')exigir(l.codigo===null&&texto(l.codigoOriginal)&&/^múltiplos(?:³|\s*\(3\)|\s*3)?$/iu.test(l.codigoOriginal));
   else exigir(l.codigo===null&&typeof l.codigoOriginal==='string'&&l.codigoOriginal.length<=100&&!codigo(l.codigoOriginal)&&!/^múltiplos/iu.test(l.codigoOriginal));
  }
  exigir(f.linhas.reduce((a,l)=>a+Math.round(l.valor*10),0)===m.valorDecimos&&f.linhas.reduce((a,l)=>a+Math.round(l.percentual*10),0)===m.percentualDecimos);
 }
 return congelar(d);
}
export function fonteInventario(documento,pagina){return 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id='+documento+'#page='+pagina}
function evidencia(f,c){
 if(c===null)return null;
 const v2=raioX.consulta(c,f.ticker,f.cnpjClasse);
 if(v2.status===200&&v2.corpo.posicoes.some(p=>p.codigo===c&&p.ticker===f.ticker&&p.cnpjClasse===f.cnpjClasse))return {tipo:'raio-x',url:'/fundos-papel/raio-x?codigo='+c};
 if(repositorioEvidencias.consulta(f.ticker,c,f.cnpjClasse).status===200)return {tipo:'rastreio',url:'/fundos-papel/'+f.ticker+'/rastreio?codigo='+c};
 return null;
}
export function criarInventario(entrada){
 let d;try{d=validarInventario(entrada)}catch{d=null}
 return Object.freeze({consulta({ticker,cnpjClasse,c,identificacao}={}){
  if(!d)return {status:503,corpo:{estado:'indisponivel'}};
  const meta={versaoContrato:d.versaoContrato,competencia:d.competencia,origem:d.origem};
  if((ticker!==undefined&&(typeof ticker!=='string'||!/^[A-Z]{4}\d{2}$/.test(ticker)))||(cnpjClasse!==undefined&&(ticker===undefined||typeof cnpjClasse!=='string'||!/^\d{14}$/.test(cnpjClasse)))||(c!==undefined&&!codigo(c))||(identificacao!==undefined&&!IDENTIFICACOES.includes(identificacao)))return {status:400,corpo:{estado:'entrada-invalida',...meta}};
  const fundos=d.fundos.filter(f=>(ticker===undefined||f.ticker===ticker)&&(cnpjClasse===undefined||f.cnpjClasse===cnpjClasse));
  if(ticker!==undefined&&!fundos.length)return {status:404,corpo:{estado:'fora-escopo',...meta}};
  const cobertura=d.fundos.map(f=>({ticker:f.ticker,cnpjClasse:f.cnpjClasse,documento:f.documento,paginas:f.paginas,sha256:f.sha256,totalLinhas:f.linhas.length,codigosDeclarados:f.linhas.filter(l=>l.identificacao==='codigo-declarado').length,multiplos:f.linhas.filter(l=>l.identificacao==='multiplos').length,semCodigo:f.linhas.filter(l=>l.identificacao==='nao-informado').length}));
  const linhas=fundos.flatMap(f=>f.linhas.filter(l=>(c===undefined||l.codigo===c)&&(identificacao===undefined||l.identificacao===identificacao)).map(l=>({...l,ticker:f.ticker,cnpjClasse:f.cnpjClasse,documento:f.documento,periodo:f.periodo,unidade:'BRL_MILHOES',denominador:'CARTEIRA_CONFORME_GESTOR',fonte:fonteInventario(f.documento,l.pagina),evidencia:evidencia(f,l.codigo)})));
  return {status:200,corpo:{estado:linhas.length?'declarado':'sem-registro',...meta,cobertura,linhas}};
 }});
}
export const inventarioCRI=criarInventario(dados);
export function respostaInventario(request){
 const p=new URL(request.url).searchParams,ks=['ticker','cnpjClasse','codigo','identificacao'];
 const r=[...p.keys()].some(k=>!ks.includes(k)||p.getAll(k).length!==1)?{status:400,corpo:{estado:'entrada-invalida'}}:inventarioCRI.consulta({ticker:p.get('ticker')??undefined,cnpjClasse:p.get('cnpjClasse')??undefined,c:p.get('codigo')??undefined,identificacao:p.get('identificacao')??undefined});
 return Response.json(r.corpo,{status:r.status,headers:{'Cache-Control':'no-store'}});
}
