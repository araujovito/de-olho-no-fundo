// Ficha de crédito na direção Z, "Relatório": painel "Informações gerais" com o instrumento em pares rótulo/valor
// (duas colunas, data-base no canto), a situação de crédito em tabela de quatro linhas com o selo em texto, e as
// seções de sempre (documentos novos, histórico). Mesmos dados e mesmas ressalvas da ficha padrão.
import TabelaDados from '../componentes/TabelaDados';
import { brl, dia } from '../dados.mjs';
import { GLOSSARIO } from '../glossario.mjs';
import { NOTA_NAO_LOCALIZADA } from '../ficha-credito.mjs';
import { SecaoAlertas, SecaoHistorico, garantias, porCento } from '../credito/pecas';
import { Corrido, Fonte, Q, Secao } from './relatorio';

const Doc = ({ f, children }) => (f?.fonte ? <a className="zq" href={f.fonte} target="_blank" rel="noreferrer">{children}</a> : children);

function Sit({ nivel, children }) {
  return <span className={'zs zs-' + nivel}>{children}</span>;
}

export function CreditoZ({ ficha, linha, nota, comp, venc, inad, liq, prov, registrados, chave, alertas, linhas }) {
  const daDf = { fonte: linha.fonte };
  const df = 'DF de ' + dia(linha.dataBase);
  const fontes = [{ texto: `${df}, nota ${linha.secao}, linha ${linha.numero}, p. ${linha.origem.pagina} (Fundos.NET, documento ${linha.documentoId})`, href: linha.fonte },
    nota && { texto: `DF, nota ${nota.numero}, p. ${nota.origem.pagina}`, href: nota.fonte },
    comp && { texto: `${comp.emissaoSerie.documento}, ${dia(comp.emissaoSerie.data)}`, href: comp.emissaoSerie.fonte }];
  const valor = Number.isFinite(linha.valor) ? brl.format(linha.valor) : linha.impresso === '-' ? '"-" na DF' : 'Não informado';
  return <>
    <Corrido dados={'demonstrações financeiras de ' + dia(linha.dataBase)} />
    <header className="z-titulo">
      <h1>{ficha.codigo} <span>ficha de crédito · RURA11</span></h1>
      <p className="z-lede">{ficha.tipo}{GLOSSARIO[ficha.tipo] ? ' (' + GLOSSARIO[ficha.tipo].curta + ')' : ''} da carteira do RURA11.
        A demonstração financeira identifica a devedora como {linha.devedor ?? 'não informada'}{/\.$/.test(linha.devedor ?? '') ? '' : '.'}</p>
      <p className="z-como-ler">A ficha junta três fontes: a DF (demonstrações financeiras), a CDA (carteira declarada a cada
        trimestre) e o Relatório Gerencial (relatório mensal da gestora). A conciliação é a ligação de cada linha do
        relatório a uma posição da CDA. Data-base é o dia a que os números se referem; competência, o mês a que se referem.
        A emissora é a securitizadora, empresa que emite o título; o CNPJ é o número de registro na Receita Federal.
        Provisão é o valor que o fundo separa porque pode não receber tudo; o CDI é a taxa de juros de referência entre
        bancos. Os documentos ficam no Fundos.NET, sistema em que os fundos publicam os documentos.</p>
      <p className="z-mais"><a href="/credito">Todos os títulos das demonstrações financeiras</a> · <a href={'/carteira?codigo=' + ficha.codigo + '#credito'}>Consulta
        por código na carteira</a>{chave && <> · <a href={'/devedor/' + chave}>Linha do tempo no relatório gerencial</a></>}</p>
    </header>

    <Secao id="informacoes" titulo="Informações gerais" canto={'data-base ' + dia(linha.dataBase)}>
      <dl className="z-pares">
        <div><dt>Valor na data-base</dt><dd><Q href={linha.fonte} rotulo={`${valor}: abrir a ${df}, página ${linha.origem.pagina}`}>{valor}</Q>
          <small>R$ mil na fonte: {linha.impresso ?? 'não informado'}; bruto, a provisão é linha separada</small></dd></div>
        <div><dt>Vencimento informado</dt><dd>{venc.data ? dia(venc.data) : 'Não informado'}</dd></div>
        <div><dt>Emissora</dt><dd><Doc f={daDf}>{linha.emissor ?? 'Não informada'}</Doc><small>grafia da fonte{comp && <>; CNPJ {comp.emissora.cnpj}</>}</small></dd></div>
        <div><dt>Devedora na DF</dt><dd><Doc f={daDf}>{linha.devedor ?? 'Não informada'}</Doc><small>grafia da fonte</small></dd></div>
        {comp && <div><dt>Emissão e série</dt><dd><Doc f={comp.emissaoSerie}>{comp.emissaoSerie.emissao}ª emissão, {comp.emissaoSerie.serie.toLowerCase()}</Doc></dd></div>}
        {comp && <div><dt>Devedora na emissora</dt><dd><Doc f={comp.devedoraAtual}>{comp.devedoraAtual.texto}</Doc></dd></div>}
        <div><dt>Emitido em</dt><dd>{nota ? <Doc f={nota}>{dia(nota.emitidoEm)}</Doc> : NOTA_NAO_LOCALIZADA}</dd></div>
        <div><dt>Taxa de aquisição</dt><dd>{nota ? <Doc f={nota}>{nota.taxaAquisicao ?? 'Não informada'}</Doc> : NOTA_NAO_LOCALIZADA}</dd></div>
        <div className="z-par-largo"><dt>Garantias</dt><dd>{!nota ? NOTA_NAO_LOCALIZADA
          : <Doc f={nota}>{nota.garantias.length ? nota.garantias.join(' · ') : garantias[nota.garantia] ?? 'Não informado'}</Doc>}</dd></div>
      </dl>
      <p className="z-legenda">{comp?.emissaoSerie.ressalva} A garantia é a declarada na nota; vigência, suficiência e valor atual não são avaliados.</p>
      {nota && <details className="z-conferencia"><summary>Texto da nota {nota.numero}, como impresso</summary><p className="z-legenda" data-origem="api">{nota.texto}</p></details>}
      <Fonte partes={fontes} />
    </Secao>

    <Secao id="situacao" titulo="Situação de crédito" canto={df}>
      <p className="z-texto">Quatro registros separados. Um não é deduzido do outro: vencer não é pagar nem deixar de pagar,
        e provisão não é inadimplência.</p>
      <div className="z-quebra"><TabelaDados rotulo="Situação de crédito por registro" papeis>
        <thead role="rowgroup"><tr role="row"><th scope="col" role="columnheader">Registro</th><th scope="col" role="columnheader">Situação</th><th scope="col" role="columnheader">O que o documento diz</th><th scope="col" role="columnheader">Documento</th></tr></thead>
        <tbody role="rowgroup">
          <tr role="row"><th scope="row" role="rowheader">Inadimplência</th><td role="cell"><Sit nivel={inad.estado === 'DOCUMENTADA' ? 'alerta' : 'vazio'}>{inad.rotulo}</Sit></td>
            <td role="cell" data-origem="api">{inad.fontes.map(f => <span key={f.fonte + f.item}>{f.texto} </span>)}</td>
            <td role="cell">{inad.fontes.length ? inad.fontes.map(f => <Doc key={f.fonte + f.item} f={f}>DF de {dia(f.dataBase)}, {f.item}</Doc>) : 'Nenhuma fonte lida afirma'}</td></tr>
          <tr role="row"><th scope="row" role="rowheader">Vencimento</th><td role="cell"><Sit nivel="registro">{venc.rotulo}</Sit></td>
            <td role="cell">{venc.data ? dia(venc.data) : venc.fontes.map(f => dia(f.data)).join(' · ')}</td>
            <td role="cell">{venc.fontes.map(f => <Doc key={f.fonte + f.dataBase} f={f}>{f.documento}, {f.item.toLowerCase()}</Doc>)}</td></tr>
          <tr role="row"><th scope="row" role="rowheader">Liquidação</th><td role="cell"><Sit nivel={liq.estado === 'NAO_CONFIRMADA' ? 'acompanhar' : liq.estado === 'CONFIRMADA' ? 'registro' : 'vazio'}>{liq.rotulo}</Sit></td>
            <td role="cell">{liq.estado === 'NAO_CONFIRMADA' && <>Venceu em {dia(liq.vencidoEm)} e nenhum documento lido{liq.revisadoEm ? ' até ' + dia(liq.revisadoEm) : ''} registra
              o pagamento. Isso não afirma que o pagamento deixou de ocorrer.</>}</td>
            <td role="cell">{liq.estado === 'NAO_CONFIRMADA' ? 'Lidos: ' + liq.documentosRevisados.join('; ') : liq.fontes.map(f => <Doc key={f.fonte} f={f}>{f.documento}</Doc>)}</td></tr>
          <tr role="row"><th scope="row" role="rowheader">Provisão atribuível</th><td role="cell"><Sit nivel="registro">{prov.rotulo}</Sit></td>
            <td role="cell">{prov.estado === 'NAO_INDIVIDUALIZADA' && <>A nota cita o código entre {prov.quantidadeDeCodigos} títulos e informa só o total agregado
              de {Number.isFinite(prov.totalDaNota) ? brl.format(prov.totalDaNota) : 'valor não informado'}. O valor deste título não é informado, e não é zero.</>}
              {prov.estado === 'INDIVIDUALIZADA' && brl.format(prov.valor)}
              {prov.percentual !== null && prov.percentual !== undefined && <> Percentual impresso na nota: {porCento(prov.percentual)} («{prov.percentualImpresso}»), sem valor calculado aqui.</>}</td>
            <td role="cell">{prov.nota ? <Doc f={prov.nota}>DF de {dia(prov.nota.dataBase)}, {prov.nota.item}</Doc> : 'Não informado'}</td></tr>
        </tbody>
      </TabelaDados></div>
      <p className="z-legenda z-chave-selos"><span><span className="zs zs-alerta">alerta</span>: um documento afirma um fato de crédito</span>
        <span><span className="zs zs-acompanhar">acompanhar</span>: processo em curso</span>
        <span><span className="zs zs-registro">registro</span>: contábil ou de calendário</span></p>
    </Secao>

    {registrados.length > 0 && <Secao id="fatos" titulo="Fatos registrados">
      <ul className="z-fatos">{registrados.map(e => <li key={e.fonte + e.item}><Doc f={e}>{e.documento}, {dia(e.dataBase ?? e.data)}</Doc>{' ('}{e.item}{'). '}
        <span data-origem="api">{e.texto}</span></li>)}</ul>
      {comp && <p className="z-legenda">O número do processo é o impresso pela emissora; não foi conferido no tribunal.</p>}
    </Secao>}

    <SecaoAlertas codigo={ficha.codigo} a={alertas} />
    <SecaoHistorico linhas={linhas} papeis />
  </>;
}
