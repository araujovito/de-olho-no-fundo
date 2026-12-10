// Ficha de crédito nas direções da rodada 2. A situação de crédito sobe para o topo em cartões (o cartão carrega um
// estado com data e fonte); o instrumento vira lista de pares rótulo/valor com a fonte como nota [n], no lugar da
// tabela de três colunas que rolava no celular. Os mesmos dados e os mesmos textos de ressalva da página padrão.
//   X (Manchete): código em destaque, frase de identificação, cartões de situação, instrumento em uma coluna.
//   Y (Dossiê): faixa marinho com código, chips e três números; situação e instrumento lado a lado no computador.
import { brl, dia } from '../dados.mjs';
import { NOTA_NAO_LOCALIZADA } from '../ficha-credito.mjs';
import { SecaoAlertas, SecaoHistorico, garantias, porCento } from '../credito/pecas';
import { Chips, ListaDeNotas, Ref } from './pecas';

/** Fonte de um campo da ficha (objeto com fonte, documento, documentoId) como nota de fonte. */
const nf = (f, documento) => f?.fonte ? { documento, url: f.fonte, id: f.documentoId } : null;

function R({ notas, f, documento }) {
  const fonte = nf(f, documento);
  return fonte ? <Ref notas={notas} fonte={fonte} /> : null;
}

/** Os quatro registros de situação, em cartões. Um não é deduzido do outro. */
function Situacao({ inad, venc, liq, prov, notas }) {
  const cartoes = [
    { titulo: 'Inadimplência', nivel: inad.estado === 'DOCUMENTADA' ? 'alerta' : 'vazio', rotulo: inad.rotulo,
      texto: inad.fontes.map(f => f.texto).join(' '),
      refs: inad.fontes.map(f => <R key={f.fonte + f.item} notas={notas} f={f} documento={`DF de ${dia(f.dataBase)}, ${f.item}`} />) },
    { titulo: 'Vencimento', nivel: 'registro', rotulo: venc.rotulo,
      texto: venc.data ? dia(venc.data) : venc.fontes.map(f => dia(f.data)).join(' · '),
      refs: venc.fontes.map(f => <R key={f.fonte + f.dataBase} notas={notas} f={f} documento={`${f.documento}, ${f.item.toLowerCase()}`} />) },
    { titulo: 'Liquidação', nivel: liq.estado === 'NAO_CONFIRMADA' ? 'acompanhar' : liq.estado === 'CONFIRMADA' ? 'registro' : 'vazio',
      rotulo: liq.rotulo,
      texto: liq.estado === 'NAO_CONFIRMADA' ? `Venceu em ${dia(liq.vencidoEm)} e nenhum documento lido${liq.revisadoEm ? ' até ' + dia(liq.revisadoEm) : ''} registra o pagamento. Isso não afirma que o pagamento deixou de ocorrer.` : '',
      detalhe: liq.estado === 'NAO_CONFIRMADA' ? 'Lidos: ' + liq.documentosRevisados.join('; ') : null,
      refs: liq.fontes.map(f => <R key={f.fonte} notas={notas} f={f} documento={f.documento} />) },
    { titulo: 'Provisão atribuível', nivel: 'registro', rotulo: prov.rotulo,
      texto: [prov.estado === 'NAO_INDIVIDUALIZADA' ? `A nota cita o código entre ${prov.quantidadeDeCodigos} títulos e informa só o total agregado de ${Number.isFinite(prov.totalDaNota) ? brl.format(prov.totalDaNota) : 'valor não informado'}. O valor deste título não é informado, e não é zero.` : null,
        prov.estado === 'INDIVIDUALIZADA' ? brl.format(prov.valor) : null,
        prov.percentual !== null && prov.percentual !== undefined ? `Percentual impresso na nota: ${porCento(prov.percentual)} («${prov.percentualImpresso}»), sem valor calculado aqui.` : null].filter(Boolean).join(' '),
      refs: prov.nota ? [<R key="p" notas={notas} f={prov.nota} documento={`DF de ${dia(prov.nota.dataBase)}, ${prov.nota.item}`} />] : [] },
  ];
  return <section className="situacao-cartoes" id="situacao" aria-labelledby="titulo-situacao">
    <h2 id="titulo-situacao">Situação de crédito</h2>
    <p className="legenda">Quatro registros separados. Um não é deduzido do outro: vencer não é pagar nem deixar de pagar, e
      provisão não é inadimplência.</p>
    <ul className="cartoes cartoes-situacao">{cartoes.map(c => <li key={c.titulo} className={'cartao cartao-' + c.nivel}>
      <h3 className="cartao-titulo">{c.titulo}</h3>
      <p className={'sit sit-' + (c.nivel === 'vazio' ? 'vazio' : c.nivel)}>{c.rotulo}</p>
      {c.texto && <p className="cartao-fato">{c.texto}{c.refs}</p>}
      {!c.texto && c.refs.length > 0 && <p className="cartao-fato">{c.refs}</p>}
      {c.detalhe && <p className="legenda">{c.detalhe}</p>}
    </li>)}</ul>
  </section>;
}

/** Instrumento como pares rótulo/valor, a fonte de cada campo como nota. */
function Instrumento({ ficha, linha, nota, comp, notas }) {
  const daDf = { fonte: linha.fonte, documentoId: linha.documentoId };
  const df = `DF de ${dia(linha.dataBase)}`;
  const pares = [
    ['Código do ativo', <>{ficha.codigo} ({ficha.tipo})</>, <R notas={notas} f={daDf} documento={`${df}, nota ${linha.secao}, linha ${linha.numero}, p. ${linha.origem.pagina}`} />],
    comp && ['Emissão e série', `${comp.emissaoSerie.emissao}ª emissão, ${comp.emissaoSerie.serie.toLowerCase()}`, <R notas={notas} f={comp.emissaoSerie} documento={`${comp.emissaoSerie.documento}, ${dia(comp.emissaoSerie.data)}`} />],
    ['Emissora', <>{linha.emissor ?? 'Não informado'} <small>(grafia da fonte){comp && <>; CNPJ {comp.emissora.cnpj}</>}</small></>,
      <><R notas={notas} f={daDf} documento={`${df}, nota ${linha.secao}, linha ${linha.numero}, p. ${linha.origem.pagina}`} />{comp && <R notas={notas} f={comp.emissora} documento={`${comp.emissora.documento ?? 'Fato relevante'}`} />}</>],
    ['Devedora na DF', <>{linha.devedor ?? 'Não informado'} <small>(grafia da fonte)</small></>, <R notas={notas} f={daDf} documento={`${df}, nota ${linha.secao}, linha ${linha.numero}, p. ${linha.origem.pagina}`} />],
    comp && ['Devedora na emissora', comp.devedoraAtual.texto, <R notas={notas} f={comp.devedoraAtual} documento={`${comp.devedoraAtual.documento}, ${dia(comp.devedoraAtual.data)}`} />],
    ['Garantias', !nota ? NOTA_NAO_LOCALIZADA : nota.garantias.length ? nota.garantias.join(' · ') : garantias[nota.garantia] ?? 'Não informado',
      nota ? <R notas={notas} f={{ fonte: nota.fonte, documentoId: nota.origem?.documentoId }} documento={`DF, nota ${nota.numero}, p. ${nota.origem.pagina}`} /> : null],
    ['Emitido em · taxa de aquisição', nota ? dia(nota.emitidoEm) + ' · ' + (nota.taxaAquisicao ?? 'Não informado') : NOTA_NAO_LOCALIZADA,
      nota ? <R notas={notas} f={{ fonte: nota.fonte, documentoId: nota.origem?.documentoId }} documento={`DF, nota ${nota.numero}, p. ${nota.origem.pagina}`} /> : null],
    ['Valor na data-base', <>{Number.isFinite(linha.valor) ? brl.format(linha.valor) : linha.impresso === '-' ? '"-" na DF' : 'Não informado'}{' '}
      <small>(R$ mil na fonte: {linha.impresso ?? 'não informado'}; bruto, a provisão é linha separada)</small></>,
      <R notas={notas} f={daDf} documento={`${df}, nota ${linha.secao}, linha ${linha.numero}, p. ${linha.origem.pagina}`} />],
  ].filter(Boolean);
  return <section className="instrumento" id="instrumento" aria-labelledby="titulo-instrumento">
    <h2 id="titulo-instrumento">Instrumento</h2>
    <dl className="pares">{pares.map(([k, v, r]) => <div key={k}><dt>{k}</dt><dd>{v}{r}</dd></div>)}</dl>
    <p className="legenda">{comp?.emissaoSerie.ressalva} A garantia é a declarada na nota; vigência, suficiência e valor atual não são avaliados.</p>
    {nota && <details><summary>Texto da nota {nota.numero}, como impresso</summary><p className="legenda">{nota.texto}</p></details>}
  </section>;
}

function Fatos({ registrados, comp, notas }) {
  if (!registrados.length) return null;
  return <section className="fatos" aria-labelledby="titulo-fatos">
    <h2 id="titulo-fatos">Fatos registrados</h2>
    <ul>{registrados.map(e => <li key={e.fonte + e.item}><strong>{dia(e.dataBase ?? e.data)}</strong> · {e.documento} ({e.item}): {e.texto}
      <R notas={notas} f={e} documento={`${e.documento}, ${dia(e.dataBase ?? e.data)}`} /></li>)}</ul>
    {comp && <p className="legenda">O número do processo é o impresso pela emissora; não foi conferido no tribunal.</p>}
  </section>;
}

function Links({ ficha, chave }) {
  return <p className="abre-sub"><a href="/credito">Todos os títulos das demonstrações financeiras</a> · <a href={'/carteira?codigo=' + ficha.codigo + '#credito'}>Consulta
    por código na carteira</a>{chave && <> · <a href={'/devedor/' + chave}>Linha do tempo no relatório gerencial</a></>}</p>;
}

export function CreditoX(p) {
  const { ficha, linha, notas, chave, alertas, linhas } = p;
  const daDf = { fonte: linha.fonte, documentoId: linha.documentoId };
  return <>
    <section className="abre abre-x" aria-labelledby="titulo-ficha">
      <h1 id="titulo-ficha" className="abre-titulo"><span className="abre-kicker">RURA11 · ficha de crédito por código</span>
        <span className="abre-display abre-codigo">{ficha.codigo}</span></h1>
      <p className="abre-deck">{ficha.tipo} da carteira do RURA11. Devedora na demonstração financeira (DF):{' '}
        {linha.devedor ?? 'não informada'}; emissora: {linha.emissor ?? 'não informada'}
        <R notas={notas} f={daDf} documento={`DF de ${dia(linha.dataBase)}, nota ${linha.secao}, linha ${linha.numero}, p. ${linha.origem.pagina}`} />.</p>
      <Links ficha={ficha} chave={chave} />
    </section>
    <Situacao {...p} />
    <Instrumento {...p} />
    <Fatos {...p} />
    <SecaoAlertas codigo={ficha.codigo} a={alertas} />
    <SecaoHistorico linhas={linhas} />
    <ListaDeNotas notas={notas} />
  </>;
}

export function CreditoY(p) {
  const { ficha, linha, nota, notas, chave, alertas, linhas, venc } = p;
  const daDf = { fonte: linha.fonte, documentoId: linha.documentoId };
  return <>
    <section className="abre abre-y" aria-labelledby="titulo-ficha">
      <div className="faixa-dossie"><div className="faixa-dossie-in">
        <p className="abre-kicker">RURA11 · ficha de crédito por código</p>
        <h1 id="titulo-ficha" className="abre-titulo abre-codigo">{ficha.codigo}</h1>
        <p className="faixa-chips"><Chips itens={[ficha.tipo, linha.emissor, linha.devedor && 'Devedora na DF: ' + linha.devedor]} /></p>
        <dl className="kpis kpis-iguais">
          <div><dt>Valor na DF de {dia(linha.dataBase)}<R notas={notas} f={daDf} documento={`DF de ${dia(linha.dataBase)}, nota ${linha.secao}, linha ${linha.numero}, p. ${linha.origem.pagina}`} /></dt>
            <dd>{Number.isFinite(linha.valor) ? brl.format(linha.valor) : 'não informado'}</dd></div>
          <div><dt>Vencimento informado</dt><dd>{venc.data ? dia(venc.data) : 'não informado'}</dd></div>
          <div><dt>Taxa de aquisição</dt><dd>{nota?.taxaAquisicao ?? 'não informada'}</dd></div>
        </dl>
      </div></div>
    </section>
    <div className="abre-corpo">
      <Links ficha={ficha} chave={chave} />
      <div className="dossie-colunas">
        <Situacao {...p} />
        <Instrumento {...p} />
      </div>
      <Fatos {...p} />
      <SecaoAlertas codigo={ficha.codigo} a={alertas} />
      <SecaoHistorico linhas={linhas} />
      <ListaDeNotas notas={notas} />
    </div>
  </>;
}
