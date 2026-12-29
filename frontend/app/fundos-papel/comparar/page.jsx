// Comparador de FIIs de papel: até quatro fundos lado a lado, com as métricas padronizadas de app/papel-metricas.mjs.
// A seleção é a URL (?fundos=...), o seletor é um formulário GET sem JavaScript e a lista de opções é o catálogo que a
// API serve: nenhum fundo é citado neste arquivo. Não há ordem de mérito, variação entre fundos nem destaque de
// "melhor": só o que cada fundo declarou, com a data de cada fonte e o aviso quando as datas não coincidem.
// Há duas leituras na tela, e o texto diz qual é qual: "Informe mensal" e "Carteira declarada" usam o informe MAIS
// RECENTE de cada fundo (datas podem diferir); "Carteiras na mesma data-base" e "Resultado e distribuição no mesmo
// mês" (./alinhado.jsx) usam as comparações alinhadas do backend, para a data (?data=) e o mês (?mes=) escolhidos.
import Moldura, { ultimaColeta } from '../../moldura';
import { direcaoDaPagina } from '../../ousado/direcao.mjs';
import Aviso from '../../componentes/Aviso';
import { dataCurta, numeroFixo } from '../../componentes/formato.mjs';
import { numero } from '../../graficos/base.mjs';
import { consultar } from '../../api.mjs';
import { metadados } from '../../metadados.mjs';
import { catalogoPapel, fichaPapel, fonteCvm, paginaFundoPapel } from '../../fundos-papel.mjs';
import { MAXIMO_COMPARADOS, composicaoPorTipo, metricasDoFundo, selecaoDoComparador } from '../../papel-metricas.mjs';
import { CabecalhoBoletim, Caderno, Carimbo, NaoDivulgado, mensagemModo } from '../pecas';
import { GRUPOS, apontamentosDoGrupo, avisoDeCompetencias, barrasDaMetrica, carteirasDosFundos, composicaoEntreFundos, concentracaoDosFundos,
  lacunasDoFundo, linhasDoGrupo, semOFundo } from '../comparar.mjs';
import { CompararBarras } from '../../graficos/papel/CompararBarras.mjs';
import { CompararComposicao } from '../../graficos/papel/CompararComposicao.mjs';
import { CompararConcentracao } from '../../graficos/papel/CompararConcentracao.mjs';
import { dataDaUrl, datasDosFundos, enderecoDoComparador, mesDaUrl, mesesDosFundos, rotaComparacaoCarteira, rotaComparacaoDividendos,
  rotaDatasDaCarteira, rotaSerieDeDividendos, validarComparacaoCarteira, validarComparacaoDividendos } from '../comparar-alinhado.mjs';
import { CarteirasNaMesmaData, ResultadoNoMesmoMes } from './alinhado';
import { Cabecalho, Celula, Corpo, Linha, TabelaLadoALado } from './tabela';

export const dynamic = 'force-dynamic';
export const metadata = metadados({ titulo: 'Comparar FIIs de papel',
  descricao: 'Até quatro fundos imobiliários de crédito lado a lado, com os números declarados à CVM e a data de cada informe.',
  caminho: '/fundos-papel/comparar', imagem: 'sobre' });

const ROTA = '/fundos-papel/comparar';
const enumerar = itens => (itens.length <= 1 ? itens.join('') : itens.slice(0, -1).join(', ') + ' e ' + itens.at(-1));

/** Aviso de datas do grupo: frase explícita; quando não é a mesma competência, moldura tracejada com hachura. */
function Datas({ aviso }) {
  return <p className={aviso.iguais ? 'comparar-datas' : 'comparar-datas diferentes'} role="note">{aviso.texto}</p>;
}

function Tabela({ grupo, fundos, aviso }) {
  const linhas = linhasDoGrupo(grupo, fundos);
  const trimestral = grupo.chave === 'trimestral';
  const fora = ticker => aviso.fora.includes(ticker);
  const classe = ticker => (fora(ticker) ? 'numero outra-comp' : 'numero');
  return <TabelaLadoALado rotulo={grupo.titulo + ': métricas por fundo'} legenda={grupo.titulo + ': uma coluna por fundo, na ordem escolhida'}>
    <Cabecalho fundos fixa="Métrica" colunas={fundos.map(f => ({ chave: f.ticker, classe: 'numero',
      conteudo: <a className="ticker" href={paginaFundoPapel(f.ticker)}>{f.ticker}</a> }))} />
    <Corpo>
      <Linha classe="linha-data" rotulo="Data do informe">
        {fundos.map(f => <Celula key={f.ticker} de={f.ticker} classe={classe(f.ticker)}>
          {f.disponivel ? <Carimbo informe={f.metricas[grupo.chave]} trimestral={trimestral} />
            : <span className="carimbo carimbo-ausente">indisponível agora</span>}
          {fora(f.ticker) && <span className="selo-outra">outra competência</span>}</Celula>)}</Linha>
      {linhas.map(l => <Linha key={l.chave} rotulo={<>{l.rotulo}{l.nota && <small>{l.nota}</small>}{l.calculo && <small>cálculo do site</small>}</>}>
        {l.celulas.map(c => <Celula key={c.ticker} de={c.ticker} classe={classe(c.ticker)}>
          {c.estado === 'valor' ? c.texto : <NaoDivulgado>{c.texto}</NaoDivulgado>}{c.motivo && <small>{c.motivo}</small>}
          {c.estado === 'valor' && fora(c.ticker) && <small>de {aviso.datas[c.ticker]}<span className="so-leitor">, outra competência</span></small>}</Celula>)}
      </Linha>)}
      <Linha rotulo="O que a fonte dos dados aponta">
        {apontamentosDoGrupo(grupo, fundos).map(a => <Celula key={a.ticker} de={a.ticker} classe="prosa">
          {a.frases.map(frase => <span key={frase}>{frase}</span>)}</Celula>)}</Linha>
    </Corpo>
  </TabelaLadoALado>;
}

function Seletor({ itens, escolhidos, aberto, data, mes }) {
  return <details className="comparar-seletor" open={aberto}>
    <summary>{aberto ? 'Escolher os fundos' : 'Trocar os fundos da comparação'}</summary>
    <form action={ROTA} method="get">
      {data && <input type="hidden" name="data" value={data} />}
      {mes && <input type="hidden" name="mes" value={mes} />}
      <fieldset>
        <legend>Fundos do catálogo: {numeroFixo(itens.length, 0)}</legend>
        <ul className="comparar-opcoes">{itens.map(f => <li key={f.ticker}><label>
          <input type="checkbox" name="fundos" value={f.ticker} defaultChecked={escolhidos.includes(f.ticker)} />
          <span className="ticker">{f.ticker}</span>
          <span className="nome">{f.nome ?? 'nome não informado'}</span>
        </label></li>)}</ul>
      </fieldset>
      <p className="legenda">Marque de dois a {MAXIMO_COMPARADOS} fundos. Com mais marcados, a tela compara os {MAXIMO_COMPARADOS} primeiros e diz quais ficaram de fora.</p>
      <p className="comparar-acoes"><button type="submit" className="botao">Comparar</button>
        {escolhidos.length > 0 && <a href={ROTA}>Limpar a seleção</a>}</p>
    </form>
  </details>;
}

function Fonte({ informe, trimestral, ticker }) {
  if (!informe) return <NaoDivulgado>{trimestral ? 'sem informe trimestral importado' : 'sem informe mensal importado'}</NaoDivulgado>;
  const url = fonteCvm(informe.fonteUrl);
  const documento = trimestral ? 'informe trimestral' : 'informe mensal';
  return <>
    <Carimbo informe={informe} trimestral={trimestral} />
    <small>Entregue em {dataCurta(informe.dataEntrega)} · coletado em {dataCurta(informe.coletadoEm)}</small>
    {url && <small><a href={url}>arquivo na CVM<span className="so-leitor">: {documento} de {ticker}</span></a></small>}
  </>;
}

export default async function Comparar({ searchParams }) {
  const params = (await searchParams) ?? {};
  // layout em avaliação (?direcao=z): o servidor marca o bloco, para valer também sem JavaScript
  const [{ modo, itens }, direcao] = await Promise.all([consultar('/api/fundos/papel').then(catalogoPapel), direcaoDaPagina(params)]);
  const { escolhidos, recusados, excedentes } = selecaoDoComparador(params.fundos, itens);
  const comparando = escolhidos.length >= 2;
  const data = dataDaUrl(params.data), mes = mesDaUrl(params.mes);
  // As datas e os meses disponíveis só são lidos quando há comparação; cada fundo responde pelo seu.
  const todas = lista => Promise.all(lista.map(rota => consultar(rota)));
  const [respostas, respostasDatas, respostasSeries] = await Promise.all([todas(escolhidos.map(t => '/api/fundos/papel/' + t)),
    comparando ? todas(escolhidos.map(rotaDatasDaCarteira)) : [], comparando ? todas(escolhidos.map(rotaSerieDeDividendos)) : []]);
  const datas = datasDosFundos(escolhidos, respostasDatas);
  // Só vão para as comparações alinhadas os fundos que a API delas conhece: com um de fora, ela recusa a seleção inteira.
  const participantes = comparando ? datas.participantes : [];
  const alinhavel = participantes.length >= 2;
  const [respostaCarteira, respostaMes] = await Promise.all([
    alinhavel && data.valor ? consultar(rotaComparacaoCarteira(participantes, data.valor)) : null,
    alinhavel && mes.valor ? consultar(rotaComparacaoDividendos(participantes, mes.valor)) : null]);
  const naData = respostaCarteira && validarComparacaoCarteira(respostaCarteira, participantes, data.valor);
  const noMes = respostaMes && validarComparacaoDividendos(respostaMes, participantes, mes.valor);
  const escolhas = { data: data.valor, mes: mes.valor };
  const fundos = escolhidos.map((ticker, i) => {
    const r = fichaPapel(ticker, respostas[i]);
    const disponivel = r.modo === 'api';
    return { ticker, disponivel, ficha: disponivel ? r.ficha : null, metricas: disponivel ? metricasDoFundo(r.ficha) : null,
      lacunas: disponivel ? lacunasDoFundo(r.ficha.lacunas) : null,
      nome: (disponivel ? r.ficha.nome : null) ?? itens.find(f => f.ticker === ticker)?.nome ?? null };
  });
  const algumDisponivel = fundos.some(f => f.disponivel);
  const avisoM = avisoDeCompetencias(GRUPOS.mensal, fundos), avisoT = avisoDeCompetencias(GRUPOS.trimestral, fundos);
  const fonteMensal = <p className="linha-fonte">Fonte: informe mensal de cada fundo, no Portal de Dados Abertos da CVM. Arquivo e versão em <a href="#fontes">Fontes</a>.</p>;
  const fonteTrimestral = <p className="linha-fonte">Fonte: informe trimestral de cada fundo, no Portal de Dados Abertos da CVM. Arquivo e versão em <a href="#fontes">Fontes</a>.</p>;
  const alinhadas = [['#data-base', 'Mesma data-base'], ['#mesmo-mes', 'Mesmo mês']];
  const secoes = !comparando ? undefined : algumDisponivel
    ? [['#selecao', 'Fundos escolhidos'], ['#mensal', 'Informe mensal'], ['#carteira', 'Carteira declarada'], ...alinhadas, ['#fontes', 'Fontes']]
    : [['#selecao', 'Fundos escolhidos'], ...alinhadas];

  return <Moldura pagina="fundos-papel" secoes={secoes} direcao={direcao}
    atualizacao={ultimaColeta(fundos.map(f => f.ficha?.mensal?.coletadoEm), fundos.map(f => f.ficha?.trimestral?.coletadoEm))}>
    <div className="papel comparar">
      <CabecalhoBoletim expediente={<><a href="/fundos-papel">FIIs de papel</a> · comparador</>}
        direita={'até ' + MAXIMO_COMPARADOS + ' fundos · dados declarados'}
        titulo="Comparar FIIs de papel" subtitulo="Fundos de investimento imobiliário de crédito, lado a lado"
        olho="Os números que cada fundo declarou à Comissão de Valores Mobiliários (CVM), postos lado a lado, com a data de cada documento.">
        <div className="comparar-leia">
          <p>O informe mensal, entregue todo mês, traz o patrimônio líquido (PL), os cotistas e a cota patrimonial.
            A cota patrimonial é o patrimônio dividido pelo número de cotas. O informe trimestral traz a carteira, posição por posição.</p>
          <p>Competência é o mês a que os números se referem. Cada informe tem a sua data.
            A tela avisa quando os fundos não estão na mesma competência.</p>
          <p>Há duas leituras. As primeiras seções usam o informe mais recente de cada fundo.
            As duas últimas alinham os fundos na mesma data-base, o dia a que os números se referem, ou no mesmo mês.</p>
          <p>Não é recomendação de investimento. Aqui não há preço de bolsa, rentabilidade nem nota de risco.
            A concentração é por posição declarada, e não por devedor: o informe não diz quem deve.</p>
        </div>
      </CabecalhoBoletim>

      <Caderno id="selecao" titulo="Fundos escolhidos" lado={<span className="carimbo">{escolhidos.length} de {MAXIMO_COMPARADOS}</span>}>
        {modo !== 'api' && <Aviso>{mensagemModo(modo)}</Aviso>}
        {excedentes.length > 0 && <Aviso>A comparação aceita até {MAXIMO_COMPARADOS} fundos. {excedentes.length === 1 ? 'Ficou' : 'Ficaram'} de
          fora: <span className="ticker">{enumerar(excedentes)}</span>.</Aviso>}
        {recusados.length > 0 && <Aviso>{recusados.length === 1 ? 'Este código não está' : 'Estes códigos não estão'} no
          catálogo: <span className="ticker">{enumerar(recusados)}</span>. Confira a lista de fundos abaixo.</Aviso>}
        {fundos.length > 0 && <ol className="comparar-escolhidos">{fundos.map(f => <li key={f.ticker}>
          <span className="ticker">{f.ticker}</span>
          <span className="nome">{f.nome ?? 'nome não informado'}{!f.disponivel && <> · <NaoDivulgado>dados indisponíveis agora</NaoDivulgado></>}</span>
          <a href={paginaFundoPapel(f.ticker)}>Ver a ficha<span className="so-leitor"> de {f.ticker}</span></a>
          <a href={enderecoDoComparador(semOFundo(escolhidos, f.ticker), escolhas)}>Remover<span className="so-leitor"> {f.ticker} da comparação</span></a>
        </li>)}</ol>}
        {!comparando && <Aviso>{fundos.length === 0
          ? 'Nenhum fundo escolhido ainda. Marque de dois a ' + MAXIMO_COMPARADOS + ' fundos na lista abaixo e use o botão Comparar.'
          : 'Só um fundo está escolhido. Marque pelo menos mais um na lista abaixo para comparar.'} O
          endereço da página guarda a escolha e pode ser compartilhado.</Aviso>}
        {comparando && !algumDisponivel && <Aviso>Os dados dos fundos escolhidos estão indisponíveis agora. Nenhum valor foi estimado.</Aviso>}
        <Seletor itens={itens} escolhidos={escolhidos} aberto={!comparando} data={data.valor} mes={mes.valor} />
      </Caderno>

      {comparando && algumDisponivel && <>
        <Caderno id="mensal" titulo={GRUPOS.mensal.titulo}>
          <p>Esta seção usa o informe mensal mais recente de cada fundo. O aviso abaixo diz se os meses coincidem.</p>
          <Datas aviso={avisoM} />
          <Tabela grupo={GRUPOS.mensal} fundos={fundos} aviso={avisoM} />
          <p className="nota-rodape">Cálculo do site: conta feita com dois campos do mesmo informe, e não um campo declarado.
            Não divulgado: o informe não trouxe o campo. Nenhuma lacuna apontada quer dizer só que o informe foi importado.</p>
          <div className="comparar-figuras">
            <CompararBarras titulo="Patrimônio líquido de cada fundo" metrica="patrimônio líquido" unidadeEixo="R$ milhões"
              itens={barrasDaMetrica(GRUPOS.mensal, 'patrimonioLiquido', fundos, avisoM)} eixo={v => numero(v / 1e6, 0)}
              cabecalho={'Informe mensal · ' + avisoM.texto} fonte={fonteMensal} />
            <CompararBarras titulo="Cotistas de cada fundo" metrica="cotistas" unidadeEixo="número de cotistas"
              itens={barrasDaMetrica(GRUPOS.mensal, 'numeroCotistas', fundos, avisoM)} eixo={v => numero(v, 0)}
              cabecalho={'Informe mensal · ' + avisoM.texto} fonte={fonteMensal} />
          </div>
        </Caderno>

        <Caderno id="carteira" titulo={GRUPOS.trimestral.titulo}>
          <p>Certificados de recebíveis imobiliários (CRI) e certificados de recebíveis do agronegócio (CRA) são títulos de dívida.
            A soma das posições do informe trimestral não é o patrimônio líquido.</p>
          <p>Esta seção usa o informe trimestral mais recente de cada fundo, e as datas podem diferir.
            Para ler todos no mesmo dia, use <a href="#data-base">Carteiras na mesma data-base</a>.</p>
          <Datas aviso={avisoT} />
          <Tabela grupo={GRUPOS.trimestral} fundos={fundos} aviso={avisoT} />
          <p className="nota-rodape">Os percentuais das maiores posições usam a soma das posições como denominador.
            Não se aplica: a carteira tem menos linhas que a faixa. Posição é uma linha do informe, não um devedor.
            Nenhuma lacuna apontada quer dizer só que o informe foi importado e tem posições; não prova que a carteira está completa.</p>
          <div className="comparar-figuras">
            <CompararComposicao titulo="Composição da carteira por tipo de ativo"
              dados={composicaoEntreFundos(carteirasDosFundos(fundos, avisoT, composicaoPorTipo))}
              cabecalho={'Informe trimestral · ' + avisoT.texto} fonte={fonteTrimestral}
              nota="Tipos como o informe declara. A ordem e a textura de cada tipo são as mesmas em todos os fundos." />
            <CompararConcentracao titulo="Concentração nas maiores posições" itens={concentracaoDosFundos(fundos, avisoT)}
              cabecalho={'Informe trimestral · ' + avisoT.texto} fonte={fonteTrimestral}
              nota="Mede posições declaradas, e não devedores. Duas posições podem ter o mesmo devedor." />
          </div>
        </Caderno>

      </>}

      {comparando && <>
        <CarteirasNaMesmaData escolhidos={escolhidos} datas={datas} data={data} r={naData} mes={mes.valor} />
        <ResultadoNoMesmoMes escolhidos={escolhidos} participantes={participantes} meses={mesesDosFundos(escolhidos, respostasSeries)}
          mes={mes} r={noMes} data={data.valor} />
      </>}

      {comparando && algumDisponivel && <>
        <Caderno id="fontes" titulo="Fontes">
          <p>Nas seções do informe mais recente, os números de cada fundo vêm de dois documentos dele. A ficha de cada fundo traz o arquivo, a versão e as posições.</p>
          <TabelaLadoALado rotulo="Fontes de cada fundo" legenda="Documentos usados na comparação, por fundo">
            <Cabecalho fixa="Fundo" colunas={[{ chave: 'm', conteudo: 'Informe mensal' }, { chave: 't', conteudo: 'Informe trimestral' }]} />
            <Corpo>{fundos.map(f => <Linha key={f.ticker} rotulo={<a className="ticker" href={paginaFundoPapel(f.ticker)}>{f.ticker}</a>}>
              {f.disponivel ? <><Celula de="Informe mensal" classe="celula-fonte"><Fonte informe={f.ficha.mensal} ticker={f.ticker} /></Celula>
                <Celula de="Informe trimestral" classe="celula-fonte"><Fonte informe={f.ficha.trimestral} trimestral ticker={f.ticker} /></Celula></>
                : <Celula de="Informes" classe="celula-fonte" colSpan={2}><NaoDivulgado>dados indisponíveis agora</NaoDivulgado></Celula>}
            </Linha>)}</Corpo>
          </TabelaLadoALado>
        </Caderno>
      </>}
      <p className="nota-rodape"><a href="/fundos-papel">Voltar ao catálogo de FIIs de papel</a></p>
    </div>
  </Moldura>;
}
