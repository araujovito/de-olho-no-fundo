import Carteira from './carteira';
import CreditoDocumentado from './credito';
import { amostra, brl, fontes, mes, ptInt, validos, adaptarCarteira } from './dados.mjs';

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

export default async function Fundo() {
  const [{ series, modo }, carteira] = await Promise.all([carregarInformes(), carregarCarteira()]);
  const atual = series[0];
  return <>
    <a className="skip" href="#conteudo">Pular para o conteúdo</a>
    <header className="masthead"><div className="shell mast-inner">
      <a className="brand" href="#conteudo"><span aria-hidden="true" className="marca"><i/><i/><i/></span> De Olho no Fundo</a>
      <a className="mast-link" href="#fontes">Fontes e método</a>
    </div></header>
    <main className="shell" id="conteudo">
      <div className="intro">
        <p className="rotulo">Ficha de investimento / FIAGRO</p>
        <div className="headline"><div><h1>RURA11</h1><p className="nome">Itaú Asset Rural Fiagro</p></div>
          <div className="ident"><span>CNPJ da classe</span><strong>42.479.593/0001-60</strong></div>
        </div>
      </div>
      <nav aria-label="Seções da ficha"><a href="#panorama">Visão geral</a><a href="#carteira">Carteira</a><a href="#credito">Crédito</a><a href="#fontes">Fontes e limites</a></nav>
      <section id="panorama" className="secao" aria-labelledby="titulo-panorama">
        <div className="section-head">
          <div><div className="rotulo">01 / Informe mensal</div><h2 id="titulo-panorama">Visão patrimonial</h2></div>
          {atual && <span className="selo">{modo === 'amostra' ? 'Amostra oficial' : 'Base importada'} · {mes(atual.competencia)}</span>}
        </div>
        {atual ? <>
          <dl className="metricas">
            <div><dt>Patrimônio líquido</dt><dd>{brl.format(atual.patrimonioLiquido)}</dd></div>
            <div><dt>Cota patrimonial</dt><dd>{brl.format(atual.valorPatrimonialCota)}</dd></div>
            <div><dt>Cotistas</dt><dd>{ptInt.format(atual.numeroCotistas)}</dd></div>
          </dl>
          <div className="meta"><span>Cota patrimonial não é preço de bolsa. {modo === 'amostra' && 'Recorte fixo, sem atualização automática.'}</span><a href={atual.fonteUrl} target="_blank" rel="noreferrer">Abrir informe oficial</a></div>
          <details className="historico"><summary>Ver histórico patrimonial ({series.length} {series.length === 1 ? 'mês' : 'meses'})</summary>
            <div className="table-wrap" tabIndex={0} role="region" aria-label="Histórico patrimonial">
              <table><thead><tr><th scope="col">Competência</th><th scope="col" className="numero">Patrimônio</th><th scope="col" className="numero">Cota patrimonial</th><th scope="col" className="numero">Cotistas</th></tr></thead>
                <tbody>{series.map(row => <tr key={row.competencia}><th scope="row"><a href={row.fonteUrl} target="_blank" rel="noreferrer">{mes(row.competencia)}</a></th><td className="numero">{brl.format(row.patrimonioLiquido)}</td><td className="numero">{brl.format(row.valorPatrimonialCota)}</td><td className="numero">{ptInt.format(row.numeroCotistas)}</td></tr>)}</tbody></table>
            </div>
          </details>
        </> : <p className="notice">{modo === 'erro' ? 'Não foi possível consultar a API patrimonial agora. Tente recarregar.' : 'Ainda não há informes importados. Nenhum valor foi estimado.'}</p>}
      </section>
      <Carteira carteira={carteira} />
      <CreditoDocumentado />
      <section id="fontes" className="secao" aria-labelledby="titulo-fontes">
        <div className="rotulo">04 / Proveniência</div><h2 id="titulo-fontes">Fontes e limites</h2>
        <div className="sources">
          <div><a href={fontes.outubro}>Informe Mensal FIAGRO</a><p>Patrimônio, cota patrimonial e cotistas. Competência mensal.</p></div>
          <div><a href={carteira.dados?.fonteUrl ?? "https://fnet.bmfbovespa.com.br/fnet/publico/abrirGerenciadorDocumentosCVM"}>CDA no Fundos.NET</a><p>Posições e valores conforme a competência identificada no bloco da carteira.</p></div>
          <div><a href={fontes.csv}>Acervo aberto da CVM</a><p>Conferência independente de valores e tipos de ativos.</p></div>
        </div>
        <p className="muted">Esta ficha não atribui devedor sem evidência e não é recomendação de investimento.</p>
      </section>
    </main>
    <footer><div className="shell footer"><strong>De Olho no Fundo</strong><span>Dados públicos · Projeto independente</span></div></footer>
  </>;
}
