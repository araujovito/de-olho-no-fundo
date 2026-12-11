import { diferencaAteCarta, historicoDesfechos } from '../risco-desfechos.mjs';
import estilos from './painel.module.css';

function Data({ data, vazio = 'Não documentada no recorte' }) {
  return data ? <time dateTime={data}>{data.split('-').reverse().join('/')}</time> : vazio;
}

function Linha({ caso, evento }) {
  const diferenca = diferencaAteCarta(caso, evento);
  return <li data-historico-evento={evento.id} data-escopo={evento.ambito}>
    <strong>{evento.titulo}</strong>
    <p className="legenda">{evento.ambito}</p>
    <dl className={estilos.datasDesfecho}>
      {evento.tipo === 'previsto' ? <>
        <dt>Data prevista</dt><dd><Data data={evento.prazo} /></dd>
      </> : evento.competenciaFato ? <>
        <dt>Mês do fluxo</dt>
        <dd><time dateTime={evento.competenciaFato}>{evento.competenciaFato.split('-').reverse().join('/')}</time></dd>
      </> : <>
        <dt>Data do fato</dt><dd><Data data={evento.dataFato} vazio="Dia não informado" /></dd>
      </>}
      {evento.dataDocumento && <><dt>Data no documento</dt><dd><Data data={evento.dataDocumento} /></dd></>}
      <dt>Divulgação oficial</dt><dd><Data data={evento.dataDivulgacao} /></dd>
      <dt>Primeiro registro localizado</dt>
      <dd>
        <Data data={evento.registro?.data} />
        {evento.registro && <small> · {evento.registro.meio}{evento.registro.retrospectiva && ' (revisão posterior)'}</small>}
      </dd>
    </dl>
    <p className="legenda"><a href={evento.fonte.url}>{evento.fonte.rotulo}</a></p>
    {diferenca !== null && <p className="legenda">
      {diferenca === 0 ? 'Registro no mesmo dia da carta.' :
        `Registro ${Math.abs(diferenca)} ${Math.abs(diferenca) === 1 ? 'dia' : 'dias'} ${diferenca > 0 ? 'antes' : 'depois'} da carta, para o mesmo fato.`}{' '}
      <a href={caso.cartaParaComparacao.fonte.url}>Carta comparada</a>
    </p>}
  </li>;
}

export default function HistoricoDesfechos() {
  const haComparacao = historicoDesfechos.some(caso =>
    caso.eventos.some(evento => diferencaAteCarta(caso, evento) !== null));
  return <details id="historico-desfechos" className={estilos.historicoDesfechos}>
    <summary>Ver histórico e desfechos</summary>
    <p>Uma data de vencimento não confirma pagamento. A data da fonte também pode ser diferente da data do fato.</p>
    <p>A securitizadora é a empresa que emite o título. O devedor paga a ela; o repasse aos titulares é outra etapa.</p>
    <p>Mostramos a antecedência só quando a carta do fundo e o radar registram o mesmo fato.
      {!haComparacao && ' Ainda não há uma comparação válida neste recorte.'}</p>
    {historicoDesfechos.map(caso => <div key={caso.id} className={estilos.grupoDesfecho} data-historico-caso={caso.id}>
      <h3>{caso.nome} <small>· {caso.codigo}</small></h3>
      <p><strong>{caso.situacao}</strong></p>
      <p>{caso.limite}</p>
      <ol className={estilos.historico}>
        {caso.eventos.map(evento => <Linha key={evento.id} caso={caso} evento={evento} />)}
      </ol>
    </div>)}
  </details>;
}
