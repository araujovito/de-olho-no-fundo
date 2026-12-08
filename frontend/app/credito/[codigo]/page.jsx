// Ficha de um título por código, para todo CRA, CRI e CPR das demonstrações financeiras importadas: o que cada fonte
// diz do título, com rótulo e documento. Tudo da DF e da CDA vem de /api/credito/{codigo}; o complemento curado
// (ficha-credito.mjs) só acrescenta o que outros documentos dizem. Os três estados de crédito (inadimplência,
// vencimento, liquidação) ficam em linhas próprias.
import { notFound } from 'next/navigation';
import Aviso from '../../componentes/Aviso';
import Selo from '../../componentes/Selo';
import TabelaDados from '../../componentes/TabelaDados';
import Moldura from '../../moldura';
import { consultar } from '../../api.mjs';
import { brl, dia } from '../../dados.mjs';
import { milhoes, pontos } from '../../devedores.mjs';
import { codigoValido, fatos, fichaValida, historico, hojeEmBrasilia, inadimplencia, instrumento, liquidacao,
  montarFicha, normalizarCodigo, NOTA_NAO_LOCALIZADA, provisaoAtribuivel, vencimento } from '../../ficha-credito.mjs';
import { metadados } from '../../metadados.mjs';
import { alertasDoCodigo } from '../../alertas.mjs';
import { GLOSSARIO } from '../../glossario.mjs';

export const dynamic = 'force-dynamic';

export async function generateMetadata({ params }) {
  const codigo = normalizarCodigo((await params).codigo);
  return metadados({ titulo: (codigoValido(codigo) ? codigo : 'Título') + ': ficha do título na carteira do RURA11',
    descricao: 'Instrumento, emissora, devedora, garantias, valor por data-base e situação de crédito, cada campo com a fonte.',
    caminho: '/credito/' + encodeURIComponent(codigo) });
}

const Fonte = ({ f, children }) => f?.fonte
  ? <a href={f.fonte} target="_blank" rel="noreferrer">{children ?? f.documento + ' (Fundos.NET ' + f.documentoId + ')'}</a>
  : 'Fonte não informada';

const rotulosVinculo = {
  POR_CODIGO: 'Pelo código', NOME_NO_RELATORIO: 'Nome no relatório', PROVAVEL: 'Provável (conciliação)',
  NAO_SERVIDO: 'Não informado',
};
const rotulosOrigem = { DF: 'Demonstração financeira', CDA: 'CDA', RELATORIO: 'Relatório gerencial' };
const confiancas = { ALTA: 'alta', MEDIA: 'média', BAIXA: 'baixa' };
const garantias = {
  SEM_DETALHE: 'A nota informa que há garantias, sem descrever quais',
  SEM_GARANTIA_DECLARADA: 'A nota declara que a operação não conta com garantias',
  NAO_RECONHECIDA: 'A nota fala de garantia em termos que a leitura não reconhece: ver o texto',
};

function valorDaLinha(l) {
  if (Number.isFinite(l.valor)) return brl.format(l.valor);
  if (Number.isFinite(l.valorMilhoes)) return milhoes(l.valorMilhoes);
  if (l.impresso === '-') return '-';
  return 'Não informado';
}

function detalheDaLinha(l) {
  if (l.origem === 'CDA' && l.vinculo === 'PROVAVEL') {
    return ['Confiança ' + (confiancas[l.confianca] ?? 'não informada') + ' do par na conciliação, etapa ' + (l.etapa ?? '?')
      + (l.motivoHistorico ? ' (histórico não confirma a continuidade: ' + l.motivoHistorico + ')' : ''),
      l.remuneracao && 'remuneração na CDA ' + l.remuneracao, l.detalhe].filter(Boolean).join(' · ');
  }
  if (l.origem === 'RELATORIO' && l.vinculo === 'NOME_NO_RELATORIO') {
    return [l.detalhe, l.indexador && Number.isFinite(l.taxa) ? l.indexador + ' ' + pontos(l.taxa) : null].filter(Boolean).join(' · ');
  }
  return l.detalhe;
}

const porCento = n => n.toLocaleString('pt-BR') + '%';

/** Documentos novos do Fundos.NET que citam o código. Mostra o trecho e o link; não diz se o título foi pago. */
function SecaoAlertas({ codigo, a }) {
  return <section className="secao" id="alertas" aria-labelledby="titulo-alertas">
    <h2 id="titulo-alertas">Documentos novos que citam o código</h2>
    <p className="muted">Uma verificação periódica procura {codigo} nos documentos entregues ao Fundos.NET
      {a.origens?.length ? ' (' + a.origens.join('; ') + ')' : ''}{a.desde ? ' a partir de ' + dia(a.desde) : ''}. Cada aviso
      diz só que o documento cita o código, com o trecho literal: o que o documento afirma é leitura de quem abre o link.</p>
    {a.estado === 'sem-api' && <Aviso>A API do projeto não está configurada aqui: os avisos de documentos novos não aparecem.</Aviso>}
    {a.estado === 'erro' && <Aviso>Não foi possível consultar os avisos de documentos novos agora.</Aviso>}
    {a.estado === 'fora-da-lista' && <Aviso>Este código não está na lista de acompanhamento.</Aviso>}
    {a.estado === 'nada-verificado' && <Aviso>O código está na lista de acompanhamento, mas nenhum documento foi verificado ainda.</Aviso>}
    {a.estado === 'sem-citacao' && <Aviso>Nenhum dos {a.documentosVerificados} documentos verificados até {a.ultimaVerificacao} cita o código.</Aviso>}
    {a.estado === 'com-citacao' && <ul className="lista-alertas">{a.alertas.map(x => <li key={x.documentoId}>
      <p><strong>Documento novo cita o código:</strong> <a href={x.fonte} target="_blank" rel="noreferrer">{x.documento} (Fundos.NET {x.documentoId})</a>,
        entregue em {x.entrega}, versão {x.versao}{x.substituida ? ' ' : ''}{x.substituida && <Selo tipo="ausente">{x.status}</Selo>}.
        {x.ocorrencias > 1 ? ' O código aparece ' + x.ocorrencias + ' vezes; o trecho é o da primeira.' : ''}</p>
      <blockquote><p>{x.trecho}</p></blockquote>
    </li>)}</ul>}
    {a.criterios?.length > 0 && <p className="muted legenda">Na lista por: {a.criterios.join('; ')}. {a.criterio}
      {a.ultimaVerificacao ? ' Última verificação em ' + a.ultimaVerificacao + '.' : ''}</p>}
  </section>;
}

export default async function FichaDeCredito({ params }) {
  const codigo = normalizarCodigo((await params).codigo);
  if (!codigoValido(codigo)) notFound();
  const resposta = await consultar('/api/credito/' + codigo);
  if (resposta.modo === 'ausente') notFound();
  const valida = resposta.modo === 'api' && fichaValida(resposta.dados);
  if (!valida) {
    return <Moldura>
      <div className="produto"><p className="tipo">RURA11 · ficha de crédito por código</p><h1>{codigo}</h1></div>
      <Aviso>{resposta.modo === 'sem-api' ? 'A API do projeto não está configurada aqui: a ficha vem da API.'
        : 'Não foi possível consultar a API agora. Nada é mostrado no lugar.'}</Aviso>
      <p><a href="/credito">Lista dos títulos das demonstrações financeiras</a></p>
    </Moldura>;
  }
  const ficha = montarFicha(resposta.dados);
  const { linha, nota } = instrumento(ficha);
  const comp = ficha.complemento;
  const venc = vencimento(ficha);
  const inad = inadimplencia(ficha);
  const liq = liquidacao(ficha, hojeEmBrasilia(), venc);
  const prov = provisaoAtribuivel(ficha);
  const linhas = historico(ficha);
  const registrados = fatos(ficha);
  const daDf = { fonte: linha.fonte };
  const chave = ficha.relatorio[0]?.chave;
  const alertas = alertasDoCodigo(await consultar('/api/alertas?codigo=' + encodeURIComponent(ficha.codigo)), ficha.codigo);
  return <Moldura secoes={[['#instrumento', 'Instrumento'], ['#situacao', 'Situação de crédito'], ['#alertas', 'Documentos novos'], ['#historico', 'Histórico']]}>
    <div className="produto">
      <p className="tipo">RURA11 · ficha de crédito por código</p>
      <h1>{ficha.codigo}</h1>
      <p>{ficha.tipo}{GLOSSARIO[ficha.tipo] ? ' (' + GLOSSARIO[ficha.tipo].curta + ')' : ''} da carteira do RURA11 cuja
        devedora a demonstração financeira identifica como {linha.devedor ?? 'não informado'}.</p>
      {/* Siglas e termos da ficha explicados antes do primeiro bloco (docs/ROTEIRO-leitura.md, Etapas 2 e 8) */}
      <p className="legenda">A ficha junta três fontes: a DF (demonstrações financeiras), a CDA (carteira declarada a cada
        trimestre) e o Relatório Gerencial (relatório mensal da gestora). A conciliação é a ligação de cada linha do
        relatório a uma posição da CDA. Data-base é o dia a que os números se referem; competência, o mês a que se referem.
        A emissora é a securitizadora, empresa que emite o título; o CNPJ é o número de registro na Receita Federal.
        Provisão é o valor que o fundo separa porque pode não receber tudo; o CDI é a taxa de juros de referência entre
        bancos. Os documentos ficam no Fundos.NET, sistema em que os fundos publicam os documentos.</p>
    </div>
    <p><a href="/credito">Todos os títulos das demonstrações financeiras</a> · <a href={'/carteira?codigo=' + ficha.codigo + '#credito'}>Consulta por código na carteira</a>
      {chave && <> · <a href={'/devedor/' + chave}>Linha do tempo no relatório gerencial</a></>}</p>

    <section className="secao" id="instrumento" aria-labelledby="titulo-instrumento">
      <h2 id="titulo-instrumento">Instrumento</h2>
      <TabelaDados rotulo={'Instrumento ' + ficha.codigo}><tbody>
        <tr><th scope="row">Código do ativo</th><td>{ficha.codigo} <small>({ficha.tipo})</small></td>
          <td><Fonte f={daDf}>DF de {dia(linha.dataBase)}, nota {linha.secao}, linha {linha.numero}, p. {linha.origem.pagina}</Fonte></td></tr>
        {comp && <tr><th scope="row">Emissão e série</th><td>{comp.emissaoSerie.emissao}ª emissão, {comp.emissaoSerie.serie.toLowerCase()}</td>
          <td><Fonte f={comp.emissaoSerie}>{comp.emissaoSerie.documento}, {dia(comp.emissaoSerie.data)}</Fonte></td></tr>}
        <tr><th scope="row">Emissora</th><td>{linha.emissor ?? 'Não informado'} <small>(grafia da fonte)</small></td>
          <td><Fonte f={daDf}>DF de {dia(linha.dataBase)}</Fonte>{comp && <>; CNPJ {comp.emissora.cnpj} no <Fonte f={comp.emissora}>fato relevante</Fonte></>}</td></tr>
        <tr><th scope="row">Devedora na DF</th><td>{linha.devedor ?? 'Não informado'} <small>(grafia da fonte)</small></td>
          <td><Fonte f={daDf}>DF de {dia(linha.dataBase)}, linha {linha.numero}</Fonte></td></tr>
        {comp && <tr><th scope="row">Devedora na emissora</th><td>{comp.devedoraAtual.texto}</td>
          <td><Fonte f={comp.devedoraAtual}>{comp.devedoraAtual.documento}, {dia(comp.devedoraAtual.data)}</Fonte></td></tr>}
        <tr><th scope="row">Garantias</th><td>{!nota ? NOTA_NAO_LOCALIZADA
          : nota.garantias.length ? nota.garantias.join(' · ') : garantias[nota.garantia] ?? 'Não informado'}</td>
          <td>{nota ? <Fonte f={nota}>DF, nota {nota.numero}, p. {nota.origem.pagina}</Fonte>
            : <>DF de {dia(linha.dataBase)}: nenhuma nota com o número {linha.numero}</>}</td></tr>
        <tr><th scope="row">Emitido em · taxa de aquisição</th><td>{nota ? dia(nota.emitidoEm) + ' · ' + (nota.taxaAquisicao ?? 'Não informado')
          : NOTA_NAO_LOCALIZADA}</td>
          <td>{nota ? <Fonte f={nota}>DF, nota {nota.numero}</Fonte> : 'Não informado'}</td></tr>
        <tr><th scope="row">Valor na data-base</th><td>{Number.isFinite(linha.valor) ? brl.format(linha.valor)
          : linha.impresso === '-' ? '"-" na DF' : 'Não informado'} <small>(R$ mil na fonte: {linha.impresso ?? 'não informado'}; bruto, a provisão é linha separada)</small></td>
          <td><Fonte f={daDf}>DF de {dia(linha.dataBase)}</Fonte></td></tr>
      </tbody></TabelaDados>
      <p className="muted legenda">{comp?.emissaoSerie.ressalva} A garantia é a declarada na nota; vigência, suficiência e valor atual não são avaliados.</p>
      {nota && <details><summary>Texto da nota {nota.numero}, como impresso</summary><p className="legenda">{nota.texto}</p></details>}
    </section>

    <section className="secao" id="situacao" aria-labelledby="titulo-situacao">
      <h2 id="titulo-situacao">Situação de crédito</h2>
      <p className="muted">Três registros separados. Um não é deduzido do outro: vencer não é pagar nem deixar de pagar,
        e provisão não é inadimplência.</p>
      <TabelaDados rotulo="Situação de crédito por estado"><tbody>
        <tr><th scope="row">Inadimplência</th><td><Selo tipo={inad.estado === 'DOCUMENTADA' ? 'marca' : 'ausente'}>{inad.rotulo}</Selo>
          {inad.fontes.map(f => <span key={f.fonte + f.item}> {f.texto}</span>)}</td>
          <td>{inad.fontes.length ? inad.fontes.map(f => <Fonte key={f.fonte + f.item} f={f}>DF de {dia(f.dataBase)}, {f.item}</Fonte>) : 'Nenhuma fonte lida afirma'}</td></tr>
        <tr><th scope="row">Vencimento</th><td><Selo>{venc.rotulo}</Selo> {venc.data ? dia(venc.data) : venc.fontes.map(f => dia(f.data)).join(' · ')}</td>
          <td>{venc.fontes.map(f => <Fonte key={f.fonte + f.dataBase} f={f}>{f.documento}, {f.item.toLowerCase()}</Fonte>)}</td></tr>
        <tr><th scope="row">Liquidação</th><td><Selo tipo={liq.estado === 'CONFIRMADA' ? 'marca' : 'ausente'}>{liq.rotulo}</Selo>
          {liq.estado === 'NAO_CONFIRMADA' && <span> Venceu em {dia(liq.vencidoEm)} e nenhum documento lido{liq.revisadoEm ? ' até ' + dia(liq.revisadoEm) : ''} registra o pagamento.
            Isso não afirma que o pagamento deixou de ocorrer.</span>}</td>
          <td>{liq.estado === 'NAO_CONFIRMADA' ? 'Lidos: ' + liq.documentosRevisados.join('; ') : liq.fontes.map(f => <Fonte key={f.fonte} f={f} />)}</td></tr>
        <tr><th scope="row">Provisão atribuível</th><td><Selo tipo="ausente">{prov.rotulo}</Selo>
          {prov.estado === 'NAO_INDIVIDUALIZADA' && <span> A nota cita o código entre {prov.quantidadeDeCodigos} títulos ({prov.nota.codigosCitados.join(', ')}) e informa só o
            total agregado de {Number.isFinite(prov.totalDaNota) ? brl.format(prov.totalDaNota) : 'valor não informado'}. O valor deste título não é informado, e não é zero.</span>}
          {prov.estado === 'INDIVIDUALIZADA' && <span> {brl.format(prov.valor)}</span>}
          {prov.percentual !== null && prov.percentual !== undefined && <span> Percentual impresso na nota: {porCento(prov.percentual)} («{prov.percentualImpresso}»), sem valor calculado aqui.</span>}</td>
          <td>{prov.nota ? <Fonte f={prov.nota}>DF de {dia(prov.nota.dataBase)}, {prov.nota.item}</Fonte> : prov.dataBase ? 'DF de ' + dia(prov.dataBase) + ', nota de provisões' : 'Não informado'}</td></tr>
      </tbody></TabelaDados>
      {registrados.length > 0 && <><h3>Fatos registrados</h3>
      <ul>{registrados.map(e => <li key={e.fonte + e.item}>
        <Fonte f={e}>{e.documento}, {dia(e.dataBase ?? e.data)}</Fonte>{' ('}{e.item}{'). '}{e.texto}
      </li>)}</ul></>}
      {comp && <p className="muted legenda">O número do processo é o impresso pela emissora; não foi conferido no tribunal.</p>}
    </section>

    <SecaoAlertas codigo={ficha.codigo} a={alertas} />

    <section className="secao" id="historico" aria-labelledby="titulo-historico">
      <h2 id="titulo-historico">Histórico por data-base</h2>
      <p className="muted">Cada linha diz de onde vem e como se liga ao título. A CDA e o relatório gerencial não trazem o
        código. Por isso, a posição da CDA aparece como vínculo provável: mesmo vencimento e valor da DF na data-base; nos
        outros trimestres, mesmo vencimento e emissor. A linha do relatório é a que a conciliação ligou a essa posição.
        Valores de fontes diferentes não são somados nem substituídos.</p>
      <TabelaDados rotulo="Histórico do título por data-base" densa>
        <thead><tr><th scope="col" className="fixa">Data-base</th><th scope="col">Fonte</th><th scope="col">Vínculo com o código</th>
          <th scope="col" className="numero">Valor</th><th scope="col">Detalhe</th><th scope="col">Documento</th></tr></thead>
        <tbody>{linhas.map((l, i) => <tr key={i}>
          <th scope="row" className="fixa">{dia(l.dataBase)}</th>
          <td>{rotulosOrigem[l.origem]}</td>
          <td><Selo tipo={l.vinculo === 'POR_CODIGO' ? 'marca' : l.vinculo === 'NAO_SERVIDO' ? 'ausente' : 'neutro'}>{rotulosVinculo[l.vinculo]}</Selo></td>
          <td className="numero">{valorDaLinha(l)}</td>
          <td className="quebra">{detalheDaLinha(l)}</td>
          <td>{l.fonte ? <a href={l.fonte} target="_blank" rel="noreferrer">{l.documentoId ? 'Fundos.NET ' + l.documentoId : 'Abrir'}</a> : 'Não informado'}</td>
        </tr>)}</tbody>
      </TabelaDados>
      <p className="muted legenda">Valor da posição do fundo, não saldo da emissão. O relatório gerencial imprime R$ milhões com uma casa; a DF, R$ mil; a CDA, reais.
        CDA só das competências com conciliação liberada para publicação.</p>
    </section>
  </Moldura>;
}
