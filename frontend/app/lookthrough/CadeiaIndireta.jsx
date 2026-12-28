import { linkDocumento } from '../devedores.mjs';
import { Secao } from '../ousado/relatorio';
import { agroSepac, contextoCotaItauba, dacaoDocumentadaAgrosepac, itauBa, mostrarCadeia, tituloCadeia } from '../lookthrough-cadeia.mjs';

const reais = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
const inteiro = new Intl.NumberFormat('pt-BR');

function ContextoCotaItauba() {
  const c = contextoCotaItauba;
  const [terceira, quarta] = c.exemplosDeSeries;
  return <div id="contexto-cota-itauba">
    <p><strong>{c.rotuloNaCarta}</strong> é o nome que a gestora usa na <a href={c.fonte}>carta de novembro, p. 12</a>.
      {' '}Em <time dateTime={c.data}>30/11/2026</time>, eram R$ {inteiro.format(c.valorMilhoesNaCarta)} mi, ou {inteiro.format(c.percentualPlRuraNaCarta)}% do patrimônio do RURA11.</p>
    <p>O ativo é uma <strong>{c.instrumento}</strong>, não saldo bancário.
      {' '}O <a href={c.regrasCotas}>regulamento</a> prevê que as cotas subordinadas absorvam perdas primeiro, até o valor dessas cotas.</p>
    <p>A carta não identifica a série do RURA11. Os {c.percentualCdiNaCarta}% do CDI são a mesma meta em duas séries com prazos diferentes:
      {' '}<a href={terceira.fonte}>{terceira.prazoMeses} meses na 3ª série</a> e <a href={quarta.fonte}>{quarta.prazoMeses} meses na 4ª série</a>,
      {' '}contados da primeira integralização de cada série. São condições das séries, não prazos confirmados para o RURA11.</p>
  </div>;
}

function OrigemCotasAgrosepac({ codigo }) {
  const d = dacaoDocumentadaAgrosepac(codigo);
  if (!d) return null;
  return <div id="origem-cota-agrosepac">
    <p><strong>Do CRA direto às cotas: o que os documentos mostram</strong></p>
    <ol>
      <li><time dateTime={d.craEmJunho.data}>30/06/2026</time>: o RURA11 tinha R$ {inteiro.format(d.craEmJunho.valorReais / 1e6)} mi no CRA {codigo}.
        {' '}Veja o <a href={d.craEmJunho.fonte}>balanço, p. 22</a>.</li>
      <li><time dateTime={d.aprovacao.data}>07/08/2026</time>: a <a href={d.aprovacao.fonte}>assembleia da {d.emissao}ª emissão, pp. 2–4</a> aprovou transferir a dívida e as garantias para o Fiagro.
        {' '}Em troca, os titulares do CRA receberiam cotas do fundo, em vez de dinheiro.</li>
      <li><time dateTime={d.cotasEmAgosto.data}>31/08/2026</time>: a <a href={d.cotasEmAgosto.fonte}>carteira na carta de agosto, p. 11</a> já mostra R$ {inteiro.format(d.cotasEmAgosto.valorReais / 1e6)} mi em cotas do Agrosepac Fiagro.</li>
      <li><time dateTime={d.cotasEmNovembro.data}>30/11/2026</time>: a <a href={d.cotasEmNovembro.fonte}>carta, p. 11</a> mostra R$ {inteiro.format(d.cotasEmNovembro.valorReais / 1e6)} mi em cotas do Agrosepac Fiagro.
        {' '}Isso equivale a {inteiro.format(d.cotasEmNovembro.percentualPl)}% do patrimônio do RURA11.</li>
    </ol>
    <p>A troca dependia de transferências e registros. A posição em cotas não mostra a data nem o valor efetivamente trocado.
      {' '}Não some os saldos nem trate a diferença como ganho ou caixa recebido.</p>
    <p><strong>Mesmo devedor, outro CRA:</strong> a <a href={d.outroCra.fonte}>ata da {d.outroCra.emissao}ª emissão, pp. 2–3</a> trata do {d.outroCra.codigo}.
      {' '}Ela aprovou uma venda de direitos e um resgate condicional, sem comprovar a quitação do {codigo}.</p>
  </div>;
}

function ConteudoCadeia() {
  const aga = agroSepac;
  const itb = itauBa;
  const set = itb.posicaoRuraSetembro;
  return <>
    <p>Dois casos de <time dateTime="2026-09-30">30/09/2026</time>, separados do cálculo do patrimônio.</p>
    <details className="historico">
      <summary>Agrosepac: vínculo documental confirmado para um valor a receber</summary>
      <ol>
        <li>O <a href={linkDocumento(aga.documentoRaiz)}>RURA11 declarou {reais.format(aga.cotaReais)} em cotas</a> do {aga.fundo}.</li>
        <li>O <a href={linkDocumento(aga.documentoInvestido)}>{aga.fundo} declarou {reais.format(aga.rubricaReais)} a receber</a>,
          linha que cita o código <strong>{aga.codigo}</strong>.</li>
        <li>O <a href={aga.agenteFiduciario}>agente fiduciário identifica esse título</a> como a série 1 da 53ª emissão de {aga.emissor}.
          {' '}O certificado de recebíveis do agronegócio (CRA) é lastreado pela dívida de <strong>{aga.devedor}</strong>.
          {' '}Veja a <a href={aga.notaDevedora}>nota 5(a) do patrimônio separado, p. 13</a>.</li>
      </ol>
      <p>A linha não confirma o saldo do título na carteira nem o recebimento do dinheiro. Ela não entra de novo na soma do patrimônio.</p>
      <OrigemCotasAgrosepac codigo={aga.codigo} />
    </details>
    <details className="historico">
      <summary>Itaúba: cotas declaradas, CRA ainda não confirmado</summary>
      <ol>
        <li id="posicao-itauba-setembro">Em <time dateTime={set.data}>30/09/2026</time>, a <a href={linkDocumento(itb.documentoRaiz)}>carteira do RURA11</a>
          {' '}informou {inteiro.format(set.cotas)} cotas do {itb.fundo}, no valor de {reais.format(itb.cotaReais)} ({inteiro.format(set.percentualPl)}% do patrimônio do RURA11).
          {' '}Série, ISIN e prazo da posição não divulgados nessa carteira.</li>
        <li>O <a href={linkDocumento(itb.documentoInvestido)}>{itb.fundo} declarou {reais.format(itb.posicaoReais)} em um CRA</a> da {itb.emissor}.
          {' '}A posição tinha {inteiro.format(itb.quantidade)} certificados e vencimento em <time dateTime={itb.vencimento}>24/07/2028</time>.</li>
        <li>O <a href={itb.informe}>informe de setembro da securitizadora</a> aponta <strong>{itb.codigoCandidato}</strong> como candidato:
          mesma emissora, vencimento e quantidade declarada.
          {' '}O <a href={itb.termo}>termo do candidato, anexo I, p. 105</a> identifica {itb.devedorDoCandidato} como devedora do lastro.</li>
      </ol>
      <p>Sem o código do título na carteira do Itaúba, o vínculo não está confirmado. A posição não é atribuída à Nooa.</p>
      <ContextoCotaItauba />
    </details>
  </>;
}

export default function CadeiaIndireta({ selecionada, z = false }) {
  if (!mostrarCadeia(selecionada)) return null;
  return z
    ? <Secao id="cadeia-indireta" titulo={tituloCadeia} canto="setembro de 2026"><ConteudoCadeia /></Secao>
    : <section id="cadeia-indireta" className="secao" aria-labelledby="titulo-cadeia-indireta">
      <div className="secao-cab"><h2 id="titulo-cadeia-indireta">{tituloCadeia}</h2></div>
      <ConteudoCadeia />
    </section>;
}
