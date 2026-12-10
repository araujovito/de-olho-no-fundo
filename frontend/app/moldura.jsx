// Moldura de todas as páginas: link para pular ao conteúdo, cabeçalho único do site (navegacao.mjs), índice "Nesta
// página" quando a página tem seções (componentes/IndiceDaPagina.mjs), a linha de datas das bases no início do
// conteúdo e o rodapé institucional. Só a faixa do cabeçalho fica fixa ao rolar (uma linha, nas duas telas); a altura
// dela entra no scroll-padding-top (site.css), para não cobrir o foco nem o alvo da âncora.
import Cabecalho, { ROTULOS } from './navegacao.mjs';
import IndiceDaPagina from './componentes/IndiceDaPagina.mjs';
import { SIGLAS, Sigla } from './glossario.mjs';
import { ultimaColeta } from './componentes/coleta.mjs';

export { ultimaColeta };

/** Datas das bases mostradas, no início do conteúdo, ao lado do título ("as of"): "Dados: CDA 09/2026 · …". */
function DatasDasBases({ asOf = [], idioma }) {
  const datas = asOf.filter(d => d?.valor);
  if (!datas.length) return null;
  return <p className="datas-pagina">{ROTULOS[idioma === 'en' ? 'en' : 'pt'].dados}: {datas.map((d, i) => <span key={d.rotulo}>
    {i > 0 && ' · '}{Object.hasOwn(SIGLAS, d.rotulo) ? <Sigla s={d.rotulo} /> : d.rotulo} <strong>{d.valor}</strong></span>)}</p>;
}

function Rodape({ idioma, atualizacao, direcao }) {
  if (idioma === 'en') return <footer className="rodape" lang="en"><div className="shell-largo grade">
    <div className="col-3"><h2>Sources</h2><p>Monthly report (CVM), portfolio filing (CDA) and manager&apos;s report (Fundos.NET).
      Every number carries its document, reference month and a link to the original; files are not redistributed.</p></div>
    <div className="col-3"><h2>Licence</h2><p>Contains data from the <a href="https://dados.cvm.gov.br/">CVM Open Data
      Portal</a>, made available under the <a href="https://opendatacommons.org/licenses/odbl/1-0/">Open Database License
      (ODbL) 1.0</a>.</p><p>IBM Plex typeface, <a href="/fonts/IBM-Plex-OFL.txt">SIL Open Font License 1.1</a>.</p></div>
    <div className="col-3"><h2>Disclaimer</h2><p>Not investment advice nor a credit assessment. Net asset value per share is
      not the exchange price; the site shows no price.</p></div>
    <div className="col-3"><h2>Updates</h2><p>{atualizacao ? 'Data collected up to ' + atualizacao + ' (dd/mm/yyyy).' : 'Collection date shown on each page.'}</p>
      <p>Independent project, not affiliated with the administrator or the manager.</p></div>
  </div></footer>;
  return <footer className="rodape"><div className="shell-largo grade">
    <div className="col-3"><h2>Fontes</h2><p>Informe Mensal (CVM), CDA e Relatório Gerencial (Fundos.NET). Cada número
      leva o documento, a competência e o link para o original; os arquivos não são redistribuídos.</p></div>
    <div className="col-3"><h2>Licença</h2><p>Contém dados do <a href="https://dados.cvm.gov.br/">Portal de Dados Abertos
      da CVM</a>, disponibilizados sob a <a href="https://opendatacommons.org/licenses/odbl/1-0/">Open Database License
      (ODbL) 1.0</a>.</p>{direcao === 'z'
        ? <p>Tipografia Public Sans e IBM Plex (gráficos e código), SIL Open Font License 1.1: <a
          href="/fonts/Public-Sans-OFL.txt">licença da Public Sans</a>, <a href="/fonts/IBM-Plex-OFL.txt">licença da IBM
          Plex</a>.</p>
        : <p>Tipografia IBM Plex, <a href="/fonts/IBM-Plex-OFL.txt">SIL Open Font License 1.1</a>.</p>}</div>
    <div className="col-3"><h2>Aviso legal</h2><p>Não é recomendação de investimento nem avaliação de crédito. Cota
      patrimonial não é preço de bolsa; o site não mostra preço.</p></div>
    <div className="col-3"><h2>Atualização</h2><p>{atualizacao ? 'Dados coletados até ' + atualizacao + '.' : 'Data de coleta indicada em cada página.'}</p>
      <p>Projeto independente, sem vínculo com o administrador ou a gestora. <a href="/sobre">Sobre o projeto</a>.</p></div>
  </div></footer>;
}

/**
 * pagina: 'ficha' | 'devedores' | 'divergencias' | 'carteira' | 'historico' | 'lookthrough' | 'comparador' | 'companhias' |
 * 'minha-lista' | 'sobre' (marca o link atual); secoes: [[href, nome]] do índice "Nesta página", na ordem da página;
 * asOf: [{ rotulo, valor }] datas das bases mostradas; atualizacao: data da coleta mais recente (dd/mm/aaaa);
 * idioma: 'pt' (padrão) ou 'en' (página de case em inglês: navegação, rodapé e lang do conteúdo).
 */
export default function Moldura({ children, atualizacao, pagina, secoes, asOf, idioma = 'pt', direcao = null }) {
  const en = idioma === 'en';
  const r = ROTULOS[en ? 'en' : 'pt'];
  const conteudo = <main className={secoes?.length ? 'conteudo' : 'shell conteudo'} id="conteudo" tabIndex={-1}
    lang={en ? 'en' : undefined}><DatasDasBases asOf={asOf} idioma={idioma} />{children}</main>;
  // direcao: 'x' | 'y' nas páginas que mudam de estrutura (app/ousado); marca o bloco para o CSS mesmo sem JavaScript.
  const corpo = <>
    <a className="skip" href="#conteudo" lang={en ? 'en' : undefined}>{r.pular}</a>
    <Cabecalho pagina={pagina} idioma={idioma} />
    {secoes?.length ? <div className="shell-largo com-indice" lang={en ? 'en' : undefined}>
      <IndiceDaPagina secoes={secoes} rotulo={r.nestaPagina} />{conteudo}</div> : conteudo}
    <Rodape idioma={idioma} atualizacao={atualizacao} direcao={direcao} />
  </>;
  return direcao ? <div className="direcao" data-direcao={direcao}>{corpo}</div> : corpo;
}
