import { Fragment } from 'react';
import { camposDaOrigem, linkDaOrigem } from './formato.mjs';

/**
 * "Ver origem": disclosure nativo (details/summary). Funciona sem JavaScript, por teclado (Enter ou Espaço) e com
 * leitor de tela. Abre o endereço do número no documento oficial: id, página, linha, posição no PDF, nó do XML,
 * etapa, confiança, coleta e hash. Abre em 160 ms (sem animação com prefers-reduced-motion).
 *
 * origem: { documento, competencia, documentoId, pagina, linha, retangulo: {x0,y0,x1,y1}, caminhoXml, etapa,
 *           confianca, coletadoEm, sha256, url }
 * extras: [{ rotulo, valor, href, mono, api }] para o que só aquela tela tem (ex.: a CDA do fundo investido); api:
 *   texto que vem pronto da API (fica de fora da contagem de frases do script de leitura).
 */
export default function PainelOrigem({ origem, rotulo = 'ver origem', descricao, extras = [] }) {
  const campos = [...camposDaOrigem(origem), ...extras.filter(e => e?.valor)];
  if (!campos.length) return null;
  const href = linkDaOrigem(origem);
  return <details className="origem">
    <summary><span className="origem-rotulo">{rotulo}</span>
      {descricao && <span className="so-leitor">: {descricao}</span>}</summary>
    <div className="origem-corpo">
      <dl>{campos.map(c => <Fragment key={c.rotulo}>
        <dt>{c.rotulo}</dt>
        <dd data-origem={c.api ? 'api' : undefined}>{c.href ? <a href={c.href} target="_blank" rel="noreferrer">{c.mono ? <code>{c.valor}</code> : c.valor}</a>
          : c.mono ? <code>{c.valor}</code> : c.valor}</dd>
      </Fragment>)}</dl>
      {href && <a className="abrir" href={href} target="_blank" rel="noreferrer">
        Abrir o documento{Number.isSafeInteger(origem?.pagina) ? ' na página ' + origem.pagina : ''}</a>}
    </div>
  </details>;
}
