import TabelaDados, { atributosDeBloco } from '../componentes/TabelaDados';
import { competencia } from '../devedores.mjs';
import {
  diferencasMensais, dividendoExercicioJunho26,
  fonteDividendo, linhasContabeis, lucroContabilAcumuladoEmCentimosDeMilhao,
  resumirCobertura, serieDividendo,
} from '../risco-dividendo.mjs';
import css from './painel.module.css';

const formato = (casas, estilo = 'decimal') => new Intl.NumberFormat('pt-BR', {
  style: estilo, minimumFractionDigits: casas, maximumFractionDigits: casas,
});
const porCota = valor => 'R$ ' + formato(3).format(valor / 1000);
const comSinal = new Intl.NumberFormat('pt-BR', {
  minimumFractionDigits: 3, maximumFractionDigits: 3, signDisplay: 'exceptZero',
});
const mesCurto = new Intl.DateTimeFormat('pt-BR', {
  month: 'short', timeZone: 'UTC',
});
const emMilhoes = valor => 'R$ ' + formato(3).format(valor / 1000) + ' mi';
const cobertura = valor => valor === null ? 'Não se aplica' : formato(1, 'percent').format(valor);

function ResumoPeriodo({ linha }) {
  if (!linha) return <dd>Não há dados completos para calcular a cobertura.</dd>;
  return <dd>{porCota(linha.resultado)} de resultado e {porCota(linha.distribuido)} distribuído por cota.
    {' '}Cobertura contábil: <strong>{cobertura(linha.cobertura)}</strong>.</dd>;
}

function GraficoDiferencas({ serie }) {
  if (!serie) return <p>Faltam dados completos para mostrar as diferenças do período.</p>;
  const iguais = serie.pontos.length - serie.acima - serie.abaixo;
  return <figure className={css.graficoDividendo} aria-labelledby="titulo-diferenca-dividendo" id="diferenca-dividendo">
    <figcaption id="titulo-diferenca-dividendo">
      <strong>Quanto o resultado ficou acima ou abaixo do dividendo</strong>
      <p>Resultado contábil menos distribuído, em R$ por cota.</p>
    </figcaption>
    <p className={css.contagemDividendo}>
      {serie.acima} acima · {serie.abaixo} abaixo · {iguais} iguais
    </p>
    <ol role="list" className={css.barrasDividendo}>
      {serie.pontos.map(({ mes, diferenca }) => <li key={mes} data-mes={mes}>
        <time dateTime={mes}>
          <span aria-hidden="true">{mesCurto.format(new Date(mes + '-01T00:00:00Z')).replace('.', '') + '/' + mes.slice(2, 4)}</span>
          <span className={css.rotuloLeitor}>{competencia(mes)}</span>
        </time>
        <span aria-hidden="true" className={css.trilhoDividendo} data-lado={diferenca < 0 ? 'abaixo' : 'acima'}>
          {diferenca !== 0 && <span className={css.barraDividendo}
            style={{ width: (50 * Math.abs(diferenca) / serie.escala) + '%' }} />}
        </span>
        <span className={css.valorDividendo}>
          <span aria-hidden="true">{comSinal.format(diferenca / 1000)}</span>
          <span className={css.rotuloLeitor}>{porCota(Math.abs(diferenca))}{' '}
            {diferenca < 0 ? 'abaixo' : diferenca > 0 ? 'acima' : 'de diferença'}</span>
        </span>
      </li>)}
    </ol>
  </figure>;
}

function CaixaExercicio() {
  const { inicio, fim, nota, dfc, ressalva } = dividendoExercicioJunho26;
  return <details>
    <summary>Ver o caixa do exercício encerrado em junho de 2026</summary>
    <p>Este exercício vai de <time dateTime={inicio}>1º de julho de 2025</time> a <time dateTime={fim}>30 de junho de 2026</time>.
      {' '}A carta de novembro não mostra o caixa operacional do mês.</p>
    <dl>
      <dt><a href={nota.fonte}>Base de distribuição (nota 8)</a></dt>
      <dd>Após os ajustes, o lucro contábil de {emMilhoes(nota.lucroContabil)} virou uma base distribuível de <strong>{emMilhoes(nota.baseDistribuicao)}</strong>.
        {' '}O fundo destinou {emMilhoes(nota.rendimentosDoExercicio)} aos cotistas pelo resultado do exercício.</dd>
      <dt><a href={dfc.fonte}>Caixa operacional e pagamentos (DFC)</a></dt>
      <dd>O fundo gerou <strong>{emMilhoes(dfc.caixaOperacionalLiquido)}</strong> nas operações e pagou {emMilhoes(dfc.rendimentosPagos)} em rendimentos no período.
        {' '}Esses pagamentos incluem {emMilhoes(dfc.pagamentosDoExercicioAnterior)} do exercício anterior.</dd>
    </dl>
    <p>A diferença de {emMilhoes(nota.baseDistribuicao - nota.rendimentosDoExercicio)} na nota 8 não mede o dinheiro disponível no banco.</p>
    <p>O caixa operacional inclui vendas de títulos e derivativos, por isso não mede só a renda recorrente.
      {' '}A devolução do principal dos CRAs está no fluxo de investimentos, separada dos rendimentos recebidos.</p>
    <p>O <a href={ressalva}>parecer do auditor</a> tem ressalva: o auditor não conseguiu conferir o valor de parte dos fundos investidos.</p>
  </details>;
}

function TributacaoCarteira() {
  return <details id="irrf-carteira">
    <summary>IRRF de 5%: o que muda nos rendimentos da carteira</summary>
    <p>A partir de <time dateTime="2027-01-01">1º de janeiro de 2027</time>, a regra prevê
      IRRF definitivo de 5% sobre rendimentos de CRA, CRI, LCA, LCI e LIG. A regra alcança fundos de investimento imobiliário (FII) e Fiagro.</p>
    <p>Títulos <strong>emitidos e integralizados</strong> até <time dateTime="2026-12-31">31 de dezembro de 2026</time> mantêm
      as regras anteriores, mesmo se negociados depois no mercado secundário.</p>
    <p>Isso não significa desconto de 5% no dividendo do cotista nem incidência sobre o principal do título.
      A lista não inclui CPR nem cotas de outros fundos. Uma CPR dada em garantia não identifica o tipo de título investido.</p>
    <p><strong>Impacto no RURA11: não apurado.</strong> Faltam as datas de emissão e integralização por título
      e os rendimentos sujeitos à nova regra. Saldo da posição e resultado contábil não são a base desse cálculo.</p>
    <p><a href="https://www.planalto.gov.br/ccivil_03/_ato2023-2026/2026/lei/l15588.htm#art36">Lei 15.588/2026, arts. 36, 38 e 40, IV</a></p>
  </details>;
}

export default function QualidadeDividendo({ z = false }) {
  const ultimo = serieDividendo.at(-1).mes;
  const mes = resumirCobertura(serieDividendo, ultimo, ultimo);
  const inicio = serieDividendo.at(-3).mes;
  const trimestre = resumirCobertura(serieDividendo, inicio, ultimo);
  const primeiro = serieDividendo[0].mes;
  const dozeMeses = resumirCobertura(serieDividendo, primeiro, ultimo);
  const diferencas = diferencasMensais(serieDividendo, primeiro, ultimo);
  const p = atributosDeBloco(z);

  return <section className="secao" id="qualidade-dividendo" aria-labelledby="titulo-qualidade-dividendo">
    <h2 id="titulo-qualidade-dividendo">Qualidade do dividendo</h2>
    <p>RURA11 · Carta de <a href={fonteDividendo.demonstracao}>novembro de 2026, p. 8</a>.
      A cobertura compara o resultado contábil ao que foi distribuído. Não mede o caixa disponível.</p>
    <dl>
      <dt><strong>Novembro de 2026</strong></dt>
      <ResumoPeriodo linha={mes} />
      <dt><strong>Setembro a novembro de 2026</strong></dt>
      <ResumoPeriodo linha={trimestre} />
      <dt><strong>Doze meses até novembro de 2026</strong></dt>
      <ResumoPeriodo linha={dozeMeses} />
    </dl>
    {trimestre?.diferenca < 0 && <p>De setembro a novembro, o resultado ficou {porCota(-trimestre.diferenca)} por cota abaixo da distribuição.
      {' '}O resultado de novembro, sozinho, não compensou a diferença dos dois meses anteriores.</p>}

    <GraficoDiferencas serie={diferencas} />

    <h3>O que mexeu com o resultado de novembro</h3>
    <TabelaDados rotulo="Composição do resultado em outubro e novembro de 2026" blocos={z}>
      <thead {...p.grupo}><tr {...p.linha}>
        <th scope="col" {...p.col}>Linha contábil</th>
        <th scope="col" className="numero" {...p.col}>Outubro (R$ mi)</th>
        <th scope="col" className="numero" {...p.col}>Novembro (R$ mi)</th>
      </tr></thead>
      <tbody {...p.grupo}>{linhasContabeis.map(({ nome, valores, nota }) => <tr key={nome} {...p.linha}>
        <th scope="row" {...p.cab}>{nome}{nota && <><br /><small>{nota}</small></>}</th>
        {valores.map((valor, i) => <td key={i} className="numero" {...p.cel(i === 0 ? 'Outubro (R$ mi)' : 'Novembro (R$ mi)')}>
          {formato(1).format(valor / 10)}
        </td>)}
      </tr>)}</tbody>
    </TabelaDados>
    <p>A maior alta foi em outros resultados. A carta não permite separar quanto dessa linha é recorrente.</p>
    <p>O <a href={fonteDividendo.comentario}>comentário da gestão, p. 4</a> menciona a venda de Terra Forte com ganho e a reversão da provisão de Dacalda.
      {' '}Não informa a contribuição individual de cada evento.</p>
    <p>Os R$ {formato(2).format(lucroContabilAcumuladoEmCentimosDeMilhao / 100)} mi são lucro contábil acumulado desde o início.
      {' '}Não representam caixa livre nem promessa de distribuição.</p>

    <details>
      <summary>Ver os 12 meses por cota</summary>
      <TabelaDados rotulo="Histórico mensal do resultado contábil e do rendimento por cota" densa blocos={z}>
        <thead {...p.grupo}><tr {...p.linha}>
          <th scope="col" {...p.col}>Mês</th>
          <th scope="col" className="numero" {...p.col}>Resultado contábil</th>
          <th scope="col" className="numero" {...p.col}>Distribuído</th>
          <th scope="col" className="numero" {...p.col}>Cobertura contábil</th>
        </tr></thead>
        <tbody {...p.grupo}>{[...serieDividendo].reverse().map(linha => {
          const resumo = resumirCobertura([linha], linha.mes, linha.mes);
          return <tr key={linha.mes} {...p.linha}>
            <th scope="row" {...p.cab}>{competencia(linha.mes)}</th>
            <td className="numero" {...p.cel('Resultado contábil')}>{resumo ? porCota(resumo.resultado) : 'Não informado'}</td>
            <td className="numero" {...p.cel('Distribuído')}>{resumo ? porCota(resumo.distribuido) : 'Não informado'}</td>
            <td className="numero" {...p.cel('Cobertura contábil')}>{resumo ? cobertura(resumo.cobertura) : 'Não calculada'}</td>
          </tr>;
        })}</tbody>
      </TabelaDados>
    </details>
    <TributacaoCarteira />
    <CaixaExercicio />
  </section>;
}
