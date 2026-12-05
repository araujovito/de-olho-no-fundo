// Cabeçalho fixo e rodapé institucional, os mesmos em todas as páginas.
const secoes = [
  ['/#panorama', 'Visão geral'], ['/#carteira', 'Carteira'], ['/#devedores', 'Devedores'],
  ['/#divergencias', 'Divergências'], ['/#lookthrough', 'Look-through'], ['/#posicao', 'Sua posição'], ['/comparador', 'Comparador'], ['/#fontes', 'Fontes'],
];

export default function Moldura({ children, atualizacao }) {
  return <>
    <a className="skip" href="#conteudo">Pular para o conteúdo</a>
    <header className="topo">
      <div className="faixa"><div className="shell">
        <a className="marca" href="/">De Olho no Fundo</a><span>Fiagros · dados públicos da CVM e do Fundos.NET</span>
      </div></div>
      <nav className="shell navegacao" aria-label="Seções">{secoes.map(([href, nome]) => <a key={href} href={href}>{nome}</a>)}</nav>
    </header>
    <main className="shell" id="conteudo">{children}</main>
    <footer className="rodape"><div className="shell">
      <div><h2>Fontes</h2><p>Informe Mensal (CVM), CDA e Relatório Gerencial (Fundos.NET). Cada número leva o documento,
        a competência e o link para o original; os arquivos não são redistribuídos.</p></div>
      <div><h2>Licença</h2><p>Contém dados do <a href="https://dados.cvm.gov.br/">Portal de Dados Abertos da CVM</a>,
        disponibilizados sob a <a href="https://opendatacommons.org/licenses/odbl/1-0/">Open Database License (ODbL) 1.0</a>.</p></div>
      <div><h2>Aviso legal</h2><p>Não é recomendação de investimento nem avaliação de crédito. Cota patrimonial não é
        preço de bolsa; o site não mostra preço.</p></div>
      <div><h2>Atualização</h2><p>{atualizacao ? 'Dados coletados até ' + atualizacao + '.' : 'Data de coleta indisponível.'}</p>
        <p>Projeto independente, sem vínculo com o administrador ou a gestora.</p></div>
    </div></footer>
  </>;
}

const dataPt = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', year: 'numeric', timeZone: 'America/Sao_Paulo' });

/** A coleta mais recente entre as datas recebidas (ISO), em dd/mm/aaaa. */
export function ultimaColeta(...datas) {
  const validas = datas.flat().filter(d => typeof d === 'string' && !Number.isNaN(Date.parse(d)));
  if (!validas.length) return null;
  return dataPt.format(new Date(Math.max(...validas.map(d => Date.parse(d)))));
}
