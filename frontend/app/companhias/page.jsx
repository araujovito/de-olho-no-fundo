// Universo de companhias abertas (Fase 9): o critério escrito na página, a busca por nome ou CNPJ e o filtro por setor
// declarado (formulário GET renderizado no servidor, sem JavaScript; o link filtrado pode ser compartilhado), e os
// números da DFP mais recente de cada companhia. A linha e o arquivo de cada número ficam na página da companhia.
import Moldura, { ultimaColeta } from '../moldura';
import Aviso from '../componentes/Aviso';
import LinhaDeFonte from '../componentes/LinhaDeFonte';
import TabelaDados from '../componentes/TabelaDados';
import { dataCurta } from '../componentes/formato.mjs';
import { consultar } from '../api.mjs';
import { parametro } from '../carga.mjs';
import { metadados } from '../metadados.mjs';
import {
  CRITERIO_EM_PALAVRAS, INDICADORES, ROTULO_CURTO, calculoDe, cnpjFormatado, emMilhoes, entregaDoExercicio,
  filtrarUniverso, linkCvm, numeroDe, paginaDaCompanhia, setoresDoUniverso,
} from '../companhias.mjs';

export const dynamic = 'force-dynamic';

export const metadata = metadados({
  titulo: 'Companhias abertas',
  descricao: 'As companhias abertas com registro ativo na CVM, categoria A e negociação em bolsa, com ativo, caixa, empréstimos, patrimônio líquido, receita e lucro da DFP mais recente; a linha de cada número na página da companhia.',
  caminho: '/companhias', imagem: 'sobre',
});

const COLUNAS = [...INDICADORES, 'DIVIDA_LIQUIDA'];

function Linha({ item }) {
  const { companhia: c, ultimoExercicio: e } = item;
  const link = linkCvm(e?.linkDocumento);
  return <tr>
    <th scope="row" className="fixa quebra"><a href={paginaDaCompanhia(c.cnpj)}>{c.denominacaoSocial}</a>
      <small>CNPJ {cnpjFormatado(c.cnpj)}</small></th>
    <td className="quebra">{c.setorAtividade ?? 'Não informado'}</td>
    <td>{e ? <>{dataCurta(e.dataReferencia)}<small>{link ? <a href={link} target="_blank" rel="noreferrer">{entregaDoExercicio(e)}</a> : entregaDoExercicio(e)}</small></>
      : <span className="muted">Sem DFP importada</span>}</td>
    {COLUNAS.map(i => {
      const celula = e ? emMilhoes(i === 'DIVIDA_LIQUIDA' ? calculoDe(e, i) : numeroDe(e, i)) : { texto: '–', valor: null };
      return <td key={i} className={celula.valor === null ? 'numero muted' : 'numero'}>{celula.texto}</td>;
    })}
  </tr>;
}

export default async function PaginaCompanhias({ searchParams }) {
  const p = (await searchParams) ?? {};
  const busca = parametro(p.busca).trim(), setorPedido = parametro(p.setor, '', 120);
  const { modo, dados } = await consultar('/api/companhias');
  const itens = Array.isArray(dados?.companhias) ? dados.companhias : [];
  const setores = setoresDoUniverso(itens);
  const setor = setores.some(s => s.setor === setorPedido) ? setorPedido : '';
  const linhas = filtrarUniverso(itens, { busca, setor });
  const coleta = ultimaColeta(itens.map(i => i.companhia?.cadastro?.coletadoEm), itens.map(i => i.ultimoExercicio?.coletadoEm));
  const coletaIso = [...itens.map(i => i.ultimoExercicio?.coletadoEm), ...itens.map(i => i.companhia?.cadastro?.coletadoEm)]
    .filter(Boolean).sort().at(-1);
  return <Moldura atualizacao={coleta} pagina="companhias" secoes={[['#universo', 'Quem entra'], ['#lista', 'Companhias']]}>
    <div className="produto">
      <p className="tipo">Companhias abertas · camada larga das Demonstrações Financeiras Padronizadas (DFP)</p>
      <h1>Companhias abertas<small>O universo coberto, com os números da DFP mais recente de cada uma</small></h1>
    </div>
    <p className="legenda"><a href="/itausa">Estudo da Itaúsa e suas sete investidas</a>: balanços, recorrência, caixa e participação.</p>
    <section id="universo" className="secao" aria-labelledby="titulo-universo">
      <div className="secao-cab"><h2 id="titulo-universo">Quem entra</h2>
        {dados && <span className="data-base"><strong>{dados.total}</strong> companhias · <strong>{dados.comDfp}</strong> com DFP importada</span>}</div>
      <p>{CRITERIO_EM_PALAVRAS} A lista não é escolhida por preferência: quem satisfaz o critério entra, e quem deixa de
        satisfazer sai na importação seguinte.</p>
      {dados?.criterio && <p className="legenda">Regra aplicada pela importação: {dados.criterio}</p>}
      <p className="legenda">Fontes: <a href="https://dados.cvm.gov.br/dataset/cia_aberta-cad">cadastro de companhias abertas
        (CIA_ABERTA/CAD)</a> e <a href="https://dados.cvm.gov.br/dataset/cia_aberta-doc-dfp">Demonstrações Financeiras
        Padronizadas (CIA_ABERTA/DOC/DFP)</a>, no Portal de Dados Abertos da CVM. Método e contas usadas em{' '}
        <a href="https://github.com/araujovito/de-olho-no-fundo/blob/main/docs/companhias.md">docs/companhias.md</a>.</p>
    </section>
    <section id="lista" className="secao" aria-labelledby="titulo-lista-companhias">
      <div className="secao-cab"><h2 id="titulo-lista-companhias">Companhias e números da DFP mais recente</h2>
        <span className="data-base">Valores em R$ milhões</span></div>
      {!dados ? <Aviso>{modo === 'sem-api' ? 'As companhias vêm da API do projeto, que não está configurada aqui. Nenhum número é mostrado sem fonte.'
        : modo === 'ausente' ? 'A lista de companhias ainda não foi importada.'
          : 'Não foi possível consultar as companhias agora. Nenhuma amostra foi usada no lugar.'}</Aviso> : <>
        <form className="tools" method="get" action="/companhias#lista" role="search" aria-label="Filtrar companhias">
          <div><label htmlFor="busca-companhia">Nome ou CNPJ</label>
            <input id="busca-companhia" name="busca" type="search" defaultValue={busca} maxLength={64} /></div>
          <div><label htmlFor="setor-companhia">Setor declarado na CVM</label>
            <select id="setor-companhia" name="setor" defaultValue={setor}>
              <option value="">Todos os setores</option>
              {setores.map(s => <option key={s.setor} value={s.setor}>{s.setor} ({s.total})</option>)}
            </select></div>
          <button type="submit" className="botao">Filtrar</button>
          {(busca || setor) && <a className="limpar" href="/companhias#lista">Limpar filtro</a>}
        </form>
        <p className="result" aria-live="polite">{linhas.length} de {itens.length} companhias
          {busca && <> com &quot;{busca}&quot;</>}{setor && <> no setor {setor}</>}</p>
        {linhas.length === 0 ? <Aviso>Nenhuma companhia corresponde ao filtro.</Aviso>
          : <TabelaDados rotulo="Tabela das companhias, com setor, exercício e números da DFP" densa>
            <thead><tr>
              <th scope="col" className="fixa">Companhia</th>
              <th scope="col">Setor declarado</th>
              <th scope="col">Exercício e entrega</th>
              {COLUNAS.map(i => <th key={i} scope="col" className="numero">{ROTULO_CURTO[i]}</th>)}
            </tr></thead>
            <tbody>{linhas.map(item => <Linha key={item.companhia.cnpj} item={item} />)}</tbody>
          </TabelaDados>}
        <p className="legenda">Valores em R$ milhões, com uma casa, só para leitura. A página da companhia traz o valor
          exato em reais, a conta, o arquivo, a linha, a versão e a data de entrega de cada número. Cada linha mostra a
          versão vigente da DFP mais recente; o exercício nem sempre termina em dezembro. &quot;Não se aplica&quot;: o plano
          de contas de bancos e seguradoras não tem a conta (receita de venda e empréstimos e financiamentos). A dívida
          líquida é um cálculo, não uma linha da DFP: empréstimos e financiamentos circulante e não circulante, menos
          caixa e equivalentes. Empréstimos e financiamentos incluem a subconta de arrendamento, que as companhias não
          preenchem todas do mesmo jeito. Patrimônio líquido e lucro incluem os acionistas não controladores. Não é
          recomendação de investimento.</p>
        <LinhaDeFonte documento="Cadastro e DFP de companhias abertas" origem="Portal de Dados Abertos da CVM"
          url="https://dados.cvm.gov.br/dataset/cia_aberta-doc-dfp" coletadoEm={coletaIso} />
      </>}
    </section>
  </Moldura>;
}
