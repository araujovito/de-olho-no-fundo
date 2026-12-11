import TabelaDados, { atributosDeBloco } from '../../componentes/TabelaDados';
import { CAIXA_INVESTIDAS_9M26 as dados, FONTES_CAIXA_INVESTIDAS as fontes, conferirCaixaInvestidas } from '../caixa-investidas.mjs';
import { NumComOrigem, Origem } from '../holding-blocos';
import { PERIODOS_POR_INVESTIDA, resolverPeriodoInvestidas } from '../caixa-trimestral.mjs';
import CaixaTrimestre from './caixa-trimestre';

const numero = (valor, origem, motivo) => ({
  valor, origem, unidade: 'R$ milhões', estado: valor === null ? 'nao-localizado' : 'informado', motivo,
});

function Recebimentos({ z, confere }) {
  const b = atributosDeBloco(z);
  return <>
    <TabelaDados rotulo="Caixa e resultado por investida" legenda="Controladora, de janeiro a setembro de 2026. Valores em R$ milhões." blocos={z}>
      <thead {...b.grupo}><tr {...b.linha}>
        <th scope="col" {...b.col}>Investida ou via</th>
        <th scope="col" className="numero" {...b.col}>Entrou em caixa</th>
        <th scope="col" className="numero" {...b.col}>Resultado da participação</th>
      </tr></thead>
      <tbody {...b.grupo}>{dados.linhas.map(l => <tr key={l.id} {...b.linha}>
        <th scope="row" {...b.cab}>{l.nome}{l.detalhe && <small className="z-itausa-origem">{l.detalhe}</small>}</th>
        <td className="numero" {...b.cel('Entrou em caixa')}>
          <NumComOrigem n={numero(l.caixa, fontes.caixa)} comum={fontes.caixa} casas={0} />
        </td>
        <td className="numero" {...b.cel('Resultado da participação')}>
          {l.id === 'nts'
            ? <>Não se aplica</>
            : <NumComOrigem n={numero(l.resultado, fontes.resultado)} comum={fontes.resultado} casas={0} />}
        </td>
      </tr>)}</tbody>
      <tfoot {...b.grupo}><tr {...b.linha}>
        <th scope="row" {...b.cab}>Total conferido</th>
        <td className="numero" {...b.cel('Entrou em caixa')}><NumComOrigem n={numero(confere.total, fontes.dfc)} comum={fontes.dfc} casas={0} /></td>
        <td className="numero" {...b.cel('Resultado da participação')}>
          <NumComOrigem n={numero(confere.resultado, fontes.resultado)} comum={fontes.resultado} casas={0} />
        </td>
      </tr></tfoot>
    </TabelaDados>
    <p className="z-itausa-nota">
      <Origem origem={fontes.caixa} prefixo="Caixa" /> <Origem origem={fontes.dfc} prefixo="Total de caixa" />
      <Origem origem={fontes.resultado} prefixo="Resultado" />
    </p>
  </>;
}

function DiferencaDoRi({ confere }) {
  const diferenca = {
    ...numero(confere.diferencaTotal, null), estado: 'calculado',
    formula: 'Recebimentos do gráfico gerencial menos recebimentos da demonstração individual.',
  };
  return <div className="z-itausa-lado">
    <h3>Por que o total do RI é diferente?</h3>
    <p>O demonstrativo e o gráfico concordam no financeiro, que soma Itaú direto e IUPAR. A diferença está no não financeiro.</p>
    <dl className="z-itausa-pares">
      <div><dt>Financeiro em ambas as fontes</dt><dd><NumComOrigem n={numero(confere.financeiro, fontes.caixa)} comum={fontes.caixa} casas={0} />
        <Origem origem={fontes.gerencial} comum={fontes.gerencial} /></dd></div>
      <div><dt>Não financeiro, nota 8</dt><dd><NumComOrigem n={numero(confere.naoFinanceiro, fontes.caixa)} comum={fontes.caixa} casas={0} /></dd></div>
      <div><dt>Não financeiro, gráfico do RI</dt><dd><NumComOrigem n={numero(dados.gerencial.naoFinanceiro, fontes.gerencial)} comum={fontes.gerencial} casas={0} /></dd></div>
      <div><dt>Diferença não atribuída</dt><dd><NumComOrigem n={diferenca} casas={0} /></dd></div>
    </dl>
    <p className="z-itausa-nota">As fontes não explicam a diferença. Não a distribuímos entre as investidas.
      <Origem origem={fontes.gerencial} />
    </p>
  </div>;
}

function EfeitosNoResultado() {
  return <div className="z-itausa-lado">
    <h3>Eventos que afetam o resultado</h3>
    <p>O RI classifica os impactos abaixo no resultado, não nos recebimentos. A lista é parcial e não calcula caixa recorrente.</p>
    <dl className="z-itausa-pares">
      {dados.efeitosNoResultado.map(e => <div key={e.id}>
        <dt>{e.nome} · {e.classificacao}</dt>
        <dd><NumComOrigem n={numero(e.valor, fontes[e.fonte])} comum={fontes[e.fonte]} casas={0} /><small>{e.detalhe}</small></dd>
      </div>)}
    </dl>
    <p className="z-itausa-nota"><Origem origem={fontes.naoRecorrentes} /> <Origem origem={fontes.aegea} /></p>
  </div>;
}

export default function CaixaPorInvestida({ z, periodo }) {
  const selecionado = resolverPeriodoInvestidas(periodo);
  const confere = conferirCaixaInvestidas();
  return <section id="caixa-investidas" className="z-itausa-secao" aria-labelledby="titulo-caixa-investidas">
    <h2 id="titulo-caixa-investidas">Caixa por investida</h2>
    <p>Equivalência patrimonial é a parte do lucro ou prejuízo da investida que cabe à Itaúsa. Não some esse resultado ao caixa recebido.</p>
    <p className="z-itausa-nota">9M26 reúne os nove primeiros meses. 3T26 é o terceiro trimestre de 2026, de julho a setembro.</p>
    <nav className="z-itausa-nav" aria-label="Período do caixa por investida">
      <ul>{PERIODOS_POR_INVESTIDA.map(p => <li key={p}>
        <a href={`?periodoCaixa=${p}&direcao=${z ? 'z' : 'atual'}#caixa-investidas`}
          aria-current={p === selecionado ? 'true' : undefined}>{p}</a>
      </li>)}</ul>
    </nav>
    {selecionado !== '9M26' ? <CaixaTrimestre periodo={selecionado} z={z} /> : !confere ? <p>Os totais não fecharam com os documentos. Nenhum valor foi exibido.</p> : <>
      <Recebimentos z={z} confere={confere} />
      <p className="z-itausa-nota">O quadro de caixa inclui pagamentos de exercícios anteriores. A DFC usada aqui é a da controladora, não a consolidada.</p>
      <div className="z-itausa-lados">
        <DiferencaDoRi confere={confere} />
        <EfeitosNoResultado />
      </div>
    </>}
  </section>;
}
