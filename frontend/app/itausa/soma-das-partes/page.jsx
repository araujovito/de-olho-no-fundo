// Soma das partes da Itaúsa (fase I9 sobre a I4): as linhas do quadro que a holding publica, numa data só, o valor
// líquido refeito e conferido com o publicado, o desconto e a sensibilidade. Todos os números de entrada são do RI e
// levam o rótulo "gerencial, RI", com link e, quando o documento tem, a página. A API recusa datas diferentes para o
// valor de mercado e o valor líquido; a página só pede uma data. A sensibilidade é cálculo, não projeção.
import Moldura from '../../moldura';
import TabelaDados, { atributosDeBloco } from '../../componentes/TabelaDados';
import { consultar } from '../../api.mjs';
import { direcaoDaPagina } from '../../ousado/direcao.mjs';
import { API, ROTAS_HOLDING, data, dataValida, datasBaseDasLinhas, partesDaSoma, pesoNoValorLiquido, somaConfere,
  quadroNaData, valorEmTexto } from '../holding-dados.mjs';
import { AberturaHolding, AvisoDaApi, Num, NumComOrigem, Origem } from '../holding-blocos';
import '../holding.css';

export const dynamic = 'force-dynamic';
export const metadata = {
  title: 'Soma das partes da Itaúsa',
  description: 'Valor líquido do portfólio da Itaúsa refeito com as linhas que ela publica, numa data só, com o desconto e uma sensibilidade rotulada como cálculo.',
  alternates: { canonical: ROTAS_HOLDING.somaDasPartes },
  robots: { index: false, follow: false },
};

function Linhas({ s, z }) {
  const b = atributosDeBloco(z);
  return <TabelaDados rotulo={`Linhas do quadro de ${data(s.data)}`} blocos={z}>
    <caption className="so-leitor">Linhas da soma das partes em {data(s.data)}, gerencial, RI</caption>
    <thead {...b.grupo}><tr {...b.linha}>
      <th scope="col" {...b.col}>Linha</th><th scope="col" {...b.col}>Como a Itaúsa avalia</th>
      <th scope="col" {...b.col}>Data-base da linha</th><th scope="col" className="numero" {...b.col}>Participação</th>
      <th scope="col" className="numero" {...b.col}>Valor</th><th scope="col" className="numero" {...b.col}>Peso no valor líquido</th>
    </tr></thead>
    <tbody {...b.grupo}>{partesDaSoma(s).map(e => <tr key={e.ordem} {...b.linha}>
      <th scope="row" {...b.cab}>{e.rotulo}{e.nota && <small data-origem="api">{e.nota}</small>}</th>
      <td {...b.cel('Como a Itaúsa avalia')}><span data-origem="api">{e.metodo}</span></td>
      <td {...b.cel('Data-base da linha')}>{data(e.dataBase)}</td>
      <td className="numero" {...b.cel('Participação')}><Num n={e.participacao} /></td>
      <td className="numero" {...b.cel('Valor')}><NumComOrigem n={e.valor} /></td>
      <td className="numero" {...b.cel('Peso no valor líquido')}><Num n={pesoNoValorLiquido(e, s)} casas={2} /></td>
    </tr>)}</tbody>
  </TabelaDados>;
}

function Sensibilidade({ s, z }) {
  const b = atributosDeBloco(z);
  return <TabelaDados rotulo="Sensibilidade por linha, cálculo" blocos={z}>
    <caption className="so-leitor">Sensibilidade, {s.rotuloSensibilidade}</caption>
    <thead {...b.grupo}><tr {...b.linha}>
      <th scope="col" {...b.col}>Linha</th><th scope="col" className="numero" {...b.col}>Variação hipotética</th>
      <th scope="col" className="numero" {...b.col}>Efeito no valor líquido</th><th scope="col" className="numero" {...b.col}>Efeito em %</th>
    </tr></thead>
    <tbody {...b.grupo}>{s.sensibilidade.map(x => <tr key={x.rotulo} {...b.linha}>
      <th scope="row" {...b.cab}>{x.rotulo}</th>
      <td className="numero" {...b.cel('Variação hipotética')}><Num n={x.variacao} /></td>
      <td className="numero" {...b.cel('Efeito no valor líquido')}><Num n={x.efeito} /></td>
      <td className="numero" {...b.cel('Efeito em %')}><Num n={x.efeitoPercentual} casas={2} /></td>
    </tr>)}</tbody>
  </TabelaDados>;
}

export default async function PaginaSomaDasPartes({ searchParams }) {
  const parametros = await searchParams;
  const solicitada = parametros?.data;
  const pedida = dataValida(solicitada);
  const consulta = solicitada && !pedida ? { modo: 'data-invalida' } : consultar(API.somaDasPartes(pedida));
  const [r, direcao] = await Promise.all([consulta, direcaoDaPagina(parametros)]);
  const resposta = quadroNaData(r, pedida);
  const z = direcao === 'z';
  const s = resposta.modo === 'api' ? resposta.dados : null;
  const confere = s ? somaConfere(s) : null;
  const datasBase = s ? datasBaseDasLinhas(s) : [];
  const desconto = s && valorEmTexto(s.desconto, { casas: 2 });
  const secoes = s ? [['#valor', 'Valor e desconto'], ['#linhas', 'Linhas do quadro'], ['#sensibilidade', 'Sensibilidade']] : [];
  return <Moldura atualizacao={null} pagina="itausa" secoes={secoes} direcao={z ? 'z' : null}>
    <div className={'z-itausa' + (z ? ' z-itausa-z' : '')}>
      <AberturaHolding atual={ROTAS_HOLDING.somaDasPartes} chapeu="Itaúsa · valor do portfólio" titulo="Soma das partes"
        resumo="Quanto valem as participações da Itaúsa somadas, pelo quadro que ela mesma publica, e a distância entre esse valor e o valor de mercado da holding."
        datas={s ? `Quadro de ${data(s.data)} · ${s.rotulo} (relações com investidores)` : null} />
      <p className="z-itausa-legenda">Todos os números de entrada vêm do RI (relações com investidores) da Itaúsa e levam
        o rótulo &quot;gerencial, RI&quot;: não são demonstração contábil. O site não usa preço da bolsa. Desconto é
        1 menos o valor de mercado da Itaúsa dividido pelo valor líquido do portfólio. Data-base é o dia a que os
        números de cada linha se referem. Valor justo é o valor de mercado estimado na data do balanço, e p.p. são pontos percentuais.</p>
      {!s ? <><AvisoDaApi modo={resposta.modo} oque="A soma das partes" />
        {solicitada && <p><a href={ROTAS_HOLDING.somaDasPartes + (z ? '?direcao=z' : '')}>Ver o último período disponível</a></p>}</> : <>
        {s.datasDisponiveis?.length > 1 && <form className="z-itausa-form" method="get" action={ROTAS_HOLDING.somaDasPartes}>
          <div><label htmlFor="data">Data do quadro</label>
            <select id="data" name="data" defaultValue={s.data}>{s.datasDisponiveis.map(x =>
              <option key={x} value={x}>{data(x)}</option>)}</select></div>
          {z && <input type="hidden" name="direcao" value="z" />}
          <button type="submit" className="botao">Consultar</button>
        </form>}
        <section id="valor" className="z-itausa-secao" aria-labelledby="titulo-valor">
          <h2 id="titulo-valor">Valor e desconto em {data(s.data)}</h2>
          <dl className="z-itausa-pares">
            <div><dt>Valor líquido do portfólio (soma refeita)</dt><dd><strong><Num n={s.valorLiquido} /></strong>
              <small className="z-itausa-formula" data-origem="api">{s.valorLiquido?.motivo}</small></dd></div>
            <div><dt>Valor líquido publicado</dt><dd><NumComOrigem n={s.valorLiquidoPublicado?.valor} />
              <small>{s.valorLiquidoConfere ? 'Igual à soma refeita.' : 'Diferente da soma refeita: os dois aparecem.'}</small></dd></div>
            <div><dt>Valor de mercado da Itaúsa</dt><dd><NumComOrigem n={s.valorMercadoHolding?.valor} />
              <small>{s.valorMercadoHolding?.metodo}, data-base {data(s.valorMercadoHolding?.dataBase)}</small></dd></div>
            <div><dt>Desconto (cálculo)</dt><dd><strong><Num n={s.desconto} casas={2} /></strong>
              <small className="z-itausa-formula" data-origem="api">{s.desconto?.motivo}</small></dd></div>
            <div><dt>Desconto publicado</dt><dd><NumComOrigem n={s.descontoPublicado?.valor} casas={2} />
              {s.descontoPublicado?.nota && <small data-origem="api">{s.descontoPublicado.nota}</small>}
              {s.diferencaDescontoPublicado && <small>Diferença para o cálculo: {valorEmTexto(s.diferencaDescontoPublicado).texto}</small>}</dd></div>
          </dl>
          <p>{desconto.ausente ? 'O desconto não foi calculado.' : <>O valor de mercado e o valor líquido usados no desconto
            são do mesmo quadro, de {data(s.data)}.</>}{' '}
            {datasBase.length > 1 ? <>As linhas do quadro têm datas-base diferentes ({datasBase.map(data).join(' e ')}),
              como a Itaúsa declara: o quadro é uma fotografia mista, não uma carteira marcada no mesmo dia.</> : null}</p>
          <p>{confere === null ? 'A soma das linhas não pôde ser refeita: falta valor em alguma linha.'
            : confere ? 'A soma das linhas, refeita aqui, é igual ao valor líquido calculado pelo servidor de dados do projeto.'
              : 'A soma das linhas, refeita aqui, é diferente do valor líquido calculado pelo servidor de dados do projeto.'}</p>
          <ul className="z-itausa-nota">{s.avisos?.map(a => <li key={a} data-origem="api">{a}</li>)}</ul>
        </section>
        <section id="linhas" className="z-itausa-secao" aria-labelledby="titulo-linhas">
          <h2 id="titulo-linhas">Linhas do quadro</h2>
          <p>Uma linha por investida e o ajuste dos demais ativos e passivos da holding. O peso no valor líquido é cálculo
            desta página; a participação no capital é outra medida.</p>
          <Linhas s={s} z={z} />
          <Origem origem={s.valorLiquidoPublicado?.valor?.origem} prefixo="Quadro" />
        </section>
        <section id="sensibilidade" className="z-itausa-secao" aria-labelledby="titulo-sensibilidade">
          <h2 id="titulo-sensibilidade">Sensibilidade ({s.rotuloSensibilidade})</h2>
          <p>Quanto o valor líquido mudaria se só uma linha variasse, com o valor de mercado da Itaúsa parado. É uma conta
            sobre o quadro publicado. Não prevê preço nem recomenda nada.</p>
          {s.sensibilidade?.length ? <>
            <Sensibilidade s={s} z={z} />
            <p className="z-itausa-nota">Cálculo: efeito = <span className="z-itausa-formula" data-origem="api">{s.sensibilidade[0].efeito?.motivo}</span>;
              efeito em % = <span className="z-itausa-formula" data-origem="api">{s.sensibilidade[0].efeitoPercentual?.motivo}</span>.
              O valor de cada linha é o do quadro publicado.</p>
            <Origem origem={s.valorLiquidoPublicado?.valor?.origem} prefixo="Quadro" />
          </> : <p>Sem sensibilidade calculada para esta data.</p>}
        </section>
      </>}
    </div>
  </Moldura>;
}
