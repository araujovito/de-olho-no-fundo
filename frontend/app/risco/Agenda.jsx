import TabelaDados from '../componentes/TabelaDados';
import { Blocos, papel } from './blocos';
import { agenda90, eventosPiloto, hojeEmBrasilia } from '../risco-agenda.mjs';
import css from './painel.module.css';

const dia = data => data.split('-').reverse().join('/');

function Eventos({ itens, z, rotulo }) {
  if (z) return <EventosZ itens={itens} rotulo={rotulo} />;
  return <ul>{itens.map(e => <li key={e.id} data-agenda-evento={e.id}>
    <strong>{e.nome} · {e.codigo}</strong>{' · '}
    {e.data && <><time dateTime={e.data}>{dia(e.data)}</time>{' · '}</>}{e.rotulo}.
    <p>{e.contexto}</p>
    <p>Fontes:</p><ul className={css.fontesAgenda}>{e.fontes.map(f => <li key={f.url}><a href={f.url}>{f.titulo}</a></li>)}</ul>
  </li>)}</ul>;
}

// Sob Z, a agenda é tabela como as outras do relatório: data | devedor e título | evento | fonte. No celular cada
// evento vira bloco (relatorio-risco-celular.css).
function EventosZ({ itens, rotulo }) {
  const p = papel(true);
  return <Blocos z classe="z-agenda"><TabelaDados rotulo={rotulo} papeis>
    <thead {...p('rowgroup')}><tr {...p('row')}><th scope="col" {...p('columnheader')}>Data</th><th scope="col" {...p('columnheader')}>Devedor e título</th>
      <th scope="col" {...p('columnheader')}>Evento</th><th scope="col" {...p('columnheader')}>Fonte</th></tr></thead>
    <tbody {...p('rowgroup')}>{itens.map(e => <tr key={e.id} data-agenda-evento={e.id} {...p('row')}>
      <td {...p('cell')}>{e.data ? <time dateTime={e.data}>{dia(e.data)}</time> : 'Sem data'}</td>
      <th scope="row" {...p('rowheader')}>{e.nome}<small>{e.codigo}</small></th>
      <td {...p('cell')}>{e.rotulo}.<small>{e.contexto}</small></td>
      <td {...p('cell')}>{e.fontes.map(f => <a key={f.url} href={f.url}>{f.titulo}</a>)}</td>
    </tr>)}</tbody>
  </TabelaDados></Blocos>;
}

// z: sob a direção Z, os eventos vão numa tabela, com as fontes na última coluna.
export default function Agenda({ titulo = 'Agenda de crédito: próximos 90 dias', z = false }) {
  const hoje = hojeEmBrasilia();
  const { ate, naJanela, datasPassadas, semData } = agenda90(eventosPiloto, hoje);
  return <section className="secao" id="agenda-credito" aria-labelledby="titulo-agenda-credito">
    <h2 id="titulo-agenda-credito">{titulo}</h2>
    <p>Piloto documental do RURA11, de {dia(hoje)} a {dia(ate)}. Não cobre toda a carteira. Uma data contratual não confirma pagamento.</p>
    {naJanela.length ? <Eventos itens={naJanela} z={z} rotulo="Agenda de crédito: datas nos próximos 90 dias" /> : <p>Sem datas nesta janela nos documentos do piloto.</p>}
    {semData.length > 0 && <><h3>Sem nova data confirmada</h3><Eventos itens={semData} z={z} rotulo="Agenda de crédito: sem nova data confirmada" /></>}
    {datasPassadas.length > 0 && <><h3>Datas informadas já passadas</h3>
      <p>A passagem da data não é prova de atraso, pagamento ou quitação.</p><Eventos itens={datasPassadas} z={z} rotulo="Agenda de crédito: datas informadas já passadas" /></>}
  </section>;
}
