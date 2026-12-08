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

function Linha({ i }) {
  const situacao = situacaoNoMes(i);
  if (i.situacao === 'PRESENTE') {
    const [linha] = i.linhas;
    return <tr>
      <th scope="row" className="fixa">{intervalo(i)}</th>
      <td className="numero">{linha ? <a href={linkPagina(linha.origem)} target="_blank" rel="noreferrer"
        aria-label={`${milhoes(i.valorMilhoes)} em ${competencia(i.de)}: abrir o relatório na página ${linha.origem?.pagina}`}>
        {valor(i.valorMilhoes)}</a> : valor(i.valorMilhoes)}</td>
      <td className="numero">{valor(i.percentualPl)}</td>
      <td>{i.marco ? <Selo>{situacao}</Selo> : situacao}</td>
      <td>{i.linhas.map(l => <PainelOrigem key={l.ordem} rotulo={`p. ${l.origem?.pagina}, linha ${l.ordem}`}
        descricao={'ver origem de ' + competencia(i.de)}
        origem={{ documento: 'Relatório Gerencial', competencia: i.de, documentoId: l.origem?.documentoId, pagina: l.origem?.pagina,
          linha: l.ordem, retangulo: l.origem, coletadoEm: i.relatorio?.coletadoEm, sha256: i.relatorio?.arquivoSha256,
          url: linkPagina(l.origem) }} />)}</td>
      <td>Não extraída</td>
    </tr>;
  }
  return <tr className={i.situacao === 'SEM_RELATORIO' ? 'sem-relatorio' : undefined}>
    <th scope="row" className="fixa">{intervalo(i)}</th>
    <td className="numero">–</td><td className="numero">–</td>
    <td><Selo tipo={i.situacao === 'SEM_RELATORIO' ? 'ausente' : 'neutro'}>{situacao}</Selo></td>
    <td className="quebra">{i.situacao === 'SEM_RELATORIO'
      ? (i.meses > 1 ? i.meses + ' meses: ' : '') + (i.motivo ?? 'motivo não informado') + '. Não quer dizer que o devedor saiu.'
      : i.relatorio ? <a href={i.relatorio.url} target="_blank" rel="noreferrer">Relatório, documento {i.relatorio.documentoId}</a> : '–'}</td>
    <td>–</td>
  </tr>;
}

export default async function LinhaDoTempo({ params }) {
  const { chave } = await params;
  const [resposta, dossie] = await Promise.all([consultarLinha(chave), consultarDossie(chave)]);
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
      <Aviso>{resposta.modo === 'sem-api' ? 'A linha do tempo vem da API do projeto, que não está configurada aqui.'
      : resposta.modo === 'ausente' ? 'Sem linha do tempo para este devedor nos Relatórios Gerenciais aceitos.'
      : 'Não foi possível consultar a linha do tempo agora.'}</Aviso></section> : <section className="secao" aria-labelledby="titulo-tempo">
      <div className="secao-cab"><h2 id="titulo-tempo">Mês a mês</h2>
        <span className="data-base">Relatórios Gerenciais aceitos · {itens.length ? intervalo({ de: itens[0].de, ate: itens.at(-1).ate }) : ''}</span></div>
      <p className="muted">Exposição é quanto o fundo tem aplicado no devedor. Aqui, o valor e o % do PL (patrimônio líquido)
        como impressos em cada Relatório Gerencial, relatório mensal da gestora. Entrada e saída são as que a série de
        relatórios aceitos mostra; mês sem relatório aceito aparece como tal, não como ausência.</p>
      <LinhaDoTempoDevedor {...linhaDoTempo(dados)} titulo={`${dados.nome}: % do PL mês a mês`}
        fonte={ultimo && <LinhaDeFonte documento="Relatório Gerencial" url={ultimo.relatorio?.url}
          id={ultimo.relatorio?.documentoId} competencia={ultimo.de} coletadoEm={ultimo.relatorio?.coletadoEm}
          proximo="o mês seguinte, um documento por mês (links de cada mês na tabela)" />} />
      <h3>Mês a mês, com a origem de cada número</h3>
      <p className="legenda">Competência é o mês a que os números se referem. Provisão é o valor que o fundo separa porque pode
        não receber tudo; o texto do relatório que a traz ainda não é extraído.</p>
      {dados.periodos?.map((p, n) => <p key={n} className="legenda">
        Período {n + 1}: {p.entradaObservada ? 'entrada em ' + competencia(p.entrada) + ' (fora do relatório em ' + competencia(p.ausenteAntesEm) + ')'
          : 'já estava no primeiro relatório lido (' + competencia(p.entrada) + ')'}; última presença em {competencia(p.ultimaPresenca)}
        {p.saida ? '; saída em ' + competencia(p.saida) : '; sem saída observada'}.</p>)}
      <TabelaDados rotulo="Linha do tempo" densa>
          <thead><tr><th scope="col" className="fixa">Competência</th>
            <th scope="col" className="numero">Valor (R$ mi)</th><th scope="col" className="numero">% do PL</th><th scope="col">Situação</th>
            <th scope="col">Origem</th><th scope="col">Provisão</th></tr></thead>
          <tbody>{itens.map(i => <Linha key={i.de} i={i} />)}</tbody>
        </TabelaDados>
      <div style={{ marginTop: 'var(--esp-4)' }}><Aviso bloco titulo="Provisão: não extraída.">
        {(dados.pendencias ?? []).map(p => <p key={p}>{p}</p>)}</Aviso></div>
    </section>}
    {dossieOk ? <Dossie d={dossieOk} /> : <section className="secao" aria-labelledby="titulo-dossie">
      <h2 id="titulo-dossie">Dossiê</h2>
      <Aviso>{dossie.modo === 'sem-api' ? 'O dossiê vem da API do projeto, que não está configurada aqui.'
        : dossie.modo === 'ausente' ? 'Devedor fora do inventário do dossiê (carta de out/2026).'
        : dossie.modo === 'api' ? 'A resposta do dossiê veio num formato que esta página não reconhece; nada é mostrado.'
        : 'Não foi possível consultar o dossiê agora.'}</Aviso></section>}
  </Moldura>;
}
