import Moldura from '../../moldura';
import Aviso from '../../componentes/Aviso';
import { numeroFixo } from '../../componentes/formato.mjs';
import { metadados } from '../../metadados.mjs';
import {direcaoDaPagina} from '../../ousado/direcao.mjs';
import {CabecalhoBoletim,Caderno,Pontilhada} from '../pecas';
import {inventarioV2} from '../inventario-cri-v2.mjs';

export const dynamic='force-dynamic';
export const metadata=metadados({titulo:'Inventário de créditos declarados pelos fundos',descricao:'Todos os certificados de recebíveis imobiliários listados nos relatórios cobertos, com código, fonte e posição declarada.',caminho:'/fundos-papel/inventario',imagem:'sobre'});
const metodo={MTM:'Valor marcado a mercado',NAO_ESPECIFICADO:'Valor declarado; método não especificado',VOLUME_DECLARADO:'Volume declarado',VALOR_MERCADO_DECLARADO:'Valor de mercado declarado'};
const denom={PL:'patrimônio líquido',ATIVO_TOTAL:'ativo total conforme gestor',CARTEIRA_CONFORME_GESTOR:'carteira conforme gestor'};
function Local({f,rotulo}){
 const l=f.localizador;
 return <a className="rastreio-link" href={f.url}>{rotulo} · {l.linhaPlanilha!==null&&l.linhaPlanilha!==undefined?'aba Carteira, célula '+l.celula:'página '+l.pagina+(l.linhaImpressa?' linha '+l.linhaImpressa:l.ordemPagina?' posição '+l.ordemPagina+' da página':'')}</a>;
}
const rota='/fundos-papel/inventario', tamanho=30;
const nome={'codigo-declarado':'Código declarado','multiplos':'Múltiplos (agrupamento sem lista por título)','nao-informado':'Código não informado'};
export default async function Inventario({searchParams}){
 const q=(await searchParams)??{},direcao=await direcaoDaPagina(q);
 const ticker=q.ticker===''?undefined:q.ticker,c=q.codigo===''?undefined:typeof q.codigo==='string'?q.codigo.trim().toUpperCase():q.codigo,identificacao=q.identificacao===''?undefined:q.identificacao;
 const periodo=q.periodo===''?undefined:q.periodo;
 const r=inventarioV2.consulta({ticker,c,identificacao,periodo}), d=r.corpo, cobertura=inventarioV2.consulta().corpo.cobertura??[];
 const total=d.linhas?.length??0, paginas=Math.ceil(total/tamanho);
 const pagina=q.pagina===undefined?1:typeof q.pagina==='string'&&/^\d+$/.test(q.pagina)?Number(q.pagina):NaN;
 const paginaValida=Number.isSafeInteger(pagina)&&pagina>=1&&pagina<=Math.max(1,paginas);
 const url=(n)=>{const p=new URLSearchParams();for(const [k,v] of Object.entries({ticker,codigo:c,identificacao,periodo,direcao:q.direcao==='z'?'z':undefined,pagina:String(n)}))if(typeof v==='string'&&v)p.set(k,v);return rota+'?'+p+'#resultados'};
 return <Moldura pagina="fundos-papel" direcao={direcao}><div className="papel catalogo">
 <CabecalhoBoletim expediente={<><a href="/fundos-papel">Fundos de investimento imobiliário (FIIs) de papel</a> · inventário de créditos</>} titulo="Quais títulos o fundo declarou?" subtitulo="Relatórios de outubro e novembro de 2026" olho="Todos os certificados de recebíveis imobiliários (CRI) listados nos relatórios cobertos, com a linha de origem.">
 <p>Relatório gerencial: relatório mensal da gestora. Valor e percentual reproduzem os campos declarados em cada fonte. Não são valores atuais nem pagamentos.</p>
 <p>A securitizadora é a empresa que emite o título. O rótulo original da linha não identifica necessariamente a pessoa jurídica devedora.</p>
 <p>Alguns grupos não revelam cada código. Outros informam vários códigos para um saldo conjunto. Não dividimos o saldo dos grupos. Outros tipos de investimento ficaram fora desta lista.</p>
 <p>A data-base (dia a que os números se referem) ou o mês de referência vêm de cada documento. Não comparamos outubro com novembro como se fossem iguais. O recorte não substitui a carteira declarada trimestral nem prova atraso ou perda. <a href="/fundos-papel/ranking">Ver composição trimestral</a> · <a href="/fundos-papel/raio-x">Ver investigação documental</a> · <a href="/fundos-papel/devedores-declarados">Buscar devedores declarados</a>.</p>
 </CabecalhoBoletim>
 <Caderno id="cobertura" titulo="Cobertura destas fontes">
 {cobertura.length?cobertura.map(f=><div key={f.ticker}><h3><a className="rastreio-link" href={'/fundos-papel/'+f.ticker}>{f.ticker}</a></h3><p>Cadastro Nacional da Pessoa Jurídica (CNPJ) da classe: {f.cnpjClasse}</p><Pontilhada itens={[{rotulo:'Linhas de CRI',valor:f.totalLinhas},{rotulo:'Linhas com código declarado',valor:f.codigosDeclarados},{rotulo:'Linhas agrupadas',valor:f.multiplos},{rotulo:'Outras linhas sem código informado',valor:f.semCodigo}]}/><p>Mês da posição declarada: {f.periodo==='2026-10'?'outubro/2026':'novembro/2026'}.</p><p className="linha-fonte">Fonte: {f.documento?'documento '+f.documento:<a className="rastreio-link" href={f.url}>arquivo oficial do gestor</a>}{f.paginas.length?', páginas '+f.paginas.join(', '):', planilha de fundamentos'}.</p>{f.ressalvas.map((t,i)=><p key={i}>{t}</p>)}</div>):<Aviso>Inventário indisponível. Nenhuma amostra ou versão anterior substitui o acervo.</Aviso>}
 <p>Contamos linhas, não títulos únicos ou devedores. O código declarado não prova a identidade do devedor. Fundos fora deste recorte ainda precisam de conferência.</p>
 </Caderno>
 <Caderno id="resultados" titulo="Consultar linhas declaradas">
 <form action={rota+'#resultados'} method="get" className="tools recorte" aria-label="Filtrar créditos declarados">
 {q.direcao==='z'&&<input type="hidden" name="direcao" value="z"/>}
 <div><label htmlFor="inventario-fundo">Fundo</label><select id="inventario-fundo" name="ticker" defaultValue={typeof ticker==='string'?ticker:''}><option value="">Todos do recorte</option>{cobertura.map(f=><option key={f.ticker} value={f.ticker}>{f.ticker}</option>)}</select></div>
 <div><label htmlFor="inventario-periodo">Mês da posição</label><select id="inventario-periodo" name="periodo" defaultValue={typeof periodo==='string'?periodo:''}><option value="">Todos os meses cobertos</option><option value="2026-11">Novembro/2026</option><option value="2026-10">Outubro/2026</option></select></div>
 <div><label htmlFor="inventario-codigo">Código exato do título</label><input id="inventario-codigo" name="codigo" maxLength={10} defaultValue={typeof c==='string'?c:''}/></div>
 <div><label htmlFor="inventario-identificacao">Identificação</label><select id="inventario-identificacao" name="identificacao" defaultValue={typeof identificacao==='string'?identificacao:''}><option value="">Todas</option>{Object.entries(nome).map(([k,v])=><option key={k} value={k}>{v}</option>)}</select></div>
 <button type="submit" className="botao">Consultar</button></form>
 {r.status!==200||!paginaValida?<Aviso>{r.status===503?'Acervo indisponível.':r.status===404?'Fundo fora deste recorte.':'Filtro ou página inválida.'} Nenhum valor anterior foi usado como substituto.</Aviso>:<>
 {d.referenciasSemLinha?.map(ref=><Aviso key={ref.ticker}>{ref.ticker}: código {ref.codigo} citado no relatório de outubro, sem linha de posição declarada. <a className="rastreio-link" href={ref.fonte}>Consultar o documento</a>.</Aviso>)}
 <p>{total} {total===1?'linha declarada':'linhas declaradas'} neste resultado.{total>0&&' Página '+pagina+' de '+paginas+'.'}</p>
 {total===0?<Aviso>Nenhuma linha encontrada neste recorte. Isso não prova ausência de posição ou falta de eventos.</Aviso>:<>
 <ol className="ranking-linhas" start={(pagina-1)*tamanho+1}>{d.linhas.slice((pagina-1)*tamanho,pagina*tamanho).map(l=><li key={l.ticker+'-'+l.linha}>
 <strong>{l.ticker} — {l.codigo??(l.codigosDeclarados.length>1?'Grupo '+l.codigoOriginal:nome[l.identificacao])}</strong><span>{l.rotulo}</span><span>Emissor informado: {l.emissor??'não divulgado'}</span>
 {l.devedorGerencial&&<small>Identificação no relatório, não identidade jurídica: {l.devedorGerencial}</small>}
 {l.codigosDeclarados.length>1&&<small>Valor e percentual do grupo inteiro, não de cada código.</small>}
 {l.statusGerencial&&<small>Estado declarado pelo gestor naquele mês: {l.statusGerencial}. Não verificado de forma independente.</small>}
 <strong>{l.valor===null?'Valor não divulgado':'R$ '+numeroFixo(l.valor,l.unidade==='BRL'?0:l.fracaoOriginal!==null?6:l.ticker==='MXRF11'?2:1)+(l.unidade==='BRL_MILHOES'?' milhões':'')} · {numeroFixo(l.percentual,l.fracaoOriginal!==null?4:['IRIM11','MXRF11'].includes(l.ticker)?2:1)}%</strong>
 <small>{l.metodo?metodo[l.metodo]+' · ':''}Percentual de {denom[l.denominador]}. {l.periodo==='2026-10'?'Outubro/2026.':'Novembro/2026.'}{l.fracaoOriginal!==null?' Exibição arredondada; precisão declarada no retorno da consulta.':''}</small>
 <small><Local f={l.fonteValor} rotulo="Fonte da linha"/>{JSON.stringify(l.fonteValor)!==JSON.stringify(l.fontePercentual)&&<> · <Local f={l.fontePercentual} rotulo="Fonte do percentual"/></>} · {l.evidencia?<a className="rastreio-link" href={l.evidencia.url}>Ver evidências documentais deste título em {l.ticker}</a>:'Identidade jurídica e eventos ainda não verificados neste inventário.'}</small>
 </li>)}</ol>
 <p>{pagina>1&&<a className="rastreio-link" href={url(pagina-1)}>Página anterior</a>}{pagina>1&&pagina<paginas&&' · '}{pagina<paginas&&<a className="rastreio-link" href={url(pagina+1)}>Próxima página</a>}</p>
 </>}
 </>}
 </Caderno></div></Moldura>;
}
