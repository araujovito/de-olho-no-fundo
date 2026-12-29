// Partes das tabelas lado a lado do comparador de FIIs de papel. Abaixo de 620 px o CSS (comparar.css) desmonta a
// tabela em blocos: cada linha vira um bloco com o rótulo em cima e uma linha por fundo. Para isso:
// - cada parte leva o papel escrito (role), porque há navegador que tira o papel de tabela de quem deixa de ter
//   display de tabela; o leitor de tela continua recebendo tabela, linha, cabeçalho e célula, uma vez só;
// - cada célula leva em data-rotulo o cabeçalho da sua coluna, que o CSS escreve ao lado do valor só para quem vê
//   (content com texto alternativo vazio): o leitor já ouve o cabeçalho da coluna e não o ouve de novo.

/** Região rolável (no computador) com a tabela; `legenda` é a caption, só para leitor de tela. */
export function TabelaLadoALado({ rotulo, legenda, children }) {
  return <div className="table-wrap comparar-tabela" tabIndex={0} role="region" aria-label={rotulo}>
    <table role="table"><caption className="so-leitor">{legenda}</caption>{children}</table>
  </div>;
}

/**
 * Cabeçalho: a coluna fixa dos rótulos e uma coluna por item de `colunas` ([{ chave, conteudo, classe }]).
 * `fundos`: as colunas são fundos, com o link da ficha; nos blocos do celular esse cabeçalho fica à vista como a linha
 * dos fundos. Sem isso ele só existe para o leitor de tela, porque cada célula já mostra o rótulo da sua coluna.
 */
export function Cabecalho({ fixa, colunas, fundos = false }) {
  return <thead role="rowgroup" className={fundos ? 'dos-fundos' : undefined}><tr role="row"><th scope="col" role="columnheader" className="fixa">{fixa}</th>
    {colunas.map(c => <th scope="col" role="columnheader" key={c.chave} className={c.classe}>{c.conteudo}</th>)}</tr></thead>;
}

export const Corpo = ({ children }) => <tbody role="rowgroup">{children}</tbody>;

/** Uma linha: o rótulo na coluna fixa e as células (<Celula>) como filhos. */
export function Linha({ rotulo, classe, children }) {
  return <tr role="row" className={classe}><th scope="row" role="rowheader" className="fixa">{rotulo}</th>{children}</tr>;
}

/** Célula de dado; `de` é o cabeçalho da coluna, em texto (o código do fundo, quase sempre). */
export function Celula({ de, classe = 'numero', colSpan, children }) {
  return <td role="cell" data-rotulo={de} className={classe} colSpan={colSpan}>{children}</td>;
}
