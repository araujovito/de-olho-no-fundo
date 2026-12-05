import Moldura from '../moldura';
import { consultar } from '../api.mjs';
import { competencia, pontos } from '../devedores.mjs';

export const dynamic = 'force-dynamic';

export const metadata = { title: 'Rastreabilidade comparada | De Olho no Fundo' };

export default async function Comparador() {
  const { modo, dados } = await consultar('/api/comparador/rastreabilidade');
  const fundos = dados?.fundos ?? [];
  const competencias = [...(dados?.competencias ?? [])].sort((a, b) => b.competencia.localeCompare(a.competencia));
  return <Moldura atualizacao={null}>
    <div className="produto">
      <p className="tipo">Comparador · Fiagros de crédito</p>
      <h1>Rastreabilidade comparada<small>{dados?.metrica ?? '% do PL rastreável até o devedor'}</small></h1>
    </div>
    <p><a href="/">Voltar à ficha do RURA11</a></p>
    <section className="secao" aria-labelledby="titulo-comparador">
      <div className="secao-cab"><h2 id="titulo-comparador">Por competência</h2>
        <span className="data-base">% do PL, CDA e Relatório Gerencial da mesma competência</span></div>
      {competencias.length === 0 ? <p className="notice">{modo === 'sem-api' ? 'O comparador vem da API do projeto, que não está configurada aqui.'
        : modo === 'api' ? 'Ainda não há competência calculada para o comparador.' : 'Não foi possível consultar o comparador agora.'}</p> : <>
        <p className="muted">{dados.metodo}</p>
        <div className="table-wrap" tabIndex={0} role="region" aria-label="Rastreabilidade por fundo e competência">
          <table>
            <thead><tr><th scope="col" className="fixa">Competência</th>{fundos.map(f => <th key={f.ticker} scope="col" className="numero">{f.ticker}</th>)}</tr></thead>
            <tbody>{competencias.map(c => <tr key={c.competencia}>
              <th scope="row" className="fixa">{competencia(c.competencia.slice(0, 7))}{!c.comparavel && <small>Não comparável: falta {c.faltas.join(', ')}</small>}</th>
              {fundos.map(f => {
                const cel = c.fundos.find(x => x.ticker === f.ticker);
                return <td key={f.ticker} className="numero">{cel?.percentualDoPl != null ? <>
                  {cel.cdaUrl ? <a href={cel.cdaUrl} target="_blank" rel="noreferrer" aria-label={`${f.ticker} ${competencia(c.competencia.slice(0, 7))}: ${pontos(cel.percentualDoPl)}, abrir a CDA`}>{pontos(cel.percentualDoPl)}</a> : pontos(cel.percentualDoPl)}
                  {cel.relatorioUrl && <small><a href={cel.relatorioUrl} target="_blank" rel="noreferrer">relatório</a></small>}
                </> : <small>{cel?.motivo ?? 'sem número'}</small>}</td>;
              })}
            </tr>)}</tbody>
          </table>
        </div>
        <p className="muted legenda">{dados.foraDaComparacao} Rastreabilidade mede quanto da carteira o projeto consegue ligar a
          um devedor pelos documentos; não mede qualidade de crédito nem é recomendação.</p>
        <p className="muted legenda">Fundos: {fundos.map(f => f.ticker + ' (' + f.nome + ', ' + f.gestora + ')').join('; ')}.</p>
      </>}
    </section>
  </Moldura>;
}
