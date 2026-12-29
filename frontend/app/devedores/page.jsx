// Todos os devedores de um Relatório Gerencial, com a origem de cada linha. A home mostra os 10 maiores e liga para
// cá: assim o HTML da home fica leve no celular e a lista inteira continua a um clique.
import Devedores from '../devedores.jsx';
import Moldura, { ultimaColeta } from '../moldura';
import { competencia } from '../componentes/formato.mjs';
import { carregarDevedores, montarSparklines } from '../carga.mjs';
import { metadados } from '../metadados.mjs';
import { direcaoDaPagina } from '../ousado/direcao.mjs';
import { DevedoresX, DevedoresY } from '../ousado/devedores';
import { DevedoresZ } from '../ousado/relatorio-devedores';
import { ordemValida } from '../ousado/relatorio';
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
  if (direcao === 'z' && exposicao) {
    const manter = typeof parametros?.direcao === 'string' && parametros.direcao === 'z' ? { direcao: 'z' } : {};
    return <Moldura pagina="devedores" direcao="z" atualizacao={ultimaColeta(exposicao.relatorio?.coletadoEm, exposicao.ligacao?.cda?.coletadoEm)}
      secoes={[['#tabela-z', '1 Carteira por devedor'], ['#uf', '2 Exposição por UF']]}>
      <DevedoresZ d={d} livro={livro} selos={selosPorDevedor(exposicao.competencia)} sparklines={montarSparklines(d.spark ?? [], exposicao)}
        ordem={ordemValida(parametros?.ordem)} manter={manter} />
    </Moldura>;
  }
  if (direcao && exposicao) {
    const Variante = direcao === 'x' ? DevedoresX : DevedoresY;
    return <Moldura pagina="devedores" direcao={direcao} atualizacao={ultimaColeta(exposicao.relatorio?.coletadoEm, exposicao.ligacao?.cda?.coletadoEm)}>
      <Variante d={d} livro={livro} selos={selosPorDevedor(exposicao.competencia)} notas={criarNotas()} sparklines={montarSparklines(d.spark ?? [], exposicao)} />
    </Moldura>;
  }
  return <Moldura pagina="devedores" atualizacao={ultimaColeta(exposicao?.relatorio?.coletadoEm, exposicao?.ligacao?.cda?.coletadoEm)}
    asOf={[{ rotulo: 'Relatório', valor: exposicao && competencia(exposicao.competencia) },
      { rotulo: 'CDA', valor: exposicao?.ligacao && competencia(exposicao.ligacao.competenciaCda) }]}>
    <div className="produto">
      <p className="tipo">RURA11 · exposição por devedor</p>
      <h1>Todos os devedores<small>Quanto o fundo tem aplicado em cada um, como impresso no Relatório Gerencial, relatório
        mensal da gestora, com a origem de cada linha</small></h1>
    </div>
    {/* Siglas e termos da tabela explicados antes dela (docs/ROTEIRO-leitura.md, Etapas 2 e 8) */}
    <p className="legenda">O RURA11 é um Fiagro (fundo do agronegócio). Cada devedor aparece com o valor e o % do PL
      (patrimônio líquido) que a gestora imprime. O tipo de cada título vem da CDA, a carteira declarada a cada trimestre.
      Os tipos são CRA (certificado de recebíveis do agronegócio), CRI (certificado de recebíveis imobiliários), CPR (cédula
      de produto rural) e cotas de outros fundos. Cada fundo aparece pelo CNPJ, o número de registro na Receita Federal. A
      securitizadora é a empresa que emite o título; não é a devedora.</p>
    <p><a href={'/' + (exposicao ? '?competencia=' + exposicao.competencia : '') + '#devedores'}>Voltar à ficha do RURA11</a></p>
    <p><a href="/risco">Painel de crédito: casos, garantias e próximos sinais</a></p>
    <Devedores todos estado={d.estado} exposicao={exposicao} livro={livro} meses={d.meses} selecionada={d.selecionada}
      sparklines={montarSparklines(d.spark ?? [], exposicao)} />
  </Moldura>;
}
