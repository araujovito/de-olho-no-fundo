import { agenda90, eventosPiloto, hojeEmBrasilia } from '../risco-agenda.mjs';

const dia = data => data.split('-').reverse().join('/');

function Eventos({ itens }) {
  return <ul>{itens.map(e => <li key={e.id}>
    <strong>{e.nome} · {e.codigo}</strong>{' · '}
    {e.data && <><time dateTime={e.data}>{dia(e.data)}</time>{' · '}</>}{e.rotulo}.
    <p>{e.contexto}</p>
    <p>Fontes: {e.fontes.map((f, i) => <span key={f.url}>{i > 0 && ' · '}<a href={f.url}>{f.titulo}</a></span>)}</p>
  </li>)}</ul>;
}

export default function Agenda() {
  const hoje = hojeEmBrasilia();
  const { ate, naJanela, datasPassadas, semData } = agenda90(eventosPiloto, hoje);
  return <section className="secao" id="agenda-credito" aria-labelledby="titulo-agenda-credito">
    <h2 id="titulo-agenda-credito">Agenda de crédito: próximos 90 dias</h2>
    <p>Piloto documental do RURA11, de {dia(hoje)} a {dia(ate)}. Não cobre toda a carteira nem confirma pagamentos.</p>
    {naJanela.length ? <Eventos itens={naJanela} /> : <p>Sem datas nesta janela nos documentos do piloto.</p>}
    {semData.length > 0 && <><h3>Sem nova data confirmada</h3><Eventos itens={semData} /></>}
    {datasPassadas.length > 0 && <><h3>Datas informadas já passadas</h3>
      <p>A passagem da data não é prova de atraso, pagamento ou quitação.</p><Eventos itens={datasPassadas} /></>}
  </section>;
}
