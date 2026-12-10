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

export function TabelaResumo({ r }) {
  const partes = partesDoResumo(r);
  const confere = somaConfere(r);
  return <TabelaDados rotulo="Resumo do look-through" densa>
      <thead><tr><th scope="col" className="fixa">Parcela</th><th scope="col" className="numero">Valor (R$ mi)</th>
        <th scope="col" className="numero">% do PL</th><th scope="col">Fonte</th><th scope="col">Coleta</th></tr></thead>
      <tbody>{partes.map(p => <tr key={p.campo}>
        <th scope="row" className="fixa quebra">{p.nome}<small>{p.texto}</small></th>
        <td className="numero">{emMilhoes(p.valor)}</td><td className="numero">{pct(p.percentualDoPl)}</td>
        <td><Documentos ids={p.documentos} /></td><td>{data(p.coletadoEm)}</td>
      </tr>)}</tbody>
      <tfoot><tr><th scope="row" className="fixa">Soma</th><td className="numero">{emMilhoes(r.soma)}</td>
        <td className="numero">{confere ? '100,00%' : '–'}</td>
        <td colSpan={2}>{confere ? 'Igual ao PL da CDA' : 'Diferente do PL da CDA'} ({emMilhoes(r.patrimonioLiquido)})</td></tr></tfoot>
    </TabelaDados>;
}

export function TabelaMotivos({ r }) {
  return <TabelaDados rotulo="Não detalhado por motivo" densa>
      <thead><tr><th scope="col" className="fixa">Motivo</th><th scope="col" className="numero">Valor (R$ mi)</th>
        <th scope="col" className="numero">% do PL</th><th scope="col">Fonte</th></tr></thead>
      <tbody>{r.naoDetalhadoPorMotivo.map(m => <tr key={m.motivo}>
        <th scope="row" className="fixa quebra">{m.descricao}</th>
        <td className="numero">{emMilhoes(m.valor)}</td><td className="numero">{pct(m.percentualDoPl)}</td>
        <td><Documentos ids={m.fonte?.documentos} /></td></tr>)}</tbody>
    </TabelaDados>;
}

export function TabelaEmissores({ linhas }) {
  return <TabelaDados rotulo="Exposição por emissor declarado" densa>
      <thead><tr><th scope="col" className="fixa">Emissor declarado na CDA</th>
        <th scope="col" className="numero">Direta</th><th scope="col" className="numero">Indireta</th>
        <th scope="col" className="numero">Total</th><th scope="col" className="numero">% do PL</th>
        <th scope="col">CNPJ</th><th scope="col">Fonte</th></tr></thead>
      <tbody>{linhas.map(l => l.tipo === 'emissor' ? <tr key={l.chave}>
        <th scope="row" className="fixa quebra">{l.nome}</th>
        <td className="numero">{emMilhoes(l.direta)}</td><td className="numero">{emMilhoes(l.indireta)}</td>
        <td className="numero">{emMilhoes(l.total)}</td><td className="numero">{pct(l.percentualDoPl)}</td>
        <td>{cnpjFormatado(l.cnpj)}</td><td><Documentos ids={l.documentos} /></td>
      </tr> : <tr key={l.chave} className="via">
        <th scope="row" className="fixa quebra"><span className="recuo">via {l.nome}</span></th>
        <td className="numero"></td><td className="numero">{emMilhoes(l.indireta)}</td>
        <td className="numero"></td><td className="numero"></td><td>{cnpjFormatado(l.cnpj)}</td><td></td>
      </tr>)}</tbody>
    </TabelaDados>;
}

export function TabelaNaoDetalhada({ linhas, nomes, rotulo }) {
  return <TabelaDados rotulo={rotulo} densa>
      <thead><tr><th scope="col" className="fixa">Fundo</th><th scope="col" className="numero">Valor (R$ mi)</th>
        <th scope="col" className="numero">% do PL</th><th scope="col">Motivo</th><th scope="col">Detalhe</th>
        <th scope="col">Origem (documento e nó)</th></tr></thead>
      <tbody>{linhas.map(p => <tr key={p.ordem}>
        <th scope="row" className="fixa nome-fundo">{p.fundo}<small>{p.cnpjFundo ? 'CNPJ ' + cnpjFormatado(p.cnpjFundo) + ' · ' : ''}nível {p.nivel}
          {p.nivel > 1 && <> · via {descreverCaminho(p.caminho.slice(0, -1), nomes)}</>}</small></th>
        <td className="numero">{emMilhoes(p.valor)}</td><td className="numero">{pct(p.percentualDoPl)}</td>
        <td className="quebra">{motivoCurto(p.motivo, p.motivoDescricao)}</td>
        <td className="quebra-larga">{detalheLegivel(p.detalhe)}</td>
        <td>{p.linkOrigem ? <PainelOrigem rotulo={'CDA ' + p.documentoId} descricao={'ver origem de ' + p.fundo}
          origem={{ documento: 'CDA', documentoId: p.documentoId, caminhoXml: p.caminhoXml, coletadoEm: p.coletadoEm, url: p.linkOrigem }}
          extras={[{ rotulo: 'CDA do investido', valor: p.documentoInvestidoId, href: p.linkInvestido, mono: true }]} /> : '–'}</td>
      </tr>)}</tbody>
    </TabelaDados>;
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
  return <TabelaDados rotulo={'Evidências: ' + l.devedorNoRelatorio} densa>
      <thead><tr><th scope="col" className="fixa">Fonte</th><th scope="col">Onde</th><th scope="col">Trecho</th>
        <th scope="col">Tipo</th></tr></thead>
      <tbody>{evidencias(l).map((e, i) => <tr key={i}>
        <th scope="row" className="fixa quebra">{e.fonte}</th>
        <td>{e.link ? <a href={e.link} target="_blank" rel="noreferrer">{e.onde}</a> : e.onde}</td>
        <td className="quebra-larga" data-origem="api">{e.trecho || '–'}</td>
        <td>{z ? (e.documental ? 'Documental' : <span className="z-traco">De apoio</span>)
          : e.documental ? <Selo tipo="marca">Documental</Selo> : <Selo>De apoio</Selo>}</td></tr>)}</tbody>
    </TabelaDados>;
}

export function TabelaDevedoresLT({ resposta }) {
  return <TabelaDados rotulo="Exposição por devedor no look-through" densa>
      <thead><tr><th scope="col" className="fixa">Devedor</th><th scope="col" className="numero">Direta</th>
        <th scope="col" className="numero">Indireta</th><th scope="col" className="numero">Total</th>
        <th scope="col" className="numero">% do PL</th></tr></thead>
      <tbody>{resposta.devedores.map((d, i) => <tr key={d.chave ?? d.nome + i}>
        <th scope="row" className="fixa quebra">{d.nome}</th>
        <td className="numero">{emMilhoes(d.direta)}</td><td className="numero">{emMilhoes(d.indireta)}</td>
        <td className="numero">{emMilhoes(d.total ?? d.valor)}</td><td className="numero">{pct(d.percentualDoPl)}</td></tr>)}</tbody>
    </TabelaDados>;
}
