import Carteira from './carteira';
import CreditoDocumentado from './credito';
import Devedores from './devedores';
import Divergencias from './divergencias';
import LookThrough from './lookthrough';
import Moldura, { ultimaColeta } from './moldura';
import Aviso from './componentes/Aviso';
import FichaChaveValor from './componentes/FichaChaveValor';
import FaixaIndicadores from './componentes/Indicadores';
import LinhaDeFonte from './componentes/LinhaDeFonte';
import TabelaDados, { ColunaNumero } from './componentes/TabelaDados';
import { competencia, numeroFixo } from './componentes/formato.mjs';
import Posicao from './posicao';
import { consultar } from './api.mjs';
import { amostra, brl, dia, fontes, mes, ptInt, validos, adaptarCarteira } from './dados.mjs';
import { competenciaValida, exposicaoValida, ordenar } from './devedores.mjs';

export const dynamic = 'force-dynamic';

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

// Relatório escolhido (ou o mais recente aceito), o livro e o look-through do trimestre com CDA usado na ligação.
async function carregarDevedores(pedida) {
  const relatorios = await consultar('/api/fundos/rura11/relatorios-gerenciais');
  if (relatorios.modo !== 'api') return { estado: relatorios.modo, meses: [] };
  const meses = (Array.isArray(relatorios.dados) ? relatorios.dados : [])
    .filter(r => r?.situacao === 'ACEITO' && competenciaValida(r.competencia))
    .sort((a, b) => b.competencia.localeCompare(a.competencia));
  const selecionada = meses.some(m => m.competencia === pedida) ? pedida : meses[0]?.competencia;
  if (!selecionada) return { estado: 'ausente', meses };
  const exposicao = await consultar('/api/fundos/rura11/exposicao/' + selecionada);
  if (exposicao.modo !== 'api') return { estado: exposicao.modo, meses, selecionada };
  if (!exposicaoValida(exposicao.dados)) return { estado: 'erro', meses, selecionada };
  const cda = exposicao.dados.ligacao?.competenciaCda;
  const [livro, lookthrough] = competenciaValida(cda) ? await Promise.all([
    consultar('/api/fundos/rura11/divergencias/' + cda), consultar('/api/fundos/rura11/lookthrough/' + cda),
  ]) : [{ modo: 'ausente' }, { modo: 'ausente' }];
  return { estado: 'api', meses, selecionada, exposicao: exposicao.dados, livro, lookthrough };
}

export default async function Fundo({ searchParams }) {
  const pedida = (await searchParams)?.competencia;
  const [{ series, modo }, carteira, devedores] = await Promise.all([
    carregarInformes(), carregarCarteira(), carregarDevedores(typeof pedida === 'string' ? pedida : null)]);
  const atual = series[0];
  const atualizacao = ultimaColeta(atual?.coletadoEm, devedores.exposicao?.relatorio?.coletadoEm,
    devedores.exposicao?.ligacao?.cda?.coletadoEm);
  const secoes = [['#panorama', 'Visão geral'], ['#devedores', 'Devedores'], ['#divergencias', 'Divergências'],
    ['#lookthrough', 'Look-through'], ['#posicao', 'Sua posição'], ['#carteira', 'Carteira'], ['#credito', 'Consulta CRA'],
    ['#fontes', 'Fontes']];
  const asOf = [{ rotulo: 'Informe', valor: atual && mes(atual.competencia) },
    { rotulo: 'Relatório', valor: devedores.exposicao && competencia(devedores.exposicao.competencia) },
    { rotulo: 'CDA', valor: devedores.exposicao?.ligacao && competencia(devedores.exposicao.ligacao.competenciaCda) }];
  return <Moldura atualizacao={atualizacao} pagina="ficha" secoes={secoes} asOf={asOf}>
    <div className="produto">
      <p className="tipo">Fiagro · cotas negociadas em bolsa</p>
      <h1>RURA11<small>Itaú Asset Rural Fiagro</small></h1>
    </div>
    <section id="panorama" className="secao" aria-labelledby="titulo-panorama">
      <div className="secao-cab">
        <h2 id="titulo-panorama">Visão geral</h2>
        {atual && <span className="data-base">{modo === 'amostra' ? 'Amostra oficial' : 'Base importada'} · Data-base <strong>{mes(atual.competencia)}</strong> · Informe Mensal (CVM)</span>}
      </div>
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
        <h3>Ficha técnica</h3>
        <FichaChaveValor itens={[
          ['Nome', 'Itaú Asset Rural Fiagro'], ['Código de negociação', 'RURA11'], ['CNPJ da classe', '42.479.593/0001-60'],
          ['ISIN informado', atual.isinInformado ?? 'BRRURAR01M16'], ['Classe', 'Fiagro (Informe Mensal FIAGRO da CVM)'],
          ['Gestora', 'Itaú Asset'], ['Administrador', 'Não consta nos dados importados'],
          ['Data-base do informe', mes(atual.competencia) + (atual.dataEntrega ? ', entregue em ' + dia(atual.dataEntrega) : '')],
        ]} />
        <details className="historico"><summary>Histórico patrimonial ({series.length} {series.length === 1 ? 'mês' : 'meses'})</summary>
          <TabelaDados rotulo="Histórico patrimonial" legenda="Histórico patrimonial por competência do Informe Mensal">
            <thead><tr><th scope="col">Competência</th><ColunaNumero titulo="Patrimônio líquido" unidade="R$" />
              <ColunaNumero titulo="Cota patrimonial" unidade="R$" /><th scope="col" className="numero">Cotistas</th></tr></thead>
            <tbody>{series.map(row => <tr key={row.competencia}><th scope="row"><a href={row.fonteUrl} target="_blank" rel="noreferrer">{mes(row.competencia)}</a></th><td className="numero">{numeroFixo(row.patrimonioLiquido, 2)}</td><td className="numero">{numeroFixo(row.valorPatrimonialCota, 2)}</td><td className="numero">{ptInt.format(row.numeroCotistas)}</td></tr>)}</tbody>
          </TabelaDados>
        </details>
      </> : <Aviso>{modo === 'erro' ? 'Não foi possível consultar a API patrimonial agora. Tente recarregar.' : 'Ainda não há informes importados. Nenhum valor foi estimado.'}</Aviso>}
    </section>
    <Devedores estado={devedores.estado} exposicao={devedores.exposicao} livro={devedores.livro?.dados}
      meses={devedores.meses} selecionada={devedores.selecionada} />
    <Divergencias estado={devedores.livro?.modo ?? devedores.estado} livro={devedores.livro?.dados}
      competenciaExposicao={devedores.exposicao?.competencia} />
    <LookThrough estado={devedores.lookthrough?.modo ?? devedores.estado} dados={devedores.lookthrough?.dados} />
    <Posicao cota={atual ? { valor: atual.valorPatrimonialCota, competencia: atual.competencia, fonteUrl: atual.fonteUrl } : null}
      devedores={devedores.exposicao ? ordenar(devedores.exposicao.devedores).slice(0, 5)
        .map(({ chave, nome, percentualPl }) => ({ chave, nome, percentualPl })) : []}
      relatorio={devedores.exposicao ? { competencia: devedores.exposicao.competencia, url: devedores.exposicao.relatorio?.url } : null}
      naoDetalhado={devedores.lookthrough?.modo === 'api' && devedores.lookthrough.dados?.indiretaNaoDetalhada
        ? { percentualDoPl: devedores.lookthrough.dados.indiretaNaoDetalhada.percentualDoPl,
          competencia: devedores.lookthrough.dados.competencia } : null} />
    <Carteira carteira={carteira} />
    <CreditoDocumentado />
    <section id="fontes" className="secao" aria-labelledby="titulo-fontes">
      <div className="secao-cab"><h2 id="titulo-fontes">Fontes e limites</h2></div>
      <div className="sources">
        <div><a href={fontes.outubro}>Informe Mensal FIAGRO</a><p>Patrimônio, cota patrimonial e cotistas. Competência mensal.</p></div>
        <div><a href={carteira.dados?.fonteUrl ?? "https://fnet.bmfbovespa.com.br/fnet/publico/abrirGerenciadorDocumentosCVM"}>CDA no Fundos.NET</a><p>Posições e valores conforme a competência identificada no bloco da carteira.</p></div>
        <div><a href={fontes.csv}>Acervo aberto da CVM</a><p>Conferência independente de valores e tipos de ativos.</p></div>
      </div>
      <p className="muted">Esta ficha não atribui devedor sem evidência e não é recomendação de investimento nem avaliação de crédito: não dá nota de risco, só mostra o que os documentos declaram, com a fonte.</p>
      <p className="muted">Cota patrimonial é o patrimônio líquido dividido pelo número de cotas, informada pelo administrador à CVM uma vez por mês. O preço é quanto a cota foi negociada na bolsa num dia; os dois costumam diferir, e o site mostra só a cota patrimonial (a licença da B3 não permite publicar o preço).</p>
      <p className="muted">Rastreabilidade comparada com outros Fiagros de crédito: <a href="/comparador">comparador</a>.</p>
      <p className="atribuicao">Contém dados do <a href="https://dados.cvm.gov.br/">Portal de Dados Abertos da CVM</a>, disponibilizados sob a <a href="https://opendatacommons.org/licenses/odbl/1-0/">Open Database License (ODbL) 1.0</a>. Documentos do Fundos.NET (CDA e Relatório Gerencial) são do administrador e da gestora do fundo; o site mostra números derivados e aponta para o original, sem servir o arquivo.</p>
    </section>
  </Moldura>;
}
