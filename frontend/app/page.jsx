// Ficha do RURA11 como uma sequência de perguntas (docs/design/briefing.md, "Páginas"): identificação e faixa de
// indicadores; quem deve, quanto está com os maiores, como o PL se divide, o que mudou, onde as fontes divergem e de
// onde vem cada número. Depois, as seções completas: histórico, sua posição, carteira e consulta de CRA.
import Carteira from './carteira';
import CreditoDocumentado from './credito';
import Devedores from './devedores';
import Divergencias from './divergencias';
import Moldura, { ultimaColeta } from './moldura';
import Aviso from './componentes/Aviso';
import FaixaIndicadores from './componentes/Indicadores';
import LinhaDeFonte from './componentes/LinhaDeFonte';
import { competencia } from './componentes/formato.mjs';
import Posicao from './posicao';
import { ComoOPlSeDivide, Concentracao, DeOndeVem, Historico, OQueMudouSecao } from './perguntas';
import { consultar } from './api.mjs';
import { amostra, brl, dia, mes, ptInt, validos, adaptarCarteira } from './dados.mjs';
import { ordenar } from './devedores.mjs';
import { carregarDevedores, montarSparklines } from './carga.mjs';
import { metadados } from './metadados.mjs';

export const dynamic = 'force-dynamic';

export const metadata = metadados({
  titulo: 'RURA11: quem deve ao fundo, com a fonte de cada número',
  descricao: 'Ficha do Fiagro RURA11: devedores, concentração, divisão do PL, mudanças entre trimestres e divergências entre o Relatório Gerencial e a CDA, cada número com o documento oficial de origem.',
  caminho: '/', imagem: 'ficha',
});

async function carregarInformes() {
  const base = process.env.FUNDO_API_URL;
  if (!base) return { series: amostra, modo: 'amostra' };
  try {
    const resposta = await fetch(new URL('/api/fundos/rura11/informes-mensais', base), { cache: 'no-store', signal: AbortSignal.timeout(2500) });
    if (!resposta.ok) throw new Error('Falha de consulta');
    const series = await resposta.json();
    if (!validos(series)) throw new Error('Resposta inválida');
    return { series: [...series].sort((a, b) => b.competencia.localeCompare(a.competencia)), modo: 'api' };
  } catch {
    return { series: [], modo: 'erro' };
  }
}

async function carregarCarteira() {
  const base = process.env.FUNDO_API_URL;
  if (!base) return { modo: 'amostra' };
  try {
    const resposta = await fetch(new URL('/api/fundos/rura11/carteiras/atual', base),
      { cache: 'no-store', signal: AbortSignal.timeout(2500) });
    if (resposta.status === 404) return { modo: 'sem-cda' };
    if (!resposta.ok) throw new Error('Carteira indisponível');
    const dados = adaptarCarteira(await resposta.json());
    if (!dados) throw new Error('Carteira inválida');
    return { modo: 'api', dados };
  } catch {
    return { modo: 'erro' };
  }
}

export default async function Fundo({ searchParams }) {
  const pedida = (await searchParams)?.competencia;
  const [{ series, modo }, carteira, devedores, serieLonga] = await Promise.all([
    carregarInformes(), carregarCarteira(), carregarDevedores(typeof pedida === 'string' ? pedida : null),
    consultar('/api/fundos/rura11/serie-longa')]);
  const atual = series[0];
  const { exposicao } = devedores;
  const ltResumo = devedores.lookthrough?.modo === 'api' ? devedores.lookthrough.dados : null;
  const lt = devedores.ltDevedores?.modo === 'api' ? devedores.ltDevedores.dados : null;
  const livro = devedores.livro?.modo === 'api' ? devedores.livro.dados : null;
  const atualizacao = ultimaColeta(atual?.coletadoEm, exposicao?.relatorio?.coletadoEm, exposicao?.ligacao?.cda?.coletadoEm);
  const secoes = [['#devedores', 'Devedores'], ['#concentracao', 'Concentração'], ['#pl', 'PL'], ['#mudou', 'Mudanças'],
    ['#divergencias', 'Divergências'], ['#fontes', 'Fontes'], ['#historico', 'Histórico'], ['#posicao', 'Posição'],
    ['#carteira', 'Carteira'], ['#credito', 'CRA']];
  const asOf = [{ rotulo: 'Informe', valor: atual && mes(atual.competencia) },
    { rotulo: 'Relatório', valor: exposicao && competencia(exposicao.competencia) },
    { rotulo: 'CDA', valor: exposicao?.ligacao && competencia(exposicao.ligacao.competenciaCda) }];
  const estadoLivro = devedores.livro?.modo ?? devedores.estado;
  return <Moldura atualizacao={atualizacao} pagina="ficha" secoes={secoes} asOf={asOf}>
    <section id="panorama" className="produto" aria-labelledby="titulo-panorama">
      <p className="tipo">Fiagro · cotas negociadas em bolsa</p>
      <h1 id="titulo-panorama">RURA11<small>Itaú Asset Rural Fiagro</small></h1>
      {atual && <p className="data-base datas-ficha">{modo === 'amostra' ? 'Amostra oficial' : 'Base importada'} · Informe
        Mensal <strong>{mes(atual.competencia)}</strong>
        {exposicao && <> · Relatório Gerencial <strong>{competencia(exposicao.competencia)}</strong></>}
        {exposicao?.ligacao && <> · Carteira (CDA trimestral) <strong>{competencia(exposicao.ligacao.competenciaCda)}</strong></>}</p>}
      {atual ? <>
        <FaixaIndicadores itens={[
          { rotulo: 'Patrimônio líquido', valor: brl.format(atual.patrimonioLiquido), asOf: 'em ' + mes(atual.competencia) },
          { rotulo: 'Cota patrimonial', valor: brl.format(atual.valorPatrimonialCota), nota: 'Não é preço de bolsa', asOf: 'em ' + mes(atual.competencia) },
          { rotulo: 'Cotistas', valor: ptInt.format(atual.numeroCotistas), asOf: 'em ' + mes(atual.competencia) },
          { rotulo: 'Competência', valor: mes(atual.competencia), href: atual.fonteUrl, hrefTexto: 'Informe oficial',
            asOf: atual.dataEntrega && 'entregue em ' + dia(atual.dataEntrega) },
        ]} />
        <LinhaDeFonte documento={modo === 'amostra' ? 'Informe Mensal FIAGRO (amostra)' : 'Informe Mensal FIAGRO'} url={atual.fonteUrl}
          origem="CVM" competencia={atual.competencia} coletadoEm={atual.coletadoEm} />
      </> : <Aviso>{modo === 'erro' ? 'Não foi possível consultar a API patrimonial agora. Tente recarregar.' : 'Ainda não há informes importados. Nenhum valor foi estimado.'}</Aviso>}
      <p className="legenda aviso-legal">Não é recomendação de investimento nem avaliação de crédito. O site mostra o que os
        documentos oficiais declaram, com a fonte; não dá nota de risco e não mostra preço de bolsa.</p>
    </section>
    <Devedores estado={devedores.estado} exposicao={exposicao} livro={livro}
      meses={devedores.meses} selecionada={devedores.selecionada}
      sparklines={montarSparklines(devedores.spark ?? [], exposicao)} />
    <Concentracao estado={devedores.estado} exposicao={exposicao} />
    <ComoOPlSeDivide estado={devedores.ltDevedores?.modo ?? devedores.estado} lt={lt} />
    <OQueMudouSecao estado={devedores.estado} antes={devedores.comparar?.antes} depois={devedores.comparar?.depois} />
    <Divergencias estado={estadoLivro} livro={livro} competenciaExposicao={exposicao?.competencia}
      plMilhoes={Number.isFinite(ltResumo?.patrimonioLiquido) ? ltResumo.patrimonioLiquido / 1e6 : undefined} />
    <DeOndeVem informe={atual} modoInforme={modo} exposicao={exposicao} carteira={carteira} lt={lt} />
    <Historico estado={serieLonga.modo} serie={serieLonga.modo === 'api' ? serieLonga.dados : null} series={series} />
    <Posicao cota={atual ? { valor: atual.valorPatrimonialCota, competencia: atual.competencia, fonteUrl: atual.fonteUrl } : null}
      devedores={exposicao ? ordenar(exposicao.devedores).slice(0, 5)
        .map(({ chave, nome, percentualPl }) => ({ chave, nome, percentualPl })) : []}
      relatorio={exposicao ? { competencia: exposicao.competencia, url: exposicao.relatorio?.url } : null}
      naoDetalhado={ltResumo?.indiretaNaoDetalhada
        ? { percentualDoPl: ltResumo.indiretaNaoDetalhada.percentualDoPl, competencia: ltResumo.competencia } : null} />
    <Carteira carteira={carteira} />
    <CreditoDocumentado />
  </Moldura>;
}
