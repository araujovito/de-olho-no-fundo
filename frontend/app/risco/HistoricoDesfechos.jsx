import { medirDesfecho, historicoDesfechos } from '../risco-desfechos.mjs';
import estilos from './painel.module.css';

function Data({ data, vazio = 'Não documentada no recorte' }) {
  return data ? <time dateTime={data}>{data.split('-').reverse().join('/')}</time> : vazio;
}

function Linha({ caso, evento }) {
  const { atrasoCapturaDias, diferencaCartaDias: diferenca } = medirDesfecho(caso, evento);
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
    {atrasoCapturaDias !== null && <p className="legenda" data-medida="captura">
      {atrasoCapturaDias === 0 ? 'Fonte divulgada e registrada no mesmo dia.' :
        `Registro ${atrasoCapturaDias} ${atrasoCapturaDias === 1 ? 'dia' : 'dias'} após a divulgação da fonte.`}{' '}
      <a href={evento.registro.evidencia.url}>Evidência do registro</a>
    </p>}
    {diferenca !== null && <p className="legenda" data-medida="carta">
      {diferenca === 0 ? 'Registro no mesmo dia da carta.' :
        `Registro ${Math.abs(diferenca)} ${Math.abs(diferenca) === 1 ? 'dia' : 'dias'} ${diferenca > 0 ? 'antes' : 'depois'} da carta, para o mesmo fato.`}{' '}
      <a href={caso.cartaParaComparacao.fonte.url}>Carta comparada</a>
    </p>}
  </li>;
}

export default function HistoricoDesfechos() {
  const medicoes = historicoDesfechos.flatMap(caso => caso.eventos.map(evento => medirDesfecho(caso, evento)));
  const fontesComRegistro = medicoes.filter(m => m.atrasoCapturaDias !== null).length;
  const paresComCarta = medicoes.filter(m => m.diferencaCartaDias !== null).length;
  return <details id="historico-desfechos" className={estilos.historicoDesfechos}>
    <summary>Ver histórico e desfechos</summary>
    <p>Uma data de vencimento não confirma pagamento. A data da fonte também pode ser diferente da data do fato.</p>
    <p>A securitizadora é a empresa que emite o título. O devedor paga a ela; o repasse aos titulares é outra etapa.</p>
    <p>O tempo de captura compara o registro com a publicação da fonte. A comparação com a carta exige o mesmo título, o mesmo fato e a mesma etapa do pagamento.</p>
    <p className="legenda" data-resumo-medicao>
      Captura com prova: {fontesComRegistro} de {medicoes.length} eventos. Comparação com a carta: {paresComCarta} de {medicoes.length}.
      {paresComCarta === 0 && ' Ainda não há uma comparação válida neste recorte.'} Essas medidas não são previsões.
    </p>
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
