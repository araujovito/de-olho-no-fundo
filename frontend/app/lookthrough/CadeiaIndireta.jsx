import { linkDocumento } from '../devedores.mjs';
import { Secao } from '../ousado/relatorio';
import { agroSepac, contextoCotaItauba, itauBa, mostrarCadeia, tituloCadeia } from '../lookthrough-cadeia.mjs';

const reais = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
const inteiro = new Intl.NumberFormat('pt-BR');

function ContextoCotaItauba() {
  const c = contextoCotaItauba;
  return <div id="contexto-cota-itauba">
    <p><strong>{c.rotuloNaCarta}</strong> é o nome que a gestora usa na <a href={c.fonte}>carta de novembro, p. 12</a>.
      {' '}Em <time dateTime={c.data}>30/11/2026</time>, eram R$ {inteiro.format(c.valorMilhoesNaCarta)} mi, ou {inteiro.format(c.percentualPlRuraNaCarta)}% do patrimônio do RURA11.</p>
    <p>O ativo é uma <strong>{c.instrumento}</strong>, não saldo bancário.
      {' '}O <a href={c.regrasCotas}>regulamento</a> prevê que as cotas subordinadas absorvam perdas primeiro, até o valor dessas cotas.</p>
    <p>A carta não identifica a série do RURA11. A referência de {c.percentualCdiNaCarta}% do CDI (taxa de juros de referência entre bancos) aparece em mais de uma série.
      {' '}Veja a <a href={c.exemplosDeSeries[0].fonte}>3ª série</a> e a <a href={c.exemplosDeSeries[1].fonte}>4ª série</a>.</p>
  </div>;
}

function ConteudoCadeia() {
  const aga = agroSepac;
  const itb = itauBa;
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
    </details>
    <details className="historico">
      <summary>Itaúba: título provável, sem código na carteira</summary>
      <ol>
        <li>O <a href={linkDocumento(itb.documentoRaiz)}>RURA11 declarou {reais.format(itb.cotaReais)} em cotas</a> do {itb.fundo}.</li>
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
