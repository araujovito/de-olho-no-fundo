// Recorte da identificação de devedores declarada na CVM. Não é verificação jurídica ou cálculo de risco.
import {createHash} from 'node:crypto';
import dados from '../dados/cvm-cri-devedores.mjs';
import {inventarioV2} from './inventario-cri-v2.mjs';
import {cnpjValido} from '../minha-lista.mjs';
export const FONTE=Object.freeze({
 autor:'Comissão de Valores Mobiliários (CVM)',
 dataset:'https://dados.cvm.gov.br/dataset/securit-doc-inf_mensal_cri',
 url:'https://dados.cvm.gov.br/dados/SECURIT/DOC/INF_MENSAL_CRI/DADOS/inf_mensal_cri_2026.zip',
 sha256:'46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a',
 corte:'2026-12-30',licenca:'ODbL 1.0',urlLicenca:'https://opendatacommons.org/licenses/odbl/1-0/',
 arquivos:Object.freeze(['inf_mensal_cri_classe_2026.csv','inf_mensal_cri_geral_2026.csv','inf_mensal_cri_cedente_devedor_2026.csv'])
});
const estados=['CNPJ_unico','CNPJ_multiplos','sem_CNPJ_devedor_valido','sem_match','conflito','duplicado_mesmo_id'];
const manifesto=Object.freeze({quantidade:748,estados:Object.freeze({CNPJ_unico:224,CNPJ_multiplos:16,sem_CNPJ_devedor_valido:232,sem_match:274,conflito:1,duplicado_mesmo_id:1}),digest:'3979025f6f5bcc3dfc5705301a45766a34ca7d497ac123f6dcefb93ba83f0259'});
const nomeOPQ=Object.freeze({cnpj:'49152919000190',nome:'OPQ Fundo de Investimento Imobiliário',fonte:'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=870513#page=21',limite:'Identidade do nome e número conferida na demonstração do PLT. Não confirma situação de pagamento ou obrigação atual.'});
const codigo=x=>typeof x==='string'&&/^[A-Z0-9]{10}$/.test(x);
const periodo=x=>['2026-10','2026-11'].includes(x);
// Contrato do serviço/recorte: 14 caracteres ASCII canônicos, 2 DV numéricos.
// A consulta aceita formato novo sem alterar a cobertura da extração congelada.
const cnpj=x=>typeof x==='string'&&x.length===14&&cnpjValido(x);
export function normalizarCnpjBusca(valor){
 if(typeof valor!=='string')return null;
 // Validar ASCII ANTES do uppercase: ß, ſ e caracteres visualmente parecidos não podem virar letras válidas.
 const compacto=valor.length===14&&/^[0-9A-Za-z]{12}[0-9]{2}$/.test(valor);
 const pontuado=valor.length===18&&/^[0-9A-Za-z]{2}\.[0-9A-Za-z]{3}\.[0-9A-Za-z]{3}\/[0-9A-Za-z]{4}-[0-9]{2}$/.test(valor);
 if(!compacto&&!pontuado)return null;
 const id=valor.replace(/[.\/-]/g,'').toUpperCase();
 return cnpj(id)?id:null;
}
export function formatarCnpjBusca(valor){
 return cnpj(valor)?valor.replace(/^([0-9A-Z]{2})([0-9A-Z]{3})([0-9A-Z]{3})([0-9A-Z]{4})([0-9]{2})$/,'$1.$2.$3/$4-$5'):valor;
}
const data=x=>typeof x==='string'&&/^2026-\d{2}-\d{2}$/.test(x)&&Number.isFinite(Date.parse(x))&&new Date(x).toISOString().slice(0,10)===x;
const exigir=x=>{if(!x)throw Error('Recorte CVM inconsistente')};
const congelar=x=>{if(x&&typeof x==='object'){Object.values(x).forEach(congelar);Object.freeze(x)}return x};
const chave=(m,c)=>m+'/'+c;
const hash=x=>createHash('sha256').update(JSON.stringify(x)).digest('hex');
const ref=l=>[l.ticker,l.ticker==='PCIP11'?l.fonteValor.localizador.linhaPlanilha:l.ticker==='RECR11'?l.fonteValor.localizador.ordemPagina:l.linha,l.fonteValor.localizador.pagina??null,l.codigosDeclarados.length>1?'grupo-sem-rateio':'individual'];
const ordenar=a=>a.map(x=>JSON.stringify(x)).sort().join('\n');
const posKey=l=>l.ticker+'/'+l.periodo+'/'+l.linha;
function candidatoValido(c,m){
 return Array.isArray(c)&&c.length===8&&cnpj(c[0])&&/^[A-Z0-9]{10,12}$/.test(c[1])&&/^[1-9]\d*$/.test(c[2])&&/^[A-Z0-9]{10,12}$/.test(c[3])&&/^\d+$/.test(c[4])&&['Sênior','Mezanino','Subordinada'].includes(c[5])&&/^\d+$/.test(c[6])&&data(c[7])&&c[7].slice(0,7)>=m&&c[7]<=FONTE.corte;
}
export function validarVinculos(entrada,carteira){
 const rows=structuredClone(entrada);
 exigir(Array.isArray(rows)&&rows.length===manifesto.quantidade&&hash(rows)===manifesto.digest&&carteira?.estado==='declarado'&&carteira.linhas.length===886);
 const idx=new Map(),pos=new Map(),cont={};
 for(const l of carteira.linhas)for(const c of l.codigosDeclarados){
   const k=chave(l.periodo,c);if(!pos.has(k))pos.set(k,[]);pos.get(k).push(l);
 }
 exigir(pos.size===manifesto.quantidade);
 for(const r of rows){
   exigir(Array.isArray(r)&&r.length===7);
   const [m,c,e,refs,docs,devs,n]=r,k=chave(m,c);
   exigir(periodo(m)&&codigo(c)&&estados.includes(e)&&!idx.has(k)&&pos.has(k)&&Array.isArray(refs)&&ordenar(refs)===ordenar(pos.get(k).map(ref))&&Array.isArray(docs)&&docs.every(d=>candidatoValido(d,m))&&Array.isArray(devs)&&devs.every(cnpj)&&new Set(devs).size===devs.length&&!docs.some(d=>devs.includes(d[0])));
   if(e==='sem_match')exigir(docs.length===0&&devs.length===0&&n===null);
   else if(e==='conflito'||e==='duplicado_mesmo_id')exigir(docs.length>=2&&devs.length===0&&n===null);
   else exigir(docs.length===1&&Number.isSafeInteger(n)&&n>=devs.length&&(e==='CNPJ_unico'?devs.length===1:e==='CNPJ_multiplos'?devs.length>1:devs.length===0));
   cont[e]=(cont[e]??0)+1;idx.set(k,r);
 }
 exigir(Object.entries(manifesto.estados).every(([k,v])=>cont[k]===v));
 return {rows:congelar(rows),pos};
}
function documento(c){return {cnpjEmissora:c[0],identificadorCertificado:c[1],versao:c[2],identificadorClasse:c[3],serie:c[4],classe:c[5],emissao:c[6],entregueEm:c[7]}}
export function criarBuscaDevedores(entrada,base=inventarioV2){
 let d;try{const b=base.consulta();exigir(b.status===200);d=validarVinculos(entrada,b.corpo)}catch{d=null}
 return Object.freeze({
 extrairCvm(){
   if(!d)return {status:503,corpo:{estado:'indisponivel'}};
   // Projeção explícita: não copiar referências a fundos, relatórios ou documentos de terceiros.
   const vinculos=d.rows.map(([competencia,codigo,estado,,docs,devs,n])=>({
     competencia,codigo,estado,documentos:docs.map(documento),
     devedoresDeclarados:devs.map(cnpj=>({cnpj})),quantidadeLinhasDevedor:n
   }));
   return {status:200,corpo:{
     versaoContrato:1,versaoRecorte:'2026-12-30-v1',fonte:FONTE,
     avisoLicenca:'Base derivada do Informe Mensal de CRI da CVM, licenciada sob ODbL 1.0. Licença dos dados, não do aplicativo.',
     cobertura:{competencias:['2026-10','2026-11'],denominador:'pares selecionados de codigo e competencia',quantidade:manifesto.quantidade,estados:manifesto.estados},
     limites:[
       'Recorte de consultas, não universo de CRIs nem posições de fundos; novembro parcial no corte.',
       'Não confirma identidade contratual, solvência, risco, perda nem saldo ou exposição financeira.',
       'Sem correspondência ou sem CNPJ válido não significa ausência de dívida.',
       'Conflitos e duplicidades bloqueiam identificação; nenhum CNPJ de emissora substitui devedor.',
       'Sem CPRs, CRAs, PDFs, nomes, CPF, valores, percentuais ou referências gerenciais. Não rateia grupos.',
       'Campo quantidadeLinhasDevedor nulo significa desconhecido ou associação bloqueada; zero registra contagem de linhas no documento selecionado, não saldo zero.'
     ],
     integridade:{algoritmo:'SHA-256',serializacao:'JSON.stringify(vinculos), UTF-8, sem quebra final',sha256:hash(vinculos)},vinculos
   }};
 },
 consulta({m,c,cnpj:identidade}={}){
   if(!d)return {status:503,corpo:{estado:'indisponivel'}};
   const meta={versaoContrato:1,fonte:FONTE};
   if(!periodo(m)||(c===undefined)===(identidade===undefined)||(c!==undefined&&!codigo(c))||(identidade!==undefined&&!cnpj(identidade)))return {status:400,corpo:{estado:'entrada-invalida',...meta}};
   const linhas=d.rows.filter(r=>r[0]===m&&(c!==undefined?r[1]===c:r[5].includes(identidade)));
   const posicoes=new Map();
   const vinculos=linhas.map(r=>{
     const [mes,cod,estado,,docs,devs,n]=r;
     for(const l of d.pos.get(chave(mes,cod))){
       const k=posKey(l);
       if(!posicoes.has(k))posicoes.set(k,{...l,codigosConsultados:[]});
       posicoes.get(k).codigosConsultados.push(cod);
     }
     return {periodo:mes,codigo:cod,estado,documentos:docs.map(documento),devedoresDeclarados:devs.map(cnpj=>({cnpj,identidadeDocumentada:cnpj===nomeOPQ.cnpj?nomeOPQ:null})),quantidadeLinhasDevedor:n};
   });
   return {status:200,corpo:{estado:linhas.length?'resultado':'sem-registro',...meta,periodo:m,vinculos,posicoes:[...posicoes.values()]}};
 }});
}
export const buscaDevedores=criarBuscaDevedores(dados);
export function respostaBuscaDevedores(request){
 const q=new URL(request.url).searchParams,ks=['periodo','codigo','cnpj'];
 const r=[...q.keys()].some(k=>!ks.includes(k)||q.getAll(k).length!==1)?{status:400,corpo:{estado:'entrada-invalida'}}:buscaDevedores.consulta({m:q.get('periodo')??undefined,c:q.get('codigo')??undefined,cnpj:q.get('cnpj')??undefined});
 return Response.json(r.corpo,{status:r.status,headers:{'Cache-Control':'no-store'}});
}

// Endpoint de exportação apenas da projeção CVM. A base deve passar pela mesma
// validação de integridade e proveniência aplicada à consulta individual.
export function respostaExportacaoCvm(request,busca=buscaDevedores){
 if([...new URL(request.url).searchParams].length)return Response.json({estado:'entrada-invalida'},{status:400,headers:{'Cache-Control':'no-store'}});
 const r=busca.extrairCvm();
 if(r.status!==200)return Response.json(r.corpo,{status:r.status,headers:{'Cache-Control':'no-store'}});
 const corpo=JSON.stringify(r.corpo);
 return new Response(corpo,{headers:{
   'Content-Type':'application/json; charset=utf-8',
   'Content-Disposition':'attachment; filename="cvm-cri-devedores-2026-12-30-v1.json"',
   'Cache-Control':'no-store',
   'X-Content-Type-Options':'nosniff',
   'Content-Digest':'sha-256=:'+createHash('sha256').update(corpo).digest('base64')+':'
 }});
}
