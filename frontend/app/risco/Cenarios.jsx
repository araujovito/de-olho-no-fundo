import TabelaDados from '../componentes/TabelaDados';
import { competencia, milhoes, pontos } from '../devedores.mjs';
import { baseDosCasos } from '../risco.mjs';
import { cenarios, mercado, posicoesDoCenario, variacao } from '../risco-cenarios.mjs';
import { ConcentracaoCenario } from './ConcentracaoCenario.mjs';

const numero = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 });

export default function Cenarios() {
  const porCenario = cenarios.map(c => [c, posicoesDoCenario(c)]);
  // Uma escala para todos os quadros: a mesma barra vale o mesmo % do PL em qualquer cenário.
  const maximo = Math.max(...porCenario.flatMap(([, ps]) => ps.map(p => p.pl)));
  return <section className="secao" id="cenarios" aria-labelledby="titulo-cenarios">
    <h2 id="titulo-cenarios">Quem pode sentir cada choque</h2>
    <p>Triagem por setor e região da carteira de {competencia(baseDosCasos)}, com posições selecionadas e ordenadas pelo
      valor no fundo. A concentração (% do PL) mede o impacto potencial no fundo, não a chance de atraso. É um
      cruzamento qualitativo, não uma correlação estatística, previsão de perda ou probabilidade de inadimplência.
      Uma posição pode estar em mais de um cenário; não some os quadros.</p>
    <details>
      <summary>Referências de mercado mais recentes neste recorte</summary>
      <p><a href={mercado.fonte}>Pink Sheet publicada em {mercado.publicacao}</a> (Banco Mundial,
        licença <a href="https://creativecommons.org/licenses/by/4.0/deed.pt-br">CC BY 4.0</a>). Médias internacionais,
        não preços pagos pelos devedores.</p>
      <TabelaDados rotulo="Preços internacionais" densa>
        <thead><tr><th scope="col">Referência</th><th scope="col">{mercado.anterior}</th>
          <th scope="col">{mercado.recente}</th><th scope="col">Variação mensal</th></tr></thead>
        <tbody>{mercado.series.map(s => <tr key={s.nome}>
          <th scope="row"><a href={mercado.fonte + '#page=' + s.pagina}>{s.nome}</a> ({s.unidade})<small>{s.especificacao} · p. {s.pagina}</small></th>
          <td>{numero.format(s.anterior)}</td>
          <td>{numero.format(s.recente)}</td><td>{numero.format(variacao(s.anterior, s.recente))}%</td>
        </tr>)}</tbody>
      </TabelaDados>
    </details>
    {porCenario.map(([c, posicoes]) => <section key={c.id} aria-labelledby={'cenario-' + c.id}>
      <h3 id={'cenario-' + c.id}>{c.titulo}</h3>
      <p>{c.tese} {c.fontes.map(([titulo, url], i) => <span key={url}>{i > 0 ? ' · ' : ''}<a href={url}>{titulo}</a></span>)}</p>
      <ConcentracaoCenario titulo={c.titulo + ': concentração das posições'} posicoes={posicoes}
        competencia={baseDosCasos} maximo={maximo} />
      <TabelaDados rotulo={c.titulo + ': o que verificar em cada posição'} densa>
        <thead><tr><th scope="col">Nome na carta</th><th scope="col">Exposição no fundo</th><th scope="col">Canal a verificar</th></tr></thead>
        <tbody>{posicoes.map(p => <tr key={p.id}>
          <th scope="row"><a href={p.fonte}>{p.nome}</a><small>{p.setor} · {p.uf}</small></th>
          <td>{milhoes(p.valor)} · {pontos(p.pl)} do PL</td><td>{p.nota}</td>
        </tr>)}</tbody>
      </TabelaDados>
      <p className="legenda">{c.observacao}</p>
    </section>)}
  </section>;
}
