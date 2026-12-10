import { COLETA } from './dados.mjs';

const nf = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 3 });
const percentual = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 2 });

export const dinheiro = valor => Number.isFinite(valor) ? `${valor < 0 ? "−" : ""}R$ ${nf.format(Math.abs(valor))} mi` : 'Não calculado';
export const porcentagem = valor => Number.isFinite(valor) ? percentual.format(valor) + '%' : 'Não calculado';

export function Referencia({ fonte }) {
  return fonte && <span className="ita-ref">
    <a href={fonte.href}>{fonte.nome}</a>{fonte.local && <> · {fonte.local}</>}
  </span>;
}

export function Dados({ numeros }) {
  return <dl className="ita-dados">
    {numeros.map(n => <div key={n.rotulo}>
      <dt>{n.rotulo}</dt>
      <dd>
        <strong>{n.valor === null ? 'Não localizado' : n.unidade === 'brl-mi' ? dinheiro(n.valor)
          : n.unidade === '%' ? porcentagem(n.valor) : nf.format(n.valor) + (n.unidade === '×' ? '×' : ' ' + n.unidade)}</strong>
        <small>{n.periodo} · {n.base}</small>
        {n.valor === null ? <small>{n.motivo}</small> : <Referencia fonte={n.fonte} />}
      </dd>
    </div>)}
  </dl>;
}

export function Abertura({ titulo, linha, resumo, filhos }) {
  return <div className="ita-abertura">
    {filhos}
    <p className="ita-chapeu">{linha}</p>
    <h1>{titulo}</h1>
    <p>{resumo}</p>
    <p className="ita-coleta">Documentos consultados em {COLETA}. Recorte documental, sem cotação ao vivo.</p>
  </div>;
}
