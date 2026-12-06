'use client';

import { SITE } from './metadados.mjs';
// Erro inesperado ao montar a página (as falhas da API já viram aviso em cada bloco). Mensagem neutra, sem número e
// sem detalhe técnico; "Tentar de novo" refaz a renderização no servidor.
export default function Erro({ reset }) {
  return <main className="shell" id="conteudo" tabIndex={-1}>
    <div className="produto">
      <p className="tipo">{SITE}</p>
      <h1>Não foi possível montar esta página<small>Nenhum número foi mostrado no lugar do que faltou.</small></h1>
    </div>
    <p className="aviso" role="alert">A consulta aos documentos importados falhou agora. Tente de novo em instantes ou
      volte para a <a href="/">ficha do RURA11</a>.</p>
    <button type="button" className="botao" onClick={() => reset()}>Tentar de novo</button>
  </main>;
}
