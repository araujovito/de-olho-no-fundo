import TabelaDados, { atributosDeBloco } from '../componentes/TabelaDados';
import { milhoes } from '../devedores.mjs';
import { classificarMovimentacao, compararPosicao, indicadoresMensais, informesMensais, mesesComparados, posicoesComparadas, rubricasDosInformes, saldoNoInforme } from '../risco-comparativo.mjs';

const { anterior, atual } = mesesComparados;

function PaginaFonte({ mes, pagina, children }) {
  return <a href={mes.fonte + '#page=' + pagina}>{children ?? (mes.rotulo + ', p. ' + pagina)}</a>;
}

function NumeroPosicao({ valor }) {
  return valor === null ? 'Não localizada' : milhoes(valor);
}

function Diferenca({ valor }) {
  if (valor === null) return 'Não calculada';
  if (valor === 0) return milhoes(0);
  return (valor > 0 ? '+' : '−') + milhoes(Math.abs(valor));
}

const mi = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const percentualPL = new Intl.NumberFormat('pt-BR', { style: 'percent', minimumFractionDigits: 2, maximumFractionDigits: 2 });

function SaldosDosInformes({ z, b }) {
  const rotulos = [anterior.rotulo, atual.rotulo];
  return <details id="saldos-informes">
    <summary>Ver composição nos informes mensais da administradora</summary>
    <p>Posições no fechamento de cada mês. O percentual usa o patrimônio líquido (PL) do próprio mês.</p>
    <TabelaDados rotulo="Saldos e percentuais do PL nos informes de outubro e novembro de 2026" blocos={z}>
      <thead {...b.grupo}><tr {...b.linha}>
        <th scope="col" {...b.col}>Rubrica</th>
        {rotulos.map(rotulo => <th key={rotulo} scope="col" {...b.col}>{rotulo}</th>)}
      </tr></thead>
      <tbody {...b.grupo}>{rubricasDosInformes.map(({ id, nome, campos }) => <tr key={id} data-rubrica-informe={id} {...b.linha}>
        <th scope="row" {...b.cab}>{nome}</th>
        {informesMensais.map((informe, i) => {
          const saldo = saldoNoInforme(informe, campos);
          return <td key={informe.mes} {...b.cel(rotulos[i])}>{saldo
            ? <>R$ {mi.format(saldo.centavos / 100_000_000)} mi
              {saldo.parcelaDoPL !== null && <small> · {percentualPL.format(saldo.parcelaDoPL)} do PL</small>}</>
            : 'Não informado'}</td>;
        })}
      </tr>)}</tbody>
    </TabelaDados>
    <p>São saldos, não compras, vendas, rendimentos ou base de IRRF. As cotas de Fiagros não abrem os títulos
      que esses fundos carregam. Os títulos para liquidez não são caixa livre.</p>
    <p className="legenda">Informes mensais FIAGRO: {informesMensais.map((informe, i) =>
      <span key={informe.mes}>{i > 0 ? ' · ' : ''}<a href={informe.fonte}>{rotulos[i]}</a></span>)}.</p>
  </details>;
}

export default function ComparativoMensal({ titulo = 'Carteira mês a mês', z = false }) {
  const b = atributosDeBloco(z);
  return <section className="secao" id="comparativo-mensal" aria-labelledby="titulo-comparativo-mensal">
    <h2 id="titulo-comparativo-mensal">{titulo}</h2>
    <p>O que mudou entre <time dateTime={anterior.data}>30/10/2026</time> e <time dateTime={atual.data}>30/11/2026</time>.
      As cartas da gestora mostram indicadores e posições selecionadas, não todas as operações.</p>

    <h3>Carteira em números</h3>
    <TabelaDados rotulo="Indicadores da carteira em outubro e novembro de 2026" blocos={z}>
      <thead {...b.grupo}><tr {...b.linha}>
        <th scope="col" {...b.col}>Indicador</th>
        <th scope="col" {...b.col}>{anterior.rotulo}</th>
        <th scope="col" {...b.col}>{atual.rotulo}</th>
      </tr></thead>
      <tbody {...b.grupo}>{indicadoresMensais.map(i => <tr key={i.id} {...b.linha}>
        <th scope="row" {...b.cab}>{i.nome}</th>
        <td {...b.cel(anterior.rotulo)}>{i.anterior}{i.unidade}</td>
        <td {...b.cel(atual.rotulo)}>{i.atual}{i.unidade}</td>
      </tr>)}</tbody>
    </TabelaDados>
    <p className="legenda">Indicadores reportados nas cartas: <PaginaFonte mes={anterior} pagina={10} /> e <PaginaFonte mes={atual} pagina={10} />.</p>

    <SaldosDosInformes z={z} b={b} />

    <h3>Posições selecionadas</h3>
    <p>A diferença compara dois saldos. Compra, venda, amortização, quitação e mudança de valor só aparecem como eventos quando a carta os documenta.</p>
    <TabelaDados rotulo="Posições selecionadas em outubro e novembro de 2026" blocos={z}>
      <thead {...b.grupo}><tr {...b.linha}>
        <th scope="col" {...b.col}>Posição</th>
        <th scope="col" {...b.col}>{anterior.rotulo}</th>
        <th scope="col" {...b.col}>{atual.rotulo}</th>
        <th scope="col" {...b.col}>Diferença de posição</th>
        <th scope="col" {...b.col}>Evento documentado</th>
      </tr></thead>
      <tbody {...b.grupo}>{posicoesComparadas.map(item => {
        const valores = compararPosicao(item);
        const evento = classificarMovimentacao(item.evento);
        return <tr key={item.id} data-posicao-mensal={item.id} {...b.linha}>
          <th scope="row" {...b.cab}>{item.nome}</th>
          <td {...b.cel(anterior.rotulo)}><NumeroPosicao valor={valores.anterior} /></td>
          <td {...b.cel(atual.rotulo)}><NumeroPosicao valor={valores.atual} /></td>
          <td {...b.cel('Diferença de posição')}><Diferenca valor={valores.variacao} /></td>
          <td {...b.cel('Evento documentado')}>
            <strong>{evento.rotulo}.</strong>
            {evento.detalhe && <> {evento.detalhe}</>}
            {evento.fonte && <> <a href={evento.fonte.href}>{evento.fonte.rotulo}</a>.</>}
          </td>
        </tr>;
      })}</tbody>
    </TabelaDados>
    <p className="legenda">Posições: <PaginaFonte mes={anterior} pagina={11}>Outubro, pp. 11–12</PaginaFonte> e <PaginaFonte mes={atual} pagina={11}>novembro, pp. 11–12</PaginaFonte>.
      “Não localizada” significa que a posição não foi encontrada no quadro. Não equivale a zero, venda ou quitação.</p>
  </section>;
}
