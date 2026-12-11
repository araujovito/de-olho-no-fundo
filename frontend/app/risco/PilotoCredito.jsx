import Aviso from '../componentes/Aviso';
import { competencia, milhoes, pontos } from '../devedores.mjs';
import { data, localizador } from '../dossie.mjs';
import estilos from './painel.module.css';

function Documento({ fonte }) {
  return <a href={fonte.url}>{localizador(fonte)}</a>;
}

function Evento({ evento }) {
  return <div className={estilos.eventoPiloto}>
    <p className={estilos.situacao}>Último evento nos documentos do dossiê</p>
    {evento ? <>
      <p><strong>{evento.rotulo || evento.tipo}</strong> · <time dateTime={evento.dataBase}>{data(evento.dataBase)}</time></p>
      <blockquote>{evento.trecho}</blockquote>
      {evento.observacao && <p className="legenda" data-origem="api">{evento.observacao}</p>}
      <p className="legenda">Fonte: <Documento fonte={evento.fonte} />{evento.dataDocumento
        && <> · documento de <time dateTime={evento.dataDocumento}>{data(evento.dataDocumento)}</time></>}.</p>
    </> : <p>Nenhum outro evento nos documentos lidos até a data de revisão.</p>}
  </div>;
}

export default function PilotoCredito({ casos, corte }) {
  return <section className="secao" id="piloto-credito" aria-labelledby="titulo-piloto-credito">
    <div className="secao-cab"><h2 id="titulo-piloto-credito">Três casos para acompanhar</h2>
      <span className="data-base">Piloto · consulta de <time dateTime={corte}>{data(corte)}</time></span></div>
    <p>Exposição é o valor aplicado pelo fundo, não a dívida total. O mês da posição, a situação informada e a data do
      evento são referências diferentes. A situação vem do Informe Mensal, formulário que o fundo entrega todo mês.
      A securitizadora é a empresa que emite o título. A gestora pode confirmar o que o fundo recebeu.
      Provisão é o valor que o fundo separa na contabilidade porque pode não receber tudo. Os três casos não são um ranking de risco.</p>
    <div className={estilos.casosPiloto}>{casos.map(c => <article key={c.chave} data-caso-piloto={c.chave} data-estado={c.estado} className={estilos.caso}
      aria-labelledby={'piloto-' + c.chave}>
      <h3 id={'piloto-' + c.chave}><a href={c.href}>{c.nome}</a></h3>
      {c.estado !== 'disponivel' ? <Aviso>{c.estado === 'ausente'
        ? 'Dossiê não encontrado no inventário publicado. A posição não foi estimada.'
        : 'Dossiê indisponível nesta consulta. Não dá para concluir a situação do crédito.'}</Aviso> : <>
        {c.exposicao ? <p>
          <strong>{milhoes(c.exposicao.valorMilhoesSoma)} · {pontos(c.exposicao.percentualPlSoma)} do PL</strong>
          {' · carta de '}{competencia(c.exposicao.competencia)}
          <br /><span className="legenda">Fonte da posição: {c.exposicao.fontes.map((f, i) =>
            <span key={f.url + ':' + i}>{i > 0 && ' · '}<Documento fonte={f} /></span>)}</span>
        </p> : <p>Valor da posição não confirmado nos documentos importados.</p>}
        <p className="legenda">{c.codigos.length ? <>Título na ficha: {c.codigos.join(', ')}.</>
          : 'Código do título não informado na ficha.'}</p>
        {c.informes.map(i => <p key={i.codigo} className="legenda">
          Informe de {competencia(i.dataBase.slice(0, 7))}: <strong>{i.rotulo || i.tipo}</strong>, {i.codigo} · <Documento fonte={i.fonte} />.
        </p>)}
        <Evento evento={c.evento} />
      </>}
      {c.atualizacaoGestora && <p className="legenda"><a href={c.atualizacaoGestora.fonte}>Carta de novembro, p. 4</a>{' '}
        {c.atualizacaoGestora.texto} {c.atualizacaoGestora.limite}</p>}
      <p><strong>O que checar:</strong> {c.verificar}</p>
      <a href={c.href + '#titulo-dossie'}>Abrir dossiê de {c.nome}</a>
    </article>)}</div>
  </section>;
}
