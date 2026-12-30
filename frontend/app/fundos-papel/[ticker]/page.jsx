// Ficha de um FII de papel, na direção "boletim impresso" (papel.css + ficha.css): a página de um fundo num anuário.
// Tudo sai do que a API serve para o ticker da rota; não há lista de tickers aqui. Informe mensal e informe trimestral
// têm datas independentes, e cada caderno leva o carimbo da sua. Campo que a fonte não informou aparece como
// "não divulgado". Contas em ../ficha.mjs e ../../papel-metricas.mjs; gráficos em ../../graficos/papel/.
import { notFound } from 'next/navigation';
import Moldura, { ultimaColeta } from '../../moldura';
import Aviso from '../../componentes/Aviso';
import TabelaDados from '../../componentes/TabelaDados';
import LinhaDeFonte from '../../componentes/LinhaDeFonte';
import { competencia, dataCurta, numeroFixo } from '../../componentes/formato.mjs';
import { consultar } from '../../api.mjs';
import { metadados } from '../../metadados.mjs';
import { fichaPapel, fichaExiste, fonteCvm, tickerDaRota, resumoPosicoes, filtrarPosicoesPapel } from '../../fundos-papel.mjs';
import { composicaoPorTipo, concentracaoPorPosicao, historicoPapel, maioresPosicoes, metricasDoFundo, fonteContestada, paginaComparador,
  vencimentosPorAno } from '../../papel-metricas.mjs';
import { cnpjFormatado, cotasEmitidas, estadoDaCarteira, filtrosDaCarteira, historicoDaFicha, historicoHabilitado, identidadeDaFicha, identificacaoDaPosicao,
  percentual, secoesDaFicha } from '../ficha.mjs';
import { ComposicaoDaCarteira, estilosDaComposicao } from '../../graficos/papel/ComposicaoDaCarteira.mjs';
import { ConcentracaoPorPosicao } from '../../graficos/papel/ConcentracaoPorPosicao.mjs';
import { VencimentosPorAno } from '../../graficos/papel/VencimentosPorAno.mjs';
import { SerieMensal } from '../../graficos/papel/SerieMensal.mjs';
import RadarCredito from '../../componentes/papel/RadarCredito.mjs';
import ConciliacaoCarteira from '../../componentes/papel/ConciliacaoCarteira.mjs';
import DistribuicaoMensal from '../../componentes/papel/DistribuicaoMensal.mjs';
import ResultadoTrimestral from '../../componentes/papel/ResultadoTrimestral.mjs';
import { caminhoDoResultadoTrimestral } from '../../componentes/papel/resultado-trimestral.mjs';
import EventosCredito from '../../componentes/papel/EventosCredito.mjs';
import ConciliacaoCompetencia from '../../componentes/papel/ConciliacaoCompetencia.mjs';
import { validarRadar } from '../../componentes/papel/radar.mjs';
import { caminhoDaConciliacaoDaCompetencia, validarConciliacaoDaCompetencia } from '../../componentes/papel/conciliacao-competencia.mjs';
import HistoricoCarteira from '../../componentes/papel/HistoricoCarteira.mjs';
import { dataDoParametro, escolherData, rotaDaData, rotaDasDatas, validarCompetencias } from '../../componentes/papel/historicoCarteira.mjs';
import { direcaoDaPagina } from '../../ousado/direcao.mjs';
import { caminhoRastreio } from '../rastreio.mjs';
import { inventarioV2 } from '../inventario-cri-v2.mjs';
import { CabecalhoBoletim, Caderno, Carimbo, FonteInforme, NaoDivulgado, Pontilhada, mensagemModo } from '../pecas';

export const dynamic = 'force-dynamic';
// O título usa só o ticker da rota: nada é consultado de novo e nenhum nome é inventado para a aba do navegador.
export async function generateMetadata({ params }) {
  const ticker = tickerDaRota((await params).ticker);
  if (!ticker) return { title: 'Fundo não encontrado' };
  return metadados({ titulo: ticker + ': dados e carteira', descricao: 'Informes mensal e trimestral da CVM, posições declaradas e lacunas de identificação.', caminho: '/fundos-papel/' + ticker, imagem: 'sobre' });
}

const finito = v => typeof v === 'number' && Number.isFinite(v);
const milhoes = (v, casas = 2) => (finito(v) ? 'R$ ' + numeroFixo(v / 1e6, casas) + ' mi' : null);
const reais = v => (finito(v) ? 'R$ ' + numeroFixo(v, 2) : null);
const inteiro = v => (finito(v) ? numeroFixo(v, 0) : null);
const plural = (n, um, varios) => numeroFixo(n, 0) + ' ' + (n === 1 ? um : varios);

/** Número de destaque: só tipografia (tamanho), com a unidade menor ao lado. Sem número: "não divulgado". */
function Destaque({ rotulo, valor, antes, depois, nota, principal }) {
  return <div className={principal ? 'principal' : undefined}>
    <dt>{rotulo}</dt>
    <dd>{valor === null ? <NaoDivulgado /> : <>{antes && <span className="un">{antes} </span>}{valor}{depois && <span className="un"> {depois}</span>}</>}
      {nota && <small>{nota}</small>}</dd>
  </div>;
}

/** Linha de fonte curta de uma figura: o mesmo documento do caderno, com o link oficial. */
function FonteFigura({ informe, trimestral = false }) {
  return <LinhaDeFonte documento={trimestral ? 'Informe trimestral FII' : 'Informe mensal FII'} url={fonteCvm(informe.fonteUrl)}
    competencia={trimestral ? informe.dataReferencia : informe.competencia} coletadoEm={informe.coletadoEm} origem="Portal de Dados Abertos da CVM" />;
}

function Identificacao({ ativo }) {
  const i = identificacaoDaPosicao(ativo);
  return i.semCodigo ? <span className="sem-codigo">{i.texto}</span> : <strong className={i.codigo ? 'mono-dado' : undefined}>{i.texto}</strong>;
}

const milhoesSemUnidade = v => (Number.isFinite(v) ? numeroFixo(v / 1e6, 2) : <NaoDivulgado />);

function Barra({ fracao, hachurada }) {
  // fração não calculada não desenha trilho: barra vazia se leria como zero
  if (!Number.isFinite(fracao)) return null;
  return <span className="barra" aria-hidden="true"><span className={hachurada ? 'hachurada' : undefined}
    style={{ width: Math.max(0, Math.min(100, fracao * 100)).toFixed(2) + '%' }} /></span>;
}

export default async function Ficha({ params, searchParams }) {
  const ticker = tickerDaRota((await params).ticker);
  if (!ticker) notFound();
  const resultado = fichaPapel(ticker, await consultar('/api/fundos/papel/' + ticker));
  if (!fichaExiste(resultado)) notFound();
  const { modo, ficha: f } = resultado;
  const m = f.mensal ?? null, t = f.trimestral ?? null;
  const ativos = f.ativos ?? [];
  const carteira = estadoDaCarteira(modo, f);
  const comPosicoes = carteira === 'com-posicoes';
  const trimestralContestada = fonteContestada(f, 'trimestral');
  const mensalContestada = fonteContestada(f, 'mensal');
  const comPosicoesAptas = comPosicoes && !trimestralContestada;
  const metricas = metricasDoFundo(f).mensal;
  const filtros = filtrosDaCarteira(await searchParams);
  const visiveis = filtrarPosicoesPapel(ativos, filtros);
  const r = resumoPosicoes(ativos);
  const grupos = comPosicoesAptas ? composicaoPorTipo(ativos) : [];
  const letras = estilosDaComposicao(grupos.filter(g => finito(g.fracao) && g.valor > 0));
  const concentracao = comPosicoesAptas ? concentracaoPorPosicao(ativos) : null;
  const maiores = comPosicoesAptas ? maioresPosicoes(ativos, 10) : [];
  const vencimentos = comPosicoesAptas ? vencimentosPorAno(ativos) : null;
  const temVencimentos = (vencimentos?.anos.length ?? 0) > 0;
  // A série mensal ainda não existe na API: só é consultada com FUNDO_PAPEL_HISTORICO=1 (contrato em historicoPapel).
  const historico = modo === 'api' && historicoHabilitado()
    ? historicoDaFicha(historicoPapel(await consultar('/api/fundos/papel/' + ticker + '/historico'), ticker)) : null;
  const pagina = '/fundos-papel/' + ticker;
  const rastreio = caminhoRastreio(ticker, f.cnpjClasse);
  const temInventario = inventarioV2.consulta({ticker,cnpjClasse:f.cnpjClasse}).corpo.estado==='declarado';
  const identidade = modo === 'api' ? identidadeDaFicha(f.identidade) : null;
  const dataT = t && dataCurta(t.dataReferencia);

  // Radar e conciliação só são consultados quando a ficha veio da API: sem ela, a página não tem cadernos.
  const pecas = modo === 'api';
  // Histórico trimestral: a lista de datas e o informe de uma delas saem juntos com as outras consultas. A data do
  // palpite é a pedida em ?historico= ou, sem pedido, a do informe da ficha (a mais recente). Só há segunda consulta
  // quando o palpite não é a data que a lista manda detalhar: data pedida sem informe, ou lista mais nova que a ficha.
  const parametroHistorico = (await searchParams)?.historico;
  const palpite = dataDoParametro(parametroHistorico) ?? t?.dataReferencia ?? null;
  // Resultado trimestral: os oito trimestres até a data do informe da ficha. Conciliação do mês: a do mês desse informe.
  const caminhoTrimestral = pecas ? caminhoDoResultadoTrimestral(ticker, t?.dataReferencia, 8) : null;
  const mesDoInforme = t?.dataReferencia?.slice(0, 7) ?? null;
  const caminhoDoMes = pecas && mesDoInforme ? caminhoDaConciliacaoDaCompetencia(ticker, mesDoInforme) : null;
  const semConsulta = { dados: null, modo: 'ausente' };
  const referenciaCredito = t?.dataReferencia ? '?dataReferencia=' + t.dataReferencia : '';
  const [radar, conciliacao, distribuicao, trimestral, eventos, conciliacaoDoMes, datasHistorico, informePalpite, direcao] = await Promise.all([
    pecas ? consultar('/api/fundos/papel/' + ticker + '/radar-credito' + referenciaCredito) : null,
    pecas ? consultar('/api/fundos/papel/' + ticker + '/conciliacao') : null,
    pecas ? consultar('/api/v1/fundos/papel/' + ticker + '/dividendos') : null,
    caminhoTrimestral ? consultar(caminhoTrimestral) : semConsulta,
    pecas ? consultar('/api/fundos/papel/' + ticker + '/radar-credito/eventos' + referenciaCredito) : null,
    caminhoDoMes ? consultar(caminhoDoMes) : semConsulta,
    pecas ? consultar(rotaDasDatas(ticker)) : null,
    pecas && palpite ? consultar(rotaDaData(ticker, palpite)) : null,
    direcaoDaPagina(await searchParams)]);
  const conciliacaoRevisada = pecas && mesDoInforme
    ? validarConciliacaoDaCompetencia(conciliacaoDoMes.dados ?? null, ticker, mesDoInforme, conciliacaoDoMes.modo, f) : null;
  const radarConferido = pecas ? validarRadar(radar.dados ?? null, ticker, radar.modo, f, conciliacaoRevisada) : null;
  const datasTrimestrais = pecas ? validarCompetencias(datasHistorico.dados ?? null, ticker, datasHistorico.modo) : null;
  const dataAberta = datasTrimestrais?.estado === 'com-dados' ? escolherData(parametroHistorico, datasTrimestrais.datas).data : null;
  const informeHistorico = dataAberta && dataAberta !== palpite ? await consultar(rotaDaData(ticker, dataAberta)) : informePalpite;
  return <Moldura pagina="fundos-papel" direcao={direcao} atualizacao={ultimaColeta(m?.coletadoEm, t?.coletadoEm)}
    secoes={secoesDaFicha({ carteira, contestada: trimestralContestada, vencimentos: temVencimentos, identidade: Boolean(identidade), pecas })}>
    <div className="papel ficha-papel">
      <CabecalhoBoletim expediente={<a href="/fundos-papel">← Catálogo de fundos de papel</a>}
        direita={<span className="data-base">CNPJ da classe {cnpjFormatado(f.cnpjClasse)}</span>}
        titulo={ticker} subtitulo={f.nome ?? null}
        olho="Ficha de um fundo de investimento imobiliário (FII) de papel: o que o fundo declarou à Comissão de Valores Mobiliários (CVM).">
        <p className="carimbos"><Carimbo informe={m} /> <Carimbo informe={t} trimestral /></p>
        <p className="legenda">O CNPJ da classe, no alto, é o registro na Receita Federal.
          {f.nome ? ' O nome abaixo do código é o que o fundo declarou no informe.' : ' O nome declarado não está disponível agora.'}</p>
        <p className="legenda aviso-legal">Os dados descrevem posições informadas; não demonstram pagamento nem risco de calote. Emissor não é necessariamente o devedor.</p>
        <p className="acoes-ficha"><a href={paginaComparador([ticker])}>Comparar com outros fundos</a></p>
        {temInventario && <p><a className="rastreio-link" href={'/fundos-papel/inventario?ticker='+ticker}>Consultar todos os títulos declarados no relatório coberto</a></p>}
        {rastreio && <p><a className="rastreio-link" href={rastreio}>Investigar dois títulos em documentos históricos</a></p>}
      </CabecalhoBoletim>

      {mensalContestada && <Aviso bloco titulo="Fonte mensal contestada.">
        <p>Uma divergência ou versão posterior foi observada. Os dados do informe importado ficam visíveis como histórico, não como valor atualizado ou comparável.</p>
      </Aviso>}
      {trimestralContestada && <Aviso bloco titulo="Fonte trimestral contestada.">
        <p>Uma divergência ou versão posterior foi observada. As posições importadas ficam visíveis como histórico; a comparação está suspensa.</p>
      </Aviso>}
      {carteira === 'indisponivel' && <Aviso bloco titulo="Ficha sem números.">
        <p>{mensagemModo(modo)}</p>
        <p>A identidade do fundo foi conferida no cadastro do site. Patrimônio, cotistas e carteira só aparecem com a resposta da fonte.</p>
      </Aviso>}

      {carteira !== 'indisponivel' && <Caderno id="patrimonio" titulo="Patrimônio e cotistas" lado={<Carimbo informe={m} />}>
        <p>O Informe Mensal é o formulário que o fundo entrega todo mês. Dele vêm o patrimônio líquido (PL) e o número de cotistas.
          A cota patrimonial é o patrimônio dividido pelo número de cotas.</p>
        {m ? <>
          <dl className="destaques">
            <Destaque principal rotulo="Patrimônio líquido" valor={finito(metricas.patrimonioLiquido) ? numeroFixo(metricas.patrimonioLiquido / 1e6, 2) : null} antes="R$" depois="mi" />
            <Destaque rotulo="Ativo total" valor={finito(metricas.valorAtivo) ? numeroFixo(metricas.valorAtivo / 1e6, 2) : null} antes="R$" depois="mi" />
            <Destaque rotulo="Cota patrimonial" valor={finito(metricas.valorPatrimonialCota) ? numeroFixo(metricas.valorPatrimonialCota, 2) : null} antes="R$"
              nota="não é preço de bolsa" />
            <Destaque rotulo="Cotistas" valor={inteiro(metricas.numeroCotistas)} />
          </dl>
          <div className="colunas-2">
            <div>
              <h3>Do informe</h3>
              <Pontilhada itens={[
                { rotulo: 'Cotas emitidas', valor: cotasEmitidas(m) },
                { rotulo: 'Data da informação de cotistas', valor: m.dataInformacaoCotistas ? dataCurta(m.dataInformacaoCotistas) : null },
                { rotulo: 'Entrega do informe', valor: m.dataEntrega ? dataCurta(m.dataEntrega) : null },
              ]} />
            </div>
            <div>
              <h3>Contas do site</h3>
              <Pontilhada itens={[
                { rotulo: 'PL por cotista', valor: reais(metricas.patrimonioPorCotista), calculo: true },
                { rotulo: 'Ativo total sobre o PL', valor: percentual(metricas.ativoSobrePatrimonio, 1), calculo: true },
              ]} />
            </div>
          </div>
          <p className="nota-rodape">A cota patrimonial é a que o fundo declarou. Não é preço negociado em bolsa.
            As linhas marcadas com “cálculo” são divisões feitas pelo site com os números do mesmo informe.
            {m.observacao && <> Observação da base: <span data-origem="api">{m.observacao}</span></>}</p>
          <FonteInforme informe={m} />
        </> : <Aviso>Sem informe mensal importado. O patrimônio e o número de cotistas não são conhecidos nesta base.</Aviso>}
      </Caderno>}

      {comPosicoesAptas && <Caderno id="composicao" titulo="Composição da carteira" lado={<Carimbo informe={t} trimestral />}>
        <p>O informe trimestral lista as posições do fundo, linha por linha.
          Certificados de recebíveis imobiliários (CRI) e certificados de recebíveis do agronegócio (CRA) são títulos de dívida.</p>
        <p>Todo percentual desta ficha usa como base a soma das posições desse informe. Essa soma não é o PL.</p>
        <div className="colunas-2 composicao">
          <div>
            <h3>Resumo do informe</h3>
            <Pontilhada itens={[
              { rotulo: 'Posições declaradas', valor: inteiro(t.posicoes) },
              { rotulo: 'Soma das posições', valor: milhoes(t.valorTotal) },
              { rotulo: 'CRI/CRA declarados', valor: milhoes(r.valorCredito), nota: plural(r.credito, 'posição', 'posições'), calculo: true },
              { rotulo: 'CRI/CRA sem código reconhecido', valor: milhoes(r.valorSemCodigo), nota: plural(r.semCodigo, 'posição', 'posições'), calculo: true },
            ]} />
            <p className="nota-rodape">Código ausente não quer dizer título sem código: ele só não foi reconhecido na linha importada.
              Os títulos identificados ainda dependem de conciliação, a ligação de cada linha ao documento de origem.</p>
          </div>
          <div>
            <ComposicaoDaCarteira grupos={grupos} dataReferencia={t.dataReferencia} titulo={'Carteira de ' + ticker + ' por tipo de ativo'} />
            <TabelaDados rotulo={'Carteira de ' + ticker + ' por tipo de ativo, em tabela'} densa legenda={'Tipos de ativo declarados por ' + ticker + ' em ' + dataT}>
              <thead><tr><th scope="col">Letra</th><th scope="col">Tipo de ativo</th><th scope="col" className="numero">Posições</th>
                <th scope="col" className="numero">Valor (R$ mi)</th><th scope="col" className="numero">% da soma</th></tr></thead>
              <tbody>{grupos.map((g, i) => <tr key={g.tipo}>
                <td className="mono-dado">{letras[i]?.letra ?? <NaoDivulgado>sem barra</NaoDivulgado>}</td>
                <th scope="row" className="quebra">{g.tipo}</th>
                <td className="numero">{inteiro(g.posicoes)}</td>
                <td className="numero">{numeroFixo(g.valor / 1e6, 2)}</td>
                <td className="numero">{percentual(g.fracao) ?? <NaoDivulgado>não calculado</NaoDivulgado>}</td></tr>)}</tbody>
              <tfoot><tr><td></td><th scope="row">Soma das posições</th><td className="numero">{inteiro(ativos.length)}</td>
                <td className="numero">{milhoesSemUnidade(t.valorTotal)}</td>
                <td className="numero">{t.valorTotal > 0 ? '100,0%' : <NaoDivulgado>não calculado</NaoDivulgado>}</td></tr></tfoot>
            </TabelaDados>
            <p className="nota-rodape">As letras da barra são as da tabela. O tipo é o texto que o fundo declarou em cada linha.</p>
          </div>
        </div>
        <FonteInforme informe={t} trimestral />
      </Caderno>}

      {comPosicoesAptas && <Caderno id="concentracao" titulo="Concentração" lado={<Carimbo informe={t} trimestral />}>
        <p>Quanto da soma das posições está nas maiores linhas do informe. A conta é por posição declarada, não por devedor.</p>
        <p>O informe não diz quem deve cada título. Duas linhas podem ter o mesmo devedor, e o site não as soma.</p>
        <ConcentracaoPorPosicao concentracao={concentracao} dataReferencia={t.dataReferencia}
          titulo={'Peso das maiores posições de ' + ticker} fonte={<FonteFigura informe={t} trimestral />} />
      </Caderno>}

      {comPosicoesAptas && <Caderno id="principais" titulo="Principais títulos" lado={<Carimbo informe={t} trimestral />}>
        <p>{maiores.length === 1 ? 'A única posição declarada' : 'As ' + maiores.length + ' maiores posições declaradas'}, pelo valor informado.
          O emissor informado é quem emitiu o título; não é necessariamente quem deve.</p>
        <div className="table-wrap principais-wrap" tabIndex={0} role="region" aria-label={'Maiores posições declaradas de ' + ticker}>
          <table className="densa principais" role="table">
            <caption className="so-leitor">Maiores posições de {ticker} em {dataT}, em reais e em percentual da soma das posições</caption>
            <thead role="rowgroup"><tr role="row"><th scope="col" role="columnheader" className="numero">Nº</th><th scope="col" role="columnheader">Título</th>
              <th scope="col" role="columnheader">Tipo</th><th scope="col" role="columnheader">Emissor informado</th><th scope="col" role="columnheader">Vencimento</th>
              <th scope="col" role="columnheader" className="numero">Valor (R$ mi)</th><th scope="col" role="columnheader" className="numero">% da soma</th>
              <th scope="col" role="columnheader"><span className="so-leitor">Proporção</span></th></tr></thead>
            <tbody role="rowgroup">{maiores.map((a, i) => { const semCodigo = identificacaoDaPosicao(a).semCodigo; return <tr key={a.ordem} role="row">
              <td role="cell" className="numero ordem">{i + 1}</td>
              <th scope="row" role="rowheader" className="quebra"><Identificacao ativo={a} /></th>
              <td role="cell" data-rotulo="Tipo">{a.tipo ?? <NaoDivulgado />}</td>
              <td role="cell" data-rotulo="Emissor informado" className="quebra">{a.emissor ?? <NaoDivulgado />}</td>
              <td role="cell" data-rotulo="Vencimento" className="numero-esq">{a.dataVencimento ? <span className="mono-dado">{dataCurta(a.dataVencimento)}</span> : <NaoDivulgado />}</td>
              <td role="cell" data-rotulo="Valor (R$ mi)" className="numero">{numeroFixo(a.valor / 1e6, 2)}</td>
              <td role="cell" data-rotulo="% da soma" className="numero">{percentual(a.fracao) ?? <NaoDivulgado>não calculado</NaoDivulgado>}</td>
              <td role="cell" className="celula-barra"><Barra fracao={a.fracao} hachurada={semCodigo} /></td></tr>; })}</tbody>
          </table>
        </div>
        <p className="nota-rodape">Barra hachurada: título de crédito sem código reconhecido na linha importada. A barra cheia vale 100% da soma das posições.</p>
        <FonteInforme informe={t} trimestral />
      </Caderno>}

      {comPosicoesAptas && temVencimentos && <Caderno id="vencimentos" titulo="Vencimentos declarados" lado={<Carimbo informe={t} trimestral />}>
        <p>Valor das posições pelo ano da data de vencimento que o fundo escreveu no informe. Só entram as linhas com data.</p>
        <div className="colunas-2 vencimentos">
          <VencimentosPorAno vencimentos={vencimentos} dataReferencia={t.dataReferencia}
            titulo={'Vencimentos declarados de ' + ticker + ', por ano'} fonte={<FonteFigura informe={t} trimestral />} />
          <div>
            <h3>Com e sem data</h3>
            <Pontilhada itens={[
              { rotulo: 'Com data declarada', valor: milhoes(vencimentos.comData.valor), nota: plural(vencimentos.comData.posicoes, 'posição', 'posições'), calculo: true },
              { rotulo: 'Sem data declarada', calculo: true, valor: milhoes(vencimentos.semData.valor),
                nota: plural(vencimentos.semData.posicoes, 'posição', 'posições') + (percentual(vencimentos.semData.fracao) ? ' · ' + percentual(vencimentos.semData.fracao) + ' da soma' : '') },
            ]} />
            <Barra fracao={vencimentos.semData.fracao} hachurada />
            <p className="nota-rodape">Parte hachurada: posições sem data, fora do gráfico. Ausência de data não é prazo desconhecido de crédito.
              Muitos tipos de ativo, como cotas de fundos e ações, não têm vencimento.</p>
          </div>
        </div>
      </Caderno>}

      {/* Acompanhamentos por fundo (app/componentes/papel). Radar e conciliação leem a resposta dos endpoints do
          backend como ela vem e dizem o próprio estado (sem dados, pendente de revisão, não disponível para o fundo);
          resultado e distribuição vêm de /api/v1/.../dividendos; fundo sem série validada diz isso, sem número. */}
      {pecas && <>
        <Caderno id="credito" titulo="Radar de crédito">
          <RadarCredito ficha={f} conciliacao={conciliacaoRevisada} ticker={ticker} dados={radar.dados ?? null} modo={radar.modo} />
          <h3>Atos e comunicados com documento</h3>
          <EventosCredito ficha={f} radar={radarConferido} ticker={ticker} dados={eventos.dados ?? null} modo={eventos.modo} nivel={4} />
        </Caderno>
        <Caderno id="conciliacao" titulo="Conciliação de carteira">
          {/* Fundo que só tem a conciliação por mês (rota geral 404) mostra só ela; quem não tem nenhuma mostra o estado da geral. */}
          {(conciliacao.modo !== 'ausente' || conciliacaoDoMes.modo === 'ausente')
            && <ConciliacaoCarteira ficha={f} ticker={ticker} dados={conciliacao.dados ?? null} modo={conciliacao.modo} />}
          {conciliacaoDoMes.modo !== 'ausente' && <>
            <h3>Conciliação do mês do informe</h3>
            <ConciliacaoCompetencia ficha={f} ticker={ticker} competencia={mesDoInforme} dados={conciliacaoDoMes.dados ?? null} modo={conciliacaoDoMes.modo} nivel={4} />
          </>}
        </Caderno>
        <Caderno id="dividendos" titulo="Resultado e distribuição">
          <DistribuicaoMensal ticker={ticker} dados={distribuicao.dados ?? null} modo={distribuicao.modo} />
          <h3>Resultado trimestral declarado à CVM</h3>
          <ResultadoTrimestral ticker={ticker} dados={trimestral.dados ?? null} modo={trimestral.modo} nivel={4} />
        </Caderno>
      </>}

      {carteira !== 'indisponivel' && <Caderno id="historico" titulo="Histórico" lado={datasTrimestrais?.estado === 'com-dados'
        ? <span className="carimbo">{plural(datasTrimestrais.datas.length, 'data trimestral', 'datas trimestrais')}</span>
        : <span className="carimbo carimbo-ausente">Sem histórico trimestral</span>}>
        <p>O que existe aqui: os totais da carteira que o fundo declarou em cada informe trimestral importado, por data de referência e versão.
          O que não existe: a série mês a mês de patrimônio e de cotistas.</p>
        {/* Carteira trimestral por data e versão (/api/v1/fundos/papel/{ticker}/carteira): a peça diz o próprio estado. */}
        <HistoricoCarteira ticker={ticker} competencias={datasHistorico} carteira={informeHistorico} parametro={parametroHistorico} pagina={pagina} />

        {/* Série mensal de patrimônio e cotistas: o endpoint não existe. O caminho antigo continua desligado
            (FUNDO_PAPEL_HISTORICO=1) e, sem ele, a seção diz o que falta. */}
        <div className="historico-mensal">
          <h3>Série mensal de patrimônio e cotistas</h3>
          {historico ? <>
            <p>Números do informe mensal, mês a mês. Mês sem informe interrompe a linha; nada é estimado entre dois pontos.</p>
            <div className="colunas-2 historico">
              {historico.campos.includes('patrimonioLiquido') && <SerieMensal meses={historico.meses} campo="patrimonioLiquido" formato="reais"
                rotulo="patrimônio líquido" titulo={'Patrimônio líquido de ' + ticker + ', mês a mês'} />}
              {historico.campos.includes('numeroCotistas') && <SerieMensal meses={historico.meses} campo="numeroCotistas" formato="contagem"
                rotulo="cotistas" titulo={'Cotistas de ' + ticker + ', mês a mês'} />}
            </div>
            <p className="nota-rodape">Fonte: informes mensais do fundo no Portal de Dados Abertos da CVM, uma versão por competência.</p>
          </> : <>
            <p>Do informe mensal, esta base guarda um retrato só: o mais recente. A série mês a mês ainda não é servida.</p>
            <Pontilhada itens={[
              { rotulo: 'Informe mensal disponível', valor: m ? competencia(m.competencia) + ' · v' + m.versao : <NaoDivulgado>nenhum importado</NaoDivulgado> },
              { rotulo: 'Informe trimestral disponível', valor: t ? dataT + ' · v' + t.versao : <NaoDivulgado>nenhum importado</NaoDivulgado>,
                nota: t && dataAberta ? 'o mais recente; as outras datas estão na tabela acima' : null },
              { rotulo: 'Série mês a mês de patrimônio e cotistas', valor: <NaoDivulgado>ainda não servida</NaoDivulgado> },
            ]} />
            <p className="nota-rodape">Um ponto só não é série: por isso não há gráfico de patrimônio nem de cotistas aqui.
              O gráfico acima, quando existe, é da carteira trimestral, não do patrimônio.</p>
          </>}
        </div>
      </Caderno>}

      {carteira !== 'indisponivel' && <Caderno id="carteira" titulo="Carteira declarada" lado={<Carimbo informe={t} trimestral />}>
        {carteira === 'sem-trimestral' && <Aviso bloco titulo="Sem informe trimestral importado.">
          <p>Não é possível afirmar que a carteira esteja vazia. A base ainda não tem o informe trimestral deste fundo.</p>
          <p>Por isso esta ficha não mostra composição, concentração, principais títulos nem vencimentos.</p>
        </Aviso>}
        {carteira === 'sem-posicoes' && <>
          <Aviso bloco titulo="Informe trimestral sem posições detalhadas.">
            <p>O informe aceito não contém posições detalhadas. Isso não prova que a carteira esteja vazia.</p>
            <p>Por isso esta ficha não mostra composição, concentração, principais títulos nem vencimentos.</p>
          </Aviso>
          <FonteInforme informe={t} trimestral />
        </>}
        {comPosicoes && <>
          {trimestralContestada && <p className="legenda">Linhas históricas da fonte contestada; métricas derivadas da carteira foram suspensas.</p>}
          <p>Todas as linhas do informe trimestral, como o fundo as declarou. O filtro muda só as linhas à vista.</p>
          <form action={pagina + '#carteira'} method="get" className="tools">
            <div><label htmlFor="busca-titulo">Buscar por código, nome do ativo ou emissor informado</label>
              <input id="busca-titulo" name="busca" defaultValue={filtros.busca} maxLength={100} placeholder="Ex.: 26A..." /></div>
            <div><label htmlFor="recorte-titulo">Posições</label>
              <select id="recorte-titulo" name="recorte" defaultValue={filtros.recorte}>
                <option value="todos">Todas</option><option value="credito">Só CRI/CRA</option><option value="sem-codigo">CRI/CRA sem código</option>
              </select></div>
            <div><label htmlFor="ordem-titulo">Ordenação</label>
              <select id="ordem-titulo" name="ordem" defaultValue={filtros.ordem}><option value="declarada">Como declarado</option><option value="valor">Maior valor primeiro</option></select></div>
            <button type="submit" className="botao">Filtrar posições</button>
          </form>
          <p className="legenda contagem-carteira"><span className="mono-dado">{visiveis.length}</span> de <span className="mono-dado">{ativos.length}</span> posições à vista.
            Os totais desta ficha continuam referentes à carteira completa.{filtros.ativos && <> <a href={pagina + '#carteira'}>Limpar filtros</a></>}</p>
          {visiveis.length ? <TabelaDados rotulo={'Posições declaradas de ' + ticker} densa legenda={'Carteira declarada de ' + ticker + ', em reais'}>
            <thead><tr><th scope="col" className="fixa">Título / tipo</th><th scope="col">Emissor informado</th>
              <th scope="col">Emissão / série informadas</th><th scope="col">Vencimento</th><th scope="col" className="numero">Quantidade</th>
              <th scope="col" className="numero">Valor (R$)</th><th scope="col" className="numero">Registro CSV</th></tr></thead>
            <tbody>{visiveis.map(a => <tr key={a.ordem}><th scope="row" className="fixa quebra"><Identificacao ativo={a} /><small>{a.tipo ?? 'Tipo não informado'}</small></th>
              <td className="quebra">{a.emissor ?? <NaoDivulgado />}{a.cnpjEmissorInformado && <small>CNPJ informado: <span className="mono-dado">{a.cnpjEmissorInformado}</span></small>}</td>
              <td>{a.emissao || a.serie ? <><span className="mono-dado">{a.emissao ?? <NaoDivulgado />}</span> / <span className="mono-dado">{a.serie ?? <NaoDivulgado />}</span></> : <NaoDivulgado />}</td>
              <td>{a.dataVencimento ? <span className="mono-dado">{dataCurta(a.dataVencimento)}</span> : <NaoDivulgado />}</td>
              <td className="numero">{finito(a.quantidade) ? a.quantidade.toLocaleString('pt-BR', { maximumFractionDigits: 8 }) : <NaoDivulgado />}</td>
              <td className="numero">{numeroFixo(a.valor, 2)}</td><td className="numero">{a.registroCsv ?? <NaoDivulgado />}</td></tr>)}</tbody>
          </TabelaDados> : <Aviso>Nenhuma posição corresponde ao filtro. <a href={pagina + '#carteira'}>Limpar filtros</a>.</Aviso>}
          <p className="nota-rodape">Registro CSV: posição lógica no arquivo original, com cabeçalho como registro 1. Emissão e série são textos declarados; zero não é identificador confirmado.</p>
          <FonteInforme informe={t} trimestral />
        </>}
      </Caderno>}

      {identidade && carteira !== 'indisponivel' && <Caderno id="identidade" titulo="Identidade">
        <p>De onde vem a ligação entre o código de negociação e o CNPJ da classe, e o que foi conferido na triagem do site.</p>
        <Pontilhada itens={[
          { rotulo: 'CNPJ da classe', valor: cnpjFormatado(f.cnpjClasse) },
          { rotulo: 'Origem do vínculo entre código e CNPJ', valor: identidade.fonteTicker
            ? <a href={identidade.fonteTicker} target="_blank" rel="noreferrer">{new URL(identidade.fonteTicker).hostname}</a> : null },
          { rotulo: 'Público-alvo na triagem', valor: identidade.publicoAlvo && <span data-origem="api">{identidade.publicoAlvo}</span>,
            nota: identidade.competenciaTriagem ? 'fotografia de ' + competencia(identidade.competenciaTriagem) + ', não verificação permanente' : null },
          { rotulo: 'Documento da triagem', valor: identidade.fonteTriagem
            ? <a href={identidade.fonteTriagem} target="_blank" rel="noreferrer">{new URL(identidade.fonteTriagem).hostname}</a> : null },
          ...(identidade.isin ? [{ rotulo: 'Código ISIN de negociação confirmado', valor: identidade.isin }] : []),
          ...identidade.aliases.map(a => ({ rotulo: 'Antes negociado como ' + a.ticker,
            valor: a.fimExclusivo ? 'até antes de ' + dataCurta(a.fimExclusivo) : <NaoDivulgado>data não divulgada</NaoDivulgado>,
            nota: a.fonteUrl ? <a href={a.fonteUrl} target="_blank" rel="noreferrer">documento em {new URL(a.fonteUrl).hostname}</a> : null })),
        ]} />
        {identidade.observacao && <p className="nota-rodape">Observação da base: <span data-origem="api">{identidade.observacao}</span></p>}
        <p className="nota-rodape">O público-alvo é o que constava no documento da triagem naquele mês. O site não acompanha mudanças depois dela.
          O código ISIN é o identificador internacional do título; ele só aparece quando foi confirmado.</p>
      </Caderno>}
    </div>
  </Moldura>;
}
