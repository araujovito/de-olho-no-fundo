// Catálogo de FIIs de papel, como caderno de cotações de jornal: um verbete por fundo, separado por fio, com a data
// do informe carimbada em cima dos números que vêm dele. A lista é a que a API serve (nenhum ticker aqui); busca,
// filtro e classificação vão na URL e funcionam sem JavaScript, e a seleção para o comparador é um formulário GET.
import Moldura, { ultimaColeta } from '../moldura';
import { direcaoDaPagina } from '../ousado/direcao.mjs';
import Aviso from '../componentes/Aviso';
import { consultar } from '../api.mjs';
import { metadados } from '../metadados.mjs';
import { catalogoPapel, paginaFundoPapel } from '../fundos-papel.mjs';
import { FILTROS_CATALOGO, ORDENS_CATALOGO, MAXIMO_COMPARADOS, competenciasDoGrupo } from '../papel-metricas.mjs';
import { PatrimonioDosFundos } from '../graficos/papel/PatrimonioDosFundos.mjs';
import { CabecalhoBoletim, Caderno, Carimbo, NaoDivulgado, Pontilhada, mensagemModo } from './pecas';
import { contagemDeFundos, fundosExibidos, patrimoniosDosFundos, recorteDaUrl, verbeteDoFundo } from './catalogo.mjs';
import SelecaoComparar from './selecao';

export const dynamic = 'force-dynamic';
export const metadata = metadados({ titulo: 'FIIs de papel', descricao: 'Catálogo de fundos imobiliários de papel acessíveis a investidores em geral, com informes oficiais, carteira declarada e a data de cada número.', caminho: '/fundos-papel', imagem: 'sobre' });

const FORMULARIO_COMPARAR = 'comparar-fundos';

function Verbete({ fundo, comDados }) {
  const v = verbeteDoFundo(fundo, comDados);
  return <li className="verbete">
    <div className="verbete-cab">
      <h3><a className="ticker" href={paginaFundoPapel(v.ticker)}>{v.ticker}</a></h3>
      {comDados && <label className="marcar"><input type="checkbox" name="fundos" value={v.ticker} />
        <span>Comparar<span className="so-leitor"> {v.ticker}</span></span></label>}
    </div>
    <p className="verbete-nome">{v.nome ?? <NaoDivulgado>{comDados ? 'nome não divulgado' : 'nome não confirmado'}</NaoDivulgado>}</p>
    {v.cnpj && <p className="verbete-cnpj">CNPJ <span className="mono-dado">{v.cnpj}</span></p>}
    {v.antigos.length > 0 && <p className="verbete-cnpj">Antes negociado como <span className="mono-dado">{v.antigos.join(', ')}</span></p>}
    {v.grupos ? v.grupos.map(g => <div className="verbete-grupo" key={g.tipo}>
      <p className="verbete-data"><Carimbo informe={g.informe} trimestral={g.tipo === 'trimestral'} /></p>
      {g.contestada && <p className="legenda">Fonte contestada; valores antigos preservados como declaração histórica, fora das classificações numéricas.</p>}
      <Pontilhada itens={g.itens} />
    </div>) : <p className="verbete-sem"><NaoDivulgado>informes não confirmados agora</NaoDivulgado></p>}
  </li>;
}

function Recorte({ recorte, comDados, exemplo }) {
  return <form action="/fundos-papel" method="get" className="tools recorte" role="search" aria-label="Recorte da lista de fundos">
    <div className="campo-busca"><label htmlFor="busca-papel">Buscar por ticker, nome ou CNPJ</label>
      <p className="dica" id="busca-papel-dica">CNPJ é o registro na Receita Federal. Vale também o ticker antigo do fundo.</p>
      <input id="busca-papel" name="busca" type="search" defaultValue={recorte.busca} placeholder={exemplo ? 'Ex.: ' + exemplo : undefined}
        maxLength={100} aria-describedby="busca-papel-dica" /></div>
    {comDados && <div><label htmlFor="filtro-papel">Mostrar</label>
      <select id="filtro-papel" name="filtro" defaultValue={recorte.filtro}>
        {Object.entries(FILTROS_CATALOGO).map(([valor, nome]) => <option key={valor} value={valor}>{nome}</option>)}</select></div>}
    {comDados && <div><label htmlFor="ordem-papel">Classificar por</label>
      <select id="ordem-papel" name="ordem" defaultValue={recorte.ordem}>
        {Object.entries(ORDENS_CATALOGO).map(([valor, nome]) => <option key={valor} value={valor}>{nome}</option>)}</select></div>}
    <button type="submit" className="botao">Aplicar</button>
    {recorte.recortado && <a className="limpar" href="/fundos-papel">Limpar recorte</a>}
  </form>;
}

function Patrimonio({ exibidos }) {
  const linhas = patrimoniosDosFundos(exibidos);
  const meses = competenciasDoGrupo(exibidos).mensal;
  const titulo = 'Patrimônio líquido dos fundos da lista';
  const fonte = <p className="linha-fonte">Fonte: informe mensal de cada fundo, no Portal de Dados Abertos da CVM.
    O arquivo, a versão e a data de coleta ficam na ficha do fundo.</p>;
  return <Caderno id="patrimonio" titulo="Tamanho dos fundos" lado={<span className="data-base">{meses.iguais ? 'mesmo mês em todos'
    : meses.datas.length > 1 ? 'meses diferentes' : meses.datas.length === 1 ? 'mesmo mês; ' + meses.ausentes + ' sem informe' : 'sem informe mensal'}</span>}>
    <p>Patrimônio líquido declarado no informe mensal, na ordem da lista acima. O comprimento da barra é o valor em reais.</p>
    {linhas.some(l => l.patrimonioLiquido !== null)
      ? <PatrimonioDosFundos fundos={linhas} titulo={titulo} mostrarTitulo={false} fonte={fonte} />
      : <Aviso>Nenhum fundo da lista tem patrimônio líquido em informe mensal importado. Sem o número, a figura não é desenhada.</Aviso>}
  </Caderno>;
}

export default async function FundosPapel({ searchParams }) {
  const parametros = (await searchParams) ?? {};
  const recorte = recorteDaUrl(parametros);
  // layout em avaliação (?direcao=z): o servidor marca o bloco, para valer também sem JavaScript
  const [{ modo, itens }, direcao] = await Promise.all([consultar('/api/fundos/papel').then(catalogoPapel), direcaoDaPagina(parametros)]);
  const comDados = modo === 'api';
  const exibidos = fundosExibidos(itens, recorte, comDados);
  const coleta = ultimaColeta(itens.map(f => f.mensal?.coletadoEm), itens.map(f => f.trimestral?.coletadoEm));
  return <Moldura pagina="fundos-papel" direcao={direcao} atualizacao={coleta}>
    <div className="papel catalogo">
      <CabecalhoBoletim expediente="Carteira Aberta · FIIs de papel" direita={coleta ? 'Coleta de ' + coleta : 'Coleta não confirmada'}
        titulo="FIIs de papel" subtitulo="Fundos de investimento imobiliário (FII) que aplicam em títulos de crédito"
        olho="Patrimônio, cotistas e carteira de cada fundo, como constam nos informes entregues à Comissão de Valores Mobiliários (CVM).">
        <p className="catalogo-abertura">O informe mensal, formulário entregue todo mês, traz o patrimônio líquido (PL) e o número de cotistas.
          O informe trimestral traz a carteira, linha a linha. São certificados de recebíveis imobiliários (CRI),
          certificados de recebíveis do agronegócio (CRA) e outros ativos.
          Os dois informes têm datas próprias: cada número abaixo fica sob a data do documento de onde saiu.</p>
        <p className="legenda aviso-legal">Projeto independente. Não é recomendação de investimento, avaliação de
          crédito ou garantia de pagamento. A lista não representa todos os fundos do mercado.</p>
        <p><strong><a href="/fundos-papel/devedores-declarados">Buscar devedores declarados</a></strong> · Identificações empresariais por código e mês.</p>
        <p><strong><a href="/fundos-papel/inventario">Inventário dos títulos declarados</a></strong> · Consulte códigos, valores e grupos nos relatórios cobertos.</p>
        <p><strong><a href="/fundos-papel/raio-x">Raio-X por código do título</a></strong> · Consulte posições documentadas de diferentes fundos.</p>
        <p><strong><a href="/fundos-papel/ranking">Descobrir a composição das carteiras de crédito</a></strong> · Compare o que os fundos informaram para a mesma data.</p>
        <p className="aviso"><strong><a href="/atualizacao-fontes">Atualização das fontes</a></strong> · Consulte os períodos de referência, as datas de coleta e as lacunas dos documentos oficiais.</p>
      </CabecalhoBoletim>

      <Caderno id="fundos" titulo="Caderno de fundos" lado={<span className="data-base">{contagemDeFundos(exibidos.length, itens.length)}</span>}>
        {!comDados && <Aviso>{mensagemModo(modo)} A lista abaixo é o cadastro conferido pelo projeto, sem os números dos informes.</Aviso>}
        {itens.length === 0
          ? <Aviso>A API não listou nenhum fundo de papel agora. Nenhum fundo foi presumido.</Aviso>
          : <>
            <Recorte recorte={recorte} comDados={comDados} exemplo={itens[0]?.ticker} />
            {exibidos.length === 0
              ? <Aviso>Nenhum fundo corresponde a este recorte. <a href="/fundos-papel">Limpar recorte</a>.</Aviso>
              : comDados ? <form id={FORMULARIO_COMPARAR} action="/fundos-papel/comparar" method="get" aria-label="Fundos para comparar">
                <ul className="verbetes">{exibidos.map(f => <Verbete key={f.ticker} fundo={f} comDados />)}</ul>
                <SelecaoComparar formulario={FORMULARIO_COMPARAR} maximo={MAXIMO_COMPARADOS} />
              </form> : <ul className="verbetes">{exibidos.map(f => <Verbete key={f.ticker} fundo={f} comDados={false} />)}</ul>}
          </>}
        {comDados && exibidos.length > 0 && <p className="nota-rodape">A soma das posições é o total das linhas do informe trimestral, não o patrimônio líquido.
          A fonte, a versão e o arquivo de cada informe ficam na ficha do fundo.</p>}
      </Caderno>

      {comDados && exibidos.length > 0 && <Patrimonio exibidos={exibidos} />}

      <Caderno id="outros" titulo="Fora deste caderno">
        <p>O Carteira Aberta começou por um fundo do agronegócio, que tem páginas próprias.</p>
        <p><a href="/">Consultar RURA11 (Fiagro, fundo do agronegócio)</a></p>
      </Caderno>
    </div>
  </Moldura>;
}
