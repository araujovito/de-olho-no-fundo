import { linkDocumento } from '../devedores.mjs';
import { Secao } from '../ousado/relatorio';
import { agroSepac, itauBa, mostrarCadeia, tituloCadeia } from '../lookthrough-cadeia.mjs';

const reais = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
const inteiro = new Intl.NumberFormat('pt-BR');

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
