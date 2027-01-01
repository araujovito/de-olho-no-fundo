'use client';
import { useState } from 'react';
import { calcular, lerCampos, PADRAO, cenarioQuery } from './calculo.mjs';
const reais = new Intl.NumberFormat('pt-BR', { style:'currency', currency:'BRL', maximumFractionDigits:2 });
const campos = [
 ['inicial','Saldo inicial (R$)',0,1e9,'0.01'],
 ['aporte','Aporte no fim do mês (R$)',0,1e9,'0.01'],
 ['anos','Prazo (anos)',0,50,'1'],
 ['taxa','Taxa efetiva ao ano (%)',undefined,100,'any']
];
export default function Simulador({ valores, aviso }) {
 const [entradas, setEntradas] = useState(valores);
 const [status, setStatus] = useState('');
 const [link, setLink] = useState('');
 let r, erro;
 try { r = calcular(lerCampos(entradas)); } catch(e) { erro = e.message; }
 function mudar(k,v) { setEntradas(prev=>({...prev,[k]:v})); setLink(''); setStatus(''); }
 async function compartilhar() {
   const url = new URL('/calculadora', location.origin);
   url.search = cenarioQuery(lerCampos(entradas)); setLink(url.href);
   try { await navigator.clipboard.writeText(url.href); setStatus('Link copiado.'); }
   catch { setStatus('Copie o link abaixo.'); }
 }
 const barra = r ? (r.aportes > 0 && r.saldo >= r.aportes ? (r.aportes/r.saldo)*100 : 100) : 0;
 return <div className="simulador">
   {aviso && <p role="status">{aviso}</p>}
   <p id="premissas">Simulação nominal com retorno constante, reinvestimento e aportes ao fim do mês. Não inclui impostos, custos ou inflação. Taxas não são previsão de nenhum ativo.</p>
   <fieldset><legend>Premissas hipotéticas</legend>
   <div className="calc-campos">{campos.map(([k,rotulo,min,max,step])=><label key={k} htmlFor={'calc-'+k}>{rotulo}
     <input id={'calc-'+k} type="number" value={entradas[k]} min={min} max={max} step={step} onChange={e=>mudar(k,e.target.value)} aria-describedby="premissas" /></label>)}</div>
   <div className="calc-acoes"><button type="button" onClick={()=>{setEntradas(PADRAO);setLink('');setStatus('Valores iniciais restaurados.');}}>Restaurar valores</button>
   <button type="button" disabled={!r} onClick={compartilhar}>Compartilhar cenário</button></div>
   <p>Ao compartilhar, o link contém somente estas quatro premissas, não sua identidade. Use valores hipotéticos.</p>
   {link && <label>Link do cenário<input readOnly value={link} onFocus={e=>e.target.select()} /></label>}
   <p role="status">{status}</p></fieldset>
   <noscript><p>Ative JavaScript para alterar as premissas. Os valores iniciais estão abaixo.</p></noscript>
   {erro ? <p role="alert">{erro}</p> : <>
   <div className="calc-resultados" aria-live="polite">
      <div><span>Aportes totais (inclui saldo inicial)</span><strong>{reais.format(r.aportes)}</strong></div>
      <div><span>Rendimentos acumulados {r.rendimentos<0?'(perda)':''}</span><strong>{reais.format(r.rendimentos)}</strong></div>
      <div><span>Saldo final</span><strong>{reais.format(r.saldo)}</strong></div>
   </div>
   {r.rendimentos>=0 && r.saldo>0 ? <figure className="calc-grafico"><div aria-hidden="true" className="calc-barra"><span style={{width:barra+'%'}}/><span style={{width:(100-barra)+'%'}}/></div><figcaption>Parte sólida: aportes {reais.format(r.aportes)} · parte listrada: rendimentos {reais.format(r.rendimentos)}</figcaption></figure>
   : <p>{r.rendimentos<0?'O saldo é inferior ao capital aportado; a diferença está indicada como perda.':'Não há valor a representar no gráfico.'}</p>}
   <h2>Evolução anual</h2><div className="calc-tabela" role="region" aria-label="Tabela de evolução anual" tabIndex={0}>
   <table><caption>Valores nominais em reais; arredondamento só na exibição.</caption><thead><tr><th scope="col">Ano</th><th scope="col">Aportes</th><th scope="col">Rendimentos</th><th scope="col">Saldo</th></tr></thead><tbody>{r.tabela.map(p=><tr key={p.ano}><th scope="row">{p.ano}</th><td>{reais.format(p.aportes)}</td><td>{reais.format(p.rendimentos)}</td><td>{reais.format(p.saldo)}</td></tr>)}</tbody></table></div></>}
 </div>;
}
