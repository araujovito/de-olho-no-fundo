import Aviso from '../../componentes/Aviso';
import PainelOrigem from '../../componentes/PainelOrigem';
import Selo from '../../componentes/Selo';
import LinhaDeFonte from '../../componentes/LinhaDeFonte';
import TabelaDados from '../../componentes/TabelaDados';
import Dossie from './Dossie';
import Moldura, { ultimaColeta } from '../../moldura';
import { consultar } from '../../api.mjs';
import { LinhaDoTempoDevedor, linhaDoTempo } from '../../graficos/index.mjs';
import { chaveValida, competencia, linkPagina, milhoes, montarLinhaDoTempo, situacaoNoMes } from '../../devedores.mjs';
import { notFound } from 'next/navigation';
import { metadados } from '../../metadados.mjs';
import { dossieValido } from '../../dossie.mjs';
import { direcaoDaPagina } from '../../ousado/direcao.mjs';
import { Secao } from '../../ousado/relatorio';
import { DevedorZ } from '../../ousado/relatorio-devedor';

export const dynamic = 'force-dynamic';

const consultarLinha = chave => chaveValida(chave)
  ? consultar('/api/fundos/rura11/devedores/' + chave + '/linha-do-tempo') : Promise.resolve({ modo: 'ausente' });
// Dossiê (docs/matriz-exposicao.md): identidade por fonte, eventos de crédito com o trecho e a matriz de exposição.
const consultarDossie = chave => chaveValida(chave)
  ? consultar('/api/devedores/' + chave) : Promise.resolve({ modo: 'ausente' });

export async function generateMetadata({ params }) {
  const { chave } = await params;
  const [{ dados }, dossie] = await Promise.all([consultarLinha(chave), consultarDossie(chave)]);
  const nome = dados?.nome ?? dossie.dados?.nome ?? 'Devedor';
  return metadados({ titulo: nome + ': % do PL do RURA11 mês a mês e dossiê',
    descricao: `Quanto ${nome} representa no patrimônio do RURA11 em cada Relatório Gerencial aceito, os eventos de crédito com o trecho de cada documento e a quais fatores externos um atributo declarado o liga.`,
    caminho: '/devedor/' + chave, imagem: 'ficha' });
}

const numero = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 2 });
const valor = v => Number.isFinite(v) ? numero.format(v) : '–';

function intervalo(i) {
  return i.de === i.ate ? competencia(i.de) : competencia(i.de) + ' a ' + competencia(i.ate);
}

// Sob Z a tabela vira blocos no celular e leva role explícito (TabelaDados papeis); a página padrão fica sem role.
const papel = z => z ? role => ({ role }) : () => null;

function Linha({ i, z }) {
  const situacao = situacaoNoMes(i);
  const p = papel(z);
  if (i.situacao === 'PRESENTE') {
    const [linha] = i.linhas;
    return <tr {...p('row')}>
      <th scope="row" className="fixa" {...p('rowheader')}>{intervalo(i)}</th>
      <td className="numero" {...p('cell')}>{linha ? <a href={linkPagina(linha.origem)} target="_blank" rel="noreferrer"
        aria-label={`${milhoes(i.valorMilhoes)} em ${competencia(i.de)}: abrir o relatório na página ${linha.origem?.pagina}`}>
        {valor(i.valorMilhoes)}</a> : valor(i.valorMilhoes)}</td>
      <td className="numero" {...p('cell')}>{valor(i.percentualPl)}</td>
      <td {...p('cell')}>{i.marco ? <Selo>{situacao}</Selo> : situacao}</td>
      <td {...p('cell')}>{i.linhas.map(l => <PainelOrigem key={l.ordem} rotulo={`p. ${l.origem?.pagina}, linha ${l.ordem}`}
        descricao={'ver origem de ' + competencia(i.de)}
        origem={{ documento: 'Relatório Gerencial', competencia: i.de, documentoId: l.origem?.documentoId, pagina: l.origem?.pagina,
          linha: l.ordem, retangulo: l.origem, coletadoEm: i.relatorio?.coletadoEm, sha256: i.relatorio?.arquivoSha256,
          url: linkPagina(l.origem) }} />)}</td>
      <td {...p('cell')}>Não extraída</td>
    </tr>;
  }
  return <tr className={i.situacao === 'SEM_RELATORIO' ? 'sem-relatorio' : undefined} {...p('row')}>
    <th scope="row" className="fixa" {...p('rowheader')}>{intervalo(i)}</th>
    <td className="numero" {...p('cell')}>–</td><td className="numero" {...p('cell')}>–</td>
    <td {...p('cell')}><Selo tipo={i.situacao === 'SEM_RELATORIO' ? 'ausente' : 'neutro'}>{situacao}</Selo></td>
    <td className="quebra" {...p('cell')}>{i.situacao === 'SEM_RELATORIO'
      ? (i.meses > 1 ? i.meses + ' meses: ' : '') + (i.motivo ?? 'motivo não informado') + '. Não quer dizer que o devedor saiu.'
      : i.relatorio ? <a href={i.relatorio.url} target="_blank" rel="noreferrer">Relatório, documento {i.relatorio.documentoId}</a> : '–'}</td>
    <td {...p('cell')}>–</td>
  </tr>;
}

export default async function LinhaDoTempo({ params, searchParams }) {
  const { chave } = await params;
  const [resposta, dossie, direcao] = await Promise.all([consultarLinha(chave), consultarDossie(chave), direcaoDaPagina(await searchParams)]);
  // Chave que não existe nos relatórios aceitos nem no inventário (ou fora do formato) é página inexistente: 404.
  if (resposta.modo === 'ausente' && dossie.modo === 'ausente') notFound();
  const dados = resposta.dados;
  const dossieOk = dossie.modo === 'api' && dossieValido(dossie.dados) ? dossie.dados : null;
  const itens = montarLinhaDoTempo(dados);
  const ultimo = [...itens].reverse().find(i => i.situacao === 'PRESENTE' && i.relatorio);
  const atualizacao = ultimaColeta((dados?.pontos ?? []).map(p => p.relatorio?.coletadoEm));
  const secoes = [['#titulo-tempo', 'Mês a mês'], ['#titulo-dossie', 'Dossiê'],
    ...(dossieOk ? [['#dossie-eventos', 'Eventos de crédito'], ['#dossie-matriz', 'Exposição a fatores'],
      ['#dossie-divergencias', 'Divergências entre fontes']] : [])];
  const avisoTempo = resposta.modo === 'sem-api' ? 'A linha do tempo vem da API do projeto, que não está configurada aqui.'
    : resposta.modo === 'ausente' ? 'Sem linha do tempo para este devedor nos Relatórios Gerenciais aceitos.'
    : 'Não foi possível consultar a linha do tempo agora.';
  const avisoDossie = dossie.modo === 'sem-api' ? 'O dossiê vem da API do projeto, que não está configurada aqui.'
    : dossie.modo === 'ausente' ? 'Devedor fora do inventário do dossiê (carta de out/2026).'
    : dossie.modo === 'api' ? 'A resposta do dossiê veio num formato que esta página não reconhece; nada é mostrado.'
    : 'Não foi possível consultar o dossiê agora.';
  const periodo = itens.length ? intervalo({ de: itens[0].de, ate: itens.at(-1).ate }) : '';
  const grafico = dados && <LinhaDoTempoDevedor {...linhaDoTempo(dados)} titulo={`${dados.nome}: % do PL mês a mês`}
    fonte={ultimo && <LinhaDeFonte documento="Relatório Gerencial" url={ultimo.relatorio?.url}
      id={ultimo.relatorio?.documentoId} competencia={ultimo.de} coletadoEm={ultimo.relatorio?.coletadoEm}
      proximo="o mês seguinte, um documento por mês (links de cada mês na tabela)" />} />;
  const periodos = dados?.periodos?.map((p, n) => <p key={n} className="legenda">
    Período {n + 1}: {p.entradaObservada ? 'entrada em ' + competencia(p.entrada) + ' (fora do relatório em ' + competencia(p.ausenteAntesEm) + ')'
      : 'já estava no primeiro relatório lido (' + competencia(p.entrada) + ')'}; última presença em {competencia(p.ultimaPresenca)}
    {p.saida ? '; saída em ' + competencia(p.saida) : '; sem saída observada'}.</p>);
  const z = direcao === 'z', p = papel(z);
  const tabela = dados && <TabelaDados rotulo="Linha do tempo" densa papeis={z}>
    <thead {...p('rowgroup')}><tr {...p('row')}><th scope="col" className="fixa" {...p('columnheader')}>Competência</th>
      <th scope="col" className="numero" {...p('columnheader')}>Valor (R$ mi)</th><th scope="col" className="numero" {...p('columnheader')}>% do PL</th>
      <th scope="col" {...p('columnheader')}>Situação</th><th scope="col" {...p('columnheader')}>Origem</th><th scope="col" {...p('columnheader')}>Provisão</th></tr></thead>
    <tbody {...p('rowgroup')}>{itens.map(i => <Linha key={i.de} i={i} z={z} />)}</tbody>
  </TabelaDados>;
  if (direcao === 'z') {
    // Z numera as seções como um relatório; o número do índice é o mesmo que o CSS põe no título.
    const secoesZ = [['#informacoes', 'Informações gerais'], ['#tempo', 'Mês a mês'], ...(dossieOk ? [['#dossie-eventos', 'Eventos de crédito'],
      ['#dossie-matriz', 'Exposição a fatores'], ['#dossie-divergencias', 'Divergências entre fontes']] : [['#dossie', 'Dossiê']])]
      .map(([h, r], i) => [h, i + 1 + ' ' + r]);
    return <Moldura atualizacao={atualizacao} pagina="ficha" direcao="z" secoes={secoesZ}>
      <DevedorZ chave={chave} nome={dados?.nome ?? dossieOk?.nome ?? 'Devedor'} outrosNomes={dados?.nomesNoRelatorio} d={dossieOk}
        avisoDossie={avisoDossie} ultimo={ultimo} tempo={<Secao id="tempo" className="z-devedor-tempo" titulo="Mês a mês" canto={dados ? 'Relatórios Gerenciais aceitos · ' + periodo : null}>
          {!dados ? <Aviso>{avisoTempo}</Aviso> : <>
            <p className="z-texto">O valor e o % do PL como impressos em cada Relatório Gerencial. Entrada e saída são as que a
              série de relatórios aceitos mostra; mês sem relatório aceito aparece como tal, não como ausência.</p>
            {grafico}
            <h3 className="z-h3">Mês a mês, com a origem de cada número</h3>
            <p className="z-legenda">Provisão é o valor que o fundo separa porque pode não receber tudo; o texto do relatório que a
              traz ainda não é extraído.</p>
            {periodos}
            <div className="z-devedor-meses">{tabela}</div>
            {(dados.pendencias ?? []).map(p => <p key={p} className="z-legenda">{p}</p>)}
          </>}</Secao>} />
    </Moldura>;
  }
  return <Moldura atualizacao={atualizacao} pagina="ficha" secoes={secoes}>
    <div className="produto">
      <p className="tipo">RURA11 · linha do tempo do devedor</p>
      <h1>{dados?.nome ?? dossieOk?.nome ?? 'Devedor'}
        {dados?.nomesNoRelatorio?.length > 1 && <small>No relatório também como: {dados.nomesNoRelatorio.join(', ')}</small>}</h1>
    </div>
    {/* Siglas e termos da página explicados antes do primeiro bloco (docs/ROTEIRO-leitura.md, Etapas 2 e 8): a linha do
        tempo pode faltar (devedor fora dos relatórios aceitos), e aí o dossiê é o primeiro texto depois do título. */}
    <p className="legenda">Exposição é quanto o fundo tem aplicado no devedor, em reais e em % do PL (patrimônio
      líquido). Os números vêm do Relatório Gerencial (relatório mensal da gestora), da DF (demonstrações financeiras)
      e da CDA (carteira declarada a cada trimestre). Os títulos são em geral CRA (certificado de recebíveis do
      agronegócio). Muitos pagam CDI (taxa de juros de referência entre bancos) mais uma taxa fixa. A securitizadora é a
      empresa que emite o título; não é a devedora. O CNPJ é o número de registro na Receita Federal.</p>
    <p className="legenda">O Informe Mensal é o formulário que a securitizadora entrega todo mês sobre cada emissão.
      Os documentos ficam no Fundos.NET, sistema em que os fundos publicam os documentos. Competência é o mês a que os
      números se referem; data-base é o dia a que se referem. A conciliação é a ligação de cada linha do relatório a
      uma posição da CDA.</p>
    <p><a href="/#devedores">Voltar à exposição por devedor</a></p>
    {!dados ? <section className="secao" aria-labelledby="titulo-tempo"><h2 id="titulo-tempo">Mês a mês</h2>
      <Aviso>{avisoTempo}</Aviso></section> : <section className="secao" aria-labelledby="titulo-tempo">
      <div className="secao-cab"><h2 id="titulo-tempo">Mês a mês</h2>
        <span className="data-base">Relatórios Gerenciais aceitos · {periodo}</span></div>
      <p className="muted">Exposição é quanto o fundo tem aplicado no devedor. Aqui, o valor e o % do PL (patrimônio líquido)
        como impressos em cada Relatório Gerencial, relatório mensal da gestora. Entrada e saída são as que a série de
        relatórios aceitos mostra; mês sem relatório aceito aparece como tal, não como ausência.</p>
      {grafico}
      <h3>Mês a mês, com a origem de cada número</h3>
      <p className="legenda">Competência é o mês a que os números se referem. Provisão é o valor que o fundo separa porque pode
        não receber tudo; o texto do relatório que a traz ainda não é extraído.</p>
      {periodos}
      {tabela}
      <div style={{ marginTop: 'var(--esp-4)' }}><Aviso bloco titulo="Provisão: não extraída.">
        {(dados.pendencias ?? []).map(p => <p key={p}>{p}</p>)}</Aviso></div>
    </section>}
    {dossieOk ? <Dossie d={dossieOk} /> : <section className="secao" aria-labelledby="titulo-dossie">
      <h2 id="titulo-dossie">Dossiê</h2>
      <Aviso>{avisoDossie}</Aviso></section>}
  </Moldura>;
}
