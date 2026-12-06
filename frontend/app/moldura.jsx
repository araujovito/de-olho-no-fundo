// Cabeçalho (faixa institucional), barra de âncoras da página e rodapé institucional, os mesmos em todas as páginas.
// No computador a faixa e a barra ficam fixas; no celular só a barra fica fixa e a faixa quebra em duas linhas, para
// nenhum item da navegação ser cortado. A altura do que fica fixo entra no scroll-padding-top (site.css), para não
// cobrir o foco nem o alvo da âncora.
import { SITE } from './metadados.mjs';
import BarraDeAncoras from './componentes/BarraDeAncoras';
import { ultimaColeta } from './componentes/coleta.mjs';

export { ultimaColeta };

const PAGINAS = {
  pt: [['ficha', '/', <>Ficha<span className="longo"> do RURA11</span></>], ['devedores', '/devedores', 'Devedores'],
    ['divergencias', '/divergencias', 'Divergências'], ['carteira', '/carteira', 'Carteira'],
    ['lookthrough', '/lookthrough', 'Look-through'], ['comparador', '/comparador', 'Comparador'], ['companhias', '/companhias', 'Companhias'],
    ['minha-lista', '/minha-lista', 'Minha lista'],
    ['sobre', '/sobre', 'Sobre']],
  en: [['ficha', '/', <>RURA11<span className="longo"> fact sheet (PT)</span></>], ['lookthrough', '/lookthrough', 'Look-through'],
    ['comparador', '/comparador', 'Comparison'], ['sobre', '/en/about', 'About']],
};

function Rodape({ idioma, atualizacao }) {
  if (idioma === 'en') return <footer className="rodape" lang="en"><div className="shell grade">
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
  return <footer className="rodape"><div className="shell grade">
    <div className="col-3"><h2>Fontes</h2><p>Informe Mensal (CVM), CDA e Relatório Gerencial (Fundos.NET). Cada número
      leva o documento, a competência e o link para o original; os arquivos não são redistribuídos.</p></div>
    <div className="col-3"><h2>Licença</h2><p>Contém dados do <a href="https://dados.cvm.gov.br/">Portal de Dados Abertos
      da CVM</a>, disponibilizados sob a <a href="https://opendatacommons.org/licenses/odbl/1-0/">Open Database License
      (ODbL) 1.0</a>.</p><p>Tipografia IBM Plex, <a href="/fonts/IBM-Plex-OFL.txt">SIL Open Font License 1.1</a>.</p></div>
    <div className="col-3"><h2>Aviso legal</h2><p>Não é recomendação de investimento nem avaliação de crédito. Cota
      patrimonial não é preço de bolsa; o site não mostra preço.</p></div>
    <div className="col-3"><h2>Atualização</h2><p>{atualizacao ? 'Dados coletados até ' + atualizacao + '.' : 'Data de coleta indicada em cada página.'}</p>
      <p>Projeto independente, sem vínculo com o administrador ou a gestora. <a href="/sobre">Sobre o projeto</a>.</p></div>
  </div></footer>;
}

/**
 * pagina: 'ficha' | 'devedores' | 'divergencias' | 'carteira' | 'historico' | 'lookthrough' | 'comparador' | 'companhias' | 'minha-lista' | 'sobre' (marca o link atual); secoes: [[href, nome]] da barra de
 * âncoras; asOf: [{ rotulo, valor }] datas das bases mostradas; atualizacao: data da coleta mais recente (dd/mm/aaaa);
 * idioma: 'pt' (padrão) ou 'en' (página de case em inglês: navegação, rodapé e lang do conteúdo).
 */
export default function Moldura({ children, atualizacao, pagina, secoes, asOf, idioma = 'pt' }) {
  const en = idioma === 'en';
  return <>
    <a className="skip" href="#conteudo">{en ? 'Skip to content' : 'Pular para o conteúdo'}</a>
    <header className="topo" lang={en ? 'en' : undefined}>
      <div className="faixa"><div className="shell">
        <a className="marca" href="/">{SITE}</a>
        <nav className="site-nav" aria-label="Site">{PAGINAS[en ? 'en' : 'pt'].map(([id, href, nome]) =>
          <a key={id} href={href} aria-current={pagina === id ? 'page' : undefined}>{nome}</a>)}</nav>
      </div></div>
    </header>
    <BarraDeAncoras secoes={secoes} asOf={asOf} />
    <main className="shell" id="conteudo" tabIndex={-1} lang={en ? 'en' : undefined}>{children}</main>
    <Rodape idioma={idioma} atualizacao={atualizacao} />
  </>;
}
