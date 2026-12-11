import TabelaDados, { atributosDeBloco } from '../../componentes/TabelaDados';
import { data } from '../holding-dados.mjs';
import { Num, NumComOrigem, Origem } from '../holding-blocos';
import { obterTrimestreInvestidas } from '../caixa-trimestral.mjs';

const numero = (valor, origem) => ({
  valor, origem, unidade: 'R$ milhões', estado: 'informado',
});

function Celula({ valor, caixa, calculado, naoSeAplica }) {
  if (naoSeAplica) return <>Não se aplica</>;
  if (valor === null) return <span className="z-itausa-ausente">Traço na fonte</span>;
  if (valor === 0 && caixa && calculado) return <>Sem incremento</>;
  return <Num n={numero(valor)} casas={0} />;
}

export default function CaixaTrimestre({ periodo, z }) {
  const t = obterTrimestreInvestidas(periodo);
  if (!t) return <p>Não foi possível conciliar os documentos do trimestre. Nenhum valor foi exibido.</p>;
  const b = atributosDeBloco(z);
  const caixa = 'Entrou em caixa';
  const resultado = 'Resultado da participação';
  return <>
    <p>{data(t.inicio)} a {data(t.fim)} · controladora.
      {t.anterior ? ' Trimestre calculado pela diferença entre os acumulados das duas datas.' : ' Trimestre informado nas notas de março.'}</p>
    <TabelaDados rotulo={`Caixa e resultado por investida · ${periodo}`} legenda={`${periodo} · controladora · R$ milhões`} blocos={z}>
      <thead {...b.grupo}><tr {...b.linha}>
        <th scope="col" {...b.col}>Investida ou via</th>
        <th scope="col" className="numero" {...b.col}>{caixa}</th>
        <th scope="col" className="numero" {...b.col}>{resultado}</th>
      </tr></thead>
      <tbody {...b.grupo}>{t.linhas.map(l => <tr key={l.id} {...b.linha}>
        <th scope="row" {...b.cab}>{l.nome}</th>
        <td className="numero" {...b.cel(caixa)}><Celula valor={l.caixa} caixa calculado={!!t.anterior} /></td>
        <td className="numero" {...b.cel(resultado)}><Celula valor={l.resultado} naoSeAplica={l.id === 'nts'} /></td>
      </tr>)}</tbody>
      <tfoot {...b.grupo}><tr {...b.linha}>
        <th scope="row" {...b.cab}>Totais conferidos</th>
        <td className="numero" {...b.cel(caixa)}><Num n={numero(t.caixa)} casas={0} /></td>
        <td className="numero" {...b.cel(resultado)}><Num n={numero(t.resultado)} casas={0} /></td>
      </tr></tfoot>
    </TabelaDados>
    <p className="z-itausa-nota"><Origem origem={t.dados.caixaFonte} prefixo="Caixa, fim do recorte" />{' '}
      <Origem origem={t.dados.resultadoFonte} prefixo="Resultado, fim do recorte" />
      {t.anterior && <>{' '}<Origem origem={t.anterior.caixaFonte} prefixo="Caixa, base anterior" />{' '}
        <Origem origem={t.anterior.resultadoFonte} prefixo="Resultado, base anterior" /></>}
    </p>
    <p className="z-itausa-nota">Traço é como o documento apresenta a célula. “Sem incremento” vale na precisão publicada. A NTS não entra no resultado da participação.</p>
    <div className="z-itausa-lados">
      <div className="z-itausa-lado">
        <h3>Eventos não recorrentes no resultado</h3>
        <p>São destaques do relatório da administração, não recebimentos nem uma lista completa de ajustes.</p>
        <dl className="z-itausa-pares">{t.efeitos.itens.map(([nome, valor, detalhe], i) => <div key={nome + i}>
          <dt>{nome}</dt><dd><NumComOrigem n={numero(valor, t.efeitos.fonte)} comum={t.efeitos.fonte} casas={0} /><small>{detalhe}</small></dd>
        </div>)}</dl>
        <Origem origem={t.efeitos.fonte} />
      </div>
      {t.efeitos.eventoCaixa && <div className="z-itausa-lado">
        <h3>Recebimento extraordinário</h3>
        <dl className="z-itausa-pares"><div>
          <dt>{t.efeitos.eventoCaixa.nome}</dt>
          <dd><NumComOrigem n={numero(t.efeitos.eventoCaixa.valor, t.dados.caixaFonte)} comum={t.dados.caixaFonte} casas={0} />
            <small>Entrou em julho. O efeito no resultado já tinha sido reconhecido no trimestre anterior.</small></dd>
        </div></dl>
        <Origem origem={t.efeitos.eventoCaixa.fonte} />
        <p>Este destaque não é uma estimativa do caixa recorrente.</p>
      </div>}
    </div>
  </>;
}
