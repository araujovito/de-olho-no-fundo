// /lookthrough na direção Z, "Relatório": linha corrida, título leve e a competência como ficha técnica (CDA, versão
// do cálculo, PL); depois seções numeradas com título nominal, o número no corpo da frase, tabelas densas e uma linha
// "Fonte:" no pé de cada bloco. As notas que no site são caixa (por que a indireta com devedor é zero, emissor não é
// devedor, lacunas) viram texto pequeno. As tabelas são as mesmas do site (lookthrough/tabelas.jsx).
import Aviso from '../componentes/Aviso';
import { FontesDoBloco } from '../componentes/LinhaDeFonte';
import { linkDocumento } from '../devedores.mjs';
import { DecomposicaoPl, decomposicaoDoLookThrough } from '../graficos/index.mjs';
import { competencia, devedoresLookThroughValidos, emMilhoes, linhasDeEmissores, linhasNaoDetalhadas, pct,
  somaConfere } from '../lookthrough.mjs';
import { FichaDaLigacao, TabelaDevedoresLT, TabelaEmissores, TabelaEvidencias, TabelaMotivos, TabelaNaoDetalhada, TabelaResumo,
  dataSimples } from '../lookthrough/tabelas';
import { respostaDoPl } from '../narrativa.mjs';
import CadeiaIndireta from '../lookthrough/CadeiaIndireta';
import { mostrarCadeia, tituloCadeia } from '../lookthrough-cadeia.mjs';
import { Corrido, Fonte, Q, Secao } from './relatorio';

const pct1 = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 });
const PARCELAS_VISIVEIS = 12;

/** Índice "Nesta página" sob Z, com o mesmo número que o CSS põe no título. */
export function secoesZ(comDevedores, selecionada) {
  return [['#informacoes', 'Informações gerais'], ['#divisao', 'Composição do PL'], ['#resumo', 'Resumo em três parcelas'],
    ...(mostrarCadeia(selecionada) ? [['#cadeia-indireta', tituloCadeia]] : []),
    ...(comDevedores ? [['#devedores-lookthrough', 'Exposição por devedor']] : []),
    ['#emissores', 'Por emissor declarado'], ['#nao-detalhado', 'Parcelas não detalhadas'], ['#recuperacao', 'Casos de recuperação']]
    .map(([h, r], i) => [h, i + 1 + ' ' + r]);
}

const cdaRaiz = v => ({ texto: `CDA do RURA11 ${competencia(v.competencia)}, documento ${v.documentoRaiz}`, href: linkDocumento(v.documentoRaiz) });

function Informacoes({ vigente, r, meses, nd }) {
  const comp = competencia(vigente.competencia);
  const href = linkDocumento(vigente.documentoRaiz);
  return <Secao id="informacoes" titulo="Informações gerais" canto={'CDA ' + comp}>
    <dl className="z-pares">
      <div><dt>Competência da CDA</dt><dd><Q href={href} rotulo={`${comp}: abrir a CDA do RURA11 no Fundos.NET`}>{comp}</Q>
        <small>trimestral, chega até 45 dias depois do fim do mês</small></dd></div>
      <div><dt>Patrimônio líquido (PL)</dt><dd>{r ? <Q href={href} rotulo={`R$ ${emMilhoes(r.patrimonioLiquido)} milhões: PL declarado na CDA ${comp}`}>
        R$ {emMilhoes(r.patrimonioLiquido)} milhões</Q> : 'Não informado'}<small>declarado na CDA</small></dd></div>
      <div><dt>Versão do cálculo</dt><dd>{vigente.versaoVigente ?? 'Não informada'}<small>só cálculos aptos à publicação</small></dd></div>
      <div><dt>Soma das três parcelas</dt><dd>{r ? (somaConfere(r) ? 'Igual ao PL' : 'Diferente do PL') : 'Não informada'}
        <small>conferida ao centavo</small></dd></div>
      <div><dt>CDA gerada em</dt><dd>{dataSimples(vigente.geradoEm)}</dd></div>
      <div><dt>Não detalhado</dt><dd>{nd ? `${linhasNaoDetalhadas(nd).length} parcelas · ${pct(nd.total?.percentualDoPl)} do PL` : 'Não informado'}</dd></div>
      <div className="z-par-largo"><dt>Competências publicadas</dt><dd>{meses.length > 1
        ? `${meses.length}, de ${competencia(meses.at(-1))} a ${competencia(meses[0])}` : comp}</dd></div>
    </dl>
    <p className="z-legenda">Posições com prazo de confidencialidade ficam agregadas, sem emissor, código ou quantidade.</p>
    <Fonte partes={[cdaRaiz(vigente)]} />
  </Secao>;
}

function Divisao({ respostas, selecionada }) {
  const porMes = respostas.filter(x => x?.modo === 'api' && x.dados).map(x => x.dados)
    .sort((a, b) => a.competencia.localeCompare(b.competencia));
  const competencias = porMes.map(decomposicaoDoLookThrough).filter(Boolean);
  const escolhida = porMes.find(x => x.competencia === selecionada);
  const r = escolhida ? respostaDoPl(escolhida) : null;
  return <Secao id="divisao" titulo="Composição do PL" canto={competencias.length > 0 && competencias.length + ' competências · R$ e % do PL'}>
    {competencias.length === 0 ? <Aviso>{respostas.some(x => x?.modo === 'erro')
      ? 'Não foi possível consultar a divisão do PL por devedor agora.'
      : 'Não há divisão do PL por devedor publicada. Nenhum valor foi estimado.'}</Aviso> : <>
      {r && <p className="z-texto">Em {competencia(escolhida.competencia)}, {pct1.format(r.percentual)}% do PL chega a um devedor com
        nome; a parte indireta{r.percentualAteEmissor !== null ? ' (' + pct1.format(r.percentualAteEmissor) + '% do PL)' : ''} para
        no emissor.</p>}
      <div className="z-lt-blocos z-lt-divisao"><DecomposicaoPl competencias={competencias} destaque={selecionada} papeis
        titulo={`Como o PL se divide: ${competencia(competencias[0].competencia)} a ${competencia(competencias.at(-1).competencia)}`}
        fonte={escolhida && <FontesDoBloco linhas={[
          { documento: 'CDA do RURA11', url: linkDocumento(escolhida.documentoCdaRaiz), id: escolhida.documentoCdaRaiz,
            competencia: escolhida.competencia, coletadoEm: escolhida.coletadoEmCdaRaiz },
          { documento: 'Relatório Gerencial', url: linkDocumento(escolhida.documentoRelatorioRaiz), id: escolhida.documentoRelatorioRaiz,
            competencia: escolhida.competencia },
        ]} />} /></div>
      {r?.indiretaParaNoEmissor && <p className="z-nota" role="note"><strong>Por que &quot;Indireta, com devedor&quot; é R$ 0,00.</strong>{' '}
        O emissor declarado é quem a CDA aponta como emissor do título. Num CRA (certificado de recebíveis do agronegócio), o emissor é a securitizadora, empresa que emite o título.
        {' '}O cálculo usa o Relatório Gerencial, relatório mensal da gestora, publicado no Fundos.NET, sistema da B3.
        {' '}Neste mês, o cálculo não ligou títulos indiretos a devedores. R$ 0,00 no cálculo não significa ausência de exposição indireta.</p>}
    </>}
  </Secao>;
}

function Resumo({ r, fonte }) {
  return <Secao id="resumo" titulo="Resumo em três parcelas" canto={'CDA ' + competencia(r.competencia) + ' · R$ milhões'}>
    <p className="z-legenda">Cada posição de cada carteira vai para um lugar só. A cota de um fundo investido some em favor
      do conteúdo dele, na proporção do RURA11. O que não pôde ser aberto fica como não detalhado, com o tamanho e o motivo.</p>
    <TabelaResumo r={r} z />
    <p className="z-legenda">A direta inclui R$ {emMilhoes(r.diretaDiferencaSaldoPl)} milhões de diferença entre o PL declarado e a soma
      das posições da própria CDA do RURA11. Essa diferença é do balanço do fundo; não é exposição a terceiro.
      {Number(r.foraDoPatrimonio) !== 0 && <> Derivativos na proporção do RURA11, fora das somas: R$ {emMilhoes(r.foraDoPatrimonio)} milhões.</>}</p>
    {r.naoDetalhadoPorMotivo?.length > 0 && <>
      <h3 className="z-h3">Não detalhado, por motivo</h3>
      <TabelaMotivos r={r} z />
    </>}
    <Fonte partes={[fonte, { texto: 'CDAs dos fundos investidos, um link em cada linha' }]} />
  </Secao>;
}

function Devedores({ resposta, fonte }) {
  return <Secao id="devedores-lookthrough" titulo="Exposição por devedor" canto={'CDA ' + competencia(resposta.competencia) + ' · R$ milhões'}>
    <p className="z-legenda">Direta mais indireta, por devedor. A ligação ao devedor vem da conciliação, a ligação de cada linha
      do relatório a uma posição da CDA.</p>
    {resposta.aviso && <p className="z-nota" data-origem="api">{resposta.aviso}</p>}
    <TabelaDevedoresLT resposta={resposta} z />
    <Fonte partes={[fonte, { texto: 'Relatórios Gerenciais da conciliação' }]} />
  </Secao>;
}

function Emissores({ resposta, estado, fonte, limite }) {
  return <Secao id="emissores" titulo="Exposição por emissor declarado" canto={resposta && limite + ' maiores · R$ milhões'}>
    {!resposta ? <Aviso>{estado === 'ausente' ? 'Sem exposição por emissor nesta competência.'
      : 'Não foi possível consultar as exposições por emissor agora.'}</Aviso> : <>
      <p className="z-legenda">A soma do que o RURA11 tem em títulos de cada emissor, pela soma direta + indireta. Num CRA
        (certificado de recebíveis do agronegócio), o emissor é a securitizadora, empresa que emite o título. Cada emissor
        aparece com o CNPJ, o número de registro na Receita Federal.</p>
      <p className="z-nota" role="note"><strong>Emissor declarado não é devedor.</strong> <span data-origem="api">{resposta.aviso}</span></p>
      <TabelaEmissores linhas={linhasDeEmissores(resposta)} z />
      <p className="z-legenda">Direta: posições da CDA do RURA11. Indireta: a parte do RURA11 nas posições que os fundos
        investidos declaram; as linhas "via" abrem a indireta por fundo declarante. Entram só posições do ativo, com o
        sinal do documento. Posição sem emissor declarado (títulos públicos, imóveis, depósito com emissor "DEFINIR") não
        aparece aqui; está no resumo.</p>
      <Fonte partes={[fonte, { texto: 'CDAs dos fundos investidos, um link em cada linha' }]} />
    </>}
  </Secao>;
}

function NaoDetalhado({ resposta, estado, nomes }) {
  const linhas = linhasNaoDetalhadas(resposta);
  return <Secao id="nao-detalhado" titulo="Parcelas não detalhadas" canto={resposta && 'R$ milhões'}>
    {!resposta ? <Aviso>{estado === 'ausente' ? 'Sem parcelas não detalhadas nesta competência.'
      : 'Não foi possível consultar as parcelas não detalhadas agora.'}</Aviso> : <>
      <p className="z-texto">{linhas.length} parcelas somam R$ {emMilhoes(resposta.total?.valor)} milhões, {pct(resposta.total?.percentualDoPl)} do
        PL.</p>
      <p className="z-legenda">Cada uma vem com o motivo, os números que o justificam e o nó do XML de onde saiu. Divergência é
        dado. Quando o PL do investido não fecha com as posições que ele declara, os dois números aparecem, e o projeto não
        escolhe um lado.</p>
      <TabelaNaoDetalhada linhas={linhas.slice(0, PARCELAS_VISIVEIS)} nomes={nomes} rotulo="Maiores parcelas não detalhadas" z />
      {linhas.length > PARCELAS_VISIVEIS && <details className="z-conferencia">
        <summary>Demais parcelas ({linhas.length - PARCELAS_VISIVEIS})</summary>
        <TabelaNaoDetalhada linhas={linhas.slice(PARCELAS_VISIVEIS)} nomes={nomes} rotulo="Demais parcelas não detalhadas" z />
      </details>}
      <p className="z-legenda">Nível 1 é cota que o RURA11 detém; nível 2 ou 3, cota dentro de um fundo investido ("via"
        diz por onde). Valores do detalhe em reais, como declarados.</p>
      <Fonte partes={[{ texto: 'a CDA indicada em cada linha, com o nó do XML; a CDA do investido traz os números do detalhe' }]} />
    </>}
  </Secao>;
}

function Ligacoes({ resposta, estado }) {
  const lista = resposta?.ligacoes ?? [];
  return <Secao id="recuperacao" titulo="Casos de recuperação" canto="do título original ao fundo veículo">
    {!resposta ? <Aviso>{estado === 'ausente'
      ? 'CRA (certificado de recebíveis do agronegócio) que virou cota de fundo veículo: sem ligação nesta competência.'
      : 'Não foi possível consultar as ligações de recuperação agora.'}</Aviso>
      : lista.length === 0 ? <Aviso>Nenhuma ligação gravada nesta competência.</Aviso> : <>
      <p className="z-legenda">Quando um crédito em recuperação vira cota de um fundo veículo, a ligação entre o CRA original e
        o veículo só é feita com evidência documental. O que nenhum documento diz fica escrito como lacuna.
        As evidências citam a DF (demonstrações financeiras) e taxas em CDI (taxa de juros de referência
        entre bancos). Citam também provisões, valores que o fundo separa porque pode não receber tudo.</p>
      {lista.map(l => <div key={l.veiculoCnpj} className="z-ligacao">
        <h3 className="z-h3">{l.devedorNoRelatorio} → {l.veiculoNome}</h3>
        <FichaDaLigacao l={l} comp={resposta.competencia} className="z-pares" />
        <h4 className="z-h4">Evidências</h4>
        <TabelaEvidencias l={l} z />
        {l.lacunas?.length > 0 && <div className="z-nota" role="note"><strong>Lacunas declaradas</strong>
          <ul data-origem="api">{l.lacunas.map(t => <li key={t}>{t}</li>)}</ul></div>}
      </div>)}
      <Fonte partes={[{ texto: 'Relatórios Gerenciais, DF, CDAs e cadastro do Fundos.NET, um link em cada evidência' }]} />
    </>}
  </Secao>;
}

export function LookThroughZ({ meses, selecionada, vigente, divisoes, r, estadoResumo, devedores, emissores, naoDetalhado, ligacoes,
  nomes, manter, limiteEmissores }) {
  const comp = competencia(selecionada);
  const fonte = vigente ? cdaRaiz(vigente) : null;
  const nd = naoDetalhado?.modo === 'api' ? naoDetalhado.dados : null;
  return <>
    <Corrido dados={'dados de ' + comp} />
    <header className="z-titulo">
      <h1>Fiagros dentro do Fiagro <span>RURA11 · fundos do agronegócio abertos até o emissor ou o devedor</span></h1>
      <p className="z-lede">A carteira declarada (CDA) de cada fundo investido, aberta na proporção do RURA11, com os números
        de {comp}, o mês a que se referem.</p>
      <p className="z-como-ler">A CDA é trimestral e chega até 45 dias depois do fim do mês. O PL
        (patrimônio líquido) se divide em direta, indireta detalhada e não detalhada. Exposição é quanto o fundo tem aplicado
        em cada emissor ou devedor.</p>
      <p className="z-mais"><a href="/#pl">Ficha do RURA11</a> · <a href={'/devedores?competencia=' + selecionada}>Devedores</a></p>
    </header>
    {meses.length > 1 && <form className="tools z-form" method="get" action="/lookthrough">
      <div><label htmlFor="competencia">Competência da CDA</label>
        <select id="competencia" name="competencia" defaultValue={selecionada}>
          {meses.map(m => <option key={m} value={m}>{competencia(m)}</option>)}</select></div>
      {Object.entries(manter).map(([k, v]) => <input key={k} type="hidden" name={k} value={v} />)}
      <button type="submit" className="botao">Consultar</button>
    </form>}

    {vigente && <Informacoes vigente={vigente} r={r} meses={meses} nd={nd} />}
    <Divisao respostas={divisoes} selecionada={selecionada} />
    {/* sem resumo a seção fica, com o aviso: o índice e a numeração do CSS contam com ela em todas as competências */}
    {r ? <Resumo r={r} fonte={fonte} /> : <Secao id="resumo" titulo="Resumo em três parcelas">
      <Aviso>{estadoResumo === 'ausente' ? 'Não há carteira aberta publicada nesta competência; nenhum valor foi estimado.'
        : 'Não foi possível consultar o resumo agora.'}</Aviso></Secao>}
    <CadeiaIndireta selecionada={selecionada} z />
    {devedores?.modo === 'api' && devedoresLookThroughValidos(devedores.dados) && <Devedores resposta={devedores.dados} fonte={fonte} />}
    <Emissores resposta={emissores?.modo === 'api' ? emissores.dados : null} estado={emissores?.modo} fonte={fonte} limite={limiteEmissores} />
    <NaoDetalhado resposta={nd} estado={naoDetalhado?.modo} nomes={nomes} />
    <Ligacoes resposta={ligacoes?.modo === 'api' ? ligacoes.dados : null} estado={ligacoes?.modo} />
  </>;
}
