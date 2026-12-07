// Ficha de um CRA por código: o que cada fonte diz do título, com rótulo e documento. Os três estados de crédito
// (inadimplência, vencimento, liquidação) ficam em linhas próprias. Valores da CDA só chegam pela API.
import { notFound } from 'next/navigation';
import Aviso from '../../componentes/Aviso';
import Selo from '../../componentes/Selo';
import TabelaDados from '../../componentes/TabelaDados';
import Moldura from '../../moldura';
import { consultar } from '../../api.mjs';
import { brl, dia } from '../../dados.mjs';
import { competenciaValida, exposicaoValida, milhoes, normalizarExposicao, pontos } from '../../devedores.mjs';
import { fichaDoCodigo, historico, hojeEmBrasilia, inadimplencia, instrumento, liquidacao, provisaoAtribuivel,
  vencimento } from '../../ficha-credito.mjs';
import { metadados } from '../../metadados.mjs';
import { alertasDoCodigo } from '../../alertas.mjs';

export const dynamic = 'force-dynamic';

export async function generateMetadata({ params }) {
  const { codigo } = await params;
  const ficha = fichaDoCodigo(codigo);
  return metadados({ titulo: (ficha?.codigo ?? 'CRA') + ': ficha do título na carteira do RURA11',
    descricao: 'Instrumento, emissora, devedora, garantias, valor por data-base e situação de crédito, cada campo com a fonte.',
    caminho: '/credito/' + (ficha?.codigo ?? codigo) });
}

/** Uma exposição por relatório aceito; o que a API não serve fica marcado, sem valor. */
async function carregarExposicoes() {
  const lista = await consultar('/api/fundos/rura11/relatorios-gerenciais');
  if (lista.modo !== 'api') return { modo: lista.modo, exposicoes: [] };
  const meses = (Array.isArray(lista.dados) ? lista.dados : [])
    .filter(r => r?.situacao === 'ACEITO' && competenciaValida(r.competencia)).map(r => r.competencia);
  const respostas = await Promise.all(meses.map(m => consultar('/api/fundos/rura11/exposicao/' + m)));
  return { modo: 'api', exposicoes: meses.map((m, i) => {
    const r = respostas[i];
    const valida = r.modo === 'api' && exposicaoValida(r.dados);
    return { competencia: m, modo: valida ? 'api' : (r.modo === 'api' ? 'erro' : r.modo),
      exposicao: valida ? normalizarExposicao(r.dados) : null };
  }) };
}

const Fonte = ({ f, children }) => f?.fonte
  ? <a href={f.fonte} target="_blank" rel="noreferrer">{children ?? f.documento + ' (Fundos.NET ' + f.documentoId + ')'}</a>
  : 'Fonte não informada';

const rotulosVinculo = {
  POR_CODIGO: 'Pelo código', NOME_NO_RELATORIO: 'Nome no relatório', PROVAVEL: 'Provável (conciliação)',
  DEVEDOR_SEM_TITULO: 'Mesmo devedor, outro título', NAO_SERVIDO: 'Não informado',
};
const rotulosOrigem = { DF: 'Demonstração financeira', CDA: 'CDA', RELATORIO: 'Relatório gerencial', API: 'API' };
const confiancas = { ALTA: 'alta', MEDIA: 'média', BAIXA: 'baixa' };

function valorDaLinha(l) {
  if (Number.isFinite(l.valor)) return brl.format(l.valor);
  if (Number.isFinite(l.valorMilhoes)) return milhoes(l.valorMilhoes);
  return 'Não informado';
}

function detalheDaLinha(l) {
  if (l.origem === 'CDA') {
    return [l.vinculo === 'PROVAVEL' ? 'Confiança ' + (confiancas[l.confianca] ?? 'não informada') + ' do motor, etapa '
      + (l.etapa ?? '?') : 'Ligada ao devedor, mas com emissor ou vencimento diferente deste título',
      l.remuneracao && 'remuneração na CDA ' + l.remuneracao, l.detalhe].filter(Boolean).join(' · ');
  }
  if (l.origem === 'RELATORIO' && l.vinculo === 'NOME_NO_RELATORIO') {
    return [l.detalhe, l.indexador && Number.isFinite(l.taxa) ? l.indexador + ' ' + pontos(l.taxa) : null].filter(Boolean).join(' · ');
  }
  return l.detalhe;
}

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
  const { codigo } = await params;
  const ficha = fichaDoCodigo(codigo);
  if (!ficha) notFound();
  const base = instrumento(ficha);
  const venc = vencimento(ficha, base);
  const inad = inadimplencia(ficha);
  const liq = liquidacao(ficha, hojeEmBrasilia(), venc);
  const prov = provisaoAtribuivel(ficha);
  const [{ modo, exposicoes }, consultaAlertas] = await Promise.all([carregarExposicoes(),
    consultar('/api/alertas?codigo=' + encodeURIComponent(ficha.codigo))]);
  const alertas = alertasDoCodigo(consultaAlertas, ficha.codigo);
  const linhas = historico(ficha, exposicoes, base);
  const { linha, garantia } = base;
  return <Moldura secoes={[['#instrumento', 'Instrumento'], ['#situacao', 'Situação de crédito'], ['#alertas', 'Documentos novos'], ['#historico', 'Histórico']]}>
    <div className="produto">
      <p className="tipo">RURA11 · ficha de crédito por código</p>
      <h1>{ficha.codigo}</h1>
      <p>CRA da carteira do RURA11 cuja devedora a demonstração financeira identifica como {linha?.devedor ?? 'não informado'}.</p>
    </div>
    <p><a href={'/carteira?codigo=' + ficha.codigo + '#credito'}>Consulta de CRA por código</a> · <a href={'/devedor/' + ficha.chaveDevedor}>Linha do tempo no relatório gerencial</a></p>

    <section className="secao" id="instrumento" aria-labelledby="titulo-instrumento">
      <h2 id="titulo-instrumento">Instrumento</h2>
      <TabelaDados rotulo={'Instrumento ' + ficha.codigo}><tbody>
        <tr><th scope="row">Código do ativo</th><td>{ficha.codigo}</td><td><Fonte f={linha && { fonte: linha.fonte }}>DF de {dia(linha?.dataBase)}, posição {linha?.nota}</Fonte></td></tr>
        <tr><th scope="row">Emissão e série</th><td>{ficha.emissaoSerie.emissao}ª emissão, {ficha.emissaoSerie.serie.toLowerCase()}</td>
          <td><Fonte f={ficha.emissaoSerie}>{ficha.emissaoSerie.documento}, {dia(ficha.emissaoSerie.data)}</Fonte></td></tr>
        <tr><th scope="row">Emissora (securitizadora)</th><td>{linha?.emissor ?? 'Não informado'}</td>
          <td><Fonte f={linha && { fonte: linha.fonte }}>DF de {dia(linha?.dataBase)}</Fonte>; CNPJ {ficha.emissora.cnpj} no <Fonte f={ficha.emissora}>fato relevante</Fonte></td></tr>
        <tr><th scope="row">Devedora na DF</th><td>{linha?.devedor ?? 'Não informado'} <small>(grafia da fonte)</small></td>
          <td><Fonte f={linha && { fonte: linha.fonte }}>DF de {dia(linha?.dataBase)}, posição {linha?.nota}</Fonte></td></tr>
        <tr><th scope="row">Devedora na emissora</th><td>{ficha.devedoraAtual.texto}</td>
          <td><Fonte f={ficha.devedoraAtual}>{ficha.devedoraAtual.documento}, {dia(ficha.devedoraAtual.data)}</Fonte></td></tr>
        <tr><th scope="row">Garantias</th><td>{garantia?.tipos?.length ? garantia.tipos.join(' · ') : 'Não informado'}</td>
          <td>{garantia ? <Fonte f={garantia}>DF, nota de garantias, item {garantia.nota}</Fonte> : 'Não informado'}</td></tr>
        <tr><th scope="row">Emitido em · taxa de aquisição</th><td>{dia(ficha.aquisicao.emitidoEm)} · {ficha.aquisicao.taxa}</td>
          <td><Fonte f={ficha.aquisicao}>DF, item {ficha.aquisicao.nota}</Fonte></td></tr>
        <tr><th scope="row">Valor na data-base</th><td>{linha ? brl.format(linha.valor) : 'Não informado'} <small>(R$ mil na fonte, bruto: a provisão é linha separada)</small></td>
          <td><Fonte f={linha && { fonte: linha.fonte }}>DF de {dia(linha?.dataBase)}</Fonte></td></tr>
      </tbody></TabelaDados>
      <p className="muted legenda">{ficha.emissaoSerie.ressalva} A garantia é a declarada na nota; vigência, suficiência e valor atual não são avaliados.</p>
    </section>

    <section className="secao" id="situacao" aria-labelledby="titulo-situacao">
      <h2 id="titulo-situacao">Situação de crédito</h2>
      <p className="muted">Três registros separados. Um não é deduzido do outro: vencer não é pagar nem deixar de pagar,
        e provisão não é inadimplência.</p>
      <TabelaDados rotulo="Situação de crédito por estado"><tbody>
        <tr><th scope="row">Inadimplência</th><td><Selo tipo={inad.estado === 'DOCUMENTADA' ? 'marca' : 'ausente'}>{inad.rotulo}</Selo>
          {inad.fontes.map(f => <span key={f.fonte}> {f.texto}</span>)}</td>
          <td>{inad.fontes.length ? inad.fontes.map(f => <Fonte key={f.fonte} f={f}>DF de {dia(f.dataBase)}, {f.item}</Fonte>) : 'Nenhuma fonte revisada afirma'}</td></tr>
        <tr><th scope="row">Vencimento</th><td><Selo>{venc.rotulo}</Selo> {dia(venc.data)}</td>
          <td>{venc.fontes.map(f => <Fonte key={f.fonte} f={f}>DF de {dia(f.dataBase)}, {f.item.toLowerCase()}</Fonte>)}</td></tr>
        <tr><th scope="row">Liquidação</th><td><Selo tipo={liq.estado === 'CONFIRMADA' ? 'marca' : 'ausente'}>{liq.rotulo}</Selo>
          {liq.estado === 'NAO_CONFIRMADA' && <span> Venceu em {dia(liq.vencidoEm)} e nenhum documento revisado até {dia(liq.revisadoEm)} registra o pagamento.
            Isso não afirma que o pagamento deixou de ocorrer.</span>}</td>
          <td>{liq.estado === 'NAO_CONFIRMADA' ? 'Revisados: ' + liq.documentosRevisados.join('; ') : liq.fontes.map(f => <Fonte key={f.fonte} f={f} />)}</td></tr>
        <tr><th scope="row">Provisão atribuível</th><td><Selo tipo="ausente">{prov.rotulo}</Selo>
          {prov.estado === 'NAO_INDIVIDUALIZADA' && <span> A nota cita o código entre {prov.quantidadeDeCodigos} CRAs ({prov.nota.codigos.join(', ')}) e informa só o
            total agregado de {brl.format(prov.totalDaNota)} para os quatro. O valor deste título não é informado, e não é zero.</span>}
          {prov.estado === 'INDIVIDUALIZADA' && <span> {brl.format(prov.valor)}</span>}</td>
          <td>{prov.nota ? <Fonte f={prov.nota}>DF de {dia(prov.nota.dataBase)}, {prov.nota.item}</Fonte> : 'Não informado'}</td></tr>
      </tbody></TabelaDados>
      <h3>Fatos registrados</h3>
      <ul>{ficha.eventos.map(e => <li key={e.fonte + e.tipo}>
        <Fonte f={e}>{e.documento}, {dia(e.dataBase ?? e.data)}</Fonte>{' ('}{e.item}{'): '}{e.texto}
      </li>)}</ul>
      <p className="muted legenda">O número do processo é o impresso pela emissora; não foi conferido no tribunal.</p>
    </section>

    <SecaoAlertas codigo={ficha.codigo} a={alertas} />

    <section className="secao" id="historico" aria-labelledby="titulo-historico">
      <h2 id="titulo-historico">Histórico por data-base</h2>
      <p className="muted">Cada linha diz de onde vem e como se liga ao título. A CDA não traz o código: a posição aparece como
        vínculo provável, com a confiança da conciliação. A linha do relatório gerencial é ligada pelo nome do devedor.
        Valores de fontes diferentes não são somados nem substituídos.</p>
      {modo !== 'api' && <Aviso>{modo === 'sem-api' ? 'A API do projeto não está configurada aqui: só as linhas da demonstração financeira aparecem.'
        : 'Não foi possível consultar a API agora: só as linhas da demonstração financeira aparecem.'}</Aviso>}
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
      <p className="muted legenda">Valor da posição do fundo, não saldo da emissão. O relatório gerencial imprime R$ milhões com uma casa; DF e CDA, em reais.</p>
    </section>
  </Moldura>;
}
