'use client';

import { useState } from 'react';
import { brl, dia } from './dados.mjs';
import { conciliarEvidencia, posicoesDocumentadas } from './evidencia.mjs';

const inicial = posicoesDocumentadas[0];
const mensagens = {
  CODIGO_INVALIDO: 'Digite o código completo do CRA, por exemplo CRA02300LWZ.',
  AMBIGUO: 'Há mais de um registro para este código na data-base. Vínculo não confirmado.',
  NAO_CONFIRMADO: 'Código não confirmado neste recorte. Isso não significa que o título não exista ou que não esteja em carteira.',
};

function descricaoGarantia(garantia, ambigua) {
  if (ambigua) return 'Não confirmada: mais de uma nota corresponde à posição.';
  if (!garantia) return 'Não localizada nas notas verificadas.';
  if (garantia.estado === 'SEM_GARANTIA_DECLARADA') return 'A nota declara que a operação não conta com garantias.';
  if (garantia.estado === 'SEM_DETALHE') return 'A nota informa que há garantias, sem descrever quais.';
  return garantia.tipos.join(' · ');
}

export default function CreditoDocumentado() {
  const [busca, setBusca] = useState(inicial.codigo);
  const [resultado, setResultado] = useState(() => conciliarEvidencia(inicial.codigo));
  const { linha, garantia, quadro, cartas } = resultado;
  const leituraGestora = quadro?.leituraGestora?.dataBase === linha?.dataBase ? quadro?.leituraGestora : null;
  return <section id="credito" className="secao" aria-labelledby="titulo-credito">
    <div className="section-head">
      <div><div className="rotulo">03 / Evidência de crédito</div><h2 id="titulo-credito">Consultar CRA por código</h2></div>
      <span className="selo">Histórico · {dia(inicial.dataBase)}</span>
    </div>
    <p className="muted">Recorte de {posicoesDocumentadas.length} títulos da demonstração financeira. Não atribui devedores às posições da CDA acima.</p>
    <form className="tools" onSubmit={e => { e.preventDefault(); setResultado(conciliarEvidencia(busca)); }}>
      <div><label htmlFor="codigo-cra">Código do título</label>
        <input id="codigo-cra" type="search" list="codigos-cra" maxLength={32}
          spellCheck={false} autoCapitalize="characters" value={busca} onChange={e => setBusca(e.target.value)} />
        <datalist id="codigos-cra">
          {posicoesDocumentadas.map(p => <option key={p.codigo} value={p.codigo}>{p.devedor}</option>)}
        </datalist>
      </div>
      <button type="submit" className="credito-buscar">Consultar</button>
    </form>
    <div aria-live="polite">
    {!linha ? <p className="notice">{mensagens[resultado.estado]}</p> : <>
    <div className="table-wrap" tabIndex={0} role="region" aria-label={'Evidência de ' + linha.codigo}>
      <table><tbody>
        <tr><th scope="row">Título</th><td>{linha.codigo}{quadro && ' · ' + quadro.emissao + 'ª emissão, série ' + quadro.serie}</td></tr>
        <tr><th scope="row">Emissor na demonstração</th><td>{linha.emissor}</td></tr>
        <tr><th scope="row">Devedor na demonstração</th><td>{linha.devedor}</td></tr>
        {quadro?.operacao && <tr><th scope="row">Operação na fonte da emissora</th><td>{quadro.operacao}</td></tr>}
        <tr><th scope="row">Valor na data-base</th><td>{brl.format(linha.valor)} <small>(publicado em milhares de reais)</small></td></tr>
        <tr><th scope="row">Vencimento informado</th><td>{dia(linha.vencimento)}</td></tr>
        <tr><th scope="row">Garantias na nota</th><td>{descricaoGarantia(garantia, resultado.garantiaAmbigua)}</td></tr>
      </tbody></table>
    </div>
    <p className="muted legenda"><a href={linha.fonte} target="_blank" rel="noreferrer">Demonstração do fundo, posição {linha.nota}</a>
      {garantia && <> · <a href={garantia.fonte} target="_blank" rel="noreferrer">Nota sobre garantias, item {garantia.nota}</a></>}
      {quadro && <> · <a href={quadro.fonte} target="_blank" rel="noreferrer">Fonte da emissora, emissão e série</a></>}</p>
    {leituraGestora && <p className="muted legenda">
      A <a href={leituraGestora.fonte} target="_blank" rel="noreferrer">carta da gestora na mesma data-base</a> informa {brl.format(leituraGestora.valor)}
      {' e descreve a garantia como: '}{leituraGestora.garantia}.
      Diferença em relação à demonstração: {brl.format(leituraGestora.valor - linha.valor)}. As fontes não são tratadas como equivalentes.
    </p>}
    {quadro?.evento && <p className="muted legenda"><a href={quadro.evento.fonte} target="_blank" rel="noreferrer">Carta da gestora · {quadro.evento.mes}</a>
      {' · '}{quadro.evento.texto}</p>}
    {cartas.length > 0 && <div className="legenda">
      <strong>O que a gestora informou depois</strong>
      <ul>
        {cartas.map(c => <li key={c.competenciaCarta}>
          <a href={c.fonte} target="_blank" rel="noreferrer">Carta de {c.competenciaCarta.slice(5)}/{c.competenciaCarta.slice(0, 4)}</a>
          {': '}{c.texto}
        </li>)}
      </ul>
      <p className="muted">As cartas citam a operação pelo nome. Este histórico não confirma posição atual, quitação ou recuperação integral.</p>
    </div>}
    {resultado.quadroAmbiguo && <p className="notice">Emissão e série não confirmadas no quadro consultado.</p>}
    <p className="muted legenda">O registro não confirma vigência, suficiência ou valor atual das garantias, nem é uma nota de crédito.</p>
    </>}
    </div>
  </section>;
}
