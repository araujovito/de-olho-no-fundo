// 404: mesma moldura do site, mensagem neutra e os caminhos que existem. Nada de número aqui.
import Moldura from './moldura';

export const metadata = { title: 'Página não encontrada', robots: { index: false } };

export default function NaoEncontrada() {
  return <Moldura>
    <div className="produto">
      <p className="tipo">Erro 404</p>
      <h1>Página não encontrada<small>O endereço não corresponde a nenhuma página deste site.</small></h1>
    </div>
    <section className="secao" aria-labelledby="titulo-404">
      <div className="secao-cab"><h2 id="titulo-404">Para onde ir</h2></div>
      <p>Se o endereço era de um devedor, ele pode aparecer com outro nome em outro relatório; a lista completa está em Todos os devedores.</p>
      <ul className="lista-metodo">
        <li><a href="/">Ficha do RURA11</a>: quem deve ao fundo, concentração, divisão do PL, o que mudou e divergências.</li>
        <li><a href="/devedores">Todos os devedores</a> do Relatório Gerencial mais recente.</li>
        <li><a href="/divergencias">Livro de divergências</a>: onde o Relatório Gerencial e a CDA não dizem a mesma coisa.</li>
        <li><a href="/carteira">Carteira</a>: as posições de crédito da CDA e a consulta de CRA por código.</li>
        <li><a href="/historico">Histórico</a>: patrimônio e cota patrimonial mês a mês.</li>
        <li><a href="/lookthrough">Look-through</a>: os Fiagros dentro do Fiagro.</li>
        <li><a href="/comparador">Comparador</a>: rastreabilidade de três Fiagros de crédito.</li>
        <li><a href="/sobre">Sobre o projeto</a>.</li>
      </ul>
    </section>
  </Moldura>;
}
