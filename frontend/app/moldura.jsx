// Cabeçalho fixo (faixa institucional + barra de âncoras da página) e rodapé institucional, os mesmos em todas as
// páginas. A altura do cabeçalho entra no scroll-padding-top (site.css), para não cobrir o foco nem o alvo da âncora.
import BarraDeAncoras from './componentes/BarraDeAncoras';
import { ultimaColeta } from './componentes/coleta.mjs';

export { ultimaColeta };

const paginas = [['ficha', '/', <>Ficha<span className="longo"> do RURA11</span></>], ['lookthrough', '/lookthrough', 'Look-through'],
  ['comparador', '/comparador', 'Comparador']];

/**
 * pagina: 'ficha' | 'lookthrough' | 'comparador' (marca o link atual); secoes: [[href, nome]] da barra de âncoras;
 * asOf: [{ rotulo, valor }] datas das bases mostradas; atualizacao: data da coleta mais recente (dd/mm/aaaa).
 */
export default function Moldura({ children, atualizacao, pagina, secoes, asOf }) {
  return <>
    <a className="skip" href="#conteudo">Pular para o conteúdo</a>
    <header className="topo">
      <div className="faixa"><div className="shell">
        <a className="marca" href="/">De Olho no Fundo</a>
        <nav className="site-nav" aria-label="Site">{paginas.map(([id, href, nome]) =>
          <a key={id} href={href} aria-current={pagina === id ? 'page' : undefined}>{nome}</a>)}</nav>
      </div></div>
      <BarraDeAncoras secoes={secoes} asOf={asOf} />
    </header>
    <main className="shell" id="conteudo">{children}</main>
    <footer className="rodape"><div className="shell grade">
      <div className="col-3"><h2>Fontes</h2><p>Informe Mensal (CVM), CDA e Relatório Gerencial (Fundos.NET). Cada número
        leva o documento, a competência e o link para o original; os arquivos não são redistribuídos.</p></div>
      <div className="col-3"><h2>Licença</h2><p>Contém dados do <a href="https://dados.cvm.gov.br/">Portal de Dados Abertos
        da CVM</a>, disponibilizados sob a <a href="https://opendatacommons.org/licenses/odbl/1-0/">Open Database License
        (ODbL) 1.0</a>.</p><p>Tipografia IBM Plex, <a href="/fonts/IBM-Plex-OFL.txt">SIL Open Font License 1.1</a>.</p></div>
      <div className="col-3"><h2>Aviso legal</h2><p>Não é recomendação de investimento nem avaliação de crédito. Cota
        patrimonial não é preço de bolsa; o site não mostra preço.</p></div>
      <div className="col-3"><h2>Atualização</h2><p>{atualizacao ? 'Dados coletados até ' + atualizacao + '.' : 'Data de coleta indisponível.'}</p>
        <p>Projeto independente, sem vínculo com o administrador ou a gestora.</p></div>
    </div></footer>
  </>;
}
