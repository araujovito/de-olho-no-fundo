import { comPrazosNoRadar, CORTE_RADAR } from '../risco-radar.mjs';
import estilos from './painel.module.css';
import HistoricoDesfechos from './HistoricoDesfechos';

const dia = data => data.split('-').reverse().join('/');

export default function RadarCredito({ corte }) {
  return <section className="secao" id="radar-credito" aria-labelledby="titulo-radar-credito">
    <h2 id="titulo-radar-credito">Radar de crédito</h2>
    <p>Quatro títulos em acompanhamento. Atualização documental mais recente em <time dateTime={CORTE_RADAR}>{dia(CORTE_RADAR)}</time>. A passagem de um prazo não confirma atraso ou pagamento.</p>
    <p className="legenda">Provisão é uma estimativa do que o fundo pode não receber, não uma perda realizada.</p>
    <ul className={estilos.radar}>
      {comPrazosNoRadar(corte).map(c => <li key={c.id} className={estilos.linhaRadar} data-radar-caso={c.id} data-estado={c.estado}>
        <div>
          <h3>{c.nome}</h3>
          <p className="legenda">{c.codigo}</p>
        </div>
        <div>
          <p><strong>{c.rotulo}</strong></p>
          <p>{c.evento}</p>
          {c.limite && <p className="legenda">{c.limite}</p>}
        </div>
        <div>
          {c.prazos.length ? <ul className={estilos.prazos}>
            {c.prazos.map(p => <li key={p.data}>
              <time dateTime={p.data}>{dia(p.data)}</time>{' '}{p.rotulo}
              {p.passou && <small> · Data passada, sem confirmação nas fontes do radar</small>}
            </li>)}
          </ul> : <p className="legenda">Sem novo prazo informado para este caso no fundo.</p>}
          <p className="legenda">{c.fontes.map((f, i) => <span key={f.url}>{i > 0 && ' · '}<a href={f.url}>{f.titulo}</a></span>)}</p>
        </div>
      </li>)}
    </ul>
    <HistoricoDesfechos />
  </section>;
}
