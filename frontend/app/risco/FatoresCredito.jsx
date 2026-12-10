import TabelaDados from '../componentes/TabelaDados';
import { Blocos, papel } from './blocos';
import { competencia, milhoes } from '../devedores.mjs';
import { periodo, valorFator } from '../dossie.mjs';

const nomes = {
  'enso-roni': 'RONI (índice relativo de El Niño e La Niña)',
  'pink-ureia': 'Ureia',
  'pink-dap': 'DAP (fosfato diamônico)',
  'pink-brent': 'Petróleo Brent',
};
const numero = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1, minimumFractionDigits: 1 });

function Observacao({ ponto, serie }) {
  if (!ponto) return 'Sem ponto para comparar';
  return <><strong>{valorFator({ ...ponto, unidade: serie.unidade })}</strong>
    {' · '}{periodo(ponto)}{ponto.rotulo ? ' · ' + ponto.rotulo : ''}
    <small><a href={ponto.documento.url}>{serie.fonte.nome} · registro v{ponto.versao}</a>
      {' · '}<a href={serie.licenca.url}>{ponto.documento.licenca}</a></small></>;
}

// z: sob a direção Z, as tabelas desta parte viram blocos no celular.
export function Referencias({ fatores, z = false }) {
  const p = papel(z);
  return <details>
    <summary>Referências das séries públicas</summary>
    {!fatores.catalogo ? <p className="legenda">Catálogo de fatores indisponível nesta conexão. Nenhum valor foi substituído por estimativa.</p> : <>
      <p>São referências de clima e mercado. Não mostram o clima na lavoura nem o preço pago pelo devedor.</p>
      <Blocos z={z} classe="z-referencias"><TabelaDados rotulo="Indicadores de clima e preços internacionais" densa papeis={z}>
        <thead {...p('rowgroup')}><tr {...p('row')}><th scope="col" {...p('columnheader')}>Referência</th><th scope="col" {...p('columnheader')}>Período mais recente</th>
          <th scope="col" {...p('columnheader')}>Ponto anterior</th><th scope="col" {...p('columnheader')}>Variação mensal</th></tr></thead>
        <tbody {...p('rowgroup')}>{fatores.destaques.map(d => <tr key={d.codigo} {...p('row')}>
          <th scope="row" {...p('rowheader')}>{nomes[d.codigo]}</th>
          {d.estado === 'disponivel' ? <>
            <td {...p('cell')}><Observacao ponto={d.ultimo} serie={d.serie} /></td>
            <td {...p('cell')}><Observacao ponto={d.anterior} serie={d.serie} /></td>
            <td {...p('cell')}>{d.variacao == null ? 'Não calculada' : numero.format(d.variacao) + '%'}</td>
          </> : <td colSpan={3} {...p('cell')}>{d.estado === 'sem-dados' ? 'Sem leitura importada' : 'Série indisponível'}</td>}
        </tr>)}</tbody>
      </TabelaDados></Blocos>
      <details>
        <summary>Catálogo, licenças e lacunas</summary>
        <p>Diesel: média das coletas por estado. Safra: valor da Conab por cultura e estado, sem recalcular.</p>
        <p>Abra o dossiê do devedor para ver a série no recorte que a matriz conseguiu ligar.</p>
        <Blocos z={z} classe="z-series"><TabelaDados rotulo="Séries públicas e cobertura importada" densa papeis={z}>
          <thead {...p('rowgroup')}><tr {...p('row')}><th scope="col" {...p('columnheader')}>Série</th><th scope="col" {...p('columnheader')}>Último período importado</th>
            <th scope="col" {...p('columnheader')}>Fonte</th><th scope="col" {...p('columnheader')}>Licença</th></tr></thead>
          <tbody {...p('rowgroup')}>{fatores.catalogo.series.map(s => <tr key={s.codigo} {...p('row')}>
            <th scope="row" {...p('rowheader')}>{s.nome}</th><td {...p('cell')}>{s.pontos ? periodo({ periodo: s.ultimoPeriodo }) : 'Sem pontos importados'}</td>
            <td {...p('cell')}><a href={s.fonte.pagina}>{s.fonte.nome}</a></td><td {...p('cell')}><a href={s.licenca.url}>{s.licenca.nome}</a></td>
          </tr>)}</tbody>
        </TabelaDados></Blocos>
        {!!fatores.catalogo.lacunas.length && <ul>{fatores.catalogo.lacunas.map(l => <li key={l.assunto} data-origem="api">
          <strong>{l.assunto}:</strong> {l.motivo}
        </li>)}</ul>}
      </details>
    </>}
  </details>;
}

export function MatrizCredito({ matriz, titulo = 'Fatores externos e devedores', fonte, z = false }) {
  const p = papel(z);
  return <section className="secao" id="fatores-devedores" aria-labelledby="titulo-fatores-devedores">
    <h2 id="titulo-fatores-devedores">{titulo}</h2>
    <p>O vínculo vem de cultura, atividade ou região documentada. Não mede impacto, perda ou probabilidade de atraso.</p>
    {matriz ? <>
      <p>{matriz.total} posições no inventário de {competencia(matriz.competencia)}. As maiores estão ordenadas pelo valor
        aplicado pelo fundo, não pelo risco. Uma posição pode aparecer em vários fatores.</p>
      <Blocos z={z} classe="z-risco-matriz"><TabelaDados rotulo="Vínculos documentados por fator" densa papeis={z}>
        <thead {...p('rowgroup')}><tr {...p('row')}><th scope="col" {...p('columnheader')}>Fator</th><th scope="col" {...p('columnheader')}>Com vínculo</th>
          <th scope="col" {...p('columnheader')}>Sem vínculo pela regra</th><th scope="col" {...p('columnheader')}>Não dá para saber</th>
          <th scope="col" {...p('columnheader')}>Até três maiores posições com vínculo</th></tr></thead>
        <tbody {...p('rowgroup')}>{matriz.linhas.map(l => <tr key={l.codigo} {...p('row')}>
          <th scope="row" data-origem="api" {...p('rowheader')}>{l.nome}</th>
          <td {...p('cell')}>{l.quantidade}</td><td {...p('cell')}>{l.semVinculo}</td><td {...p('cell')}>{l.semEvidencia}</td>
          <td {...p('cell')}>{l.maiores.length ? <ul>{l.maiores.map(p => <li key={p.chave}>
            <a href={'/devedor/' + p.chave + '#dossie-matriz'}>{p.nome}</a> · {milhoes(p.exposicao.valorMilhoesSoma)}
          </li>)}</ul> : 'Nenhuma posição com vínculo documentado'}</td>
        </tr>)}</tbody>
      </TabelaDados></Blocos>
      <p className="legenda">O dossiê de cada posição mostra a regra, a fonte do atributo e a série disponível.</p>
      {fonte}
    </> : <p className="legenda">Inventário de devedores indisponível. Não dá para cruzar os fatores nesta conexão.</p>}
  </section>;
}
