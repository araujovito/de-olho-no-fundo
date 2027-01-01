import Moldura from '../../moldura';
import Aviso from '../../componentes/Aviso';
import { numeroFixo, dataCurta } from '../../componentes/formato.mjs';
import { metadados } from '../../metadados.mjs';
import {direcaoDaPagina} from '../../ousado/direcao.mjs';
import {CabecalhoBoletim,Caderno,Pontilhada} from '../pecas';
import {buscaDevedores,FONTE,normalizarCnpjBusca,formatarCnpjBusca} from '../devedores-cvm.mjs';

export const dynamic='force-dynamic';
export const metadata=metadados({titulo:'Identificação de devedores declarados nos créditos',descricao:'Busca exata por código ou número de registro empresarial na mesma competência, com posições por fundo.',caminho:'/fundos-papel/devedores-declarados',imagem:'sobre'});
const rota='/fundos-papel/devedores-declarados';
const estados={CNPJ_unico:'Um número de registro empresarial válido declarado',CNPJ_multiplos:'Mais de um número empresarial declarado; não dividimos posições',sem_CNPJ_devedor_valido:'Classe localizada, sem número empresarial válido no campo devedor',sem_match:'Classe não localizada no arquivo deste mês',conflito:'Mais de uma classe possível: associação suspensa',duplicado_mesmo_id:'Registros de classe divergentes: associação suspensa'};
const denom={PL:'patrimônio líquido',ATIVO_TOTAL:'ativo total conforme gestor',CARTEIRA_CONFORME_GESTOR:'carteira conforme gestor'};
const metodo={MTM:'Valor marcado a mercado',NAO_ESPECIFICADO:'Valor declarado; método não especificado',VOLUME_DECLARADO:'Volume declarado',VALOR_MERCADO_DECLARADO:'Valor de mercado declarado'};
const mes=m=>m==='2026-10'?'Outubro/2026':'Novembro/2026';
function Cnpj({valor}){return <span className="numero">{formatarCnpjBusca(valor)}</span>}
function Seletor({id,m}){return <div><label htmlFor={id}>Mês da posição</label><select id={id} name="periodo" defaultValue={typeof m==='string'?m:'2026-11'}><option value="2026-11">Novembro/2026</option><option value="2026-10">Outubro/2026</option></select></div>}
export default async function DevedoresDeclarados({searchParams}){
 const q=(await searchParams)??{},direcao=await direcaoDaPagina(q);
 const m=q.periodo??'2026-11', inicial=q.codigo===undefined&&q.cnpj===undefined;
 const c=inicial?'23H1250138':typeof q.codigo==='string'?q.codigo.trim().toUpperCase():q.codigo;
 const id=q.cnpj===undefined?undefined:normalizarCnpjBusca(q.cnpj);
 const r=buscaDevedores.consulta({m,c,cnpj:id}),d=r.corpo;
 return <Moldura pagina="fundos-papel" direcao={direcao}><div className="papel catalogo">
 <CabecalhoBoletim expediente={<><a href="/fundos-papel">Fundos de investimento imobiliário (FIIs) de papel</a> · identificação declarada</>} titulo="Quem aparece como devedor?" subtitulo="Busca por código ou empresa" olho="Uma primeira ligação entre o título e a identificação de devedor declarada à Comissão de Valores Mobiliários (CVM).">
 <p>Um certificado de recebíveis imobiliários (CRI) é um título de dívida. A securitizadora é a empresa que emite o título, não necessariamente a devedora.</p>
 <p>Buscamos o Cadastro Nacional da Pessoa Jurídica (CNPJ) no campo devedor e o código exato no mesmo mês. Aceitamos o formato numérico ou alfanumérico válido, sem afirmar que o recorte contenha ambos. Não buscamos pessoas físicas nem nomes aproximados.</p>
 <p>Trata-se de declaração da emissora. Não confirma identidade jurídico-contratual, obrigação atual, adimplência ou perda. Não usamos o identificador da emissora como substituto.</p>
 <p>A pesquisa cobre 748 pares de código e mês do inventário de nove fundos. Novembro ainda pode ter informes ausentes. Nenhuma posição foi transportada de outro mês.</p>
 <p><a href="/fundos-papel/inventario">Ver inventário de títulos declarados</a> · <a href="/fundos-papel/raio-x">Ver investigação documental</a>.</p>
 </CabecalhoBoletim>
 <Caderno id="buscar" titulo="Escolha uma pesquisa">
 <form action={rota+'#vinculos'} method="get" className="tools recorte" aria-label="Pesquisar código e mês">
 {q.direcao==='z'&&<input type="hidden" name="direcao" value="z"/>}
 <Seletor id="devedor-mes-codigo" m={m}/><div><label htmlFor="devedor-codigo">Código exato do título</label><input id="devedor-codigo" name="codigo" maxLength={10} defaultValue={typeof c==='string'?c:''} required/></div><button type="submit" className="botao">Buscar código</button>
 </form>
 <form action={rota+'#vinculos'} method="get" className="tools recorte" aria-label="Pesquisar CNPJ e mês">
 {q.direcao==='z'&&<input type="hidden" name="direcao" value="z"/>}
 <Seletor id="devedor-mes-cnpj" m={m}/><div><label htmlFor="devedor-cnpj">CNPJ da entidade declarada</label><input id="devedor-cnpj" name="cnpj" maxLength={18} defaultValue={typeof id==='string'?formatarCnpjBusca(id):typeof q.cnpj==='string'?q.cnpj:''} required/></div><button type="submit" className="botao">Buscar CNPJ</button>
 </form>
 <p><a className="rastreio-link" href={rota+'?periodo=2026-11&cnpj=49152919000190#vinculos'}>Exemplo: OPQ, novembro/2026</a></p>
 </Caderno>
 <Caderno id="vinculos" titulo="Identificação na fonte oficial">
 {r.status!==200?<Aviso>{r.status===503?'Recorte indisponível. Nenhuma versão anterior substitui o acervo.':'Informe um mês e um código exato ou CNPJ válido.'}</Aviso>:d.estado==='sem-registro'?<Aviso>Nenhuma ligação encontrada neste recorte e mês. Isso não significa ausência de dívida, posição ou evento de crédito.</Aviso>:<>
 <p>{d.vinculos.length} {d.vinculos.length===1?'par de código e mês':'pares de código e mês'} encontrados. {mes(m)}.</p>
 {d.vinculos.map(v=><section className="papel-cartao" key={v.codigo}><h3>{v.codigo}</h3><p><strong>{estados[v.estado]}.</strong></p>
 {v.devedoresDeclarados.length>0&&<ul>{v.devedoresDeclarados.map(de=><li key={de.cnpj}><Cnpj valor={de.cnpj}/>{de.identidadeDocumentada&&<> · {de.identidadeDocumentada.nome}. <a className="rastreio-link" href={de.identidadeDocumentada.fonte}>Documento de identificação</a><p>{de.identidadeDocumentada.limite}</p></>}</li>)}</ul>}
 {v.documentos.length>0&&<details><summary>Identificação da emissão e versão do informe</summary>{v.documentos.map((doc,i)=><div key={i}><Pontilhada itens={[{rotulo:'Registro da emissora (não é o devedor)',valor:<Cnpj valor={doc.cnpjEmissora}/>},{rotulo:'Identificador do certificado',valor:doc.identificadorCertificado},{rotulo:'Identificador informado da classe',valor:doc.identificadorClasse},{rotulo:'Versão do informe',valor:doc.versao},{rotulo:'Série / classe',valor:doc.serie+' / '+doc.classe},{rotulo:'Entrega',valor:dataCurta(doc.entregueEm)}]}/></div>)}</details>}
 <p>Não reproduzimos percentuais declarados do lastro porque a escala não foi confirmada. A fonte não estabelece a parcela da posição do fundo devida por cada entidade.</p>
 <p className="linha-fonte"><a className="rastreio-link" href={FONTE.dataset}>Fonte CVM, informe mensal de CRI</a> · {mes(v.periodo)}.</p></section>)}
 </>}
 </Caderno>
 <Caderno id="posicoes" titulo="Posições dos fundos no mesmo mês">
 {r.status===200&&d.posicoes.length>0?<><p>{d.posicoes.length} linhas encontradas no inventário gerencial. Os valores são próprios de cada fundo, não saldo devedor do certificado. Não somamos valores nem percentuais.</p>
 <ol className="ranking-linhas">{d.posicoes.map(l=><li key={l.ticker+'/'+l.periodo+'/'+l.linha}><strong>{l.ticker} — {l.rotulo}</strong><span>{l.codigo??l.codigoOriginal}</span>{l.codigosDeclarados.length>1&&<small>Grupo inteiro; não repartimos valores pelos códigos.</small>}
 <strong>{l.valor===null?'Valor não divulgado':'R$ '+numeroFixo(l.valor,l.unidade==='BRL'?0:l.fracaoOriginal!==null?6:l.ticker==='MXRF11'?2:1)+(l.unidade==='BRL_MILHOES'?' milhões':'')} · {numeroFixo(l.percentual,l.fracaoOriginal!==null?4:['IRIM11','MXRF11'].includes(l.ticker)?2:1)}%</strong>
 <small>{l.metodo?metodo[l.metodo]+' · ':''}Percentual de {denom[l.denominador]}. {mes(l.periodo)}.</small>
 <small><a className="rastreio-link" href={l.fonteValor.url}>Fonte da linha {l.fonteValor.localizador.linhaPlanilha??l.fonteValor.localizador.linhaImpressa??l.fonteValor.localizador.ordemPagina}</a> · <a className="rastreio-link" href={'/fundos-papel/inventario?ticker='+l.ticker+'&periodo='+l.periodo+'&codigo='+l.codigosConsultados[0]}>Ver posição no inventário</a></small></li>)}</ol></>:<p>Não há posições para mostrar neste resultado.</p>}
 </Caderno>
 <Caderno id="fonte" titulo="Fonte e limites">
 <p>Dados derivados dos informes mensais de CRI, formulários entregues todo mês à CVM. Arquivo de 2026, corte da pesquisa em 30/12/2026. A licença dos dados é separada da licença do código.</p>
 <p><a className="rastreio-link" href={FONTE.url}>Arquivo oficial CVM</a> · <a className="rastreio-link" href={FONTE.urlLicenca}>Licença Open Database (ODbL 1.0)</a></p>
 {r.status!==503&&<p><a className="rastreio-link" href="/api/devedores-declarados/exportar">Baixar recorte CVM (JSON, 748 pares, ODbL 1.0)</a>. Inclui documentos e estados declarados, sem dados de posição dos fundos, valores ou relatórios de gestores.</p>}
 <details><summary>Identificador do arquivo</summary><p className="mono">{FONTE.sha256}</p></details>
 <p>Linhas sem código e grupos sem lista individual não permitem identificar todas as entidades. Um conflito documental bloqueia a associação, mesmo se houver uma indicação aproximada.</p>
 </Caderno></div></Moldura>;
}
