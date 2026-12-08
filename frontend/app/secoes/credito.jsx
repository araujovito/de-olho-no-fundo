// Consulta de CRA por código: formulário GET renderizado no servidor (?codigo=…), sem JavaScript no navegador. Os
// títulos documentados (evidencia.mjs) ficam no servidor; o navegador recebe só a resposta.
import Aviso from '../componentes/Aviso';
import TabelaDados from '../componentes/TabelaDados';
import { brl, dia } from '../dados.mjs';
import { conciliarEvidencia, posicoesDocumentadas } from '../evidencia.mjs';
import { linkDaFicha } from '../ficha-credito.mjs';

const inicial = posicoesDocumentadas[0];
const mensagens = {
  CODIGO_INVALIDO: 'Digite o código completo do CRA, por exemplo CRA02300LWZ.',
  AMBIGUO: 'Há mais de um registro para este código na data-base. Vínculo não confirmado.',
  NAO_CONFIRMADO: 'Código não confirmado neste recorte. Isso não significa que o título não exista ou que não esteja em carteira.',
};

function descricaoGarantia(garantia, ambigua) {
  if (ambigua) return 'Não confirmada: mais de uma nota corresponde à posição.';
  if (!garantia) return 'Não localizada nas notas verificadas.';
  if (garantia.estado === 'SEM_GARANTIA_DECLARADA') return 'A nota declara que a operação não conta com garantias.';
  if (garantia.estado === 'SEM_DETALHE') return 'A nota informa que há garantias, sem descrever quais.';
  return garantia.tipos.join(' · ');
}

/** O link da ficha só aponta para /credito/{codigo} quando /api/credito traz o código; senão leva à lista. */
function LinkDaFicha({ codigo, fichas }) {
  const link = linkDaFicha(codigo, fichas);
  if (link.estado === 'FICHA') {
    return <p className="legenda"><a href={link.href}>Ficha completa de {codigo}</a>: situação de crédito e histórico por data-base, com a fonte de cada campo.</p>;
  }
  return <p className="legenda">{link.estado === 'SEM_FICHA'
    ? 'As demonstrações financeiras importadas na API não trazem ' + codigo + ', então não há ficha dele por enquanto. '
    : 'Não foi possível confirmar agora se há ficha de ' + codigo + '. '}
    <a href={link.href}>Ver os títulos que têm ficha</a>.</p>;
}

/**
 * codigo: o da URL (padrão: o primeiro título documentado); busca, ordem: os do filtro da carteira, preservados;
 * fichas: a resposta de consultar('/api/credito'), que decide se há ficha do código.
 */
export default function CreditoDocumentado({ codigo, busca, ordem, fichas }) {
  const pedido = codigo || inicial.codigo;
  const resultado = conciliarEvidencia(pedido);
  const { linha, garantia, quadro, cartas } = resultado;
  const codigosValidos = posicoesDocumentadas.map(p => p.codigo).join(', ');
  const leituraGestora = quadro?.leituraGestora?.dataBase === linha?.dataBase ? quadro?.leituraGestora : null;
  return <section id="credito" className="secao" aria-labelledby="titulo-credito">
    <div className="secao-cab">
      <h2 id="titulo-credito">Consulta de CRA por código</h2>
      <span className="data-base">Demonstração financeira · data-base <strong>{dia(inicial.dataBase)}</strong></span>
    </div>
    <p className="muted">Recorte de {posicoesDocumentadas.length} títulos da demonstração financeira. A data-base é o dia a
      que os números da demonstração se referem. Não atribui devedores às posições da CDA.
      {' '}<a href="/credito">Fichas de todos os CRAs, CRIs e CPRs das demonstrações financeiras</a>, servidas pela API.</p>
    <form className="tools" method="get" action="/carteira#credito" role="search" aria-label="Consultar CRA por código">
      <div><label htmlFor="codigo-cra">Código do título</label>
        <input id="codigo-cra" name="codigo" type="search" list="codigos-cra" maxLength={32}
          spellCheck={false} autoCapitalize="characters" defaultValue={pedido} /></div>
      {busca && <input type="hidden" name="busca" value={busca} />}
      {ordem && ordem !== 'maior' && <input type="hidden" name="ordem" value={ordem} />}
      <datalist id="codigos-cra">
        {posicoesDocumentadas.map(p => <option key={p.codigo} value={p.codigo}>{p.devedor}</option>)}
      </datalist>
      <button type="submit" className="botao">Consultar</button>
    </form>
    <div>
    {!linha ? <Aviso>{mensagens[resultado.estado]} Códigos documentados: {codigosValidos}.</Aviso> : <>
    <TabelaDados rotulo={'Evidência de ' + linha.codigo}><tbody>
        <tr><th scope="row">Título</th><td>{linha.codigo}{quadro && ' · ' + quadro.emissao + 'ª emissão, série ' + quadro.serie}</td></tr>
        <tr><th scope="row">Emissor na demonstração</th><td>{linha.emissor}</td></tr>
        <tr><th scope="row">Devedor na demonstração</th><td>{linha.devedor}</td></tr>
        {quadro?.operacao && <tr><th scope="row">Operação na fonte da emissora</th><td>{quadro.operacao}</td></tr>}
        <tr><th scope="row">Valor na data-base</th><td>{brl.format(linha.valor)} <small>(publicado em milhares de reais)</small></td></tr>
        <tr><th scope="row">Vencimento informado</th><td>{dia(linha.vencimento)}</td></tr>
        <tr><th scope="row">Garantias na nota</th><td>{descricaoGarantia(garantia, resultado.garantiaAmbigua)}</td></tr>
      </tbody></TabelaDados>
    <p className="muted legenda"><a href={linha.fonte} target="_blank" rel="noreferrer">Demonstração do fundo, posição {linha.nota}</a>
      {garantia && <> · <a href={garantia.fonte} target="_blank" rel="noreferrer">Nota sobre garantias, item {garantia.nota}</a></>}
      {quadro && <> · <a href={quadro.fonte} target="_blank" rel="noreferrer">Fonte da emissora, emissão e série</a></>}</p>
    {leituraGestora && <p className="muted legenda">
      A <a href={leituraGestora.fonte} target="_blank" rel="noreferrer">carta da gestora na mesma data-base</a> informa {brl.format(leituraGestora.valor)}
      {' e descreve a garantia como: '}{leituraGestora.garantia}.
      Diferença em relação à demonstração: {brl.format(leituraGestora.valor - linha.valor)}. As fontes não são tratadas como equivalentes.
    </p>}
    {quadro?.evento && <p className="muted legenda"><a href={quadro.evento.fonte} target="_blank" rel="noreferrer">Carta da gestora · {quadro.evento.mes}</a>
      {' · '}{quadro.evento.texto}</p>}
    {cartas.length > 0 && <div className="legenda">
      <strong>O que a gestora informou depois</strong>
      <ul>
        {cartas.map(c => <li key={c.competenciaCarta}>
          <a href={c.fonte} target="_blank" rel="noreferrer">Carta de {c.competenciaCarta.slice(5)}/{c.competenciaCarta.slice(0, 4)}</a>
          {': '}{c.texto}
        </li>)}
      </ul>
      <p className="muted">As cartas citam a operação pelo nome. Este histórico não confirma posição atual, quitação ou recuperação integral.</p>
    </div>}
    <LinkDaFicha codigo={linha.codigo} fichas={fichas} />
    {resultado.quadroAmbiguo && <Aviso>Emissão e série não confirmadas no quadro consultado.</Aviso>}
    <p className="muted legenda">O registro não confirma vigência, suficiência ou valor atual das garantias, nem é uma nota de crédito.</p>
    </>}
    </div>
  </section>;
}
