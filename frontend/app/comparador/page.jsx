import Aviso from '../componentes/Aviso';
import Selo from '../componentes/Selo';
import TabelaDados from '../componentes/TabelaDados';
import Moldura from '../moldura';
import { consultar } from '../api.mjs';
import { competencia } from '../devedores.mjs';

const duas = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const pontos = v => duas.format(v) + '%';

export const dynamic = 'force-dynamic';

export const metadata = { title: 'Rastreabilidade comparada | De Olho no Fundo' };

export default async function Comparador() {
  const { modo, dados } = await consultar('/api/comparador/rastreabilidade');
  const fundos = dados?.fundos ?? [];
  const competencias = [...(dados?.competencias ?? [])].sort((a, b) => b.competencia.localeCompare(a.competencia));
  return <Moldura atualizacao={null} pagina="comparador">
    <div className="produto">
      <p className="tipo">Comparador · Fiagros de crédito</p>
      <h1>Rastreabilidade comparada<small>{dados?.metrica ?? '% do PL rastreável até o devedor'}</small></h1>
    </div>
    <p><a href="/">Voltar à ficha do RURA11</a></p>
    <section className="secao" aria-labelledby="titulo-comparador">
      <div className="secao-cab"><h2 id="titulo-comparador">Por competência</h2>
        <span className="data-base">% do PL, CDA e Relatório Gerencial da mesma competência</span></div>
      {competencias.length === 0 ? <Aviso>{modo === 'sem-api' ? 'O comparador vem da API do projeto, que não está configurada aqui.'
        : modo === 'api' ? 'Ainda não há competência calculada para o comparador.' : 'Não foi possível consultar o comparador agora.'}</Aviso> : <>
        <p className="muted">{dados.metodo}</p>
        <TabelaDados rotulo="Rastreabilidade por fundo e competência">
            <thead><tr><th scope="col" className="fixa">Competência</th>{fundos.map(f => <th key={f.ticker} scope="col" className="numero">{f.ticker}</th>)}</tr></thead>
            <tbody>{competencias.map(c => <tr key={c.competencia}>
              <th scope="row" className="fixa">{competencia(c.competencia.slice(0, 7))}{!c.comparavel && <> <Selo tipo="ausente">Não comparável</Selo></>}</th>
              {fundos.map(f => {
                const cel = c.fundos.find(x => x.ticker === f.ticker);
                return <td key={f.ticker} className="numero">{cel?.percentualDoPl != null ? <>
                  {cel.cdaUrl ? <a href={cel.cdaUrl} target="_blank" rel="noreferrer" aria-label={`${f.ticker} ${competencia(c.competencia.slice(0, 7))}: ${pontos(cel.percentualDoPl)}, abrir a CDA`}>{pontos(cel.percentualDoPl)}</a> : pontos(cel.percentualDoPl)}
                  {cel.relatorioUrl && <small><a href={cel.relatorioUrl} target="_blank" rel="noreferrer">relatório</a></small>}
                </> : <a href={'#nota-' + c.competencia.slice(0, 7) + '-' + f.ticker}>Sem número</a>}</td>;
              })}
            </tr>)}</tbody>
          </TabelaDados>
        <h3>Notas: competências não comparáveis</h3>
        <ul className="legenda">{competencias.filter(c => !c.comparavel).flatMap(c => c.fundos.filter(x => x.percentualDoPl == null)
          .map(x => <li key={c.competencia + x.ticker} id={'nota-' + c.competencia.slice(0, 7) + '-' + x.ticker}>
            {competencia(c.competencia.slice(0, 7))}, {x.ticker}: {x.motivo ?? 'sem número'}</li>))}</ul>
        <p className="muted legenda">{dados.foraDaComparacao} Rastreabilidade mede quanto da carteira o projeto consegue ligar a
          um devedor pelos documentos; não mede qualidade de crédito nem é recomendação.</p>
        <p className="muted legenda">Fundos: {fundos.map(f => f.ticker + ' (' + f.nome + ', ' + f.gestora + ')').join('; ')}.</p>
      </>}
    </section>
  </Moldura>;
}
