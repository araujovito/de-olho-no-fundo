'use client';

import { useState } from 'react';
import { brl, dia, fontes, percentual, plCarteira, posicoes, selecionar } from './dados.mjs';

export default function Carteira() {
  const [busca, buscar] = useState('');
  const [ordem, ordenar] = useState('maior');
  const linhas = selecionar(posicoes, busca, ordem);
  return <section id="carteira" className="secao" aria-labelledby="titulo-carteira">
    <div className="section-head">
      <div><div className="rotulo">02 / Carteira trimestral</div><h2 id="titulo-carteira">Posições de crédito</h2></div>
      <span className="selo">Amostra oficial · 09/2026</span>
    </div>
    <p className="muted">Três posições conferidas no CDA de setembro. A amostra não representa a carteira toda; emissor e devedor são papéis diferentes.</p>
    <div className="tools">
      <div><label htmlFor="filtro">Filtrar posições</label><input id="filtro" type="search" placeholder="Ex.: VERT ou CRA" value={busca} onChange={e => buscar(e.target.value)} /></div>
      <div><label htmlFor="ordem">Ordenar por valor</label><select id="ordem" value={ordem} onChange={e => ordenar(e.target.value)}><option value="maior">Maior primeiro</option><option value="menor">Menor primeiro</option></select></div>
    </div>
    <p className="result" aria-live="polite">{linhas.length} de {posicoes.length} posições na amostra</p>
    {linhas.length === 0 ? <p className="notice">Nenhuma posição corresponde à busca.</p> : <div className="table-wrap" tabIndex={0} role="region" aria-label="Tabela de posições">
      <table>
        <thead><tr><th scope="col">Emissor</th><th scope="col" className="detail-col">Devedor</th><th scope="col" className="detail-col">Vencimento</th><th scope="col" className="numero">Valor na CDA</th><th scope="col" className="numero">% do PL da CDA</th><th scope="col">Fonte</th></tr></thead>
        <tbody>{linhas.map(p => <tr key={p.id}>
          <th scope="row"><span>{p.nome}</span><small>{p.tipo} · {p.papel}</small></th>
          <td className="detail-col">{p.devedor}</td><td className="detail-col">{dia(p.vencimento)}</td><td className="numero">{brl.format(p.valor)}</td>
          <td className="numero">{percentual.format(p.valor / plCarteira)}</td>
          <td><a href={fontes.cda} target="_blank" rel="noreferrer" aria-label={`Abrir CDA oficial, ${p.nome}, ${brl.format(p.valor)}`}>CDA</a></td>
        </tr>)}</tbody>
      </table>
    </div>}
    <p className="muted legenda">Percentuais calculados com o patrimônio da própria CDA de setembro: {brl.format(plCarteira)}. O link abre o documento, não o trecho destacado.</p>
  </section>;
}
