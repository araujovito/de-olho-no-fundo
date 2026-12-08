// Página da companhia (Fase 9): cadastro na CVM e, por exercício, os números da DFP com arquivo, linha, versão e data
// de entrega ao lado de cada um; os cálculos (dívida bruta e líquida) à parte, rotulados; "não se aplica" onde o plano
// de contas não tem a conta. O botão "na minha lista" grava só no navegador, como na ficha dos fundos.
import { notFound } from 'next/navigation';
import Moldura, { ultimaColeta } from '../../moldura';
import Aviso from '../../componentes/Aviso';
import BotaoLista from '../../componentes/BotaoLista';
import FichaChaveValor from '../../componentes/FichaChaveValor';
import LinhaDeFonte from '../../componentes/LinhaDeFonte';
import PainelOrigem from '../../componentes/PainelOrigem';
import Selo from '../../componentes/Selo';
import TabelaDados from '../../componentes/TabelaDados';
import { dataCurta } from '../../componentes/formato.mjs';
import { consultar } from '../../api.mjs';
import { metadados } from '../../metadados.mjs';
import {
  BASE, PLANO, SITUACAO, cnpjDaRota, cnpjFormatado, comoVeio, entregaDoExercicio, entregaSemNumeros, linkCvm, reaisExatos,
  rotuloDaCompanhia,
} from '../../companhias.mjs';

export const dynamic = 'force-dynamic';

const consultarCompanhia = cnpj => cnpj ? consultar('/api/companhias/' + cnpj) : Promise.resolve({ modo: 'ausente' });

export async function generateMetadata({ params }) {
  const cnpj = cnpjDaRota((await params).cnpj);
  const { dados } = await consultarCompanhia(cnpj);
  const nome = dados?.companhia?.denominacaoSocial ?? 'Companhia aberta';
  return metadados({ titulo: nome + ': números da DFP com a linha de cada um',
    descricao: `Ativo, caixa, empréstimos, patrimônio líquido, receita e lucro de ${nome} na DFP entregue à CVM, cada número com arquivo, linha, versão e data de entrega; dívida líquida como cálculo.`,
    caminho: '/companhias/' + (cnpj ?? ''), imagem: 'sobre' });
}

const idExercicio = e => 'exercicio-' + e.dataReferencia;

function Numero({ n, e }) {
  const valor = reaisExatos(n);
  const veio = comoVeio(n);
  return <tr>
    <th scope="row" className="fixa quebra">{n.rotulo}</th>
    <td className="numero">{valor ?? <span className="muted">{SITUACAO[n.situacao]?.toLowerCase() ?? 'não informado'}</span>}
      {veio && <small>{veio}</small>}</td>
    <td>{n.situacao === 'INFORMADO' ? SITUACAO.INFORMADO : <Selo tipo="ausente">{SITUACAO[n.situacao] ?? n.situacao}</Selo>}</td>
    <td>{n.arquivo ? <code>{n.arquivo}</code> : '–'}</td>
    <td className="numero">{Number.isSafeInteger(n.linha) ? n.linha : '–'}
      {n.linhasRepetidas?.length > 0 && <small>repetida nas linhas {n.linhasRepetidas.join(', ')}, com o mesmo valor</small>}</td>
    <td className="numero">{e.versao}</td>
    <td>{dataCurta(e.dataEntrega)}</td>
    <td className="quebra-larga">{n.codigoConta ? <><code>{n.codigoConta}</code> {n.descricaoConta}</> : <span className="muted">Sem conta</span>}
      <small>{n.demonstracao}{n.motivo ? '. ' + n.motivo : ''}</small></td>
  </tr>;
}

function Calculo({ c }) {
  const valor = reaisExatos(c);
  return <tr>
    <th scope="row" className="fixa quebra">{c.rotulo}</th>
    <td className="numero">{valor ?? <span className="muted">{SITUACAO[c.situacao]?.toLowerCase() ?? 'não informado'}</span>}</td>
    <td>{c.situacao === 'CALCULADO' ? SITUACAO.CALCULADO : <Selo tipo="ausente">{SITUACAO[c.situacao] ?? c.situacao}</Selo>}</td>
    <td className="quebra-larga">{c.formula}{c.motivo && <small>{c.motivo}</small>}</td>
  </tr>;
}

function Exercicio({ e, nome }) {
  const ano = e.dataReferencia.slice(0, 4);
  const link = linkCvm(e.linkDocumento);
  const titulo = 'Exercício encerrado em ' + dataCurta(e.dataReferencia);
  return <section id={idExercicio(e)} className="secao" aria-labelledby={'titulo-' + idExercicio(e)}>
    <div className="secao-cab"><h2 id={'titulo-' + idExercicio(e)}>{titulo}</h2>
      <span className="data-base">{link ? <a href={link} target="_blank" rel="noreferrer">{entregaDoExercicio(e)}</a>
        : entregaDoExercicio(e)} · documento {e.idDocumento}</span></div>
    <p className="muted">Demonstração {BASE[e.base] ?? e.base?.toLowerCase()}{e.motivoBase ? ' (' + e.motivoBase.replace(/\.$/, '') + ')' : ''}.
      Plano de contas: {PLANO[e.plano] ?? e.plano}. Os valores são os da última versão entregue; uma versão nova entra ao
      lado da anterior, sem apagar nada.</p>
    <h3>Números declarados na DFP</h3>
    <TabelaDados rotulo={`${titulo}: números declarados`} densa>
      <thead><tr>
        <th scope="col" className="fixa">Número</th>
        <th scope="col" className="numero">Valor (R$)</th>
        <th scope="col">Situação</th>
        <th scope="col">Arquivo</th>
        <th scope="col" className="numero">Linha</th>
        <th scope="col" className="numero">Versão</th>
        <th scope="col">Entregue em</th>
        <th scope="col">Conta na DFP</th>
      </tr></thead>
      <tbody>{(e.numeros ?? []).map(n => <Numero key={n.indicador} n={n} e={e} />)}</tbody>
    </TabelaDados>
    <p className="legenda">Linha: número da linha no CSV dentro do ZIP da CVM, contando o cabeçalho como linha 1. A CVM regera
      os ZIPs: a linha vale para o arquivo com o SHA-256 abaixo. &quot;Não se aplica&quot;: o plano de contas desta
      companhia não tem a conta. Patrimônio líquido e lucro incluem os acionistas não controladores.</p>
    {e.calculos?.length > 0 && <>
      <h3>Cálculos (não são linhas da DFP)</h3>
      <TabelaDados rotulo={`${titulo}: cálculos`} densa>
        <thead><tr><th scope="col" className="fixa">Cálculo</th><th scope="col" className="numero">Valor (R$)</th>
          <th scope="col">Situação</th><th scope="col">Fórmula</th></tr></thead>
        <tbody>{e.calculos.map(c => <Calculo key={c.indicador} c={c} />)}</tbody>
      </TabelaDados>
      <p className="legenda">Calculados pelo site com os números acima; um número ausente deixa o cálculo incompleto, nunca
        vira zero. Empréstimos e financiamentos incluem debêntures e a subconta de arrendamento, que as companhias não
        preenchem todas do mesmo jeito. Por isso, a dívida bruta não é comparável entre companhias sem olhar essa
        subconta.</p>
    </>}
    {e.versoesEntregues?.length > 0 && <>
      <h3>Versões entregues</h3>
      <ul>{e.versoesEntregues.map(v => <li key={v.versao}>Versão {v.versao}, entregue em {dataCurta(v.dataEntrega)}:{' '}
        {linkCvm(v.linkDocumento) ? <a href={v.linkDocumento} target="_blank" rel="noreferrer">documento {v.idDocumento} na CVM</a>
          : 'documento ' + v.idDocumento}{v.versao === e.versao ? ' (números desta página)' : ''}</li>)}</ul>
    </>}
    <PainelOrigem rotulo="ver origem do arquivo" descricao={`${nome}, DFP ${ano}`}
      origem={{ documento: 'DFP ' + ano + ' (dados abertos da CVM)', coletadoEm: e.coletadoEm, sha256: e.arquivoSha256, url: e.fonteUrl }}
      extras={[{ rotulo: 'Arquivo', valor: e.fonteUrl?.split('/').at(-1), href: e.fonteUrl, mono: true },
        { rotulo: 'Documento na CVM', valor: e.idDocumento, href: link, mono: true }]} />
    <LinhaDeFonte documento={'DFP ' + ano} origem="Portal de Dados Abertos da CVM" url={e.fonteUrl} coletadoEm={e.coletadoEm} />
  </section>;
}

export default async function PaginaCompanhia({ params }) {
  const cnpj = cnpjDaRota((await params).cnpj);
  const resposta = await consultarCompanhia(cnpj);
  // CNPJ inválido ou fora do universo importado é página inexistente: 404, não 200 com aviso.
  if (resposta.modo === 'ausente') notFound();
  const dados = resposta.dados;
  const c = dados?.companhia;
  const exercicios = [...(dados?.exercicios ?? [])].sort((a, b) => b.dataReferencia.localeCompare(a.dataReferencia));
  const [recente] = exercicios;
  const pendente = entregaSemNumeros(dados);
  const rotulo = c ? rotuloDaCompanhia(c) : null;
  return <Moldura atualizacao={ultimaColeta(c?.cadastro?.coletadoEm, exercicios.map(e => e.coletadoEm))} pagina="companhias"
    secoes={c ? [['#cadastro', 'Cadastro'], ...exercicios.map(e => ['#' + idExercicio(e), 'Exercício ' + dataCurta(e.dataReferencia)])] : undefined}
    asOf={recente ? [{ rotulo: 'DFP', valor: dataCurta(recente.dataReferencia) }] : undefined}>
    <div className="produto">
      <p className="tipo">Companhia aberta{c?.setorAtividade ? ' · ' + c.setorAtividade : ''}</p>
      <h1>{c?.denominacaoSocial ?? 'Companhia aberta'}{cnpj && <small>CNPJ (número de registro na Receita Federal){' '}
        {cnpjFormatado(cnpj)}</small>}</h1>
      {c && <BotaoLista item={{ tipo: 'companhia', cnpj: c.cnpj, rotulo }} />}
      {recente && <p className="data-base">{pendente ? 'DFP mais recente com números no site' : 'DFP mais recente'}: exercício
        encerrado em <strong>{dataCurta(recente.dataReferencia)}</strong>, versão {recente.versao}, entregue
        em {dataCurta(recente.dataEntrega)}</p>}
    </div>
    {/* Siglas da página explicadas antes do primeiro bloco (docs/ROTEIRO-leitura.md, Etapa 2) */}
    <p className="legenda">Os números vêm das Demonstrações Financeiras Padronizadas (DFP), o balanço anual que a companhia
      entrega à Comissão de Valores Mobiliários (CVM).</p>
    {pendente && <Aviso>A CVM já indexa uma DFP mais nova desta companhia: exercício encerrado
      em {dataCurta(pendente.dataReferencia)}, versão {pendente.versao}, entregue em {dataCurta(pendente.dataEntrega)}
      ({linkCvm(pendente.linkDocumento) ? <a href={pendente.linkDocumento} target="_blank" rel="noreferrer">documento {pendente.idDocumento} na CVM</a>
        : 'documento ' + pendente.idDocumento}). Os números dessa entrega ainda não foram importados.
      {recente ? ' Os números desta página são da entrega indicada acima.' : ' Esta página ainda não tem números de DFP.'} Nenhum
      valor foi estimado.</Aviso>}
    <p><a href="/companhias">Voltar à lista de companhias</a></p>
    {!dados ? <Aviso>{resposta.modo === 'sem-api' ? 'Os dados da companhia vêm da API do projeto, que não está configurada aqui.'
      : 'Não foi possível consultar a companhia agora. Nenhuma amostra foi usada no lugar.'}</Aviso> : <>
      <section id="cadastro" className="secao" aria-labelledby="titulo-cadastro">
        <div className="secao-cab"><h2 id="titulo-cadastro">Cadastro na CVM</h2>
          <span className="data-base">Coletado em {dataCurta(c.cadastro?.coletadoEm)}</span></div>
        <FichaChaveValor itens={[['CNPJ', cnpjFormatado(c.cnpj)], ['Código CVM', c.codigoCvm],
          ['Setor declarado', c.setorAtividade], ['Situação', c.situacao], ['Categoria de registro', c.categoriaRegistro],
          ['Tipo de mercado', c.tipoMercado],
          ['Linha do cadastro', c.cadastro ? <><code>{c.cadastro.arquivo}</code>, linha {c.cadastro.linha}</> : null]]} />
        <p className="legenda">Está no universo do site porque o cadastro de companhias abertas da CVM traz registro ativo,
          categoria A e negociação em bolsa (<a href="/companhias#universo">critério</a>). Não é recomendação de investimento.</p>
        <LinhaDeFonte documento="Cadastro de companhias abertas" origem="Portal de Dados Abertos da CVM"
          url={c.cadastro?.fonteUrl} coletadoEm={c.cadastro?.coletadoEm} />
      </section>
      {exercicios.length === 0 ? <Aviso>Não há DFP importada para esta companhia. Nenhum valor foi estimado.</Aviso>
        : exercicios.map(e => <Exercicio key={e.dataReferencia} e={e} nome={c.denominacaoSocial} />)}
    </>}
  </Moldura>;
}
