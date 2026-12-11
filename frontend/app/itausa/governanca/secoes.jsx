// Seções de /itausa/governanca. Cada tabela leva a linha do arquivo da CVM em cada número (ou na linha da tabela) e,
// embaixo, a origem do arquivo: nome, documento, versão, data de entrega, SHA-256 e link. Sob a direção Z, as tabelas
// viram um bloco por linha no celular (z-blocos). Texto livre que vem da companhia (explicação do CGVN, natureza da
// transação, honorários do auditor) vai marcado com data-origem="api" data-texto-da-companhia="": é do documento, não da página.
import Aviso from '../../componentes/Aviso';
import PainelOrigem from '../../componentes/PainelOrigem';
import TabelaDados, { atributosDeBloco } from '../../componentes/TabelaDados';
import {
  ADOCAO, controleParaTabela, dataBR, linhasDoControle, quantidadeRepetidaNaComposicao, mesCurto, paragrafos, praticasComExplicacao, remuneracaoPorOrgao, texto, vlmoPorCargo,
} from './modelo.mjs';

// Arquivo de recompras coletado em 10/12/2026 (COLETA-2026-12-10.txt, fora do Git); o SHA-256 vale para esse arquivo.
const RECOMPRAS = { url: 'https://dados.cvm.gov.br/dados/CIA_ABERTA/EVENTOS/RECOMPRA_ACOES/DADOS/cia_aberta_recompra_acoes.zip',
  sha256: '61cedaf0beaddce45bed4c6876cbd2177c69cf768db07af958c8677135f9c6cf' };
const ND = <span className="muted">não informado</span>;
const valor = (n, unidade) => texto(n, unidade) ?? ND;
const cnpjFormatado = c => c?.replace(/^(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})$/, '$1.$2.$3/$4-$5');

/** Origem de um documento (FRE, CGVN, VLMO) servido pela API: { formulario, versao, idDocumento, dataEntrega, link, … }. */
function OrigemDoDocumento({ documento, arquivo, linhas = [], descricao }) {
  if (!documento) return null;
  const ls = linhas.filter(Number.isSafeInteger);
  return <PainelOrigem rotulo={`ver origem: ${documento.formulario} versão ${documento.versao}, documento ${documento.idDocumento}`}
    descricao={descricao}
    origem={{ coletadoEm: documento.coletadoEm, sha256: documento.origem?.sha256, url: documento.link }}
    extras={[
      { rotulo: 'Arquivo', valor: arquivo ?? documento.origem?.arquivo, href: documento.fonteUrl, mono: true },
      { rotulo: 'Linhas', valor: ls.length ? (ls.length === 1 ? String(ls[0]) : `${Math.min(...ls)} a ${Math.max(...ls)}`) : null },
      { rotulo: 'Entregue em', valor: dataBR(documento.dataEntrega) },
      { rotulo: 'Data de referência', valor: dataBR(documento.dataReferencia) },
    ]} />;
}

function Secao({ id, titulo, chapeu, children }) {
  return <section className="ita-secao" id={id} aria-labelledby={'titulo-' + id}>
    {chapeu && <p className="ita-chapeu">{chapeu}</p>}
    <h2 id={'titulo-' + id}>{titulo}</h2>
    {children}
  </section>;
}

export function Controle({ resposta, z }) {
  if (!resposta.dados) return <Secao id="controle" titulo="Quem controla"><Aviso>{resposta.aviso}</Aviso></Secao>;
  const d = resposta.dados;
  const todas = linhasDoControle(d.acionistas);
  const { linhas, omitidas } = controleParaTabela(todas);
  const repetida = quantidadeRepetidaNaComposicao(d.acionistas);
  const topo = linhas.filter(l => l.nivel === 1);
  const pf = topo.find(l => l.pf);
  const b = atributosDeBloco(z);
  const origens = linhas.map(l => l.total?.origem).filter(Boolean);
  const o = origens[0] ?? {};
  const doc = { formulario: 'FRE', versao: d.vigente.versao, idDocumento: d.vigente.documento, dataEntrega: d.vigente.entregaEm,
    dataReferencia: d.vigente.dataReferencia, link: d.vigente.url, fonteUrl: d.vigente.fonte, coletadoEm: d.vigente.coletadoEm,
    origem: { sha256: o.sha256, arquivo: o.arquivo } };
  return <Secao id="controle" titulo="Quem controla" chapeu={`FRE versão ${d.vigente.versao}, entregue em ${dataBR(d.vigente.entregaEm)}`}>
    {pf && <p className="ita-destaque" data-sem-fonte="resume a linha de pessoas físicas da tabela abaixo, com a origem no fim da seção">{pf.pessoas} pessoas físicas, somadas, detêm {valor(pf.ordinarias)} das ações
      ordinárias e {valor(pf.preferenciais)} das preferenciais. {pf.controladores} delas são declaradas controladoras.</p>}
    <p>Acionistas como o FRE os declara. A linha recuada é a composição do acionista de cima, com o percentual do capital
      dele, como a CVM pede.</p>
    <div className="ita-gov-composicao">
      <TabelaDados rotulo="Tabela da posição acionária" legenda="Posição acionária declarada no FRE, em % de cada classe" blocos={z}>
        <thead {...b.grupo}><tr {...b.linha}><th scope="col" className="fixa" {...b.col}>Acionista</th>
          <th scope="col" className="numero" {...b.col}>Ordinárias</th><th scope="col" className="numero" {...b.col}>Preferenciais</th>
          <th scope="col" className="numero" {...b.col}>Total</th><th scope="col" {...b.col}>Controle e acordo</th></tr></thead>
        <tbody {...b.grupo}>{linhas.map((l, i) => <tr key={i} {...b.linha}>
          <th scope="row" className={`fixa quebra ita-gov-nivel-${Math.min(l.nivel, 3)}`} {...b.cab}>
            {l.nivel > 1 && <small>Na composição de {l.de}</small>}
            {l.nome}{l.pf && <small>{l.pessoas} pessoas, sem nome nem CPF</small>}
            {l.cnpj && <small>CNPJ {cnpjFormatado(l.cnpj)}</small>}
            <small className="ita-linha">linha {l.total?.origem?.linha ?? 'não informada'}</small></th>
          <td className="numero" {...b.cel('Ordinárias')}>{valor(l.ordinarias)}</td>
          <td className="numero" {...b.cel('Preferenciais')}>{valor(l.preferenciais)}</td>
          <td className="numero" {...b.cel('Total')}>{valor(l.total)}</td>
          <td {...b.cel('Controle e acordo')}>{l.controladores > 0 ? `${l.controladores} controlador${l.controladores > 1 ? 'es' : ''}` : 'Fora do controle'}
            {l.participantesAcordo > 0 && <small>{l.participantesAcordo} no acordo de acionistas</small>}</td>
        </tr>)}</tbody>
      </TabelaDados>
    </div>
    <p className="legenda">CNPJ é o número de registro na Receita Federal. O site não mostra a composição de um acionista
      pessoa física.{omitidas > 0 && ` ${omitidas} linhas de tesouraria e "outros" com 0% nas três colunas, repetidas em
      cada composição, não entram na tabela.`}</p>
    {repetida && <p className="ita-nota">Na composição de {repetida.acionista}, a soma das quantidades declaradas para as
      pessoas físicas é {texto(repetida.quantidade, 'ações')}. É o mesmo número das ações ordinárias da companhia que
      as pessoas físicas somam no primeiro nível. O FRE traz assim; os percentuais da composição são outros.</p>}
    <OrigemDoDocumento documento={doc} linhas={origens.map(x => x.linha)} descricao="posição acionária" />
  </Secao>;
}

export function ClassesDeAcao({ classes, z }) {
  const b = atributosDeBloco(z);
  return <Secao id="classes" titulo="Classes de ação">
    {classes.length === 0 ? <Aviso>Nenhuma classe com código de negociação no FCA importado.</Aviso> : <>
      <p>Cada classe com o próprio código de negociação, pelo FCA (Formulário Cadastral).</p>
      <TabelaDados rotulo="Tabela das classes de ação" legenda="Classes de ação no FCA" blocos={z}>
        <thead {...b.grupo}><tr {...b.linha}><th scope="col" {...b.col}>Código</th><th scope="col" {...b.col}>Classe</th>
          <th scope="col" {...b.col}>Mercado e segmento</th><th scope="col" {...b.col}>Origem</th></tr></thead>
        <tbody {...b.grupo}>{classes.map(c => <tr key={c.codigoNegociacao ?? c.classe} {...b.linha}>
          <th scope="row" {...b.cab}>{c.codigoNegociacao ?? 'sem código'}</th>
          <td {...b.cel('Classe')}>{c.especie ?? c.classe}</td>
          <td {...b.cel('Mercado')}>{c.mercado}{c.segmento && <>, {c.segmento}</>}</td>
          <td {...b.cel('Origem')}><a href={c.origem?.url} target="_blank" rel="noreferrer">FCA, documento {c.origem?.documento}</a>
            <small className="ita-linha">{c.origem?.arquivo}, linha {c.origem?.linha}, entregue em {dataBR(c.origem?.entregaEm)}</small></td>
        </tr>)}</tbody>
      </TabelaDados>
    </>}
  </Secao>;
}

export function PartesRelacionadas({ partes, z }) {
  const b = atributosDeBloco(z);
  const t = partes.transacoes ?? [];
  return <Secao id="partes-relacionadas" titulo="Transações com partes relacionadas"
    chapeu={partes.documento ? `FRE versão ${partes.documento.versao}, entregue em ${dataBR(partes.documento.dataEntrega)}` : null}>
    <p>{partes.total} transações declaradas no FRE mais recente. {partes.nomesOmitidos > 0
      ? `${partes.nomesOmitidos} sem nome: a parte não tem marca de pessoa jurídica.` : 'Todas as partes são pessoas jurídicas ou entidades.'}</p>
    <p className="ita-nota">Alguns textos de objeto vêm cortados no próprio arquivo da CVM, como &quot;Contrato de
      alugue&quot;. A página mostra como estão.</p>
    <TabelaDados rotulo="Tabela das partes relacionadas" legenda="Transações com partes relacionadas no FRE" blocos={z}>
      <thead {...b.grupo}><tr {...b.linha}><th scope="col" className="fixa" {...b.col}>Parte</th>
        <th scope="col" {...b.col}>Relação</th><th scope="col" {...b.col}>Objeto</th><th scope="col" {...b.col}>Data</th>
        <th scope="col" className="numero" {...b.col}>Montante</th><th scope="col" className="numero" {...b.col}>Saldo</th></tr></thead>
      <tbody {...b.grupo}>{t.map((x, i) => <tr key={i} {...b.linha}>
        <th scope="row" className="fixa quebra" {...b.cab}>{x.parteOmitida || !x.parte ? <span className="muted">Nome omitido</span> : x.parte}
          <small className="ita-linha">linha {x.montante?.origem?.linha ?? x.saldo?.origem?.linha ?? 'não informada'}</small></th>
        <td className="quebra" {...b.cel('Relação')} data-origem="api" data-texto-da-companhia="">{x.relacao}</td>
        <td className="quebra" {...b.cel('Objeto')} data-origem="api" data-texto-da-companhia="">{x.objeto}</td>
        <td className="ita-sem-quebra" {...b.cel('Data')}>{dataBR(x.dataTransacao) ?? 'não informada'}</td>
        <td className="numero" {...b.cel('Montante')}>{valor(x.montante)}</td>
        <td className="numero" {...b.cel('Saldo')}>{valor(x.saldo)}</td>
      </tr>)}</tbody>
    </TabelaDados>
    <p className="legenda">Montante e saldo em reais, como a companhia declarou.</p>
    <OrigemDoDocumento documento={partes.documento} arquivo={t[0]?.montante?.origem?.arquivo}
      linhas={t.map(x => x.montante?.origem?.linha)} descricao="partes relacionadas" />
  </Secao>;
}

const CONFERENCIA = { CONFERE: 'Soma confere', DIVERGE: 'Soma diverge', INCOMPLETO: 'Soma incompleta' };

export function Remuneracao({ remuneracao, z }) {
  const r = remuneracaoPorOrgao(remuneracao);
  const b = atributosDeBloco(z);
  const col = e => e.ano + (e.previsao ? ' (previsão)' : '');
  return <Secao id="remuneracao" titulo="Remuneração por órgão"
    chapeu={remuneracao.documento ? `FRE versão ${remuneracao.documento.versao}, entregue em ${dataBR(remuneracao.documento.dataEntrega)}` : null}>
    {r.exercicios.length === 0 ? <Aviso>Sem remuneração no FRE importado.</Aviso> : <>
      <p>Remuneração total de cada órgão por exercício, em reais. O ano corrente é previsão da companhia.</p>
      <TabelaDados rotulo="Tabela da remuneração por órgão" legenda="Remuneração total por órgão e exercício, em reais" blocos={z}>
        <thead {...b.grupo}><tr {...b.linha}><th scope="col" className="fixa" {...b.col}>Órgão</th>
          {r.exercicios.map(e => <th key={e.fim} scope="col" className="numero" {...b.col}>{col(e)}</th>)}</tr></thead>
        <tbody {...b.grupo}>
          {r.orgaos.map(o => <tr key={o.orgao} {...b.linha}><th scope="row" className="fixa quebra" {...b.cab}>{o.orgao}</th>
            {o.celulas.map((c, i) => <td key={r.exercicios[i].fim} className="numero" {...b.cel(col(r.exercicios[i]))}>
              {c ? <>{valor(c.total)}<small className="ita-linha">{texto(c.membros) ?? 'membros não informados'} membros
                (média), linha {c.total?.origem?.linha}</small></> : <span className="muted">órgão sem linha</span>}</td>)}</tr>)}
          <tr {...b.linha}><th scope="row" className="fixa" {...b.cab}>Total declarado</th>
            {r.exercicios.map(e => <td key={e.fim} className="numero" {...b.cel(col(e))}>{valor(e.totalDeclarado)}</td>)}</tr>
          <tr {...b.linha}><th scope="row" className="fixa" {...b.cab}>Soma dos órgãos (cálculo)</th>
            {r.exercicios.map(e => <td key={e.fim} className="numero" {...b.cel(col(e))}>{valor(e.somaOrgaos)}
              <small>{CONFERENCIA[e.conferencia] ?? e.conferencia}</small></td>)}</tr>
        </tbody>
      </TabelaDados>
      <p className="legenda">Membros: média anual de pessoas no órgão, como o FRE informa. A soma dos órgãos é cálculo do
        site e é comparada ao total que a companhia declarou.</p>
      <OrigemDoDocumento documento={remuneracao.documento} arquivo={r.orgaos[0]?.celulas.find(Boolean)?.total?.origem?.arquivo}
        linhas={r.orgaos.flatMap(o => o.celulas.map(c => c?.total?.origem?.linha))} descricao="remuneração" />
    </>}
  </Secao>;
}

export function Auditores({ auditores, z }) {
  const lista = auditores?.auditores ?? [];
  const b = atributosDeBloco(z);
  return <Secao id="auditor" titulo="Auditor independente">
    {lista.length === 0 ? <Aviso>Sem auditor no FRE importado.</Aviso> : <>
      <TabelaDados rotulo="Tabela do auditor" legenda="Auditor independente no FRE" blocos={z}>
        <thead {...b.grupo}><tr {...b.linha}><th scope="col" {...b.col}>Auditor</th><th scope="col" {...b.col}>Contratado em</th>
          <th scope="col" {...b.col}>Honorários, como a companhia descreve</th></tr></thead>
        <tbody {...b.grupo}>{lista.map(a => <tr key={a.cnpj ?? a.nome} {...b.linha}>
          <th scope="row" className="quebra" {...b.cab}>{a.nomeOmitido ? <span className="muted">Nome omitido</span> : a.nome}
            {a.cnpj && <small>CNPJ {cnpjFormatado(a.cnpj)}</small>}</th>
          <td {...b.cel('Contratado em')}>{dataBR(a.inicioContratacao) ?? 'não informado'}</td>
          <td className="quebra-larga" {...b.cel('Honorários')} data-origem="api" data-texto-da-companhia="">{a.remuneracao ?? 'não informado'}</td>
        </tr>)}</tbody>
      </TabelaDados>
      <OrigemDoDocumento documento={auditores.documento} descricao="auditor" />
    </>}
  </Secao>;
}

export function Cgvn({ cgvn, z }) {
  const destaques = praticasComExplicacao(cgvn.praticas);
  const b = atributosDeBloco(z);
  const doc = cgvn.documento;
  return <Secao id="cgvn" titulo="Código de governança: o que a companhia adota"
    chapeu={doc ? `CGVN de ${doc.dataReferencia?.slice(0, 4)}, entregue em ${dataBR(doc.dataEntrega)}` : null}>
    {!doc ? <Aviso>A companhia não tem CGVN importado.</Aviso> : <>
      <ul className="ita-gov-resumo">{Object.entries(ADOCAO).map(([k, rotulo]) => <li key={k}>
        <strong>{cgvn.resumo?.[k] ?? 0}</strong> {rotulo.toLowerCase()}</li>)}</ul>
      <p>Abaixo, as práticas que a companhia não adota ou adota em parte, com a explicação dela.</p>
      <ul className="ita-gov-lista">{destaques.map(p => <li key={p.item} id={'pratica-' + p.item}>
        <h3><code>{p.item}</code> {ADOCAO[p.adocao]}</h3>
        {paragrafos(p.praticaRecomendada).map((par, i) => <p key={i} data-origem="api" data-texto-da-companhia="">{par}</p>)}
        <details className="ita-gov-explicacao"><summary>Explicação da companhia, item {p.item}</summary>
          {paragrafos(p.explicacao).map((par, i) => <p key={i} data-origem="api" data-texto-da-companhia="">{par}</p>)}
          <p className="ita-nota">{p.origem?.arquivo}, linha {p.origem?.linha}, documento {p.origem?.documento}.</p>
        </details>
      </li>)}</ul>
      <details className="ita-gov-explicacao"><summary>Todas as {cgvn.praticas.length} práticas do informe</summary>
        <TabelaDados rotulo="Todas as práticas do CGVN" legenda="Práticas do CGVN e a adoção declarada" blocos={z}>
          <thead {...b.grupo}><tr {...b.linha}><th scope="col" {...b.col}>Item</th><th scope="col" {...b.col}>Princípio</th>
            <th scope="col" {...b.col}>Adoção</th><th scope="col" {...b.col}>Linha</th></tr></thead>
          <tbody {...b.grupo}>{cgvn.praticas.map(p => <tr key={p.item} {...b.linha}>
            <th scope="row" {...b.cab}><code>{p.item}</code></th>
            <td className="quebra" {...b.cel('Princípio')} data-origem="api" data-texto-da-companhia="">{p.capitulo}: {p.principio}</td>
            <td {...b.cel('Adoção')}>{ADOCAO[p.adocao] ?? p.adocao}</td>
            <td className="numero" {...b.cel('Linha')}>{p.origem?.linha}</td>
          </tr>)}</tbody>
        </TabelaDados>
      </details>
      <OrigemDoDocumento documento={doc} arquivo={cgvn.praticas[0]?.origem?.arquivo}
        linhas={cgvn.praticas.map(p => p.origem?.linha)} descricao="CGVN" />
    </>}
  </Secao>;
}

function TabelaVlmo({ mes, z }) {
  const linhas = vlmoPorCargo(mes);
  const b = atributosDeBloco(z);
  const titulo = `Ações de controladores e administradores, ${mesCurto(mes.mes)}`;
  return <>
    <TabelaDados rotulo={titulo} legenda={titulo + ', em quantidade de ações'} blocos={z}>
      <thead {...b.grupo}><tr {...b.linha}><th scope="col" className="fixa" {...b.col}>Empresa, cargo e classe</th>
        <th scope="col" className="numero" {...b.col}>Saldo inicial</th><th scope="col" className="numero" {...b.col}>Entradas</th>
        <th scope="col" className="numero" {...b.col}>Saídas</th><th scope="col" className="numero" {...b.col}>Saldo final (cálculo)</th></tr></thead>
      <tbody {...b.grupo}>{linhas.map((l, i) => <tr key={i} {...b.linha}>
        <th scope="row" className="fixa quebra" {...b.cab}>{l.cargo}<small>{l.empresa} ({l.tipoEmpresa.toLowerCase()}),
          {' '}{l.ativo.toLowerCase()} {l.classe}{l.codigo ? ` · ${l.codigo}` : ''}</small></th>
        <td className="numero" {...b.cel('Saldo inicial')}>{valor(l.saldoInicial)}</td>
        <td className="numero" {...b.cel('Entradas')}>{texto(l.entradas, 'ações') ?? ND}</td>
        <td className="numero" {...b.cel('Saídas')}>{texto(l.saidas, 'ações') ?? ND}</td>
        <td className="numero" {...b.cel('Saldo final')}>{valor(l.saldoFinal)}{l.confere === false && <small>não fecha com as entradas e saídas</small>}</td>
      </tr>)}</tbody>
    </TabelaDados>
    <OrigemDoDocumento documento={mes.documento} descricao={'VLMO de ' + mesCurto(mes.mes)} />
  </>;
}

export function Vlmo({ vlmo, z }) {
  const [atual, ...anteriores] = vlmo.meses ?? [];
  return <Secao id="vlmo" titulo="Ações de controladores e administradores"
    chapeu={atual ? `VLMO de ${mesCurto(atual.mes)}, entregue em ${dataBR(atual.documento?.dataEntrega)}` : null}>
    {!atual ? <Aviso>Nenhum VLMO importado para a companhia.</Aviso> : <>
      <p>Saldo e movimento do mês, somados por cargo e classe de ação. O arquivo da CVM já vem por cargo, sem nome de
        pessoa. Entradas e saídas são a soma das compras, vendas e demais movimentos.</p>
      <h3>{mesCurto(atual.mes)}</h3>
      <TabelaVlmo mes={atual} z={z} />
      {anteriores.map(m => <details key={m.mes} className="ita-gov-explicacao"><summary>Mês anterior: {mesCurto(m.mes)}</summary>
        <TabelaVlmo mes={m} z={z} /></details>)}
      {vlmo.descontinuidades?.length > 0 && <Aviso bloco titulo="Saldos que não continuam de um mês para o outro.">
        <ul>{vlmo.descontinuidades.map((d, i) => <li key={i}>{d.empresa}, {d.tipoCargo}, {d.classe}: saldo final de
          {' '}{mesCurto(d.mes)} {texto(d.saldoFinalCalculado, 'ações')}; saldo inicial de {mesCurto(d.mesSeguinte)}
          {' '}{texto(d.saldoInicialSeguinte, 'ações')}.</li>)}</ul></Aviso>}
      <p className="legenda">Meses importados: {vlmo.mesesImportados?.length ?? 0}. A página mostra os mais recentes.</p>
    </>}
  </Secao>;
}

export function Recompras({ recompras, z }) {
  const b = atributosDeBloco(z);
  const programas = recompras.programas ?? [];
  return <Secao id="recompras" titulo="Programas de recompra">
    {programas.length === 0 ? <Aviso>Nenhum programa de recompra da companhia no arquivo da CVM.</Aviso> : <>
      <p>{programas.length} programas na lista da CVM, do mais recente ao mais antigo, com a quantidade aprovada por classe.</p>
      <TabelaDados rotulo="Tabela dos programas de recompra" legenda="Programas de recompra de ações na CVM" blocos={z}>
        <thead {...b.grupo}><tr {...b.linha}><th scope="col" className="fixa" {...b.col}>Programa</th>
          <th scope="col" {...b.col}>Prazo</th><th scope="col" {...b.col}>Situação</th>
          <th scope="col" {...b.col}>Quantidade aprovada</th><th scope="col" {...b.col}>Motivo declarado</th></tr></thead>
        <tbody {...b.grupo}>{programas.map(p => <tr key={p.idPrograma} {...b.linha}>
          <th scope="row" className="fixa" {...b.cab}>Programa {p.idPrograma}<small>aprovado em {dataBR(p.dataDeliberacao) ?? 'data não informada'}</small></th>
          <td {...b.cel('Prazo')}>até {dataBR(p.dataFinalPrazo) ?? 'não informado'}</td>
          <td {...b.cel('Situação')}>{p.situacao}</td>
          <td {...b.cel('Quantidade')}>{(p.quantidades ?? []).length
            ? p.quantidades.map(q => <span key={q.classe + q.codigoNegociacao} className="ita-gov-qtd">
              {q.codigoNegociacao ?? q.classe}: {valor(q.programa)}</span>)
            : <>ON: {valor(p.quantidadeOrdinarias)}; PN: {valor(p.quantidadePreferenciais)}</>}</td>
          <td className="quebra" {...b.cel('Motivo')} data-origem="api" data-texto-da-companhia="">{p.motivo ?? 'não informado'}</td>
        </tr>)}</tbody>
      </TabelaDados>
      <p className="legenda">Quantidade em ações. Quantidade vazia no arquivo da CVM aparece como não informada, e não
        como zero. Fonte: <a href={RECOMPRAS.url} target="_blank" rel="noreferrer">programas de
        recompra nos dados abertos da CVM</a>, coletados em {dataBR(programas[0]?.coletadoEm) ?? 'data não informada'}
        (SHA-256 <code className="ita-hash">{RECOMPRAS.sha256}</code>).</p>
    </>}
  </Secao>;
}
