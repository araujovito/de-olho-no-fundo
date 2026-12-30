import Moldura, { ultimaColeta } from '../../moldura';
import { consultar } from '../../api.mjs';
import Aviso from '../../componentes/Aviso';
import { dataCurta, numeroFixo } from '../../componentes/formato.mjs';
import { metadados } from '../../metadados.mjs';
import { direcaoDaPagina } from '../../ousado/direcao.mjs';
import { catalogoPapel, fonteCvm, paginaFundoPapel } from '../../fundos-papel.mjs';
import { CabecalhoBoletim, Caderno, Carimbo } from '../pecas';
import { INDICADORES, rankingCarteiras } from '../ranking.mjs';

export const dynamic = 'force-dynamic';
export const metadata = metadados({ titulo: 'Descobrir carteiras de crédito de FIIs de papel',
  descricao: 'Composição declarada das carteiras de crédito na mesma data-base, com fontes e lacunas explícitas.',
  caminho: '/fundos-papel/ranking', imagem: 'sobre' });

export default async function Ranking({ searchParams }) {
  const params = (await searchParams) ?? {};
  const [{ modo, itens }, direcao] = await Promise.all([consultar('/api/fundos/papel').then(catalogoPapel), direcaoDaPagina(params)]);
  const comDados = modo === 'api';
  const r = await rankingCarteiras(comDados ? itens : [], params, consultar);
  const coleta = ultimaColeta(r.linhas.map(l => l.informe.coletadoEm));
  return <Moldura pagina="fundos-papel" direcao={direcao} atualizacao={coleta}>
    <div className="papel catalogo">
      <CabecalhoBoletim expediente={<><a href="/fundos-papel">FIIs de papel</a> · composição</>}
        titulo="O que estou comprando?" subtitulo="Descubra as carteiras de crédito"
        olho="Ordene fundos por composição e visibilidade das posições declaradas, em uma mesma data-base trimestral (dia a que os números se referem).">
        <p>Os fundos entregam os informes à Comissão de Valores Mobiliários (CVM). Entre os ativos estão certificados de recebíveis imobiliários (CRI) e certificados de recebíveis do agronegócio (CRA).</p>
        <p>Não é classificação de risco, qualidade ou retorno. A maior posição é uma linha declarada, não um devedor; emissor e devedor não são necessariamente a mesma pessoa.</p>
        <p>A parcela em CRI/CRA e a maior posição usam a soma dos valores das posições declaradas, não o patrimônio líquido. A parcela sem código informado usa apenas o valor de CRI/CRA declarado. Código informado não valida o título, não identifica necessariamente o devedor, nem prova qualidade de crédito.</p>
        <p>O universo é o catálogo do projeto, não todo o mercado. Só usamos o último informe de cada fundo: escolher uma data anterior não consulta a série histórica completa.</p>
        <p><a href="/fundos-papel/comparar">Comparar fundos lado a lado</a> · <a href="/fundos-papel/inventario">Inventário dos créditos declarados</a> · <a href="/fundos-papel/raio-x">Raio-X por código</a> · <a href="/atualizacao-fontes">Atualização das fontes</a></p>
      </CabecalhoBoletim>
      <Caderno id="ranking" titulo="Ranking por data-base" lado={<span className="data-base">{comDados ? r.linhas.length + ' de ' + r.universo + ' fundos' : 'Indisponível'}</span>}>
        {!comDados ? <Aviso>Ranking indisponível: o catálogo não pôde ser confirmado agora.</Aviso>
          : r.datas.length === 0 ? <Aviso>Não há datas-base trimestrais confirmadas.</Aviso>
          : <>
            <form action="/fundos-papel/ranking#ranking" method="get" className="tools recorte" aria-label="Escolher indicador e data-base">
              {params.direcao === 'z' && <input type="hidden" name="direcao" value="z" />}
              <div><label htmlFor="ranking-data">Data-base trimestral</label>
                <select id="ranking-data" name="data" defaultValue={r.selecionada}>{r.datas.map(d => <option value={d} key={d}>{dataCurta(d)}</option>)}</select></div>
              <div><label htmlFor="ranking-indicador">Indicador (maior valor primeiro)</label>
                <select id="ranking-indicador" name="indicador" defaultValue={r.indicador}>{Object.entries(INDICADORES).map(([v,n]) => <option key={v} value={v}>{n}</option>)}</select></div>
              <button type="submit" className="botao">Atualizar ranking</button>
            </form>
            {r.invalida && <Aviso>Data-base solicitada indisponível; exibindo a mais recente no catálogo.</Aviso>}
            {r.limitado && <Aviso>Universo acima do limite de consulta; classificação suspensa para não publicar uma lista arbitrariamente parcial.</Aviso>}
            {r.linhas.length ? <ul className="ranking-linhas" aria-label={INDICADORES[r.indicador] + ' em ' + dataCurta(r.selecionada)}>
              {r.linhas.map(l => <li key={l.ticker}>
                <span>Posição {l.posicao}</span><a href={paginaFundoPapel(l.ticker)}>{l.ticker}</a>
                <strong>{numeroFixo(Math.round(l.valor*10000)/100, 2)}%</strong><Carimbo informe={l.informe} trimestral />
                <small>Soma das posições: R$ {numeroFixo(l.totalPosicoes, 2)} · CRI/CRA: R$ {numeroFixo(l.totalCredito, 2)}</small>
                <small>Coleta: {dataCurta(l.informe.coletadoEm)} · <a href={fonteCvm(l.informe.fonteUrl)}>arquivo CVM<span className="so-leitor"> de {l.ticker}</span></a></small>
              </li>)}</ul> : <Aviso>Nenhum fundo pode ser classificado neste indicador e data-base.</Aviso>}
            <p className="linha-fonte">Fonte: informes trimestrais da CVM. Cálculo do site sobre posições declaradas. Empates na precisão exibida recebem a mesma posição; valores maiores não são necessariamente melhores.</p>
          </>}
        {comDados && r.fora.length > 0 && <details className="ranking-fora"><summary>{r.fora.length} fundos fora da classificação: ver motivos</summary>
          <ul>{r.fora.map(f => <li key={f.ticker}><a href={paginaFundoPapel(f.ticker)}>{f.ticker}</a>: {f.motivo}{f.data ? ' (' + dataCurta(f.data) + ')' : ''}.</li>)}</ul></details>}
      </Caderno>
    </div>
  </Moldura>;
}
