// Tabelas do look-through, as mesmas no site e na direção Z (ousado/relatorio-lookthrough.jsx): o que muda entre as
// duas é a moldura das seções, não as linhas.
import PainelOrigem from '../componentes/PainelOrigem';
import Selo from '../componentes/Selo';
import TabelaDados from '../componentes/TabelaDados';
import { linkDocumento } from '../devedores.mjs';
import { cnpjFormatado, competencia, descreverCaminho, detalheLegivel, emMilhoes, evidencias, motivoCurto, partesDoResumo, pct,
  situacaoDoVeiculo, somaConfere } from '../lookthrough.mjs';

const dataPt = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', year: 'numeric', timeZone: 'America/Sao_Paulo' });
export const data = iso => iso && !Number.isNaN(Date.parse(iso)) ? dataPt.format(new Date(iso)) : 'não informada';
export const dataSimples = d => typeof d === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(d) ? d.split('-').reverse().join('/') : 'não informada';

export function Documentos({ ids }) {
  if (!ids?.length) return '–';
  if (ids.length === 1) return <a href={linkDocumento(ids[0])} target="_blank" rel="noreferrer">CDA {ids[0]}</a>;
  return <details className="docs"><summary>{ids.length} CDAs</summary>
    {ids.map(id => <a key={id} className="bloco" href={linkDocumento(id)} target="_blank" rel="noreferrer">CDA {id}</a>)}</details>;
}

// Sob Z, abaixo de 560 px, cada linha vira um bloco (ousado/relatorio-lookthrough.css) e o Safari tira o papel de tabela
// de quem perde display:table: as tabelas levam role explícito, como TabelaZ. No site, nenhum atributo a mais.
const PAPEIS = { grupo: 'rowgroup', linha: 'row', col: 'columnheader', lin: 'rowheader', cel: 'cell' };
function Tabela({ z, classe, rotulo, children }) {
  return z ? <div className={'z-lt-blocos ' + classe}><TabelaDados rotulo={rotulo} densa papeis>{children}</TabelaDados></div>
    : <TabelaDados rotulo={rotulo} densa>{children}</TabelaDados>;
}

export function TabelaResumo({ r, z = false }) {
  const partes = partesDoResumo(r);
  const confere = somaConfere(r);
  const p = z ? PAPEIS : {};
  return <Tabela z={z} classe="z-lt-resumo" rotulo="Resumo do look-through">
      <thead role={p.grupo}><tr role={p.linha}><th scope="col" role={p.col} className="fixa">Parcela</th><th scope="col" role={p.col} className="numero">Valor (R$ mi)</th>
        <th scope="col" role={p.col} className="numero">% do PL</th><th scope="col" role={p.col}>Fonte</th><th scope="col" role={p.col}>Coleta</th></tr></thead>
      <tbody role={p.grupo}>{partes.map(x => <tr key={x.campo} role={p.linha}>
        <th scope="row" role={p.lin} className="fixa quebra">{x.nome}<small>{x.texto}</small></th>
        <td role={p.cel} className="numero">{emMilhoes(x.valor)}</td><td role={p.cel} className="numero">{pct(x.percentualDoPl)}</td>
        <td role={p.cel}><Documentos ids={x.documentos} /></td><td role={p.cel}>{data(x.coletadoEm)}</td>
      </tr>)}</tbody>
      <tfoot role={p.grupo}><tr role={p.linha}><th scope="row" role={p.lin} className="fixa">Soma</th><td role={p.cel} className="numero">{emMilhoes(r.soma)}</td>
        <td role={p.cel} className="numero">{confere ? '100,00%' : '–'}</td>
        <td role={p.cel} colSpan={2}>{confere ? 'Igual ao PL da CDA' : 'Diferente do PL da CDA'} ({emMilhoes(r.patrimonioLiquido)})</td></tr></tfoot>
    </Tabela>;
}

export function TabelaMotivos({ r, z = false }) {
  const p = z ? PAPEIS : {};
  return <Tabela z={z} classe="z-lt-motivos" rotulo="Não detalhado por motivo">
      <thead role={p.grupo}><tr role={p.linha}><th scope="col" role={p.col} className="fixa">Motivo</th><th scope="col" role={p.col} className="numero">Valor (R$ mi)</th>
        <th scope="col" role={p.col} className="numero">% do PL</th><th scope="col" role={p.col}>Fonte</th></tr></thead>
      <tbody role={p.grupo}>{r.naoDetalhadoPorMotivo.map(m => <tr key={m.motivo} role={p.linha}>
        <th scope="row" role={p.lin} className="fixa quebra">{m.descricao}</th>
        <td role={p.cel} className="numero">{emMilhoes(m.valor)}</td><td role={p.cel} className="numero">{pct(m.percentualDoPl)}</td>
        <td role={p.cel}><Documentos ids={m.fonte?.documentos} /></td></tr>)}</tbody>
    </Tabela>;
}

export function TabelaEmissores({ linhas, z = false }) {
  const p = z ? PAPEIS : {};
  // sob Z a seção tem esse mesmo título, e duas regiões com o mesmo nome confundem quem navega por elas (landmark-unique)
  return <Tabela z={z} classe="z-lt-emissores" rotulo={'Exposição por emissor declarado' + (z ? ' no look-through' : '')}>
      <thead role={p.grupo}><tr role={p.linha}><th scope="col" role={p.col} className="fixa">Emissor declarado na CDA</th>
        <th scope="col" role={p.col} className="numero">Direta</th><th scope="col" role={p.col} className="numero">Indireta</th>
        <th scope="col" role={p.col} className="numero">Total</th><th scope="col" role={p.col} className="numero">% do PL</th>
        <th scope="col" role={p.col}>CNPJ</th><th scope="col" role={p.col}>Fonte</th></tr></thead>
      <tbody role={p.grupo}>{linhas.map(l => l.tipo === 'emissor' ? <tr key={l.chave} role={p.linha}>
        <th scope="row" role={p.lin} className="fixa quebra">{l.nome}</th>
        <td role={p.cel} className="numero">{emMilhoes(l.direta)}</td><td role={p.cel} className="numero">{emMilhoes(l.indireta)}</td>
        <td role={p.cel} className="numero">{emMilhoes(l.total)}</td><td role={p.cel} className="numero">{pct(l.percentualDoPl)}</td>
        <td role={p.cel}>{cnpjFormatado(l.cnpj)}</td><td role={p.cel}><Documentos ids={l.documentos} /></td>
      </tr> : <tr key={l.chave} role={p.linha} className="via">
        <th scope="row" role={p.lin} className="fixa quebra"><span className="recuo">via {l.nome}</span></th>
        <td role={p.cel} className="numero"></td><td role={p.cel} className="numero">{emMilhoes(l.indireta)}</td>
        <td role={p.cel} className="numero"></td><td role={p.cel} className="numero"></td><td role={p.cel}>{cnpjFormatado(l.cnpj)}</td><td role={p.cel}></td>
      </tr>)}</tbody>
    </Tabela>;
}

export function TabelaNaoDetalhada({ linhas, nomes, rotulo, z = false }) {
  const p = z ? PAPEIS : {};
  return <Tabela z={z} classe="z-lt-nao-detalhada" rotulo={rotulo}>
      <thead role={p.grupo}><tr role={p.linha}><th scope="col" role={p.col} className="fixa">Fundo</th><th scope="col" role={p.col} className="numero">Valor (R$ mi)</th>
        <th scope="col" role={p.col} className="numero">% do PL</th><th scope="col" role={p.col}>Motivo</th><th scope="col" role={p.col}>Detalhe</th>
        <th scope="col" role={p.col}>Origem (documento e nó)</th></tr></thead>
      <tbody role={p.grupo}>{linhas.map(x => <tr key={x.ordem} role={p.linha}>
        <th scope="row" role={p.lin} className="fixa nome-fundo">{x.fundo}<small>{x.cnpjFundo ? 'CNPJ ' + cnpjFormatado(x.cnpjFundo) + ' · ' : ''}nível {x.nivel}
          {x.nivel > 1 && <> · via {descreverCaminho(x.caminho.slice(0, -1), nomes)}</>}</small></th>
        <td role={p.cel} className="numero">{emMilhoes(x.valor)}</td><td role={p.cel} className="numero">{pct(x.percentualDoPl)}</td>
        <td role={p.cel} className="quebra">{motivoCurto(x.motivo, x.motivoDescricao)}</td>
        <td role={p.cel} className="quebra-larga">{detalheLegivel(x.detalhe)}</td>
        <td role={p.cel}>{x.linkOrigem ? <PainelOrigem rotulo={'CDA ' + x.documentoId} descricao={'ver origem de ' + x.fundo}
          origem={{ documento: 'CDA', documentoId: x.documentoId, caminhoXml: x.caminhoXml, coletadoEm: x.coletadoEm, url: x.linkOrigem }}
          extras={[{ rotulo: 'CDA do investido', valor: x.documentoInvestidoId, href: x.linkInvestido, mono: true }]} /> : '–'}</td>
      </tr>)}</tbody>
    </Tabela>;
}

/** Ficha de uma ligação de recuperação; className: 'ficha' no site, 'z-pares' sob Z. */
export function FichaDaLigacao({ l, comp, className }) {
  return <dl className={className}>
    <div><dt>Fundo veículo</dt><dd>{l.veiculoNome} (CNPJ {cnpjFormatado(l.veiculoCnpj)})</dd></div>
    <div><dt>No RURA11 em {competencia(comp)}</dt><dd>{Number.isFinite(l.valorVeiculoNaCompetencia)
      ? 'R$ ' + emMilhoes(l.valorVeiculoNaCompetencia) + ' mi' : 'sem valor'}; {situacaoDoVeiculo(l.situacaoVeiculo)}</dd></div>
    <div><dt>CRA original</dt><dd>Emissor declarado CNPJ {cnpjFormatado(l.craEmissorDeclaradoCnpj)}, vencimento{' '}
      {dataSimples(l.craVencimento)}{Number.isFinite(l.craSpread) ? ', spread ' + pct(l.craSpread) : ''}</dd></div>
    <div><dt>CRA na CDA até</dt><dd>{competencia(l.craUltimaCompetencia)}; veículo desde {competencia(l.primeiraCompetenciaVeiculo)}</dd></div>
    <div><dt>Ligação do CRA ao devedor</dt><dd data-origem="api">{l.craLigacaoAoDevedor}</dd></div>
    <div><dt>Fonte do valor</dt><dd><Documentos ids={l.fonteValorVeiculo?.documentos} /></dd></div>
  </dl>;
}

/** Evidências de uma ligação. Sob Z o tipo vai em texto, sem o selo em caixa. */
export function TabelaEvidencias({ l, z = false }) {
  const p = z ? PAPEIS : {};
  return <Tabela z={z} classe="z-lt-evidencias" rotulo={'Evidências: ' + l.devedorNoRelatorio}>
      <thead role={p.grupo}><tr role={p.linha}><th scope="col" role={p.col} className="fixa">Fonte</th><th scope="col" role={p.col}>Onde</th><th scope="col" role={p.col}>Trecho</th>
        <th scope="col" role={p.col}>Tipo</th></tr></thead>
      <tbody role={p.grupo}>{evidencias(l).map((e, i) => <tr key={i} role={p.linha}>
        <th scope="row" role={p.lin} className="fixa quebra">{e.fonte}</th>
        <td role={p.cel}>{e.link ? <a href={e.link} target="_blank" rel="noreferrer">{e.onde}</a> : e.onde}</td>
        <td role={p.cel} className="quebra-larga" data-origem="api">{e.trecho || '–'}</td>
        <td role={p.cel}>{z ? (e.documental ? 'Documental' : <span className="z-traco">De apoio</span>)
          : e.documental ? <Selo tipo="marca">Documental</Selo> : <Selo>De apoio</Selo>}</td></tr>)}</tbody>
    </Tabela>;
}

export function TabelaDevedoresLT({ resposta, z = false }) {
  const p = z ? PAPEIS : {};
  return <Tabela z={z} classe="z-lt-devedores" rotulo="Exposição por devedor no look-through">
      <thead role={p.grupo}><tr role={p.linha}><th scope="col" role={p.col} className="fixa">Devedor</th><th scope="col" role={p.col} className="numero">Direta</th>
        <th scope="col" role={p.col} className="numero">Indireta</th><th scope="col" role={p.col} className="numero">Total</th>
        <th scope="col" role={p.col} className="numero">% do PL</th></tr></thead>
      <tbody role={p.grupo}>{resposta.devedores.map((d, i) => <tr key={d.chave ?? d.nome + i} role={p.linha}>
        <th scope="row" role={p.lin} className="fixa quebra">{d.nome}</th>
        <td role={p.cel} className="numero">{emMilhoes(d.direta)}</td><td role={p.cel} className="numero">{emMilhoes(d.indireta)}</td>
        <td role={p.cel} className="numero">{emMilhoes(d.total ?? d.valor)}</td><td role={p.cel} className="numero">{pct(d.percentualDoPl)}</td></tr>)}</tbody>
    </Tabela>;
}
