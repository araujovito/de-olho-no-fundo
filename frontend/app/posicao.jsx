'use client';

// Fase 6: posição pessoal só no navegador. O campo não tem "name" e o formulário não é enviado: a quantidade não
// vai para a URL nem para o servidor; fica no localStorage até o botão "Apagar".
import { useEffect, useState } from 'react';
import { apagarCotas, calcularPosicao, carregarCotas, guardarCotas, lerQuantidade } from './posicao.mjs';
import { competencia } from './devedores.mjs';

const reais = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
const inteiro = new Intl.NumberFormat('pt-BR');
const duas = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const pct = v => Number.isFinite(v) ? duas.format(v) + '%' : '–';
const mesDe = data => typeof data === 'string' ? competencia(data.slice(0, 7)) : 'não informada';

function armazenamento() {
  try { return window.localStorage; } catch { return null; }
}

export default function Posicao({ cota, devedores, relatorio, naoDetalhado }) {
  const [cotas, setCotas] = useState(null);
  const [texto, setTexto] = useState('');
  const [aviso, setAviso] = useState('');
  useEffect(() => { setCotas(carregarCotas(armazenamento())); }, []);

  function guardar(e) {
    e.preventDefault();
    const n = lerQuantidade(texto);
    if (!n) { setAviso('Digite um número inteiro de cotas, por exemplo 250 ou 1.250.'); return; }
    setAviso(guardarCotas(armazenamento(), n) ? '' : 'O navegador não deixou guardar; a conta vale só enquanto a página estiver aberta.');
    setCotas(n); setTexto('');
  }
  function apagar() {
    apagarCotas(armazenamento()); setCotas(null); setTexto(''); setAviso('Quantidade apagada deste navegador.');
  }

  const posicao = cotas ? calcularPosicao({ cotas, cota, devedores, naoDetalhado }) : null;
  return <section id="posicao" className="secao" aria-labelledby="titulo-posicao">
    <div className="secao-cab"><h2 id="titulo-posicao">Sua posição, só neste navegador</h2>
      {cota && <span className="data-base">Cota patrimonial de <strong>{mesDe(cota.competencia)}</strong></span>}</div>
    <p className="muted">A quantidade de cotas fica guardada só neste navegador (localStorage). Ela não é enviada ao
      servidor, não entra no endereço da página e não é registrada em log. Para tirar, use "Apagar".</p>
    {!cota ? <p className="notice">Sem cota patrimonial importada, não há como calcular a posição.</p> : <>
      <form className="tools" onSubmit={guardar} autoComplete="off">
        <div><label htmlFor="cotas-pessoais">Quantidade de cotas</label>
          <input id="cotas-pessoais" inputMode="numeric" autoComplete="off" spellCheck={false} maxLength={13}
            placeholder={cotas ? inteiro.format(cotas) : 'Ex.: 250'} value={texto} onChange={e => setTexto(e.target.value)} /></div>
        <button type="submit" className="credito-buscar">Guardar neste navegador</button>
        {cotas && <button type="button" className="botao-secundario" onClick={apagar}>Apagar</button>}
      </form>
      <p className="result" aria-live="polite">{aviso}</p>
      {posicao && <>
        <dl className="indicadores">
          <div><dt>Cotas</dt><dd>{inteiro.format(posicao.cotas)}</dd></div>
          <div><dt>Cota patrimonial</dt><dd>{reais.format(cota.valor)}</dd><dd className="nota">{mesDe(cota.competencia)}, Informe Mensal (CVM)</dd></div>
          <div><dt>Valor patrimonial da posição</dt><dd>{reais.format(posicao.valor)}</dd><dd className="nota">Não é preço de mercado</dd></div>
          <div><dt>Data da cota</dt><dd>{mesDe(cota.competencia)}</dd>{cota.fonteUrl && <dd className="nota">
            <a href={cota.fonteUrl} target="_blank" rel="noreferrer">Informe oficial</a></dd>}</div>
        </dl>
        <p className="legenda">Valor patrimonial = cotas × cota patrimonial ({mesDe(cota.competencia)}). É o patrimônio do fundo
          dividido pelo número de cotas, não o preço de bolsa: o site não mostra preço (licença da B3), e vender as cotas
          hoje daria outro valor.</p>
        <h3>Quanto da posição está, proporcionalmente, com cada parte</h3>
        <div className="table-wrap" tabIndex={0} role="region" aria-label="Posição proporcional por devedor">
          <table className="densa">
            <thead><tr><th scope="col" className="fixa">Parte</th><th scope="col" className="numero">% do PL</th>
              <th scope="col" className="numero">Na sua posição (R$)</th><th scope="col">Data do dado</th></tr></thead>
            <tbody>
              {posicao.devedores.map((d, i) => <tr key={d.chave}>
                <th scope="row" className="fixa quebra"><span className="muted">{i + 1}.</span> {d.nome}</th>
                <td className="numero">{pct(d.percentualPl)}</td><td className="numero">{reais.format(d.valor)}</td>
                <td>{relatorio?.url ? <a href={relatorio.url} target="_blank" rel="noreferrer">Relatório Gerencial {competencia(relatorio.competencia)}</a>
                  : 'Relatório Gerencial ' + competencia(relatorio?.competencia)}</td></tr>)}
              {posicao.naoDetalhado && <tr>
                <th scope="row" className="fixa quebra">Parcela não detalhada do look-through<small>Cotas de fundos investidos que não puderam ser abertas</small></th>
                <td className="numero">{pct(posicao.naoDetalhado.percentualDoPl)}</td>
                <td className="numero">{reais.format(posicao.naoDetalhado.valor)}</td>
                <td><a href={'/lookthrough?competencia=' + posicao.naoDetalhado.competencia}>CDA {competencia(posicao.naoDetalhado.competencia)}</a></td></tr>}
            </tbody>
          </table>
        </div>
        {posicao.devedores.length === 0 && <p className="notice">Sem Relatório Gerencial aceito: os devedores não aparecem.</p>}
        <p className="legenda">Cada linha é o valor patrimonial da posição × o %PL do documento indicado. É uma proporção do
          patrimônio, não um valor a receber de cada devedor, e as datas diferem: o %PL dos devedores é o impresso no
          relatório, o não detalhado vem da última CDA com look-through, e a cota é a do Informe Mensal mais recente.
          Não é recomendação de investimento.</p>
      </>}
    </>}
  </section>;
}
