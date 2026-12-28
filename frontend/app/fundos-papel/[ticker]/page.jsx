import { notFound } from 'next/navigation';
import Moldura, { ultimaColeta } from '../../moldura';
import Aviso from '../../componentes/Aviso';
import TabelaDados from '../../componentes/TabelaDados';
import { competencia, dataCurta, numeroFixo } from '../../componentes/formato.mjs';
import { reaisEmMilhoes, reais } from '../../graficos/base.mjs';
import { consultar } from '../../api.mjs';
import { metadados } from '../../metadados.mjs';
import { fichaPapel, fichaExiste, tickerDaRota, resumoPosicoes, tipoCredito, filtrarPosicoesPapel } from '../../fundos-papel.mjs';
import { FonteInforme, mensagemModo } from '../pecas';

export const dynamic = 'force-dynamic';
export async function generateMetadata({ params }) {
  const ticker = tickerDaRota((await params).ticker);
  if (!ticker) return { title: 'Fundo não encontrado' };
  return metadados({ titulo: ticker + ': dados e carteira', descricao: 'Informes mensal e trimestral da CVM, posições declaradas e lacunas de identificação.', caminho: '/fundos-papel/' + ticker, imagem: 'sobre' });
}
function Campo({ titulo, valor }) { return <div><dt>{titulo}</dt><dd>{valor}</dd></div>; }
function Identificacao({ ativo }) {
  const titulo = tipoCredito(ativo.tipo) ? (ativo.codigoTitulo || 'Código não identificado')
    : (ativo.codigoAcao || ativo.nomeAtivo || 'Sem código individual');
  return <><strong>{titulo}</strong><small>{ativo.tipo}</small></>;
}
export default async function Ficha({ params, searchParams }) {
  const ticker = tickerDaRota((await params).ticker);
  if (!ticker) notFound();
  const resultado = fichaPapel(ticker, await consultar('/api/fundos/papel/' + ticker));
  if (!fichaExiste(resultado)) notFound();
  const { modo, ficha: f } = resultado;
  const m = f.mensal, t = f.trimestral;
  const ativos = f.ativos ?? [];
  const r = resumoPosicoes(ativos);
  const q = (await searchParams) ?? {};
  const busca = typeof q.busca === 'string' ? q.busca.slice(0, 100) : '';
  const recorte = ['credito', 'sem-codigo'].includes(q.recorte) ? q.recorte : 'todos';
  const ordem = q.ordem === 'valor' ? 'valor' : 'declarada';
  const visiveis = filtrarPosicoesPapel(ativos, { busca, recorte, ordem });
  return <Moldura pagina="fundos-papel" atualizacao={ultimaColeta(m?.coletadoEm, t?.coletadoEm)}
    secoes={[['#patrimonio','Patrimônio'], ['#carteira','Carteira declarada']]}>
    <div className="produto">
      <p className="tipo"><a href="/fundos-papel">FIIs de papel</a> (fundos de investimento imobiliário) · ficha piloto</p>
      <h1>{ticker}{f.nome && <small>{f.nome}</small>}</h1>
      <p className="data-base">CNPJ da classe: <code>{f.cnpjClasse.replace(/^(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})$/, '$1.$2.$3/$4-$5')}</code></p>
      {modo !== 'api' && <Aviso>{mensagemModo(modo)}</Aviso>}
      <p>O CNPJ é o número de registro na Receita Federal. A fonte é a Comissão de Valores Mobiliários (CVM).</p>
      <p className="legenda aviso-legal">Os dados descrevem posições informadas; não demonstram pagamento nem risco de calote. Emissor não é necessariamente o devedor.</p>
    </div>
    <section className="secao" id="patrimonio" aria-labelledby="titulo-patrimonio">
      <div className="secao-cab"><h2 id="titulo-patrimonio">Patrimônio e cotistas</h2>{m && <span className="data-base">Informe mensal {competencia(m.competencia)} · v{m.versao}</span>}</div>
      <p>O Informe Mensal é o formulário entregue todo mês. Cota patrimonial: patrimônio dividido pelo número de cotas.</p>
      {m ? <>
        <dl className="indicadores">
          <Campo titulo="Patrimônio líquido" valor={reaisEmMilhoes(m.patrimonioLiquido)} />
          <Campo titulo="Ativo total" valor={reaisEmMilhoes(m.valorAtivo)} />
          <Campo titulo="Cota patrimonial" valor={reais(m.valorPatrimonialCota)} />
          <Campo titulo="Cotistas" valor={numeroFixo(m.numeroCotistas, 0)} />
        </dl>
        <p className="legenda">Cota patrimonial declarada, não preço negociado em bolsa.{m.observacao && ' ' + m.observacao}</p>
        <FonteInforme informe={m} />
      </> : <Aviso>Sem informe mensal importado. O patrimônio e o número de cotistas não são conhecidos nesta base.</Aviso>}
    </section>
    <section className="secao" id="carteira" aria-labelledby="titulo-carteira">
      <div className="secao-cab"><h2 id="titulo-carteira">Carteira declarada</h2>{t && <span className="data-base">Informe trimestral {dataCurta(t.dataReferencia)} · v{t.versao}</span>}</div>
      <p>Certificados de recebíveis imobiliários (CRI) e certificados de recebíveis do agronegócio (CRA) são títulos de dívida.</p>
      {t ? <>
        <dl className="indicadores">
          <Campo titulo="Posições declaradas" valor={numeroFixo(t.posicoes, 0)} />
          <Campo titulo="Valor de todas as posições" valor={reaisEmMilhoes(t.valorTotal)} />
          <Campo titulo="CRI/CRA declarados" valor={reaisEmMilhoes(r.valorCredito)} />
          <Campo titulo="CRI/CRA sem código reconhecido" valor={reaisEmMilhoes(r.valorSemCodigo)} />
        </dl>
        <p className="legenda">Soma das posições declaradas no trimestre; {numeroFixo(r.semCodigo, 0)} de {numeroFixo(r.credito, 0)} lotes CRI/CRA sem
          código reconhecido. Não é o patrimônio líquido (PL) do informe mensal nem prova de ausência de risco. Os títulos identificados ainda precisam de conciliação: ligação de cada linha à fonte documental.</p>
        {ativos.length > 0 && <form action={'/fundos-papel/'+ticker} method="get" className="tools">
          <div><label htmlFor="busca-titulo">Buscar por código, nome do ativo ou emissor informado</label>
            <input id="busca-titulo" name="busca" defaultValue={busca} maxLength={100} placeholder="Ex.: 26A..." /></div>
          <div><label htmlFor="recorte-titulo">Posições</label>
            <select id="recorte-titulo" name="recorte" defaultValue={recorte}>
              <option value="todos">Todas</option><option value="credito">Só CRI/CRA</option><option value="sem-codigo">CRI/CRA sem código</option>
            </select></div>
          <div><label htmlFor="ordem-titulo">Ordenação</label>
            <select id="ordem-titulo" name="ordem" defaultValue={ordem}><option value="declarada">Como declarado</option><option value="valor">Maior valor primeiro</option></select></div>
          <button type="submit">Filtrar posições</button>
        </form>}
        {ativos.length > 0 && <p className="legenda">{visiveis.length} de {ativos.length} posições. Os totais acima continuam referentes à carteira completa.</p>}
        {visiveis.length ? <TabelaDados rotulo={'Posições declaradas de ' + ticker} densa legenda={'Carteira declarada de ' + ticker + ', em reais'}>
          <thead><tr><th scope="col" className="fixa">Título / tipo</th><th scope="col">Emissor informado</th>
            <th scope="col">Emissão / série informadas</th><th scope="col">Vencimento</th><th scope="col" className="numero">Quantidade</th>
            <th scope="col" className="numero">Valor (R$)</th><th scope="col">Registro CSV</th></tr></thead>
          <tbody>{visiveis.map(a => <tr key={a.ordem}><th scope="row" className="fixa quebra"><Identificacao ativo={a} /></th>
            <td className="quebra">{a.emissor ?? '–'}{a.cnpjEmissorInformado && <small>CNPJ informado: {a.cnpjEmissorInformado}</small>}</td>
            <td>{a.emissao ?? '–'} / {a.serie ?? '–'}</td><td>{a.dataVencimento ? dataCurta(a.dataVencimento) : '–'}</td>
            <td className="numero">{Number.isFinite(a.quantidade) ? a.quantidade.toLocaleString('pt-BR', {maximumFractionDigits: 8}) : '–'}</td>
            <td className="numero">{numeroFixo(a.valor, 2)}</td><td>{a.registroCsv ?? '–'}</td></tr>)}</tbody>
        </TabelaDados> : <Aviso>{ativos.length ? <>Nenhuma posição corresponde ao filtro. <a href={'/fundos-papel/'+ticker}>Limpar filtros</a>.</> : 'O informe aceito não contém posições detalhadas.'}</Aviso>}
        <p className="legenda">Registro CSV: posição lógica no arquivo original, com cabeçalho como registro 1. Campo ausente não foi preservado na importação anterior. Emissão e série são textos declarados; zero não é identificador confirmado.</p>
        <FonteInforme informe={t} trimestral />
      </> : <Aviso>Sem informe trimestral importado. Não é possível afirmar que a carteira esteja vazia.</Aviso>}
    </section>
  </Moldura>;
}
