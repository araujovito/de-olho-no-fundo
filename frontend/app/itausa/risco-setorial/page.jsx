import Moldura from '../../moldura';
import { direcaoDaPagina } from '../../ousado/direcao.mjs';
import { AberturaHolding, TermosDaPagina } from '../holding-blocos';
import { AEGEA_COMPARATIVO_ITAUSA, FONTES_RISCO_SETORIAL as fontes, MOTIVA_CAPEX_GERENCIAL, RISCO_AEGEA_DFC, RISCO_AEGEA_DIVIDA,
  RISCO_BANCO, RISCO_MOTIVA, ROTA_RISCO_SETORIAL, clausulasDividaAegea, comparativoCreditoItau, ponteAegea, ponteMotiva } from './modelo.mjs';
import '../holding.css';
import './risco-setorial.css';

export const metadata = {
  title: 'Risco setorial das investidas da Itaúsa',
  description: 'Inadimplência no Itaú, caixa depois de investimentos e juros na Motiva e endividamento na Aegea.',
  alternates: { canonical: ROTA_RISCO_SETORIAL },
  robots: { index: false, follow: false },
};

const secoes = [['#itau', 'Itaú Unibanco'], ['#motiva', 'Motiva'], ['#aegea', 'Aegea'], ['#cobertura', 'Cobertura']];
const data = d => d.split('-').reverse().join('/');
const decimal = (x, casas) => x.toLocaleString('pt-BR', { minimumFractionDigits: casas, maximumFractionDigits: casas });
const porcento = x => decimal(x / 10, 1) + '%';
const vezes = x => decimal(x / 100, 2) + '×';
const milhoes = (x, casas = 0) => 'R$ ' + decimal(x, casas) + ' mi';

function Fonte({ id }) {
  const f = fontes[id];
  return <p className="z-itausa-origem">
    Fonte: <a href={f.url}>{f.nome}</a> · {f.local}{f.publicadoEm ? ' · publicação: ' + data(f.publicadoEm) : ''}.
  </p>;
}

function Quadro({ titulo, atual, comparativo, linhas }) {
  return <dl className="z-itausa-pares z-itausa-risco-quadro" aria-label={titulo}>
    {linhas.map(({ rotulo, a, b, unidade, metodo }) => <div key={rotulo}>
      <dt>{rotulo}</dt>
      <dd><strong>{a}</strong>{' '}<span>{atual}{unidade && ' · ' + unidade}</span>
        <small>{comparativo}: {b}</small>
        {metodo && <small>{metodo}</small>}
      </dd>
    </div>)}
  </dl>;
}

function Banco() {
  const serie = RISCO_BANCO.inadimplencia90;
  const b = serie.at(-2), a = serie.at(-1);
  const delta = a.decimos - b.decimos;
  const comparativo = comparativoCreditoItau(b.data, a.data);
  return <section id="itau" className="z-itausa-secao" aria-labelledby="titulo-risco-itau">
    <p className="z-itausa-chapeu">Banco · consolidado gerencial (BRGAAP)</p>
    <h2 id="titulo-risco-itau">Itaú Unibanco: qualidade do crédito</h2>
    <p>De junho a setembro de 2026, os atrasos acima de 90 dias subiram <strong>{decimal(delta / 10, 1)} ponto percentual</strong>,
      de {porcento(b.decimos)} para {porcento(a.decimos)}. O indicador considera o saldo total das operações com pelo menos
      uma parcela vencida há mais de 90 dias. A carteira inclui títulos e valores mobiliários.</p>
    <dl className="z-itausa-pares z-itausa-risco-serie" aria-label="Inadimplência acima de 90 dias por trimestre">
      {serie.map(p => <div key={p.data}><dt><time dateTime={p.data}>{data(p.data)}</time></dt>
        <dd><strong>{porcento(p.decimos)}</strong></dd></div>)}
    </dl>
    <Fonte id="itau" />
    {comparativo && <>
      <h3>No trimestre, as faixas seguiram em direções diferentes</h3>
      <Quadro titulo="Atrasos e novos atrasos no Itaú" atual="3T26" comparativo="2T26" linhas={[
        { rotulo: 'Atrasos de 15 a 90 dias · carteira total', a: porcento(comparativo.atual.atraso15a90),
          b: porcento(comparativo.anterior.atraso15a90), metodo: 'Queda puxada pela América Latina fora do Brasil; Brasil estável.' },
        { rotulo: 'Atrasos acima de 90 dias · pequenas e médias empresas no Brasil', a: porcento(comparativo.atual.empresasBrasilAcima90),
          b: porcento(comparativo.anterior.empresasBrasilAcima90), metodo: 'Inclui microempresas. O banco associa a alta ao fim das carências de programas públicos.' },
        { rotulo: 'Novos atrasos acima de 90 dias · formação no trimestre', a: porcento(comparativo.atual.formacaoAcima90),
          b: porcento(comparativo.anterior.formacaoAcima90), metodo: 'Sobre a carteira de referência do trimestre anterior, sem garantias financeiras prestadas.' },
      ]} />
      <Fonte id="itauFormacao" />
    </>}
    <p className="z-itausa-nota">Os dados agregados não mostram migração de contratos entre faixas nem projetam inadimplência futura.
      Acompanhe os segmentos, o custo do crédito e o efeito das vendas de carteiras.</p>
    <a href="/itausa/itau-unibanco">Ficha do Itaú Unibanco</a>
  </section>;
}

function Motiva() {
  const [b, a] = RISCO_MOTIVA;
  const ca = ponteMotiva(a), cb = ponteMotiva(b);
  return <section id="motiva" className="z-itausa-secao" aria-labelledby="titulo-risco-motiva">
    <p className="z-itausa-chapeu">Mobilidade · fluxo de caixa consolidado de janeiro a setembro</p>
    <h2 id="titulo-risco-motiva">Motiva: caixa após imobilizado, intangível e juros pagos</h2>
    <p>No acumulado de 2026, o caixa operacional ficou abaixo das compras de imobilizado e adições ao intangível.
      Depois de deduzir também os juros pagos das dívidas, a diferença foi de <strong>{milhoes(ca.aposDesembolsosEJuros / 1000)}</strong>,
      ante {milhoes(cb.aposDesembolsosEJuros / 1000)} no mesmo recorte de 2025.</p>
    <Quadro titulo="Ponte de caixa da Motiva" atual={a.periodo} comparativo={b.periodo} linhas={[
      { rotulo: 'Caixa operacional', a: milhoes(a.operacional / 1000), b: milhoes(b.operacional / 1000) },
      { rotulo: 'Imobilizado e intangível', a: milhoes(ca.desembolsos / 1000), b: milhoes(cb.desembolsos / 1000), metodo: 'Soma dos desembolsos das contas 6.02.02 e 6.02.03.' },
      { rotulo: 'Juros pagos de dívidas', a: milhoes(a.juros / 1000), b: milhoes(b.juros / 1000), metodo: 'Classificados em financiamento (6.03.06), não no caixa operacional.' },
      { rotulo: 'Após esses desembolsos e juros · cálculo', a: milhoes(ca.aposDesembolsosEJuros / 1000), b: milhoes(cb.aposDesembolsosEJuros / 1000), metodo: 'Caixa operacional menos imobilizado, intangível e juros pagos de dívidas.' },
    ]} />
    <p className="z-itausa-nota">O recebimento de {milhoes(a.vendaAeroportos / 1000)} pela venda dos aeroportos fica fora da conta.
      Isso não retira a operação de aeroportos das demais linhas. O cálculo não inclui amortização do principal,
      arrendamentos, dividendos ou outros investimentos. Não é o fluxo de caixa livre divulgado.</p>
    <Fonte id="motiva" />
    <h3>Investimento divulgado é outra medida</h3>
    <p>Os dois desembolsos da tabela caíram, mas o indicador da Motiva para investimentos e manutenção subiu
      <strong> {decimal(MOTIVA_CAPEX_GERENCIAL.variacaoPct, 1)}%</strong>, de {milhoes(MOTIVA_CAPEX_GERENCIAL.anterior)} para{' '}
      {milhoes(MOTIVA_CAPEX_GERENCIAL.atual)}. Ele também inclui investimentos a receber dos concedentes.</p>
    <Fonte id="motivaCapex" />
    <p className="z-itausa-nota">A linha de intangível inclui direitos de concessão, não apenas obras. As duas séries não se somam.</p>
    <p className="z-itausa-nota"><strong>O que acompanhar:</strong> se o caixa operacional passa a cobrir os desembolsos da tabela e os juros pagos da dívida.</p>
    <a href="/itausa/motiva">Ficha da Motiva</a>
  </section>;
}

function Aegea() {
  const [b, a] = RISCO_AEGEA_DIVIDA;
  const [bf, af] = RISCO_AEGEA_DFC;
  const ca = ponteAegea(af), cb = ponteAegea(bf);
  const clausulas = clausulasDividaAegea(a.data);
  const mi = x => milhoes(x / 1000, 1);
  return <section id="aegea" className="z-itausa-secao" aria-labelledby="titulo-risco-aegea">
    <p className="z-itausa-chapeu">Saneamento · endividamento societário e fluxo de caixa consolidado</p>
    <h2 id="titulo-risco-aegea">Aegea: dívida e desembolsos em expansão</h2>
    <p>A dívida líquida societária chegou a <strong>{milhoes(a.liquida)}</strong> em setembro de 2026.
      A relação entre dívida líquida e EBITDA ajustado de 12 meses foi de <strong>{vezes(a.alavancagemCentesimos)}</strong>.</p>
    <Quadro titulo="Dívida e fôlego financeiro da Aegea" atual={a.periodo} comparativo={b.periodo} linhas={[
      { rotulo: 'Dívida líquida societária · fim do período', a: milhoes(a.liquida), b: milhoes(b.liquida) },
      { rotulo: 'Dívida líquida / EBITDA ajustado de 12 meses', a: vezes(a.alavancagemCentesimos), b: vezes(b.alavancagemCentesimos),
        metodo: 'O cálculo das cláusulas financeiras inclui 12 meses de resultados da Regenera Rio.' },
    ]} />
    <Fonte id="aegeaRI" />
    <p className="z-itausa-nota">Para o 3T25, o relatório da Itaúsa informa {vezes(AEGEA_COMPARATIVO_ITAUSA.alavancagemCentesimos)},
      enquanto a Aegea informa {vezes(b.alavancagemCentesimos)} no comparativo reapresentado. Não conciliamos essa diferença.
      A série acima usa apenas números da própria Aegea.</p>
    <Fonte id="itausaRI" />
    {clausulas?.cumprimentoReportado && <>
      <h3>Cláusulas da dívida e dividendos</h3>
      <p>Na posição de <time dateTime={clausulas.dataBase}>{data(clausulas.dataBase)}</time>, a Aegea informou o cumprimento das cláusulas
        monitoradas e citou o limite de <strong>{vezes(clausulas.limiteCentesimos)}</strong> para dívida líquida sobre EBITDA.</p>
      <Fonte id={clausulas.fonte} />
      <p className="z-itausa-nota">O limite divulgado não substitui a análise de cada contrato. Segundo o{' '}
        <a href={fontes.itausaRI.url}>relatório da Itaúsa</a>, o plano da Aegea condiciona dividendos às cláusulas aplicáveis
        e a um caixa mínimo. Cumprir o limite não garante pagamento.</p>
    </>}
    <h3>Investimentos · janeiro a setembro</h3>
    <Quadro titulo="Caixa e investimentos da Aegea" atual={af.periodo} comparativo={bf.periodo} linhas={[
      { rotulo: 'Caixa operacional', a: mi(af.operacional), b: mi(bf.operacional), metodo: 'Já inclui os juros pagos classificados na operação.' },
      { rotulo: 'Desembolsos em concessões, intangível e imobilizado', a: mi(ca.investimentoDireto), b: mi(cb.investimentoDireto), metodo: 'Soma das contas 6.02.14 a 6.02.16 da DFC.' },
      { rotulo: 'Fluxo líquido de investimento', a: mi(af.investimentoLiquido), b: mi(bf.investimentoLiquido), metodo: 'Inclui entradas e outras saídas, e não apenas os desembolsos mostrados acima.' },
      { rotulo: 'Operação mais investimento líquido · cálculo', a: mi(ca.depoisInvestimentoLiquido), b: mi(cb.depoisInvestimentoLiquido), metodo: 'Antes de financiamento; não é caixa livre normalizado.' },
    ]} />
    <Fonte id="aegeaDfc" />
    <p className="z-itausa-nota"><strong>O que acompanhar:</strong> vencimentos próximos, custo de financiamento e transformação
      dos investimentos em caixa nas concessões.</p>
    <a href="/itausa/aegea">Ficha da Aegea</a>
  </section>;
}

export default async function RiscoSetorial({ searchParams }) {
  const z = await direcaoDaPagina(await searchParams) === 'z';
  return <Moldura atualizacao="11/12/2026" pagina="itausa" secoes={secoes} direcao={z ? 'z' : null}>
    <div className={'z-itausa z-itausa-risco' + (z ? ' z-itausa-z' : '')}>
      <AberturaHolding atual={ROTA_RISCO_SETORIAL} chapeu="Itaúsa · investidas" titulo="Riscos por setor"
        resumo="O que merece acompanhamento no banco, nas concessões de mobilidade e no saneamento. Sem nota única: os indicadores respondem a perguntas diferentes."
        datas="Posições em 30/09/2026 · fluxos de janeiro a setembro, quando indicado · conferência: 11/12/2026" />
      <TermosDaPagina termos={['3T26', '9M26', 'CVM', 'BRGAAP', 'DFC', 'EBITDA', 'ITR', 'covenant']} />
      <Banco /><Motiva /><Aegea />
      <section id="cobertura" className="z-itausa-secao" aria-labelledby="titulo-risco-cobertura">
        <h2 id="titulo-risco-cobertura">Cobertura e limites</h2>
        <p>Este recorte não atribui risco às outras investidas: Dexco, Alpargatas, NTS e Copa Energia ainda não têm
          fichas setoriais neste painel. Os números são de documentos datados, não uma atualização automática nem uma recomendação.</p>
        <Fonte id="aberto" />
      </section>
    </div>
  </Moldura>;
}
