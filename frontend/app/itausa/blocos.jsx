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

export function HistoricoEmpresa({ linhas }) {
  return <section className="ita-secao" id="historico" aria-labelledby="titulo-historico">
    <p className="ita-chapeu">Comparação anual · mesmo período</p>
    <h2 id="titulo-historico">O que mudou de 2025 para 2026</h2>
    <p>O valor divulgado em 2025 e o comparativo publicado em 2026 ficam lado a lado quando ambos foram conferidos. Nove meses de caixa não são um trimestre.</p>
    {linhas.map(l => <div className="ita-historico" key={l.rotulo}>
      <h3>{l.rotulo}</h3>
      <small>{l.base}</small>
      <dl className="ita-resumo">
        {l.pontos.map(p => <div key={p.rotulo}>
          <dt>{p.rotulo}</dt>
          <dd>{dinheiro(p.valor)}
            {p.data && <small>Documento de {p.data}</small>}
            <Referencia fonte={p.fonte} />
          </dd>
        </div>)}
      </dl>
      {l.nota && <div className="ita-nota"><p>{l.nota}</p><Referencia fonte={l.fonteNota} /></div>}
    </div>)}
  </section>;
}

export function MarcosPortfolio({ marcos }) {
  return <section className="ita-secao" id="estrategia" aria-labelledby="titulo-estrategia">
    <p className="ita-chapeu">Histórico do portfólio · fatos selecionados</p>
    <h2 id="titulo-estrategia">A diversificação da Itaúsa é nova?</h2>
    <p>Não. O ciclo de 2017 a 2022 mudou os setores e a forma de investir. O peso do banco na carteira continua muito superior ao das demais investidas.</p>
    <ol className="ita-marcos">
      {marcos.map(m => <li key={m.data}>
        <small>{m.data}</small>
        <div><h3>{m.titulo}</h3><p>{m.texto}</p>
          {m.fontes.map(f => <Referencia key={f.href} fonte={f} />)}
        </div>
      </li>)}
    </ol>
  </section>;
}
