import Moldura, { ultimaColeta } from '../moldura';
import Aviso from '../componentes/Aviso';
import TabelaDados from '../componentes/TabelaDados';
import { consultar } from '../api.mjs';
import { metadados } from '../metadados.mjs';
import { numeroFixo } from '../componentes/formato.mjs';
import { reaisEmMilhoes } from '../graficos/base.mjs';
import { catalogoPapel, filtrarFundosPapel, paginaFundoPapel } from '../fundos-papel.mjs';
import { DataInforme, mensagemModo } from './pecas';

export const dynamic = 'force-dynamic';
export const metadata = metadados({ titulo: 'FIIs de papel', descricao: 'Catálogo piloto de fundos de papel acessíveis a investidores em geral, com informes oficiais e carteira declarada.', caminho: '/fundos-papel', imagem: 'sobre' });

export default async function FundosPapel({ searchParams }) {
  const params = (await searchParams) ?? {};
  const busca = typeof params.busca === 'string' ? params.busca.slice(0, 100) : '';
  const { modo, itens } = catalogoPapel(await consultar('/api/fundos/papel'));
  const exibidos = filtrarFundosPapel(itens, busca);
  return <Moldura pagina="fundos-papel" atualizacao={ultimaColeta(itens.map(f => f.mensal?.coletadoEm), itens.map(f => f.trimestral?.coletadoEm))}>
    <div className="produto">
      <p className="tipo">Carteira Aberta · renda fixa imobiliária · piloto</p>
      <h1>FIIs de papel<small>Fundos de investimento imobiliário de crédito</small></h1>
      <p>Catálogo de nove fundos selecionados pela triagem de novembro de 2026 para investidores em geral. Acompanhe patrimônio, cotistas e posições
        conforme os informes da Comissão de Valores Mobiliários (CVM). A carteira título a título tem referência trimestral. O Informe Mensal, formulário entregue todo mês, traz o patrimônio.</p>
      <p className="legenda aviso-legal">Projeto independente. Não é recomendação de investimento, avaliação de
        crédito ou garantia de pagamento. A lista não representa todos os fundos do mercado.</p>
    </div>
    <section className="secao" aria-labelledby="titulo-lista">
      <div className="secao-cab"><h2 id="titulo-lista">Fundos acompanhados</h2><span className="data-base">{exibidos.length} de {itens.length} pilotos</span></div>
      {modo !== 'api' && <Aviso>{mensagemModo(modo)}</Aviso>}
      <form action="/fundos-papel" method="get" className="tools">
        <div><label htmlFor="busca-papel">Buscar por ticker, nome ou CNPJ (registro na Receita Federal)</label>
          <input id="busca-papel" name="busca" defaultValue={busca} placeholder="Ex.: KNCR11" maxLength={100} /></div>
        <button type="submit">Buscar</button>
      </form>
      {exibidos.length ? <TabelaDados rotulo="Fundos de papel: últimos informes disponíveis" legenda="Fundos de papel acessíveis ao público geral">
        <thead><tr><th scope="col" className="fixa">Fundo</th><th scope="col">Informe mensal</th>
          <th scope="col" className="numero">Patrimônio líquido</th><th scope="col" className="numero">Cotistas</th>
          <th scope="col">Carteira trimestral</th></tr></thead>
        <tbody>{exibidos.map(f => <tr key={f.ticker}>
          <th scope="row" className="fixa quebra"><a href={paginaFundoPapel(f.ticker)}>{f.ticker}</a>{f.nome && <small>{f.nome}</small>}</th>
          <td><DataInforme informe={f.mensal} /></td>
          <td className="numero">{reaisEmMilhoes(f.mensal?.patrimonioLiquido)}</td>
          <td className="numero">{numeroFixo(f.mensal?.numeroCotistas, 0)}</td>
          <td><DataInforme informe={f.trimestral} trimestral /></td>
        </tr>)}</tbody>
      </TabelaDados> : <Aviso>Nenhum dos pilotos corresponde à busca. <a href="/fundos-papel">Limpar filtro</a>.</Aviso>}
      <p className="legenda">Uma posição sem código individual não é atribuída a um devedor automaticamente.
        A data e as fontes de cada informe ficam na ficha do fundo.</p>
      <p><a href="/">Consultar RURA11 (Fiagro, fundo do agronegócio)</a></p>
    </section>
  </Moldura>;
}
