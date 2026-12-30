// Contrato v1: acervo manual revisado, não é posição vigente nem resultado de ingestão.
// A validação é estrutural e de consistência; não verifica a veracidade do documento online.
import { fundoPapel, tickerValido } from '../fundos-papel.mjs';

const registro = x => x !== null && typeof x === 'object' && !Array.isArray(x) && [Object.prototype,null].includes(Object.getPrototypeOf(x));
const exato = (o, campos) => registro(o) && Object.keys(o).length === campos.length && campos.every(k => Object.hasOwn(o,k));
const texto = v => typeof v === 'string' && v.trim() === v && v.length > 0 && v.length <= 1000 && !/[\u0000-\u001f\u007f]/.test(v);
const codigoValido = v => typeof v === 'string' && /^[A-Z0-9]{10}$/.test(v);
const dia = v => typeof v === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(v) && Number.isFinite(Date.parse(v)) && new Date(v).toISOString().slice(0,10) === v;
const mes = v => typeof v === 'string' && /^\d{4}-(0[1-9]|1[0-2])$/.test(v);
const hash = v => typeof v === 'string' && /^[a-f0-9]{64}$/.test(v);
const dinheiro = v => typeof v === 'number' && Number.isFinite(v) && v >= 0 && v <= Number.MAX_SAFE_INTEGER/1e6;
const decimalUmaCasa = v => Number.isFinite(v) && Math.abs(v * 10 - Math.round(v * 10)) < 1e-7;
const lista = (v,max=1000) => Array.isArray(v) && v.length <= max;
const exigir = (ok, mensagem) => { if (!ok) throw new Error(mensagem); };
const identidade = (ticker,cnpj) => tickerValido(ticker) && fundoPapel(ticker)?.cnpjClasse === cnpj;
const idFonte = v => typeof v === 'string' && /^[a-z][a-zA-Z0-9]{0,63}$/.test(v);
const localizador = n => Number.isSafeInteger(n) && n>0;
const tiposFundo = ['demonstracao-financeira','nota-explicativa','relatorio-gerencial','ressalva-gerencial'];
const camposComuns = ['titulo','url','tipo','conferidoEm'];

function conferirUrl(f) {
  let u;
  try { u=new URL(f.url); } catch { return false; }
  if (u.protocol!=='https:' || u.username || u.password || u.port || u.href!==f.url) return false;
  if (tiposFundo.includes(f.tipo)) return u.hostname==='fnet.bmfbovespa.com.br'
    && u.pathname==='/fnet/publico/exibirDocumento' && /^\?id=[1-9]\d*$/.test(u.search) && /^#page=[1-9]\d*$/.test(u.hash);
  if (f.tipo==='registro-fiduciario') return u.hostname==='www.vortx.com.br' && u.pathname==='/investidor/dcm/operacao'
    && /^\?id=[1-9]\d*$/.test(u.search) && !u.hash;
  return ['registro-emissao','ata-assembleia'].includes(f.tipo) && u.hostname==='app.opea.com.br'
    && u.pathname==='/pt/emissoes/'+f.codigo && !u.hash && !u.search;
}

function conferirFonte(f,revisao) {
  const tipo=f?.tipo;
  const extras= ['demonstracao-financeira','nota-explicativa'].includes(tipo) ? ['dataReferencia','ticker','cnpjClasse','localizadores']
    : tipo==='relatorio-gerencial' ? ['periodo','ticker','cnpjClasse','localizadores']
    : tipo==='ressalva-gerencial' ? ['periodo','ticker','cnpjClasse']
    : tipo==='ata-assembleia' ? ['codigo','dataDocumento','arquivo','sha256'] : ['codigo'];
  exigir(exato(f,[...camposComuns,...extras]) && texto(f.titulo) && texto(f.url) && dia(f.conferidoEm) && f.conferidoEm<=revisao && conferirUrl(f),'fonte inválida');
  if (tiposFundo.includes(tipo)) {
    exigir(identidade(f.ticker,f.cnpjClasse),'identidade da fonte inválida');
    if(tipo!=='ressalva-gerencial') exigir(registro(f.localizadores) && Object.keys(f.localizadores).length>0
      && Object.keys(f.localizadores).every(codigoValido) && Object.values(f.localizadores).every(localizador)
      && new Set(Object.values(f.localizadores)).size===Object.keys(f.localizadores).length,'localizadores inválidos');
    if (['demonstracao-financeira','nota-explicativa'].includes(tipo)) exigir(dia(f.dataReferencia) && f.dataReferencia<=f.conferidoEm,'data da fonte inválida');
    else exigir(mes(f.periodo) && f.periodo<=f.conferidoEm.slice(0,7),'período da fonte inválido');
  } else {
    exigir(codigoValido(f.codigo),'código da fonte inválido');
    if (tipo==='ata-assembleia') exigir(dia(f.dataDocumento) && f.dataDocumento<=f.conferidoEm && texto(f.arquivo) && hash(f.sha256),'ata sem proveniência');
  }
}

function congelar(o) {
  if (o && typeof o==='object') { Object.values(o).forEach(congelar); Object.freeze(o); }
  return o;
}

export function validarAcervo(acervo) {
  // Clonar evita que um chamador possa alterar um registro já validado.
  const a=structuredClone(acervo);
  exigir(exato(a,['versaoContrato','versaoAcervo','origem','conferidoEm','fontes','fundos'])
    && a.versaoContrato===1 && a.origem==='EDITORIAL_MANUAL' && dia(a.conferidoEm)
    && typeof a.versaoAcervo==='string' && new RegExp('^'+a.conferidoEm+'\\.[1-9]\\d*$').test(a.versaoAcervo)
    && registro(a.fontes) && Object.keys(a.fontes).length<=5000 && lista(a.fundos,100),'acervo inválido');
  for(const [id,f] of Object.entries(a.fontes)) { exigir(idFonte(id),'id de fonte inválido'); conferirFonte(f,a.conferidoEm); }
  const fonte=(id,tipo)=>{
    exigir(idFonte(id) && Object.hasOwn(a.fontes,id),'fonte ausente');
    const f=a.fontes[id]; exigir(f.tipo===tipo,'tipo de fonte divergente'); return f;
  };
  const tickers=new Set(), cnpjs=new Set();
  for(const fundo of a.fundos) {
    exigir(exato(fundo,['ticker','cnpjClasse','relatos']) && identidade(fundo.ticker,fundo.cnpjClasse)
      && lista(fundo.relatos) && !tickers.has(fundo.ticker) && !cnpjs.has(fundo.cnpjClasse),'fundo inválido ou duplicado');
    tickers.add(fundo.ticker); cnpjs.add(fundo.cnpjClasse);
    const doFundo=(id,tipo)=>{
      const f=fonte(id,tipo); exigir(f.ticker===fundo.ticker && f.cnpjClasse===fundo.cnpjClasse,'fonte de outro fundo'); return f;
    };
    const codigos=new Set();
    for(const l of fundo.relatos) {
      exigir(exato(l,['codigo','rotulo','observacoes','instrumento','devedor','emissaoEstado','sucessao','eventos'])
        && codigoValido(l.codigo) && !codigos.has(l.codigo) && texto(l.rotulo) && lista(l.observacoes,1000) && l.observacoes.length>0,'título inválido ou duplicado');
      codigos.add(l.codigo);
      const observados=new Set(), datasExatas=new Set();
      for(const o of l.observacoes) {
        const comum=['tipo','emissor','valor','unidade','fonte','linha'];
        exigir(texto(o?.emissor) && dinheiro(o?.valor) && localizador(o?.linha),'observação inválida');
        if(o.tipo==='demonstracao-financeira') {
          exigir(exato(o,[...comum,'dataReferencia']) && dia(o.dataReferencia) && o.unidade==='BRL_MIL' && Number.isSafeInteger(o.valor)
            && doFundo(o.fonte,o.tipo).dataReferencia===o.dataReferencia,'saldo contábil inválido');
          datasExatas.add(o.dataReferencia);
        } else {
          exigir(exato(o,[...comum,'periodo','percentual','denominador','ressalva','fonteRessalva']) && o.tipo==='relatorio-gerencial'
            && mes(o.periodo) && o.unidade==='BRL_MILHOES' && decimalUmaCasa(o.valor) && decimalUmaCasa(o.percentual)
            && o.percentual>=0 && o.percentual<=100 && o.denominador==='CARTEIRA_CONFORME_GESTOR'
            && doFundo(o.fonte,o.tipo).periodo===o.periodo,'declaração gerencial inválida');
          if(o.ressalva===null) exigir(o.fonteRessalva===null,'ressalva incoerente');
          else {
            exigir(texto(o.ressalva),'ressalva inválida');
            const f=doFundo(o.fonteRessalva,'ressalva-gerencial'), g=doFundo(o.fonte,o.tipo);
            exigir(f.periodo===o.periodo && new URL(f.url).search===new URL(g.url).search,'ressalva de outro documento');
          }
        }
        exigir(doFundo(o.fonte,o.tipo).localizadores[l.codigo]===o.linha,'linha de outro título');
        const chave=o.tipo+':'+(o.dataReferencia??o.periodo);
        exigir(!observados.has(chave),'observação duplicada'); observados.add(chave);
      }
      const i=l.instrumento,d=l.devedor;
      exigir(exato(i,['emissao','isin','emitidoEm','vencimento','fonte','registro','fiduciario','nota']) && texto(i.emissao)
        && (i.isin===null || /^[A-Z]{2}[A-Z0-9]{9}\d$/.test(i.isin)) && dia(i.emitidoEm) && dia(i.vencimento) && i.emitidoEm<i.vencimento
        && localizador(i.nota) && doFundo(i.fonte,'nota-explicativa').localizadores[l.codigo]===i.nota
        && datasExatas.has(doFundo(i.fonte,'nota-explicativa').dataReferencia) && i.emitidoEm<=doFundo(i.fonte,'nota-explicativa').dataReferencia,'instrumento inválido');
      for(const [k,tipo] of [['registro','registro-emissao'],['fiduciario','registro-fiduciario']]) {
        if(i[k]!==null) exigir(fonte(i[k],tipo).codigo===l.codigo,'registro de outro título');
      }
      exigir(exato(d,['nome','descricao','fonte','nota']) && texto(d.nome) && texto(d.descricao) && d.fonte===i.fonte && d.nota===i.nota,
        'devedor sem documento específico');
      const e=l.eventos;
      exigir(exato(e,['estado','registros','referenciaRelacionada']) && lista(e.registros,100)
        && (e.estado==='documentado'? e.registros.length>0 && e.referenciaRelacionada===null
          : e.estado==='nao-verificado' && e.registros.length===0),'estado de eventos inválido');
      const eventos=new Set();
      for(const ev of e.registros) {
        exigir(exato(ev,['codigo','data','estado','titulo','descricao','condicoes','ressalva','fonte']) && ev.codigo===l.codigo
          && dia(ev.data) && ev.data>=i.emitidoEm && ev.estado==='aprovacao-documentada-eficacia-nao-verificada'
          && [ev.titulo,ev.descricao,ev.condicoes,ev.ressalva].every(texto),'evento inválido');
        const f=fonte(ev.fonte,'ata-assembleia');
        exigir(f.codigo===l.codigo && f.dataDocumento===ev.data && !eventos.has(ev.fonte),'evento de outro título, data ou duplicado');
        eventos.add(ev.fonte);
      }
      if(e.referenciaRelacionada!==null) {
        const r=e.referenciaRelacionada;
        exigir(exato(r,['codigo','fonte','descricao']) && codigoValido(r.codigo) && r.codigo!==l.codigo && texto(r.descricao)
          && fonte(r.fonte,'ata-assembleia').codigo===r.codigo,'referência relacionada inválida');
      }
      if(l.emissaoEstado==='sucessao-documentada-sem-data-exata') {
        const s=l.sucessao;
        exigir(exato(s,['dataDocumento','de','para','escopo','dataSucessao','fonte','descricao','limite'])
          && [s.de,s.para,s.escopo,s.descricao,s.limite].every(texto) && s.de!==s.para && s.dataSucessao===null
          && dia(s.dataDocumento) && fonte(s.fonte,'ata-assembleia').dataDocumento===s.dataDocumento
          && s.fonte===e.referenciaRelacionada?.fonte,'sucessão inválida');
      } else exigir(l.emissaoEstado==='identidade-documentada' && l.sucessao===null,'estado de emissão inválido');
    }
    for(const l of fundo.relatos) {
      const r=l.eventos.referenciaRelacionada;
      if(r) exigir(codigos.has(r.codigo),'referência a título não cadastrado');
    }
  }
  return congelar(a);
}

/** Único serviço do endpoint e da página. Um acervo corrompido não fornece nem registros parciais. */
export function criarRepositorioEvidencias(dados) {
  let a;
  try { a=validarAcervo(dados); } catch { a=null; }
  const estado=(estado,status,extras={})=>({status,corpo:{estado,...extras}});
  const meta=()=>({versaoContrato:a.versaoContrato,versaoAcervo:a.versaoAcervo,origem:a.origem,conferidoEm:a.conferidoEm});
  function consulta(ticker, codigo, cnpjClasse) {
    if(!a) return estado('indisponivel',503);
    if(!tickerValido(ticker) || (codigo!==undefined && !codigoValido(codigo)) ||
      (cnpjClasse!==undefined && (typeof cnpjClasse!=='string'|| !/^[0-9A-Z]{12}\d{2}$/.test(cnpjClasse)))) return estado('entrada-invalida',400,meta());
    const f=a.fundos.find(f=>f.ticker===ticker && (cnpjClasse===undefined || f.cnpjClasse===cnpjClasse));
    if(!f) return estado('fora-escopo',404,meta());
    const fundo={ticker:f.ticker,cnpjClasse:f.cnpjClasse};
    if(codigo===undefined) return estado('documentado',200,{...meta(),fundo,relatos:f.relatos.map(({codigo,rotulo})=>({codigo,rotulo}))});
    const l=f.relatos.find(r=>r.codigo===codigo);
    if(!l) return estado('sem-registro',404,{...meta(),fundo,codigo});
    const ids=new Set([l.instrumento.fonte,l.instrumento.registro,l.instrumento.fiduciario,l.devedor.fonte,l.sucessao?.fonte,
      l.eventos.referenciaRelacionada?.fonte,...l.eventos.registros.map(e=>e.fonte),...l.observacoes.flatMap(o=>[o.fonte,o.fonteRessalva])].filter(Boolean));
    const fontes=Object.fromEntries([...ids].map(id=>[id,a.fontes[id]]));
    return estado('documentado',200,{...meta(),fundo,relato:l,fontes});
  }
  return Object.freeze({consulta});
}
