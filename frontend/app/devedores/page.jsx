// Todos os devedores de um Relatório Gerencial, com a origem de cada linha. A home mostra os 10 maiores e liga para
// cá: assim o HTML da home fica leve no celular e a lista inteira continua a um clique.
import Devedores from '../devedores';
import Moldura, { ultimaColeta } from '../moldura';
import { competencia } from '../componentes/formato.mjs';
import { carregarDevedores, montarSparklines } from '../carga.mjs';
import { metadados } from '../metadados.mjs';
import { direcaoDaPagina } from '../ousado/direcao.mjs';
import { DevedoresX, DevedoresY } from '../ousado/devedores';
import { criarNotas } from '../ousado/pecas';
import { selosPorDevedor } from '../ousado/situacao.mjs';

export const dynamic = 'force-dynamic';

export const metadata = metadados({
  titulo: 'Todos os devedores do RURA11',
  descricao: 'Cada devedor do Relatório Gerencial do RURA11, com valor e % do PL como impressos, a evolução por trimestre, a página e a linha de origem, a ligação à CDA e as divergências entre as fontes.',
  caminho: '/devedores', imagem: 'ficha',
});

export default async function TodosOsDevedores({ searchParams }) {
  const parametros = await searchParams;
  const pedida = parametros?.competencia;
  const d = await carregarDevedores(typeof pedida === 'string' ? pedida : null);
  const { exposicao } = d;
  const livro = d.livro?.modo === 'api' ? d.livro.dados : null;
  const direcao = await direcaoDaPagina(parametros);
  if (direcao && exposicao) {
    const Variante = direcao === 'x' ? DevedoresX : DevedoresY;
    return <Moldura pagina="devedores" direcao={direcao} atualizacao={ultimaColeta(exposicao.relatorio?.coletadoEm, exposicao.ligacao?.cda?.coletadoEm)}>
      <Variante d={d} livro={livro} selos={selosPorDevedor()} notas={criarNotas()} sparklines={montarSparklines(d.spark ?? [], exposicao)} />
    </Moldura>;
  }
  return <Moldura pagina="devedores" atualizacao={ultimaColeta(exposicao?.relatorio?.coletadoEm, exposicao?.ligacao?.cda?.coletadoEm)}
    asOf={[{ rotulo: 'Relatório', valor: exposicao && competencia(exposicao.competencia) },
      { rotulo: 'CDA', valor: exposicao?.ligacao && competencia(exposicao.ligacao.competenciaCda) }]}>
    <div className="produto">
      <p className="tipo">RURA11 · exposição por devedor</p>
      <h1>Todos os devedores<small>Como impressos no Relatório Gerencial, com a origem de cada linha</small></h1>
    </div>
    <p><a href={'/' + (exposicao ? '?competencia=' + exposicao.competencia : '') + '#devedores'}>Voltar à ficha do RURA11</a></p>
    <p><a href="/risco">Painel de crédito: casos, garantias e próximos sinais</a></p>
    <Devedores todos estado={d.estado} exposicao={exposicao} livro={livro} meses={d.meses} selecionada={d.selecionada}
      sparklines={montarSparklines(d.spark ?? [], exposicao)} />
  </Moldura>;
}
