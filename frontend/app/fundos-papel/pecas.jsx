import LinhaDeFonte from '../componentes/LinhaDeFonte';
import PainelOrigem from '../componentes/PainelOrigem';
import { competencia, dataCurta } from '../componentes/formato.mjs';
import { fonteCvm } from '../fundos-papel.mjs';

export function MensalAusente() { return <span className="muted">Sem informe mensal importado</span>; }
export function TrimestralAusente() { return <span className="muted">Sem informe trimestral importado</span>; }

export function FonteInforme({ informe, trimestral = false }) {
  if (!informe) return null;
  const data = trimestral ? informe.dataReferencia : informe.competencia;
  const documento = trimestral ? 'Informe trimestral FII' : 'Informe mensal FII';
  const url = fonteCvm(informe.fonteUrl);
  return <>
    <LinhaDeFonte documento={documento} url={url} competencia={data} coletadoEm={informe.coletadoEm}
      origem="Portal de Dados Abertos da CVM" />
    <PainelOrigem rotulo="Ver arquivo e versão" origem={{ documento, competencia: data, url,
      coletadoEm: informe.coletadoEm, sha256: informe.arquivoSha256 }}
      extras={[{rotulo:'Versão', valor: String(informe.versao)}, {rotulo:'Entregue em', valor:dataCurta(informe.dataEntrega)},
        {rotulo:'Arquivos CSV', valor:informe.arquivosCsv, mono:true}]} />
  </>;
}
export function DataInforme({ informe, trimestral }) {
  return informe ? <><strong>{trimestral ? dataCurta(informe.dataReferencia) : competencia(informe.competencia)}</strong>
    <small>Versão {informe.versao}</small></> : trimestral ? <TrimestralAusente /> : <MensalAusente />;
}
export function mensagemModo(modo) {
  return modo === 'sem-api' ? 'API não configurada neste ambiente. Nenhum valor foi estimado.'
    : modo === 'ausente' ? 'Não há dados disponíveis nesta rota. Nenhum valor foi estimado.'
    : 'Não foi possível confirmar os dados da API agora. Nenhuma amostra substituiu a fonte.';
}

/* ---------- Peças do "boletim impresso" (estilos em papel.css) ---------- */

/** Texto de campo que a fonte não informou. Nunca traço solto nem zero: a palavra diz o que falta. */
export function NaoDivulgado({ children = 'não divulgado' }) { return <span className="nd">{children}</span>; }

/** Valor já formatado ou, se null/undefined/"–", "não divulgado". */
export function Valor({ children, ausente }) {
  return children === null || children === undefined || children === '–' ? <NaoDivulgado>{ausente}</NaoDivulgado> : children;
}

/** Carimbo com a data de referência e a versão de um informe; sem informe, carimbo tracejado dizendo o que falta. */
export function Carimbo({ informe, trimestral = false }) {
  if (!informe) return <span className="carimbo carimbo-ausente">{trimestral ? 'Sem informe trimestral' : 'Sem informe mensal'}</span>;
  return <span className="carimbo">{trimestral ? 'Carteira ' + dataCurta(informe.dataReferencia) : 'Mensal ' + competencia(informe.competencia)} · v{informe.versao}</span>;
}

/**
 * Lista de livro-razão: rótulo, pontilhado e número. itens: [{ rotulo, valor, nota, calculo }]; valor ausente vira
 * "não divulgado" (ou "não calculado", se for conta do site: aí não foi o informe que deixou de divulgar); calculo
 * marca número calculado pelo site (não é campo do informe); ausente troca o texto do valor que falta.
 */
export function Pontilhada({ itens }) {
  return <dl className="pontilhada">{itens.map(i => <div key={i.rotulo} className={i.calculo ? 'calculo' : undefined}>
    <dt><span>{i.rotulo}</span></dt>
    <dd><Valor ausente={i.ausente ?? (i.calculo ? 'não calculado' : undefined)}>{i.valor}</Valor>{i.nota && <small>{i.nota}</small>}</dd>
  </div>)}</dl>;
}

/** Cabeçalho do boletim: expediente (esquerda e direita), título, subtítulo e o "olho" (uma frase de abertura). */
export function CabecalhoBoletim({ expediente, direita, titulo, subtitulo, olho, children }) {
  return <header className="boletim-cab">
    <p className="expediente"><span>{expediente}</span>{direita && <span>{direita}</span>}</p>
    <h1>{titulo}{subtitulo && <small>{subtitulo}</small>}</h1>
    {olho && <p className="olho">{olho}</p>}
    {children}
  </header>;
}

/** Seção numerada do caderno. id vira a âncora; lado é o que vai à direita do título (carimbo, contagem). */
export function Caderno({ id, titulo, lado, children }) {
  return <section className="caderno" id={id} aria-labelledby={'titulo-' + id}>
    <div className="caderno-cab"><h2 id={'titulo-' + id}>{titulo}</h2>{lado}</div>
    {children}
  </section>;
}
