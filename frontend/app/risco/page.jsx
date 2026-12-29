import Moldura from '../moldura';
import Aviso from '../componentes/Aviso';
import TabelaDados from '../componentes/TabelaDados';
import { Blocos, papel } from './blocos';
import { carregarExposicao } from '../carga.mjs';
import { carregarFatoresCredito, carregarMatrizCredito } from '../fatores-credito.mjs';
import { MatrizCredito } from './FatoresCredito.jsx';
import { competencia, emissores, linkPagina, milhoes, pontos } from '../devedores.mjs';
import { metadados } from '../metadados.mjs';
import { baseDosCasos, casos, fonteDaPosicao, linhasDoPainel, relatorios, situacoes } from '../risco.mjs';
import estilos from './painel.module.css';
import Cenarios from './Cenarios';
import Agenda from './Agenda';
import RadarCredito from './RadarCredito';
import ComparativoMensal from './ComparativoMensal';
import QualidadeDividendo from './QualidadeDividendo';
import PilotoCredito from './PilotoCredito';
import { carregarPilotoCredito } from '../piloto-credito.mjs';
import { hojeEmBrasilia } from '../risco-agenda.mjs';
import { direcaoDaPagina } from '../ousado/direcao.mjs';
import { Fonte } from '../ousado/relatorio';
import { CabecalhoRiscoZ, CasosZ, PilotoZ, TITULOS_RISCO_Z as Z } from '../ousado/relatorio-risco';

export const dynamic = 'force-dynamic';
export const metadata = metadados({
  titulo: 'Painel de crédito do RURA11',
  descricao: 'Onde o fundo está exposto, fatos documentados e o que acompanhar nas próximas divulgações.',
  caminho: '/risco',
});

// z: sob a direção Z, a tabela vira blocos no celular e o aviso não fala de cartões, que lá não existem.
function Exposicao({ exposicao, linhas, titulo = 'Onde o fundo está exposto', fonte, z = false }) {
  const p = papel(z);
  return <section className="secao" id="carteira-credito" aria-labelledby="titulo-exposicao">
    <h2 id="titulo-exposicao">{titulo}</h2>
    {linhas.length ? <>
      <p>Relatório Gerencial de {competencia(exposicao.competencia)}. Valores da posição do fundo, não da dívida total do devedor.
        A coluna de emissor vem da CDA, a carteira declarada a cada trimestre. Num CRA, o emissor é a securitizadora,
        empresa que emite o título. Competência é o mês a que os números se referem.
        <a href={'/devedores?competencia=' + exposicao.competencia}> Ver a conciliação (ligação de cada linha do relatório a
        uma posição da CDA) e a evolução por devedor.</a></p>
      <Blocos z={z} classe="z-exposicao"><TabelaDados rotulo="Exposição por devedor, maior valor primeiro" densa papeis={z}>
        <thead {...p('rowgroup')}><tr {...p('row')}><th scope="col" {...p('columnheader')}>Nome no relatório</th><th scope="col" {...p('columnheader')}>Exposição · % do PL</th>
          <th scope="col" {...p('columnheader')}>Título, região e setor</th><th scope="col" {...p('columnheader')}>Garantia reportada</th>
          <th scope="col" {...p('columnheader')}>Emissor do título na CDA do mês (securitizadora, não o devedor)</th><th scope="col" {...p('columnheader')}>Fonte</th></tr></thead>
        <tbody {...p('rowgroup')}>{linhas.map(d => {
          const nomes = emissores({ ativosNaCda: d.ativosDoMes });
          return <tr key={d.chave} {...p('row')}>
            <th scope="row" {...p('rowheader')}><a href={'/devedor/' + d.chave}>{d.nome}</a></th>
            <td {...p('cell')}>{milhoes(d.valorMilhoes)} · {pontos(d.percentualPl)}</td>
            <td {...p('cell')}>{[d.instrumentos, d.regioes, d.setores].map(itens => itens?.join(', ')).filter(Boolean).join(' · ') || 'Não informado'}</td>
            <td {...p('cell')}>{d.garantias?.join(', ') || 'Não informada'}</td>
            <td {...p('cell')}>{nomes.join(', ') || 'Sem emissor ligado na competência'}</td>
            <td {...p('cell')}>{d.fontes.length ? d.fontes.map(f => <span key={f.url}><a href={f.url}>{f.pagina ? 'p. ' + f.pagina : 'PDF'}</a>{' '}</span>) : 'Página não disponível'}</td>
          </tr>;
        })}</tbody>
      </TabelaDados></Blocos>
      {fonte}
    </> : <Aviso>{z ? 'O relatório da carteira não está disponível nesta conexão. Os casos das seções acima continuam com a data e a fonte próprias; eles não substituem a carteira.'
      : 'O relatório da carteira não está disponível nesta conexão. Os cartões acima continuam com a data e a fonte próprias; eles não substituem a carteira.'}</Aviso>}
  </section>;
}

function ProximosSinais({ titulo = 'O que observar nos próximos meses' }) {
  return <section className="secao" id="proximos-sinais" aria-labelledby="titulo-sinais">
    <h2 id="titulo-sinais">{titulo}</h2>
    <ul>
      <li><strong>Primeiro, os casos com atraso ou execução informados:</strong> conferir parcelas, pagamentos e acordos nas próximas divulgações.</li>
      <li><strong>Em recuperação:</strong> acompanhar a conversão das garantias em recebimentos. Imóvel em garantia não é dinheiro recuperado.</li>
      <li><strong>Para risco novo:</strong> verificar vencimentos e amortizações nos próximos 90 dias, quebra de cláusulas contratuais e liquidez do devedor, quando houver documentos.</li>
    </ul>
    <p>Não há calendário completo, dados financeiros comparáveis nem base histórica validada para estimar probabilidade
      de inadimplência. Sem evidência pública, a situação é desconhecida, não baixo risco.</p>
  </section>;
}

export default async function PainelDeCredito({ searchParams }) {
  const corte = hojeEmBrasilia();
  const direcao = await direcaoDaPagina(await searchParams);
  const [{ exposicao }, fatores, matriz, piloto] = await Promise.all([
    carregarExposicao(), carregarFatoresCredito(), carregarMatrizCredito(), carregarPilotoCredito(corte),
  ]);
  const linhas = linhasDoPainel(exposicao);
  const fonteOutubro = linkPagina({ documentoId: relatorios[baseDosCasos], pagina: 4 });
  const fonteSetembro = linkPagina({ documentoId: relatorios['2026-09'], pagina: 4 });
  if (direcao === 'z') return <PainelZ corte={corte} exposicao={exposicao} linhas={linhas} fatores={fatores} matriz={matriz} piloto={piloto} />;
  return <Moldura pagina="risco" secoes={[['#radar-credito', 'Radar de crédito'], ['#comparativo-mensal', 'Carteira mês a mês'], ['#qualidade-dividendo', 'Qualidade do dividendo'], ['#piloto-credito', 'Três casos'], ['#casos-credito', 'Casos nas cartas'], ['#carteira-credito', 'Exposição'], ['#fatores-devedores', 'Fatores e devedores'], ['#cenarios', 'Choques externos'], ['#agenda-credito', 'Agenda de crédito'], ['#proximos-sinais', 'Próximos sinais']]}>
    <div className="produto">
      <p className="tipo">RURA11 · monitoramento de crédito</p>
      <h1>Painel de crédito</h1>
      <p>Onde está a exposição do fundo, isto é, quanto o fundo tem aplicado em cada devedor; o que aconteceu; e o que vale
        acompanhar.</p>
      {/* Siglas da página explicadas antes dos cartões (docs/ROTEIRO-leitura.md, Etapas 2 e 8) */}
      <p className="legenda">O RURA11 é um Fiagro (fundo do agronegócio). Os valores vêm do Relatório Gerencial, relatório
        mensal da gestora, em % do PL (patrimônio líquido). Os títulos são CRA (certificado de recebíveis do agronegócio),
        CRI (certificado de recebíveis imobiliários) e CPR (cédula de produto rural). Há também um CDCA (certificado de
        direitos creditórios do agronegócio).</p>
    </div>
    <RadarCredito corte={corte} />
    <ComparativoMensal />
    <QualidadeDividendo />
    <PilotoCredito casos={piloto} corte={corte} />
    <section className="secao" id="casos-credito" aria-labelledby="titulo-casos">
      <h2 id="titulo-casos">Casos nas cartas da gestora</h2>
      <p>As posições dos cartões são de outubro de 2026. O histórico inclui a atualização da Dacalda em novembro.
        Provisão é uma estimativa contábil do que o fundo pode não receber, não uma perda já realizada. Na <a href={fonteOutubro}>carta de outubro, p. 4</a>, a gestora informou que os casos marcados com
        provisão somam 9,3% de valor bruto e que a provisão marcada é de 3,0%. A <a href={fonteSetembro}>carta de setembro (p. 4)</a> contava
        seis casos com provisão e nomeava quatro (Leal, Dacalda, Lot e Portal Agro); a Consentini aparece na mesma
        página, pela recuperação da garantia. Os casos abaixo são os que a carta detalha, não a relação completa.</p>
      <div className={estilos.casos}>{casos.map(c => <article key={c.id} className={estilos.caso} aria-labelledby={c.id}>
        <p className={estilos.situacao}>{situacoes[c.situacao]}</p>
        <h3 id={c.id}>{c.nome}</h3>
        <p>{c.instrumento} · {c.uf}<br />Garantia indicada: {c.garantia}</p>
        {c.posicoes.length > 0 ? <p><a href={fonteDaPosicao}>Exposição na carta de {competencia(baseDosCasos)}</a>:{' '}
          {c.posicoes.map(p => milhoes(p.valor) + ' (' + pontos(p.pl) + ' do PL)').join(' e ')}</p>
          : <p>Exposição não consolidada neste cartão; veja as posições por competência abaixo.</p>}
        {c.notaPosicao && <p className="legenda">{c.notaPosicao.texto} <a href={c.notaPosicao.fonte}>Carta de 09/2026, p. 11</a>.</p>}
        <ol className={estilos.historico}>{c.fatos.map(f => <li key={f.mes}>
          <a href={f.fonte} aria-label={c.nome + ': carta de ' + competencia(f.mes) + ', página 4'}>{competencia(f.mes)}</a>{' '}
          {f.texto}
        </li>)}</ol>
        <p><strong>{c.situacao === 'encerrado' ? 'Limite da fonte:' : 'Próximo ponto de controle:'}</strong> {c.acompanhar}</p>
      </article>)}</div>
      <p className="legenda">O andamento aqui vem das cartas da gestora. Não é consulta judicial em tempo real.
        A localização é a região indicada para a exposição, não o foro da ação nem o endereço da garantia.</p>
    </section>
    <Exposicao exposicao={exposicao} linhas={linhas} />
    <MatrizCredito matriz={matriz} />
    <Cenarios fatores={fatores} />
    <Agenda />
    <ProximosSinais />
  </Moldura>;
}

// Z numera as seções como um relatório; o número do índice é o mesmo que o CSS põe no título.
const SECOES_Z = [['#radar-credito', 'Radar de crédito'], ['#comparativo-mensal', 'Carteira mês a mês'], ['#qualidade-dividendo', 'Qualidade do dividendo'], ['#piloto-credito', Z.piloto], ['#casos-credito', Z.casos], ['#carteira-credito', Z.exposicao],
  ['#fatores-devedores', Z.fatores], ['#cenarios', Z.cenarios], ['#agenda-credito', Z.agenda], ['#proximos-sinais', Z.sinais]]
  .map(([h, r], i) => [h, i + 1 + ' ' + r]);

function PainelZ({ corte, exposicao, linhas, fatores, matriz, piloto }) {
  const rel = exposicao?.relatorio;
  const cda = exposicao?.ligacao?.cda;
  return <Moldura pagina="risco" direcao="z" secoes={SECOES_Z}>
    <CabecalhoRiscoZ />
    <RadarCredito corte={corte} />
    <ComparativoMensal z />
    <QualidadeDividendo z />
    <PilotoZ casos={piloto} corte={corte} />
    <CasosZ />
    <Exposicao exposicao={exposicao} linhas={linhas} titulo={Z.exposicao} fonte={exposicao && <Fonte partes={[
      { texto: `Relatório Gerencial ${competencia(exposicao.competencia)} (Fundos.NET, documento ${rel?.documentoId ?? 'não informado'})`, href: rel?.url },
      cda && { texto: `CDA ${competencia(exposicao.ligacao.competenciaCda)}, emissor de cada título`, href: cda.url }]} />} z />
    <MatrizCredito matriz={matriz} z titulo={Z.fatores} fonte={matriz && <Fonte partes={[
      { texto: `inventário de devedores do Relatório Gerencial ${competencia(matriz.competencia)}; regra e atributo no dossiê de cada posição` }]} />} />
    <Cenarios fatores={fatores} titulo={Z.cenarios} z />
    <Agenda titulo={Z.agenda} z />
    <ProximosSinais titulo={Z.sinais} />
  </Moldura>;
}
