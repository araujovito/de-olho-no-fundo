// As duas seções ALINHADAS do comparador de FIIs de papel: carteiras na mesma data-base e resultado e distribuição no
// mesmo mês. Cada uma tem um formulário GET (funciona sem JavaScript, preserva os fundos escolhidos) e só desenha o
// que o backend respondeu para aquela data ou aquele mês; a conferência está em ../comparar-alinhado.mjs.
// Nenhum fundo é citado aqui, não há ordem de mérito e fundo sem número fica com o motivo por extenso.
import Aviso from '../../componentes/Aviso';
import { competencia as mesCurto, dataCurta } from '../../componentes/formato.mjs';
import { numero } from '../../graficos/base.mjs';
import { EstadoSemDados } from '../../componentes/papel/comum.mjs';
import { dia, porcento, reais, reaisPorCota } from '../../componentes/papel/fontes.mjs';
import { paginaFundoPapel } from '../../fundos-papel.mjs';
import { Caderno, NaoDivulgado } from '../pecas';
import { barrasDaDataBase, enumerar, linhasDaCarteira, rotuloDaData, textosDaConsulta, textosDoMes } from '../comparar-alinhado.mjs';
import { CompararBarras } from '../../graficos/papel/CompararBarras.mjs';

const ROTA = '/fundos-papel/comparar';
const Ticker = ({ t }) => <a className="ticker" href={paginaFundoPapel(t)}>{t}</a>;

/**
 * Formulário GET de uma escolha (data ou mês). Os fundos e a outra escolha vão em campos ocultos, para o endereço
 * continuar completo. Sem opções conhecidas, vira um campo de texto com o formato pedido.
 */
function Escolha({ ancora, nome, rotulo, opcoes, atual, escolhidos, outro, botao, formato, exemplo }) {
  const id = 'escolha-' + nome;
  const lista = atual && !opcoes.some(o => o.valor === atual) ? [{ valor: atual, texto: formato(atual) + ' · fora da lista' }, ...opcoes] : opcoes;
  return <form action={ROTA + '#' + ancora} method="get" className="comparar-escolha">
    {escolhidos.map(t => <input key={t} type="hidden" name="fundos" value={t} />)}
    {outro?.valor && <input type="hidden" name={outro.nome} value={outro.valor} />}
    <div className="campo"><label htmlFor={id}>{rotulo}</label>
      {lista.length > 0
        ? <select id={id} name={nome} defaultValue={atual ?? ''}>
          <option value="">Escolha na lista</option>
          {lista.map(o => <option key={o.valor} value={o.valor}>{o.texto}</option>)}</select>
        : <input id={id} name={nome} type="text" defaultValue={atual ?? ''} placeholder={exemplo} maxLength={10} autoComplete="off" />}</div>
    <button type="submit" className="botao">{botao}</button>
  </form>;
}

const Estado = ({ textos, estado, children }) => <EstadoSemDados estado={estado} textos={textos}>{children}</EstadoSemDados>;

/** Lista "fundo: o que a API diz", para os estados em que não há números lado a lado. */
function Fatos({ itens }) {
  return <ul className="comparar-fatos">{itens.map(i => <li key={i.ticker}><Ticker t={i.ticker} /><span>{i.texto}{i.extra}</span></li>)}</ul>;
}

function InformeDaData({ fundo }) {
  const i = fundo.informe;
  if (!i) return <span className="carimbo carimbo-ausente">Sem informe nesta data</span>;
  return <>
    <span className="carimbo">Carteira {dataCurta(i.dataReferencia)} · v{i.versao}</span>
    {i.dataEntrega && <small>Entregue em {dataCurta(i.dataEntrega)}</small>}
    {i.url ? <small><a href={i.url}>arquivo na CVM<span className="so-leitor">: informe trimestral de {fundo.ticker}</span></a></small>
      : <small><NaoDivulgado>endereço do arquivo não confirmado</NaoDivulgado></small>}
  </>;
}

function TabelaDaData({ r }) {
  const linhas = linhasDaCarteira(r);
  return <div className="table-wrap comparar-tabela" tabIndex={0} role="region" aria-label={'Carteiras em ' + dataCurta(r.data) + ': métricas por fundo'}>
    <table>
      <caption className="so-leitor">Carteiras declaradas em {dataCurta(r.data)}: uma coluna por fundo, em ordem alfabética</caption>
      <thead><tr><th scope="col" className="fixa">Métrica</th>
        {r.fundos.map(f => <th scope="col" key={f.ticker} className="numero"><Ticker t={f.ticker} /></th>)}</tr></thead>
      <tbody>
        <tr className="linha-data"><th scope="row" className="fixa">Informe da data</th>
          {r.fundos.map(f => <td key={f.ticker} className="numero"><InformeDaData fundo={f} /></td>)}</tr>
        {linhas.map(l => <tr key={l.chave}>
          <th scope="row" className="fixa">{l.rotulo}<small>{l.nota}</small></th>
          {l.celulas.map(c => <td key={c.ticker} className="numero">
            {c.estado === 'valor' ? c.texto : <NaoDivulgado>{c.texto}</NaoDivulgado>}{c.detalhe && <small>{c.detalhe}</small>}</td>)}
        </tr>)}
        <tr><th scope="row" className="fixa">O que a fonte dos dados aponta</th>
          {r.fundos.map(f => <td key={f.ticker} className="prosa">{f.lacunas.length
            ? f.lacunas.map(l => <span key={l.codigo}>{l.frase}</span>) : <span>nenhuma lacuna apontada</span>}</td>)}</tr>
      </tbody>
    </table>
  </div>;
}

/**
 * Seção "Carteiras na mesma data-base".
 * datas: datasDosFundos(); data: { valor, recusado } de dataDaUrl(); r: validarComparacaoCarteira() ou null quando a
 * comparação não foi pedida; mes: o mês escolhido na outra seção (para o formulário preservar).
 */
export function CarteirasNaMesmaData({ escolhidos, datas, data, r, mes }) {
  const comTodos = datas.opcoes.filter(o => o.todos);
  const semLista = datas.fundos.filter(f => ['erro-consulta', 'sem-api', 'invalido'].includes(f.estado)).map(f => f.ticker);
  const parciais = datas.fundos.filter(f => f.parcial).map(f => f.ticker);
  const fonte = <p className="linha-fonte">Fonte: informe trimestral de cada fundo na data escolhida, no Portal de Dados Abertos da CVM. Arquivo e versão na linha “Informe da data”.</p>;
  const cabecalho = r?.estado === 'com-resposta' ? 'Informe trimestral · mesma data-base: ' + dataCurta(r.data) : null;
  return <Caderno id="data-base" titulo="Carteiras na mesma data-base"
    lado={<span className={data.valor ? 'carimbo' : 'carimbo carimbo-ausente'}>{data.valor ? 'Data-base ' + dataCurta(data.valor) : 'Sem data escolhida'}</span>}>
    <p>A seção anterior usa o informe trimestral mais recente de cada fundo, e as datas podem não coincidir.
      Aqui todos os fundos são lidos na mesma data-base, o dia a que os números se referem.</p>
    {datas.foraDoCatalogo.length > 0 && <Aviso><span className="ticker">{enumerar(datas.foraDoCatalogo)}</span> não
      {datas.foraDoCatalogo.length === 1 ? ' está' : ' estão'} no catálogo das comparações alinhadas e {datas.foraDoCatalogo.length === 1 ? 'fica' : 'ficam'} de fora desta seção.</Aviso>}
    {semLista.length > 0 && <Aviso>Não foi possível ler agora as datas de <span className="ticker">{enumerar(semLista)}</span>. A lista abaixo não diz se {semLista.length === 1 ? 'ele tem' : 'eles têm'} informe em cada data.</Aviso>}
    {data.recusado && <Aviso>A data pedida no endereço não é uma data válida: <span className="mono-dado">{data.recusado}</span>. Escolha uma data da lista.</Aviso>}
    {datas.participantes.length < 2
      ? <Aviso>Esta comparação precisa de pelo menos dois fundos do catálogo dela. Troque os fundos em <a href="#selecao">Fundos escolhidos</a>.</Aviso>
      : <>
        <Escolha ancora="data-base" nome="data" rotulo="Data-base" botao="Ver nesta data" escolhidos={escolhidos} atual={data.valor}
          outro={{ nome: 'mes', valor: mes }} formato={dataCurta} exemplo="AAAA-MM-DD"
          opcoes={datas.opcoes.map(o => ({ valor: o.data, texto: rotuloDaData(o) }))} />
        <p className="legenda">{datas.opcoes.length === 0
          ? 'Nenhuma data de informe trimestral foi encontrada para os fundos escolhidos.'
          : <>A lista traz as datas dos informes trimestrais importados dos fundos escolhidos. {comTodos.length === 0
            ? 'Em nenhuma delas todos os fundos têm informe.'
            : 'Todos têm informe em: ' + enumerar(comTodos.map(o => dataCurta(o.data))) + '.'}</>}
          {parciais.length > 0 && ' Há datas mais antigas de ' + enumerar(parciais) + ' fora da lista.'}</p>
      </>}

    {r === null && !data.recusado && datas.participantes.length >= 2
      && <p className="comparar-espera">Nenhuma data escolhida ainda. Sem a data, esta seção não mostra número nenhum.</p>}
    {r && r.estado !== 'com-resposta' && <Estado estado={r.estado} textos={textosDaConsulta(r.estado, 'carteira')} />}
    {r?.estado === 'com-resposta' && !r.disponivel && <Estado estado="sem-comparacao" textos={{ carimbo: 'Sem comparação nesta data', paragrafos: [
      'Não há comparação em ' + dataCurta(r.data) + ': ' + (r.comparaveis === 0 ? 'nenhum fundo tem' : 'só um fundo tem') + ' carteira comparável nessa data.',
      'Com menos de dois fundos, nenhum número é posto lado a lado e nenhum gráfico é desenhado.'] }}>
      <Fatos itens={r.fundos.map(f => ({ ticker: f.ticker, texto: f.metricas ? 'tem carteira nesta data; os números estão na ficha do fundo' : f.motivo,
        extra: f.informe?.url ? <> · <a href={f.informe.url}>arquivo na CVM<span className="so-leitor">: informe trimestral de {f.ticker}</span></a></> : null }))} />
    </Estado>}
    {r?.estado === 'com-resposta' && r.disponivel && <>
      <p className="comparar-datas" role="note">Mesma data-base: {dataCurta(r.data)}. {r.comparaveis} de {r.fundos.length} fundos com carteira comparável nessa data.
        {r.comparaveis < r.fundos.length && ' A coluna de quem não tem diz o motivo.'}</p>
      <TabelaDaData r={r} />
      <p className="nota-rodape">Contagens, valores e códigos são os que a fonte dos dados calculou sobre o informe de cada fundo; o site não refaz a conta.
        As colunas seguem a ordem alfabética. Código é o do título, escrito no próprio informe.</p>
      <div className="comparar-figuras">
        <CompararBarras titulo={'Valor declarado em ' + dataCurta(r.data)} metrica="valor declarado" unidadeEixo="R$ milhões"
          itens={barrasDaDataBase(r, 'valor')} eixo={v => numero(v / 1e6, 0)} cabecalho={cabecalho} fonte={fonte}
          nota="Soma dos saldos do informe trimestral de cada fundo, todos da mesma data. Não é o patrimônio líquido." />
        <CompararBarras titulo={'Posições declaradas em ' + dataCurta(r.data)} metrica="posições declaradas" unidadeEixo="linhas do informe"
          itens={barrasDaDataBase(r, 'posicoes')} eixo={v => numero(v, 0)} cabecalho={cabecalho} fonte={fonte}
          nota="Posição é uma linha do informe, não um devedor." />
      </div>
    </>}
  </Caderno>;
}

function Documento({ fonte, ticker }) {
  const partes = [fonte.pagina && 'página ' + fonte.pagina, fonte.versao && 'versão ' + fonte.versao,
    fonte.dataEntrega && 'entregue em ' + dia(fonte.dataEntrega)].filter(Boolean).join(', ');
  return <><a href={fonte.url} rel="noopener noreferrer">relatório do gestor<span className="so-leitor"> de {ticker}</span></a>{partes && <small>{partes}</small>}</>;
}

function TabelaDoMes({ r }) {
  const porCota = r.base === 'cota';
  const valor = porCota ? reaisPorCota : reais;
  const unidade = porCota ? 'R$ por cota' : 'R$';
  const linha = (rotulo, nota, de) => <tr key={rotulo}><th scope="row" className="fixa">{rotulo}{nota && <small>{nota}</small>}</th>
    {r.fundos.map(f => <td key={f.ticker} className="numero">{de(f.mes)}</td>)}</tr>;
  return <div className="table-wrap comparar-tabela" tabIndex={0} role="region" aria-label={'Resultado e distribuição em ' + mesCurto(r.competencia) + ', por fundo'}>
    <table>
      <caption className="so-leitor">Resultado e distribuição em {mesCurto(r.competencia)}: uma coluna por fundo, na ordem escolhida</caption>
      <thead><tr><th scope="col" className="fixa">Métrica</th>
        {r.fundos.map(f => <th scope="col" key={f.ticker} className="numero"><Ticker t={f.ticker} /></th>)}</tr></thead>
      <tbody>
        <tr className="linha-data"><th scope="row" className="fixa">Documento do mês</th>
          {r.fundos.map(f => <td key={f.ticker} className="numero"><Documento fonte={f.mes.fonte} ticker={f.ticker} /></td>)}</tr>
        {linha('Resultado', unidade, m => valor(m.resultado))}
        {linha('Distribuição', unidade, m => valor(m.distribuicao))}
        {linha('Cobertura', 'calculada pela fonte dos dados', m => porcento(m.cobertura))}
        {porCota && linha('Reserva publicada', 'R$ por cota', m => (m.reserva === null ? <NaoDivulgado /> : reaisPorCota(m.reserva)))}
        <tr><th scope="row" className="fixa">O que a fonte dos dados aponta</th>
          {r.fundos.map(f => <td key={f.ticker} className="prosa">{f.mes.lacunas.length
            ? f.mes.lacunas.map(l => <span key={l.codigo}>{l.frase}</span>) : <span>nenhuma lacuna apontada</span>}</td>)}</tr>
      </tbody>
    </table>
  </div>;
}

/**
 * Seção "Resultado e distribuição no mesmo mês".
 * participantes: os fundos que a comparação aceita; meses: mesesDosFundos(); mes: { valor, recusado } de mesDaUrl();
 * r: validarComparacaoDividendos() ou null quando a comparação não foi pedida; data: a data-base da outra seção.
 */
export function ResultadoNoMesmoMes({ escolhidos, participantes, meses, mes, r, data }) {
  const semNumeros = r && ['bases-incompativeis', 'dados-insuficientes'].includes(r.estado);
  return <Caderno id="mesmo-mes" titulo="Resultado e distribuição no mesmo mês"
    lado={<span className={mes.valor ? 'carimbo' : 'carimbo carimbo-ausente'}>{mes.valor ? 'Mês ' + mesCurto(mes.valor) : 'Sem mês escolhido'}</span>}>
    <p>Resultado é o que o gestor publicou como resultado do mês; distribuição é o que o fundo destinou aos cotistas no mesmo mês.
      Os números só aparecem lado a lado quando a fonte dos dados diz que os fundos são comparáveis nesse mês.</p>
    {mes.recusado && <Aviso>O mês pedido no endereço não é um mês válido: <span className="mono-dado">{mes.recusado}</span>. Use o formato AAAA-MM.</Aviso>}
    {participantes.length < 2
      ? <Aviso>Esta comparação precisa de pelo menos dois fundos do catálogo dela. Troque os fundos em <a href="#selecao">Fundos escolhidos</a>.</Aviso>
      : <>
        <Escolha ancora="mesmo-mes" nome="mes" rotulo="Mês" botao="Ver neste mês" escolhidos={escolhidos} atual={mes.valor}
          outro={{ nome: 'data', valor: data }} formato={mesCurto} exemplo="AAAA-MM"
          opcoes={meses.map(c => ({ valor: c, texto: mesCurto(c) }))} />
        <p className="legenda">{meses.length > 0
          ? 'A lista traz os meses do intervalo acompanhado. Ela não diz em quais há comparação: isso vem da resposta de cada mês.'
          : 'Não foi possível ler o intervalo acompanhado. Escreva o mês no formato AAAA-MM.'}</p>
      </>}

    {r === null && !mes.recusado && participantes.length >= 2
      && <p className="comparar-espera">Nenhum mês escolhido ainda. Sem o mês, esta seção não mostra número nenhum.</p>}
    {r && !semNumeros && r.estado !== 'comparavel' && <Estado estado={r.estado} textos={textosDoMes(r)} />}
    {semNumeros && <Estado estado={r.estado} textos={textosDoMes(r)}>
      <Fatos itens={r.fundos.map(f => ({ ticker: f.ticker, texto: f.fato + (f.mes && f.rotuloDaBase ? '; base: ' + f.rotuloDaBase : '') }))} />
      <p className="legenda">Os números de cada fundo, com o documento, estão na ficha dele.</p>
    </Estado>}
    {r?.estado === 'comparavel' && <>
      <p className="comparar-datas" role="note">Mesmo mês: {mesCurto(r.competencia)}. Base comum: {r.rotuloDaBase}.</p>
      <TabelaDoMes r={r} />
      <p className="nota-rodape">Cobertura é o resultado dividido pela distribuição do mesmo mês, na conta feita pela fonte dos dados; o site não refaz a conta.
        Ela descreve o mês publicado: não é rendimento, preço de bolsa nem previsão. Resultado do gestor não é lucro contábil nem caixa.</p>
    </>}
  </Caderno>;
}
