import cssNavegacao from './navegacao.module.css';
import Aviso from '../componentes/Aviso';
import LinhaDeFonte from '../componentes/LinhaDeFonte';
import Moldura, { ultimaColeta } from '../moldura';
import { consultar } from '../api.mjs';
import { linkDocumento } from '../devedores.mjs';
import { DecomposicaoPl, decomposicaoDoLookThrough } from '../graficos/index.mjs';
import { metadados } from '../metadados.mjs';
import { respostaDoPl } from '../narrativa.mjs';
import { competencia, devedoresLookThroughValidos, emMilhoes, escolherCompetencia, linhasDeEmissores, linhasNaoDetalhadas, pct,
  resumoValido } from '../lookthrough.mjs';
import { direcaoDaPagina } from '../ousado/direcao.mjs';
import { LookThroughZ, secoesZ } from '../ousado/relatorio-lookthrough';
import CadeiaIndireta from './CadeiaIndireta';
import { mostrarCadeia, tituloCadeia } from '../lookthrough-cadeia.mjs';
import { FichaDaLigacao, TabelaDevedoresLT, TabelaEmissores, TabelaEvidencias, TabelaMotivos, TabelaNaoDetalhada,
  TabelaResumo, dataSimples } from './tabelas';

export const dynamic = 'force-dynamic';

export const metadata = metadados({
  titulo: 'Look-through do RURA11: os Fiagros dentro do Fiagro',
  descricao: 'Como o patrimônio do RURA11 se divide entre carteira direta, cotas de outros Fiagros abertas até o emissor e o que não pôde ser detalhado, por competência da CDA, com o nó do XML de cada parcela.',
  caminho: '/lookthrough', imagem: 'lookthrough',
});

const pct1 = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 });

/** O PL em cinco partes, em R$ (competência escolhida) e em % (todas as competências publicadas). */
function Divisao({ respostas, selecionada }) {
  const porMes = respostas.filter(r => r?.modo === 'api' && r.dados).map(r => r.dados)
    .sort((a, b) => a.competencia.localeCompare(b.competencia));
  const competencias = porMes.map(decomposicaoDoLookThrough).filter(Boolean);
  const escolhida = porMes.find(r => r.competencia === selecionada);
  const r = escolhida ? respostaDoPl(escolhida) : null;
  return <section id="divisao" className="secao" aria-labelledby="titulo-divisao">
    <div className="secao-cab"><h2 id="titulo-divisao">Como o PL se divide</h2>
      {competencias.length > 0 && <span className="data-base">{competencias.length} competências da CDA · R$ e % do PL</span>}</div>
    {competencias.length === 0 ? <Aviso>{respostas.some(x => x?.modo === 'erro')
      ? 'Não foi possível consultar a divisão do PL por devedor agora.'
      : 'Não há divisão do PL por devedor publicada. Nenhum valor foi estimado.'}</Aviso> : <>
      {r && <p className="resposta"><strong className="num-resposta">{pct1.format(r.percentual)}% do PL</strong>{' '}
        chega a um devedor com nome em {competencia(escolhida.competencia)}; a parte indireta
        {r.percentualAteEmissor !== null ? ' (' + pct1.format(r.percentualAteEmissor) + '% do PL)' : ''} para no emissor.</p>}
      <DecomposicaoPl competencias={competencias} destaque={selecionada}
        titulo={`Como o PL se divide: ${competencia(competencias[0].competencia)} a ${competencia(competencias.at(-1).competencia)}`}
        fonte={escolhida && <>
          <LinhaDeFonte documento="CDA do RURA11" url={linkDocumento(escolhida.documentoCdaRaiz)} id={escolhida.documentoCdaRaiz}
            competencia={escolhida.competencia} coletadoEm={escolhida.coletadoEmCdaRaiz} />
          <LinhaDeFonte documento="Relatório Gerencial" url={linkDocumento(escolhida.documentoRelatorioRaiz)}
            id={escolhida.documentoRelatorioRaiz} competencia={escolhida.competencia} />
        </>} />
      {r?.indiretaParaNoEmissor && <Aviso role="note" titulo="Por que &quot;Indireta, com devedor&quot; é R$ 0,00.">
        O emissor declarado é quem a CDA aponta como emissor do título. Num CRA (certificado de recebíveis do agronegócio), o emissor é a securitizadora, empresa que emite o título.
        {' '}O cálculo usa o Relatório Gerencial, relatório mensal da gestora, publicado no Fundos.NET, sistema da B3.
        {' '}Neste mês, o cálculo não ligou títulos indiretos a devedores. R$ 0,00 no cálculo não significa ausência de exposição indireta.</Aviso>}
    </>}
  </section>;
}

const BASE = '/api/fundos/rura11/lookthrough';
const LIMITE_EMISSORES = 20;
const PARCELAS_VISIVEIS = 12;

function Resumo({ r }) {
  return <section id="resumo" className="secao" aria-labelledby="titulo-resumo">
    <div className="secao-cab"><h2 id="titulo-resumo">Resumo: o PL em três parcelas</h2>
      <span className="data-base">CDA <strong>{competencia(r.competencia)}</strong> · R$ milhões</span></div>
    <p className="muted">Cada posição de cada carteira vai para um lugar só. A cota de um fundo investido some em favor
      do conteúdo dele, na proporção do RURA11. O que não pôde ser aberto fica como não detalhado, com o tamanho e o motivo.</p>
    <TabelaResumo r={r} />
    <p className="legenda">A direta inclui {emMilhoes(r.diretaDiferencaSaldoPl)} de diferença entre o PL declarado e a soma
      das posições da própria CDA do RURA11. Essa diferença é do balanço do fundo; não é exposição a terceiro.
      {Number(r.foraDoPatrimonio) !== 0 && <> Derivativos na proporção do RURA11, fora das somas: {emMilhoes(r.foraDoPatrimonio)}.</>}</p>
    {r.naoDetalhadoPorMotivo?.length > 0 && <>
      <h3>Não detalhado, por motivo</h3>
      <TabelaMotivos r={r} />
    </>}
  </section>;
}

function Emissores({ resposta, estado }) {
  const linhas = linhasDeEmissores(resposta);
  return <section id="emissores" className="secao" aria-labelledby="titulo-emissores">
    <div className="secao-cab"><h2 id="titulo-emissores">Maiores exposições por emissor declarado</h2>
      {resposta && <span className="data-base">{LIMITE_EMISSORES} maiores pela soma direta + indireta · R$ milhões</span>}</div>
    {!resposta ? <Aviso>{estado === 'ausente' ? 'Sem exposição por emissor nesta competência.'
      : 'Não foi possível consultar as exposições por emissor agora.'}</Aviso> : <>
      <p className="muted">A soma do que o RURA11 tem em títulos de cada emissor. Num CRA (certificado de recebíveis do
        agronegócio), o emissor é a securitizadora, empresa que emite o título. Cada emissor aparece com o CNPJ, o número
        de registro na Receita Federal.</p>
      <Aviso role="note"><strong>Emissor declarado não é devedor.</strong> <span data-origem="api">{resposta.aviso}</span></Aviso>
      <TabelaEmissores linhas={linhas} />
      <p className="legenda">Direta: posições da CDA do RURA11. Indireta: a parte do RURA11 nas posições que os fundos
        investidos declaram; as linhas "via" abrem a indireta por fundo declarante. Entram só posições do ativo, com o
        sinal do documento. Posição sem emissor declarado (títulos públicos, imóveis, depósito com emissor "DEFINIR") não
        aparece aqui; está no resumo.</p>
    </>}
  </section>;
}

function NaoDetalhado({ resposta, estado, nomes }) {
  const linhas = linhasNaoDetalhadas(resposta);
  return <section id="nao-detalhado" className="secao" aria-labelledby="titulo-nao-detalhado">
    <div className="secao-cab"><h2 id="titulo-nao-detalhado">O que ficou não detalhado</h2>
      {resposta && <span className="data-base">{linhas.length} parcelas · {emMilhoes(resposta.total?.valor)} R$ mi
        ({pct(resposta.total?.percentualDoPl)} do PL)</span>}</div>
    {!resposta ? <Aviso>{estado === 'ausente' ? 'Sem parcelas não detalhadas nesta competência.'
      : 'Não foi possível consultar as parcelas não detalhadas agora.'}</Aviso> : <>
      <p className="muted">Cada parcela com o motivo, os números que o justificam e o nó do XML de onde saiu. Divergência
        é dado. Quando o PL do investido não fecha com as posições que ele declara, os dois números aparecem, e o projeto
        não escolhe um lado.</p>
      <TabelaNaoDetalhada linhas={linhas.slice(0, PARCELAS_VISIVEIS)} nomes={nomes} rotulo="Maiores parcelas não detalhadas" />
      {linhas.length > PARCELAS_VISIVEIS && <details className="historico">
        <summary>Demais parcelas ({linhas.length - PARCELAS_VISIVEIS})</summary>
        <TabelaNaoDetalhada linhas={linhas.slice(PARCELAS_VISIVEIS)} nomes={nomes} rotulo="Demais parcelas não detalhadas" />
      </details>}
      <p className="legenda">Nível 1 é cota que o RURA11 detém; nível 2 ou 3, cota dentro de um fundo investido ("via"
        diz por onde). O nó do XML está na CDA indicada; a CDA do investido é a que traz os números do detalhe. Valores
        do detalhe em reais, como declarados.</p>
    </>}
  </section>;
}

function Ligacoes({ resposta, estado }) {
  const lista = resposta?.ligacoes ?? [];
  return <section id="recuperacao" className="secao" aria-labelledby="titulo-recuperacao">
    <div className="secao-cab"><h2 id="titulo-recuperacao">Casos de recuperação: do CRA ao fundo veículo</h2></div>
    {!resposta ? <Aviso>{estado === 'ausente'
      ? 'CRA (certificado de recebíveis do agronegócio) que virou cota de fundo veículo: sem ligação nesta competência.'
      : 'Não foi possível consultar as ligações de recuperação agora.'}</Aviso>
      : lista.length === 0 ? <Aviso>Nenhuma ligação gravada nesta competência.</Aviso> : <>
      <p className="muted">Quando um crédito em recuperação vira cota de um fundo veículo, a ligação entre o CRA original e
        o veículo só é feita com evidência documental. O que nenhum documento diz fica escrito como lacuna. As evidências
        citam a DF (demonstrações financeiras) e taxas em CDI (taxa de juros de referência entre bancos). Citam também provisões, valores
        que o fundo separa porque pode não receber tudo.</p>
      {lista.map(l => <div key={l.veiculoCnpj} className="ligacao">
        <h3>{l.devedorNoRelatorio} → {l.veiculoNome}</h3>
        <FichaDaLigacao l={l} comp={resposta.competencia} className="ficha" />
        <h3 className="sub">Evidências</h3>
        <TabelaEvidencias l={l} />
        {l.lacunas?.length > 0 && <Aviso bloco titulo="Lacunas declaradas">
          <ul data-origem="api">{l.lacunas.map(t => <li key={t}>{t}</li>)}</ul></Aviso>}
      </div>)}
    </>}
  </section>;
}

/** Lugar previsto para a exposição por devedor (direta + indireta); só aparece quando a API a servir. */
function DevedoresLookThrough({ resposta }) {
  if (!devedoresLookThroughValidos(resposta)) return null;
  return <section id="devedores-lookthrough" className="secao" aria-labelledby="titulo-devedores-lt">
    <div className="secao-cab"><h2 id="titulo-devedores-lt">Exposição por devedor, direta + indireta</h2>
      <span className="data-base">CDA <strong>{competencia(resposta.competencia)}</strong> · R$ milhões</span></div>
    <p className="muted">Direta mais indireta, por devedor. A ligação ao devedor vem da conciliação, a ligação de cada linha
      do relatório a uma posição da CDA.</p>
    {resposta.aviso && <p className="muted" data-origem="api">{resposta.aviso}</p>}
    <TabelaDevedoresLT resposta={resposta} />
  </section>;
}

export default async function PaginaLookThrough({ searchParams }) {
  const parametros = await searchParams;
  const pedida = parametros?.competencia;
  const lista = await consultar(BASE);
  const { meses, selecionada } = escolherCompetencia(lista.dados, typeof pedida === 'string' ? pedida : null);
  const vigente = (lista.dados ?? []).find(c => c?.competencia === selecionada);
  const [resumo, emissores, naoDetalhado, ligacoes, devedores] = selecionada ? await Promise.all([
    consultar(BASE + '/' + selecionada), consultar(BASE + '/' + selecionada + '/emissores?ordem=total&limite=' + LIMITE_EMISSORES),
    consultar(BASE + '/' + selecionada + '/nao-detalhado'), consultar(BASE + '/' + selecionada + '/ligacoes-de-recuperacao'),
    consultar(BASE + '/' + selecionada + '/devedores'),
  ]) : [];
  const divisoes = await Promise.all(meses.map(m => m === selecionada ? devedores : consultar(BASE + '/' + m + '/devedores')));
  const r = resumo?.modo === 'api' && resumoValido(resumo.dados) ? resumo.dados : null;
  const nomes = Object.fromEntries((naoDetalhado?.dados?.parcelas ?? []).filter(p => p.cnpjFundo && p.nomeFundo)
    .map(p => [p.cnpjFundo, p.nomeFundo]));
  for (const e of emissores?.dados?.emissores ?? []) for (const f of e.indiretaPorFundo ?? [])
    if (f.cnpjFundo && f.nomeFundo) nomes[f.cnpjFundo] ??= f.nomeFundo;
  const atualizacao = ultimaColeta(vigente?.coletadoEm, r?.indiretaDetalhada?.fonte?.coletadoEmAte,
    r?.indiretaNaoDetalhada?.fonte?.coletadoEmAte);
  const comDevedores = devedores?.modo === 'api' && devedoresLookThroughValidos(devedores.dados);
  // Z só com competência publicada; sem ela fica o aviso do site, que já recebe os tokens.
  if (await direcaoDaPagina(parametros) === 'z' && selecionada) {
    const manter = parametros?.direcao === 'z' ? { direcao: 'z' } : {};
    return <Moldura atualizacao={atualizacao} pagina="lookthrough" direcao="z" secoes={secoesZ(comDevedores, selecionada)}>
      <LookThroughZ meses={meses} selecionada={selecionada} vigente={vigente} divisoes={divisoes} r={r} estadoResumo={resumo?.modo}
        devedores={devedores} emissores={emissores} naoDetalhado={naoDetalhado} ligacoes={ligacoes} nomes={nomes} manter={manter}
        limiteEmissores={LIMITE_EMISSORES} />
    </Moldura>;
  }
  const secoes = selecionada ? [['#divisao', 'Divisão do PL'], ['#resumo', 'Resumo'],
    ...(mostrarCadeia(selecionada) ? [['#cadeia-indireta', tituloCadeia]] : []),
    ...(comDevedores ? [['#devedores-lookthrough', 'Por devedor']] : []),
    ['#emissores', 'Por emissor declarado'], ['#nao-detalhado', 'Não detalhado'], ['#recuperacao', 'Casos de recuperação']] : [];
  return <Moldura atualizacao={atualizacao} pagina="lookthrough" secoes={secoes}
    asOf={[{ rotulo: 'CDA', valor: selecionada && competencia(selecionada) }]}>
    <div className="produto">
      <p className="tipo">RURA11 · look-through</p>
      <h1>Fiagros dentro do Fiagro<small>Abrir a carteira de cada fundo investido (fundos do agronegócio) até o
        devedor</small></h1>
    </div>
    {/* Siglas e termos da página explicados antes do primeiro bloco (docs/ROTEIRO-leitura.md, Etapas 2 e 8) */}
    <p className="legenda">A CDA é a carteira declarada pelo fundo a cada trimestre. Em cada competência, o mês a que os
      números se referem, o PL (patrimônio líquido) do RURA11 se divide em direta, indireta detalhada e não detalhada.
      Exposição é quanto o fundo tem aplicado em cada emissor ou devedor.</p>
    <p><a className={cssNavegacao.voltar} href="/#pl">Voltar à ficha do RURA11</a></p>
    {!selecionada ? <Aviso>{lista.modo === 'sem-api' ? 'O look-through vem da API do projeto, que não está configurada aqui.'
      : lista.modo === 'erro' ? 'Não foi possível consultar o look-through agora.'
        : 'Não há look-through publicado. Nenhum valor foi estimado.'}</Aviso> : <>
      <div className="secao">
        <div className="secao-cab"><h2>Competência</h2>
          {vigente && <span className="data-base">CDA gerada em {dataSimples(vigente.geradoEm)} · cálculo versão {vigente.versaoVigente}</span>}</div>
        {meses.length > 1 && <form className="tools" method="get" action="/lookthrough">
          <div><label htmlFor="competencia">Competência da CDA</label>
            <select id="competencia" name="competencia" defaultValue={selecionada}>
              {meses.map(m => <option key={m} value={m}>{competencia(m)}</option>)}</select></div>
          <button type="submit" className="botao">Consultar</button>
        </form>}
        <p className="muted">A CDA é trimestral e chega até 45 dias depois do fim do mês: estes números são de{' '}
          {competencia(selecionada)}, não de hoje. Só aparecem cálculos aptos à publicação; posições com prazo de
          confidencialidade ficam agregadas, sem emissor, código ou quantidade.</p>
        {vigente && <LinhaDeFonte documento="CDA do RURA11" url={linkDocumento(vigente.documentoRaiz)} id={vigente.documentoRaiz}
          competencia={selecionada} coletadoEm={vigente.coletadoEm} />}
      </div>
      <Divisao respostas={divisoes} selecionada={selecionada} />
      {r ? <Resumo r={r} /> : <Aviso>{resumo?.modo === 'ausente'
        ? 'Não há look-through (a carteira de cada fundo investido aberta até o devedor) publicado nesta competência.'
        : 'Não foi possível consultar o resumo do look-through agora.'}</Aviso>}
      <CadeiaIndireta selecionada={selecionada} />
      {devedores?.modo === 'api' && <DevedoresLookThrough resposta={devedores.dados} />}
      <Emissores resposta={emissores?.modo === 'api' ? emissores.dados : null} estado={emissores?.modo} />
      <NaoDetalhado resposta={naoDetalhado?.modo === 'api' ? naoDetalhado.dados : null} estado={naoDetalhado?.modo} nomes={nomes} />
      <Ligacoes resposta={ligacoes?.modo === 'api' ? ligacoes.dados : null} estado={ligacoes?.modo} />
    </>}
  </Moldura>;
}
