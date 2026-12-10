import TabelaDados from '../componentes/TabelaDados';
import { competencia, milhoes, pontos } from '../devedores.mjs';
import { baseDosCasos, fonteDaPosicao } from '../risco.mjs';
import { Fonte } from '../ousado/relatorio';
import { cenarios, posicoesDoCenario } from '../risco-cenarios.mjs';
import { Referencias } from './FatoresCredito.jsx';
import { ConcentracaoCenario } from './ConcentracaoCenario.mjs';

// z: sob a direção Z, as fontes de cada cenário saem do meio do texto e vão para uma linha "Fonte:" no pé do quadro.
export default function Cenarios({ fatores, titulo = 'Quem pode sentir cada choque', z = false }) {
  const porCenario = cenarios.map(c => [c, posicoesDoCenario(c)]);
  // Uma escala para todos os quadros: a mesma barra vale o mesmo % do PL em qualquer cenário.
  const maximo = Math.max(...porCenario.flatMap(([, ps]) => ps.map(p => p.pl)));
  return <section className="secao" id="cenarios" aria-labelledby="titulo-cenarios">
    <h2 id="titulo-cenarios">{titulo}</h2>
    <p>Triagem por setor e região da carteira de {competencia(baseDosCasos)}, com posições selecionadas e ordenadas pelo
      valor no fundo. A concentração (% do PL) mede o impacto potencial no fundo, não a chance de atraso. É um
      cruzamento qualitativo, não uma correlação estatística, previsão de perda ou probabilidade de inadimplência.
      Uma posição pode estar em mais de um cenário; não some os quadros.</p>
    <Referencias fatores={fatores} />
    {porCenario.map(([c, posicoes]) => <section key={c.id} aria-labelledby={'cenario-' + c.id}>
      <h3 id={'cenario-' + c.id}>{c.titulo}</h3>
      <p>{c.tese}{!z && <> {c.fontes.map(([titulo, url], i) => <span key={url}>{i > 0 ? ' · ' : ''}<a href={url}>{titulo}</a></span>)}</>}</p>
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
      {z && <Fonte partes={[{ texto: 'Relatório Gerencial ' + competencia(baseDosCasos) + ', p. 11', href: fonteDaPosicao },
        ...c.fontes.map(([texto, href]) => ({ texto, href }))]} />}
    </section>)}
  </section>;
}
