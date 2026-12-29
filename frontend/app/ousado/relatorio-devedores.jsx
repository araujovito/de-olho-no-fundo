// /devedores na direção Z, "Relatório": a faixa de números e, logo abaixo, a tabela densa como vista principal,
// ordenável por link (sem JavaScript), com a barra de % do PL numa coluna e a situação em texto com um quadradinho. A tabela de conferência, com a origem de cada
// linha no PDF e a ligação à CDA, fica num <details> logo abaixo.
import Aviso from '../componentes/Aviso';
import { TabelaDeDevedores } from '../devedores.jsx';
import { competencia, linkPagina, milhoes, ordenar, pontos } from '../devedores.mjs';
import { Corrido, Fonte, LegendaDosTipos, MapaUF, Numeros, Secao, TabelaZ } from './relatorio';

function AvisoCda({ exposicao }) {
  const { ligacao } = exposicao;
  if (!ligacao) return <Aviso>Não há conciliação com CDA até este mês: o relatório é mostrado sem ligação ao ativo.</Aviso>;
  if (ligacao.mesmoMes) return null;
  return <p className="z-texto z-nota-cda">Mês sem CDA. A ligação ao ativo vem da <a href={ligacao.cda.url} target="_blank"
    rel="noreferrer">CDA de {competencia(ligacao.competenciaCda)}</a>, o último trimestre com CDA. Ela não acompanha o que mudou depois.</p>;
}

export function DevedoresZ({ d, livro, selos, sparklines, ordem, manter }) {
  const e = d.exposicao;
  const comp = competencia(e.competencia);
  const lista = ordenar(e.devedores);
  const rel = { texto: `Relatório Gerencial ${comp} (Fundos.NET, documento ${e.relatorio?.documentoId ?? 'não informado'})`, href: e.relatorio?.url };
  const href = o => '/devedores?' + new URLSearchParams({ competencia: e.competencia, ordem: o, ...manter }).toString() + '#tabela-z';
  const top5 = e.top5?.maiores === 5 ? e.top5 : null;
  const top10 = e.top10?.maiores === 10 ? e.top10 : null;
  const emCaso = lista.filter(x => (selos.get(x.chave) ?? []).some(s => s.nivel !== 'registro')).length;
  return <>
    <Corrido dados={'dados de ' + comp} />
    <header className="z-titulo">
      <h1>Devedores <span>RURA11 · carteira de {comp}</span></h1>
      <p className="z-lede">Exposição, quanto o RURA11 tem aplicado em cada devedor, como o Relatório Gerencial (relatório mensal
        da gestora) informa. Não é estimativa de perda.</p>
      <p className="z-como-ler">Fiagro, nos nomes, é fundo do agronegócio. PL é o patrimônio líquido. A CDA é a carteira declarada a cada
        trimestre. A situação diz o que a carta da gestora ou as demonstrações financeiras (DF) informam. Provisão é o valor que o
        fundo separa porque pode não receber tudo. O CNPJ é o número de registro na Receita Federal; a securitizadora é a
        empresa que emite o título. Os documentos ficam no Fundos.NET, sistema em que os fundos publicam os documentos.</p>
      <p className="z-mais"><a href={'/?competencia=' + e.competencia}>Ficha do RURA11</a> · <a href="/risco">Painel de crédito</a></p>
    </header>
    {d.meses?.length > 1 && <form className="tools z-form" method="get" action="/devedores">
      <div><label htmlFor="competencia">Mês do relatório</label>
        <select id="competencia" name="competencia" defaultValue={d.selecionada}>
          {d.meses.map(m => <option key={m.competencia} value={m.competencia}>{competencia(m.competencia)}{m.temCda ? ' (com CDA)' : ''}</option>)}
        </select></div>
      {Object.entries(manter).map(([k, v]) => <input key={k} type="hidden" name={k} value={v} />)}
      <button type="submit" className="botao">Consultar</button>
    </form>}
    <AvisoCda exposicao={e} />

    <Secao id="tabela-z" titulo="Carteira por devedor" canto={'Relatório Gerencial ' + comp}>
      <Numeros rotulo="Números da carteira" itens={[
        { rotulo: 'Devedores', valor: lista.length },
        { rotulo: 'Os 5 maiores', valor: top5 ? pontos(top5.percentualPl) : '–', unidade: 'do PL' },
        { rotulo: 'Os 10 maiores', valor: top10 ? pontos(top10.percentualPl) : '–', unidade: 'do PL' },
        { rotulo: 'Com caso nas cartas', valor: emCaso },
      ]} />
      <LegendaDosTipos devedores={lista} />
      <TabelaZ exposicao={e} livro={livro} selos={selos} rotulo={`Os ${lista.length} devedores`} ordenacao={{ ordem, href }} />
      <p className="z-legenda">Ordene pelos títulos de coluna com link. Nº é a posição pelo valor, em qualquer ordem.</p>
      {e.linhasSemDevedor?.length > 0 && <p className="z-legenda">Linhas sem devedor (caixa e equivalentes):{' '}
        {e.linhasSemDevedor.map((l, i) => <span key={l.ordem}>{i > 0 && '; '}
          <a className="zq" href={linkPagina(l.origem)} target="_blank" rel="noreferrer">{l.setor}</a> {milhoes(l.valorMilhoes)}</span>)}.</p>}
      <Fonte partes={[rel, { texto: 'situação: cartas dos Relatórios Gerenciais e DF de 30/06/2026, nota 21, um link em cada selo' }]} />
      <details className="z-conferencia" id="tabela">
        <summary>Tabela de conferência: origem de cada linha no PDF, ativo na CDA e trimestres</summary>
        <TabelaDeDevedores exposicao={e} livro={livro} sparklines={sparklines} papeis />
      </details>
    </Secao>

    <Secao id="uf" titulo="Exposição por UF" canto={'Relatório Gerencial ' + comp}>
      <MapaUF exposicao={e} fonte={<Fonte partes={[rel]} nota="Soma dos percentuais impressos por UF, sem recálculo" />} />
    </Secao>
  </>;
}
