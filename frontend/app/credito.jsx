import { brl, dia } from './dados.mjs';
import { evidenciaHohl as e } from './evidencia.mjs';

export default function CreditoDocumentado() {
  return <section id="credito" className="secao" aria-labelledby="titulo-credito">
    <div className="section-head">
      <div><div className="rotulo">03 / Evidência de crédito</div><h2 id="titulo-credito">Um CRA documentado</h2></div>
      <span className="selo">Histórico · {dia(e.competenciaDf)}</span>
    </div>
    <p className="muted">Amostra verificada manualmente na demonstração financeira. Não é uma atribuição às posições da carteira trimestral exibida acima.</p>
    <div className="table-wrap" tabIndex={0} role="region" aria-label="Evidência do CRA">
      <table><tbody>
        <tr><th scope="row">Título</th><td>{e.codigo} · {e.emissao}ª emissão, série {e.serie}</td></tr>
        <tr><th scope="row">Emissor na demonstração</th><td>{e.emissorNaDf}</td></tr>
        <tr><th scope="row">Devedora na demonstração</th><td>{e.devedoraNaDf}</td></tr>
        <tr><th scope="row">Valor na data-base</th><td>{brl.format(e.valorNaDf)} <small>(publicado em milhares de reais)</small></td></tr>
        <tr><th scope="row">Vencimento informado</th><td>{dia(e.vencimento)}</td></tr>
        <tr><th scope="row">Garantias em documento histórico</th><td>{e.garantiasHistoricas.join(' e ')}</td></tr>
      </tbody></table>
    </div>
    <p className="muted legenda"><a href={e.fonteDf} target="_blank" rel="noreferrer">Demonstração do fundo, página 22</a>
      {' · '}<a href={e.fonteGarantias} target="_blank" rel="noreferrer">Quadro histórico da emissora, página 177</a></p>
    <p className="muted legenda">O registro não confirma vigência, suficiência ou valor atual das garantias, nem é uma nota de crédito.</p>
  </section>;
}
