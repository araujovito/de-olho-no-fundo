import Moldura from '../moldura.jsx';
import { Abertura, Dados, HistoricoEmpresa, MarcosPortfolio, Referencia, dinheiro, porcentagem } from './blocos.jsx';
import { COLETA, ITAUSA, fonteNav } from './dados.mjs';
import { ROTA, carteira, cenario, desconto, ponte, proventosComESemPontual, urlDaEmpresa } from './modelo.mjs';
import { historicoDaEmpresa, MARCOS } from './historico.mjs';
import './itausa.css';

export const metadata = {
  title: 'Itaúsa e investidas',
  description: 'Valor das participações, análise das sete investidas e conciliação entre lucro e caixa da Itaúsa.',
  alternates: { canonical: ROTA },
  robots: { index: false, follow: false },
};

const secoes = [
  ['#portfolio', 'Investidas'], ['#recorrencia', 'Lucro e ajustes'],
  ['#caixa', 'Caixa e proventos'], ['#desconto', 'Valor e desconto'],
  ['#historico', '3T25 × 3T26'], ['#estrategia', 'Estratégia'],
];

export default function PaginaItausa() {
  const { linhas, fotografia, confere } = carteira();
  const p = ponte();
  const pr = proventosComESemPontual();
  return <Moldura atualizacao={COLETA} pagina="itausa" secoes={secoes}>
    <article className="ita-piloto">
      <Abertura titulo="Itaúsa e investidas" linha="Pesquisa de companhias · ITSA3 / ITSA4"
        resumo="O que cada negócio vale, como opera e quanto contribui para o lucro e o caixa da holding." />
      <section className="ita-secao" id="portfolio" aria-labelledby="titulo-portfolio">
        <header className="ita-cab"><div><p className="ita-chapeu">Portfólio em {fotografia.data}</p><h2 id="titulo-portfolio">Sete investidas, sete análises</h2></div>
          <div><strong>{dinheiro(fotografia.patrimonio)}</strong><small>Valor líquido do portfólio</small></div></header>
        <p>As barras mostram quanto cada participação representa no valor líquido do portfólio. O percentual de capital detido é outra medida.</p>
        <ul className="ita-investidas">
          {linhas.map(e => <li key={e.id}>
            <div><a href={urlDaEmpresa(e.id)}>{e.nome}</a><small>{e.setor}</small></div>
            <div className="ita-barra" aria-hidden="true"><span style={{ width: Math.max(0, Math.min(100, e.peso)) + '%' }} /></div>
            <strong>{porcentagem(e.peso)}</strong>
          </li>)}
        </ul>
        <p className="ita-nota">Demais ativos e passivos líquidos: {dinheiro(ITAUSA.demais)}. {confere ? 'A soma das participações e desse ajuste confere com o total.' : 'A soma não confere com o total divulgado.'}</p>
        <Referencia fonte={fonteNav} />
      </section>

      <section className="ita-secao" id="recorrencia" aria-labelledby="titulo-recorrencia">
        <p className="ita-chapeu">Resultado do 3T26 · divulgado em {ITAUSA.publicado}</p>
        <h2 id="titulo-recorrencia">Do recorrente ao contábil</h2>
        <dl className="ita-resumo">
          <div><dt>Recorrente divulgado</dt><dd>{dinheiro(ITAUSA.resultado.recorrente)}</dd></div>
          <div><dt>Itens não recorrentes divulgados</dt><dd>{dinheiro(p.ajusteOficial)}</dd></div>
          <div><dt>Lucro contábil atribuível</dt><dd>{dinheiro(ITAUSA.resultado.contabil)}</dd></div>
        </dl>
        <details className="ita-ponte"><summary>Ver itens já excluídos do recorrente</summary>
          <dl>{ITAUSA.naoRecorrente.map(([nome, valor]) => <div key={nome}><dt>{nome}</dt><dd>{dinheiro(valor)}</dd></div>)}</dl>
          <p>{p.conciliado ? 'O recorrente mais esses itens fecha com o lucro contábil.' : 'A soma não fecha com o lucro contábil divulgado.'}</p>
          <Referencia fonte={ITAUSA.resultado.fonte} />
        </details>
        <h3>Efeitos que ficaram dentro do recorrente divulgado</h3>
        <ul className="ita-ajustes">{ITAUSA.ajustesDentro.map(({ nome, classe, valor, fonte }) => <li key={nome}>
          <strong>{nome}</strong> · {dinheiro(valor)} <small>{classe}</small><Referencia fonte={fonte} />
        </li>)}</ul>
        <p className="ita-destaque"><strong>{dinheiro(p.sensibilidade)}</strong> na sensibilidade que retira só esses dois efeitos. O valor oficial continua {dinheiro(ITAUSA.resultado.recorrente)}. A sensibilidade não é lucro normalizado completo nem caixa.</p>
      </section>

      <section className="ita-secao" id="caixa" aria-labelledby="titulo-caixa">
        <p className="ita-chapeu">Holding · 9M26</p><h2 id="titulo-caixa">O que entrou e saiu do caixa</h2>
        <dl className="ita-resumo">
          <div><dt>Recebido das investidas</dt><dd>{dinheiro(ITAUSA.caixa.recebido)}</dd></div>
          <div><dt>Pago aos acionistas</dt><dd>{dinheiro(ITAUSA.caixa.pago)}</dd></div>
        </dl>
        <Referencia fonte={ITAUSA.caixa.fonte} />
        <h3>Proventos por competência</h3>
        <p>{dinheiro(ITAUSA.proventos.declaradoPelasInvestidas)} líquidos recebidos e a receber, para {dinheiro(ITAUSA.proventos.declaradoPelaHolding)} pagos e a pagar.
          O quociente ilustrativo passa de {porcentagem(pr?.com)} para {porcentagem(pr?.sem)} sem os {dinheiro(ITAUSA.proventos.itautec)} da Itautec. Não equivale a caixa livre.</p>
        <Referencia fonte={ITAUSA.proventos.fonte} />
        <h3>Indicadores da holding</h3>
        <Dados numeros={ITAUSA.financeiro} />
      </section>

      <section className="ita-secao" id="desconto" aria-labelledby="titulo-desconto">
        <h2 id="titulo-desconto">Desconto da holding por data</h2>
        <p>Calculado como 1 menos valor de mercado da Itaúsa dividido pelo valor líquido do portfólio. Os valores privados usam a base informada em cada documento.</p>
        <dl className="ita-resumo">{ITAUSA.valores.map(v => <div key={v.data}>
          <dt>{v.data}</dt><dd>{porcentagem(desconto(v.mercado, v.patrimonio))}
          <small>Mercado: {dinheiro(v.mercado)} · Portfólio: {dinheiro(v.patrimonio)}</small>
          <Referencia fonte={v.fonte} /></dd>
        </div>)}</dl>
        <h3>Sensibilidades independentes na fotografia de outubro</h3>
        <ul className="ita-cenarios">{[
          ['Itaú Unibanco −10%', -10, 0], ['Aegea −20%', 0, -20],
        ].map(([rotulo, banco, aegea]) => {
          const s = cenario(banco, aegea);
          return <li key={rotulo}><strong>{rotulo}</strong><small>Portfólio {dinheiro(s.valor)} · desconto {porcentagem(s.desconto)}</small></li>;
        })}</ul>
        <p className="ita-nota">Cada cenário altera só a participação indicada e mantém o valor de mercado da holding constante. Não é previsão ou preço-alvo.</p>
      </section>
      <HistoricoEmpresa linhas={historicoDaEmpresa('itausa')} />
      <MarcosPortfolio marcos={MARCOS} />
    </article>
  </Moldura>;
}
