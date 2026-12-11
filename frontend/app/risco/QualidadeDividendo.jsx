import TabelaDados, { atributosDeBloco } from '../componentes/TabelaDados';
import { competencia } from '../devedores.mjs';
import {
  fonteDividendo, linhasContabeis, lucroContabilAcumuladoEmCentimosDeMilhao,
  resumirCobertura, serieDividendo,
} from '../risco-dividendo.mjs';

const formato = (casas, estilo = 'decimal') => new Intl.NumberFormat('pt-BR', {
  style: estilo, minimumFractionDigits: casas, maximumFractionDigits: casas,
});
const porCota = valor => 'R$ ' + formato(3).format(valor / 1000);
const cobertura = valor => valor === null ? 'Não se aplica' : formato(1, 'percent').format(valor);

function ResumoPeriodo({ linha }) {
  if (!linha) return <dd>Não há dados completos para calcular a cobertura.</dd>;
  return <dd>{porCota(linha.resultado)} de resultado e {porCota(linha.distribuido)} distribuído por cota.
    {' '}Cobertura contábil: <strong>{cobertura(linha.cobertura)}</strong>.</dd>;
}

export default function QualidadeDividendo({ z = false }) {
  const ultimo = serieDividendo.at(-1).mes;
  const mes = resumirCobertura(serieDividendo, ultimo, ultimo);
  const inicio = serieDividendo.at(-3).mes;
  const trimestre = resumirCobertura(serieDividendo, inicio, ultimo);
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
    </dl>
    {trimestre?.diferenca < 0 && <p>De setembro a novembro, o resultado ficou {porCota(-trimestre.diferenca)} por cota abaixo da distribuição.
      {' '}O resultado de novembro, sozinho, não compensou a diferença dos dois meses anteriores.</p>}

    <h3>O que mexeu com o resultado de novembro</h3>
    <TabelaDados rotulo="Composição do resultado em outubro e novembro de 2026" densa blocos={z}>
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
  </section>;
}
