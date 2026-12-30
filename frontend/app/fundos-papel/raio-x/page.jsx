import Moldura from '../../moldura';
import Aviso from '../../componentes/Aviso';
import { dataCurta, competencia, numeroFixo } from '../../componentes/formato.mjs';
import { metadados } from '../../metadados.mjs';
import { direcaoDaPagina } from '../../ousado/direcao.mjs';
import { CabecalhoBoletim, Caderno, Pontilhada } from '../pecas';
import { raioX, urlDocumento } from '../raio-x.mjs';

export const dynamic='force-dynamic';
export const metadata=metadados({titulo:'Raio-X documental dos títulos de crédito',descricao:'Consulte o mesmo título em fundos diferentes, com valores próprios e documentos.',caminho:'/fundos-papel/raio-x',imagem:'sobre'});
function Fonte({f}){
 return <p className="linha-fonte"><a href={urlDocumento(f)}>Documento oficial de {f.ticker}, página {f.pagina}, {f.tipo==='nota-explicativa'?'nota':'linha'} {f.localizador}</a></p>;
}
const estados={'devedor-documentado':'Devedor do crédito imobiliário documentado','identificacao-gerencial':'Identificação gerencial; identidade jurídica não confirmada','nao-verificado':'Identidade jurídica não verificada'};
export default async function RaioX({searchParams}){
 const params=(await searchParams)??{}, lista=raioX.consulta(), direcao=await direcaoDaPagina(params);
 const selecionado=params.codigo===undefined?'23H1250138':typeof params.codigo==='string'?params.codigo.trim().toUpperCase():params.codigo;
 const consulta=raioX.consulta(selecionado), r=consulta.corpo;
 return <Moldura pagina="fundos-papel" direcao={direcao}><div className="papel catalogo">
 <CabecalhoBoletim expediente={<><a href="/fundos-papel">Fundos de investimento imobiliário (FIIs) de papel</a> · acervo documental</>} titulo="Raio-X de crédito" subtitulo="Um título, posições independentes" olho="Procure pelo código exato e veja quais fundos têm posições documentadas neste recorte.">
 <p>Um certificado de recebíveis imobiliários (CRI) é um título de dívida. Um código pode aparecer em vários fundos. Cada carteira tem seu próprio valor e percentual.</p>
 <p>Nome semelhante não prova que dois títulos sejam iguais. A securitizadora é a empresa que emite o título. Emissor, devedor e rótulo do relatório têm papéis distintos.</p>
 <p>São exemplos históricos conferidos manualmente, não uma carteira vigente. Não é classificação de risco, recomendação ou prova de pagamento.</p>
 {lista.status===200&&<p className="linha-fonte">Acervo manual v{lista.corpo.versaoAcervo}. Conferido em {dataCurta(lista.corpo.conferidoEm)}.</p>}
 </CabecalhoBoletim>
 <Caderno id="consulta" titulo="Consultar um título">
 {lista.status!==200?<Aviso>Acervo indisponível. Não exibimos dados de versões anteriores como substituto.</Aviso>:<>
 <form action="/fundos-papel/raio-x#posicoes" method="get" className="tools recorte" aria-label="Consultar código do título">
 {params.direcao==='z'&&<input type="hidden" name="direcao" value="z"/>}
 <div><label htmlFor="raio-x-codigo">Código do título</label><input id="raio-x-codigo" name="codigo" defaultValue={typeof selecionado==='string'?selecionado:''} maxLength={10}/></div><button className="botao" type="submit">Consultar</button>
 </form>
 <ul className="raio-x-codigos">{lista.corpo.codigos.map(c=><li key={c}><a href={'/fundos-papel/raio-x?codigo='+c+(params.direcao==='z'?'&direcao=z':'')+'#posicoes'}>{c}</a></li>)}</ul>
 </>}
 </Caderno>
 <Caderno id="posicoes" titulo={r.estado==='documentado'?r.codigo+' — posições documentadas':'Resultado da consulta'}>
 {r.estado!=='documentado'?<Aviso>{r.estado==='indisponivel'?'Acervo indisponível.':r.estado==='entrada-invalida'?'Informe um único código de 10 letras ou algarismos.':'Nenhuma posição documentada neste recorte.'} Isso não prova ausência da carteira ou falta de eventos.</Aviso>:<>
 <p>{r.posicoes.length} {r.posicoes.length===1?'fundo com posição documentada':'fundos com posições documentadas'} neste recorte. Não somamos percentuais nem calculamos quanto o investidor tem aplicado.</p>
 {r.posicoes.map(p=><section key={p.cnpjClasse} className="papel-cartao"><h3><a href={'/fundos-papel/'+p.ticker}>{p.ticker}</a></h3>
 <p>Cadastro Nacional da Pessoa Jurídica (CNPJ) da classe: {p.cnpjClasse}</p>
 <h4>Posições e nomes nas fontes</h4>
 {p.observacoes.map(o=><div key={o.fonte.tipo+o.fonte.periodo}>
 <Pontilhada itens={[{rotulo:o.unidade==='BRL_MIL'?'Valor em '+dataCurta(o.fonte.periodo):'Valor marcado a mercado em '+competencia(o.fonte.periodo),valor:'R$ '+numeroFixo(o.unidade==='BRL_MIL'?o.valor*1000:o.valor,o.unidade==='BRL_MIL'?0:1)+(o.unidade==='BRL_MILHOES'?' milhões':'')},{rotulo:'Rótulo na fonte',valor:o.rotulo},{rotulo:'Emissor na fonte',valor:o.emissor},...(o.percentual===null?[]:[{rotulo:'Percentual da carteira conforme gestor',valor:numeroFixo(o.percentual,1)+'%'}])]} />
 <Fonte f={o.fonte}/></div>)}
 <h4>Identidade e obrigação</h4>
 <Pontilhada itens={[{rotulo:'Emissão / série',valor:p.instrumento.emissao},{rotulo:'Emissão em',valor:dataCurta(p.instrumento.emitidoEm)},{rotulo:'Vencimento previsto',valor:dataCurta(p.instrumento.vencimento)},{rotulo:'Identificação',valor:estados[p.devedor.estado]},{rotulo:'Nome associado',valor:p.devedor.nome,ausente:'não confirmado'}]}/>
 <Fonte f={p.instrumento.fonte}/><p>{p.devedor.descricao}</p>
 {p.devedor.fonte&&<Fonte f={p.devedor.fonte}/>}
 <p>Não inferimos liquidação, compras, vendas, inadimplência ou mudança de garantias pela diferença de valores.</p>
 </section>)}
 </>}
 <p>Os percentuais usam o conceito de carteira de cada gestor. Não foram recalculados sobre o patrimônio líquido. Ausência de registro não significa posição zero.</p>
 </Caderno>
 <Caderno id="limites" titulo="Continue a investigação"><p><a href="/fundos-papel/KNCR11/rastreio">Rastreio detalhado dos dois títulos de JHSF no KNCR11</a> · <a href="/fundos-papel/ranking">Descobrir carteiras por composição</a></p><p>Este recorte não substitui os documentos de emissão nem cobre todos os títulos. A busca por nome jurídico e o histórico de eventos ainda estão em ampliação.</p><p><a href="/fundos-papel/inventario">Consultar o inventário mais amplo de títulos declarados</a> · <a href="/fundos-papel/devedores-declarados">Buscar devedores declarados</a></p></Caderno>
 </div></Moldura>;
}
