import Aviso from '../componentes/Aviso';
import BotaoLista from '../componentes/BotaoLista';
import LinhaDeFonte from '../componentes/LinhaDeFonte';
import Selo from '../componentes/Selo';
import TabelaDados, { atributosDeBloco } from '../componentes/TabelaDados';
import Moldura from '../moldura';
import { consultar } from '../api.mjs';
import { competencia } from '../devedores.mjs';
import { cnpjFormatado } from '../lookthrough.mjs';
import { ComparadorRastreabilidade } from '../graficos/index.mjs';
import { metadados } from '../metadados.mjs';
import { direcaoDaPagina } from '../ousado/direcao.mjs';
import { FUNDOS_COBERTOS } from '../minha-lista.mjs';

const duas = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const pontos = v => duas.format(v) + '%';

export const dynamic = 'force-dynamic';

export const metadata = metadados({
  titulo: 'Rastreabilidade comparada de Fiagros de crédito',
  descricao: 'Quanto do patrimônio de RURA11, KNCA11 e XPAG11 os documentos públicos permitem ligar a um devedor, trimestre a trimestre, na mesma escala e com o motivo de cada falta.',
  caminho: '/comparador', imagem: 'comparador',
});

export default async function Comparador({ searchParams }) {
  const [{ modo, dados }, direcao] = await Promise.all([consultar('/api/comparador/rastreabilidade'), direcaoDaPagina(await searchParams)]);
  const z = direcao === 'z', b = atributosDeBloco(z);
  const fundos = dados?.fundos ?? [];
  const competencias = [...(dados?.competencias ?? [])].sort((a, b) => b.competencia.localeCompare(a.competencia));
  return <Moldura atualizacao={null} pagina="comparador">
    <div className="produto">
      <p className="tipo">Comparador · Fiagros (fundos do agronegócio) de crédito</p>
      <h1>Rastreabilidade comparada<small>{dados?.metrica ?? '% do PL rastreável até o devedor'}</small></h1>
    </div>
    {/* Siglas e termos da página explicados antes do primeiro bloco (docs/ROTEIRO-leitura.md, Etapas 2 e 8) */}
    <p className="legenda">Quanto do PL (patrimônio líquido) de cada fundo os documentos ligam a um devedor com nome. A CDA
      é a carteira declarada a cada trimestre; o Relatório Gerencial é o relatório mensal da gestora. Os dois ficam no
      Fundos.NET, sistema em que os fundos publicam os documentos. Cada competência é o mês a que os números se referem. Os
      fundos aparecem pelo CNPJ, o número de registro na Receita Federal. No gráfico, FIDC é o fundo de investimento em
      direitos creditórios.</p>
    <p><a href="/">Voltar à ficha do RURA11</a></p>
    <section className="secao" aria-labelledby="titulo-fundos-comparados">
      <div className="secao-cab"><h2 id="titulo-fundos-comparados">Fundos comparados</h2>
        <span className="data-base">Marque na <a href="/minha-lista">minha lista</a>, guardada só neste navegador</span></div>
      <ul className="lista-fundos">{FUNDOS_COBERTOS.map(f => <li key={f.cnpj}>
        <span><strong>{f.rotulo}</strong> · {f.nome} <span className="muted">CNPJ {cnpjFormatado(f.cnpj)}</span></span>
        <BotaoLista item={{ tipo: f.tipo, cnpj: f.cnpj, rotulo: f.rotulo }} /></li>)}</ul>
    </section>
    <section className="secao" aria-labelledby="titulo-comparador">
      <div className="secao-cab"><h2 id="titulo-comparador">Por competência</h2>
        <span className="data-base">% do PL, CDA e Relatório Gerencial da mesma competência</span></div>
      {competencias.length === 0 ? <Aviso>{modo === 'sem-api' ? 'O comparador vem da API do projeto, que não está configurada aqui.'
        : modo === 'api' ? 'Ainda não há competência calculada para o comparador.' : 'Não foi possível consultar o comparador agora.'}</Aviso> : <>
        <p className="muted">{dados.metodo}</p>
        <ComparadorRastreabilidade titulo={dados?.metrica ? dados.metrica + ', por Fiagro' : '% do PL rastreável até o devedor, por Fiagro'}
          fundos={fundos} competencias={[...competencias].reverse()} papeis={z}
          fonte={<LinhaDeFonte documento="CDA e Relatório Gerencial de cada fundo" origem="Fundos.NET"
            url="https://fnet.bmfbovespa.com.br/fnet/publico/abrirGerenciadorDocumentosCVM"
            competencia={competencias[0]?.competencia?.slice(0, 7)} />} />
        <h3>Os números, com os documentos</h3>
        <TabelaDados rotulo="Rastreabilidade por fundo e competência" blocos={z}>
            <thead {...b.grupo}><tr {...b.linha}><th scope="col" className="fixa" {...b.col}>Competência</th>
              {fundos.map(f => <th key={f.ticker} scope="col" className="numero" {...b.col}>{f.ticker}</th>)}</tr></thead>
            <tbody {...b.grupo}>{competencias.map(c => <tr key={c.competencia} {...b.linha}>
              <th scope="row" className="fixa" {...b.cab}>{competencia(c.competencia.slice(0, 7))}{!c.comparavel && <> <Selo tipo="ausente">Não comparável</Selo></>}</th>
              {fundos.map(f => {
                const cel = c.fundos.find(x => x.ticker === f.ticker);
                return <td key={f.ticker} className="numero" {...b.cel(f.ticker)}>{cel?.percentualDoPl != null ? <>
                  {cel.cdaUrl ? <a href={cel.cdaUrl} target="_blank" rel="noreferrer" aria-label={`${f.ticker} ${competencia(c.competencia.slice(0, 7))}: ${pontos(cel.percentualDoPl)}, abrir a CDA`}>{pontos(cel.percentualDoPl)}</a> : pontos(cel.percentualDoPl)}
                  {cel.relatorioUrl && <small><a href={cel.relatorioUrl} target="_blank" rel="noreferrer">relatório</a></small>}
                </> : <a href={'#nota-' + c.competencia.slice(0, 7) + '-' + f.ticker}>Sem número</a>}</td>;
              })}
            </tr>)}</tbody>
          </TabelaDados>
        <h3>Notas: competências não comparáveis</h3>
        <ul className="legenda">{competencias.filter(c => !c.comparavel).flatMap(c => c.fundos.filter(x => x.percentualDoPl == null)
          .map(x => <li key={c.competencia + x.ticker} id={'nota-' + c.competencia.slice(0, 7) + '-' + x.ticker}>
            {competencia(c.competencia.slice(0, 7))}, {x.ticker}: {x.motivo ?? 'sem número'}</li>))}</ul>
        <p className="muted legenda">{dados.foraDaComparacao} Rastreabilidade mede quanto da carteira o projeto consegue ligar a
          um devedor pelos documentos; não mede qualidade de crédito nem é recomendação.</p>
        <p className="muted legenda">Fundos: {fundos.map(f => f.ticker + ' (' + f.nome + ', ' + f.gestora + ')').join('; ')}.</p>
      </>}
    </section>
  </Moldura>;
}
