// Cabeçalho e rodapé das páginas internas (linha do tempo, comparador), iguais aos da ficha.
export default function Moldura({ children }) {
  return <>
    <a className="skip" href="#conteudo">Pular para o conteúdo</a>
    <header className="masthead"><div className="shell mast-inner">
      <a className="brand" href="/"><span aria-hidden="true" className="marca"><i/><i/><i/></span> De Olho no Fundo</a>
      <a className="mast-link" href="/#fontes">Fontes e método</a>
    </div></header>
    <main className="shell" id="conteudo">{children}</main>
    <footer><div className="shell footer"><strong>De Olho no Fundo</strong><span>Dados públicos · Projeto independente · Não é recomendação de investimento · Contém dados da CVM sob a <a href="https://opendatacommons.org/licenses/odbl/1-0/">ODbL 1.0</a></span></div></footer>
  </>;
}
