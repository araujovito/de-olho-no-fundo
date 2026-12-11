// Cadeia societária da Itaúsa (fase I9 sobre a I1): o que a holding declara no FRE dela, a posição que cada investida
// informa no FRE próprio e os caminhos indiretos, com a participação efetiva rotulada como cálculo. Direta e indireta
// ficam em colunas separadas e não se somam. Diagrama acessível (role="img", título e descrição) e a tabela
// equivalente logo depois, com a origem de cada número.
import Moldura from '../../moldura';
import TabelaDados, { atributosDeBloco } from '../../componentes/TabelaDados';
import { consultar } from '../../api.mjs';
import { direcaoDaPagina } from '../../ousado/direcao.mjs';
import { ultimaColeta } from '../../componentes/coleta.mjs';
import { API, ROTAS_HOLDING, cadeiaValida, cnpjFormatado, data, historicoQueMudou, linhasDaCadeia, nomeCurto,
  nomeDoArquivo } from '../holding-dados.mjs';
import { geometriaDoDiagrama } from '../holding-diagrama.mjs';
import { AberturaHolding, AvisoDaApi, Num, NumComOrigem, Origem } from '../holding-blocos';
import '../holding.css';

export const dynamic = 'force-dynamic';
export const metadata = {
  title: 'Cadeia societária da Itaúsa',
  description: 'Participações diretas e indiretas da Itaúsa pelo Formulário de Referência, com a versão, a data de entrega e a linha de cada percentual.',
  alternates: { canonical: ROTAS_HOLDING.cadeia },
  robots: { index: false, follow: false },
};

const SECOES = [['#documento', 'Documento usado'], ['#diagrama', 'Diagrama'], ['#tabela', 'Direta e indireta'],
  ['#abaixo', 'Abaixo de cada investida'], ['#historico', 'Mudanças entre versões'], ['#metodo', 'Método']];

function Diagrama({ cadeia }) {
  const g = geometriaDoDiagrama(cadeia);
  return <figure className="z-itausa-figura">
    <svg className="z-itausa-diagrama" role="img" viewBox={`0 0 ${g.largura} ${g.altura}`} aria-labelledby="dg-titulo dg-desc">
      <title id="dg-titulo">Cadeia societária da Itaúsa pelo FRE vigente</title>
      <desc id="dg-desc">{g.descricao}</desc>
      <rect x="2" y="6" width="96" height="26" className="z-itausa-dg-raiz" />
      <text x="50" y="24" textAnchor="middle" className="z-itausa-dg-raiz-texto">Itaúsa</text>
      <line x1={g.xTronco} y1="32" x2={g.xTronco} y2={g.troncoAte} className="z-itausa-dg-linha" />
      {g.itens.map((i, k) => i.tipo === 'direta' ? <g key={k}>
        <line x1={g.xTronco} y1={i.y - 5} x2={i.xNome - 6} y2={i.y - 5} className="z-itausa-dg-linha" />
        <text x={i.xNome} y={i.y} className="z-itausa-dg-nome">{i.texto}</text>
        <text x={g.largura - 4} y={i.y} textAnchor="end" className="z-itausa-dg-pct">{i.direita}</text>
        <rect x={g.xBarra} y={i.y + 5} width={g.larguraBarra} height="3" className="z-itausa-dg-trilho" />
        {i.barra !== null && <rect x={g.xBarra} y={i.y + 5} width={i.barra.toFixed(1)} height="3" className="z-itausa-dg-barra" />}
      </g> : <g key={k}>
        <path d={`M ${i.xNome - 22} ${i.y - 26} V ${i.y - 5} H ${i.xNome - 6}`} className="z-itausa-dg-linha z-itausa-dg-indireta" />
        <text x={i.xNome} y={i.y} className="z-itausa-dg-nome">{i.texto}</text>
        <text x={i.xNome} y={i.y + 16} className="z-itausa-dg-detalhe">{i.detalhe}</text>
        {i.ressalva && <text x={i.xNome} y={i.y + 32} className="z-itausa-dg-detalhe">{i.ressalva}</text>}
      </g>)}
    </svg>
    <figcaption>Linha cheia: participação que a Itaúsa declara no FRE dela. Linha tracejada: caminho indireto, com o
      percentual do elo e o cálculo. A data de entrega identifica a fonte, não a data-base acionária. A tabela explica
      a origem dos percentuais. O cálculo indireto não se soma ao percentual declarado.</figcaption>
  </figure>;
}

function EntregasDoCaminho({ caminho }) {
  if (!caminho.entregasDistintas) return null;
  return <small className="z-itausa-origem">Entregas distintas ({caminho.entregas.map(data).join(' e ')}).
    Data-base comum não confirmada.</small>;
}

function Tabela({ linhas, z }) {
  const b = atributosDeBloco(z);
  const comum = linhas.find(l => l.direta?.origem)?.direta.origem ?? null;
  return <TabelaDados rotulo="Participações diretas e indiretas da Itaúsa" blocos={z}>
    <caption className="so-leitor">Participações da Itaúsa: declarada no FRE da Itaúsa, posição informada pela investida e caminhos indiretos</caption>
    <thead {...b.grupo}><tr {...b.linha}>
      <th scope="col" {...b.col}>Sociedade</th>
      <th scope="col" className="numero" {...b.col}>Declarada pela Itaúsa</th>
      <th scope="col" className="numero" {...b.col}>Informada pela investida</th>
      <th scope="col" {...b.col}>Indireta (cálculo por caminho)</th>
      <th scope="col" {...b.col}>Observação</th>
    </tr></thead>
    <tbody {...b.grupo}>{linhas.map(l => <tr key={l.sociedade.cnpj ?? l.sociedade.nome} {...b.linha}>
      <th scope="row" {...b.cab}>{l.nome}<small>{l.sociedade.nome}</small>
        {cnpjFormatado(l.sociedade.cnpj) ? <small className="z-itausa-cnpj">CNPJ {cnpjFormatado(l.sociedade.cnpj)}</small>
          : <small>Sem CNPJ válido no FRE (veio {l.sociedade.documentoInformado ?? 'vazio'})</small>}</th>
      <td className="numero" {...b.cel('Declarada pela Itaúsa')}><NumComOrigem n={l.direta} comum={comum} /></td>
      <td className="numero" {...b.cel('Informada pela investida')}>{l.naInvestida ? <NumComOrigem n={l.naInvestida} />
        : <span className="z-itausa-ausente">Não localizado<small>sem a Itaúsa como acionista direta no FRE da investida, ou a investida não entrega FRE</small></span>}</td>
      <td {...b.cel('Indireta')}>{l.indiretas.length ? <ul className="z-itausa-lista">{l.indiretas.map((i, k) => <li key={k}>
        Via {i.via.join(' → ')}: <Num n={i.efetiva} casas={2} />
        <small className="z-itausa-formula" data-origem="api">{i.efetiva?.formula}</small>
        <EntregasDoCaminho caminho={i} />
        <span data-origem="api">
          {i.elos.map(({ sociedade, numero }, k) => <Origem key={k} origem={numero?.origem}
            prefixo={`Elo até ${nomeCurto(sociedade)}`} />)}
        </span></li>)}</ul>
        : <span className="z-itausa-traco">Sem caminho indireto</span>}</td>
      <td {...b.cel('Observação')}>{l.observacao ? <span data-origem="api">{l.observacao}</span> : <span className="z-itausa-traco">Sem observação</span>}</td>
    </tr>)}</tbody>
  </TabelaDados>;
}

/** Sociedades abaixo de uma investida (nível 2 em diante), num bloco que abre. */
function Abaixo({ linha, z }) {
  const b = atributosDeBloco(z);
  const docs = [...new Map(linha.abaixo.flatMap(x => x.elos.map(e => e.numero?.origem)).filter(Boolean)
    .map(o => [o.documento, o])).values()];
  // sociedade de nível 1 também alcançada por outro caminho: a API usa a posição direta como primeiro elo abaixo dela
  const sobreposta = linha.abaixo.some(x => x.primeiroElo === 'posicao-direta-na-investida');
  return <details className="z-itausa-details">
    <summary>{linha.nome}: {linha.abaixo.length} sociedades declaradas abaixo</summary>
    {sobreposta && <p data-origem="api">Nos caminhos que descem por {linha.nome}, o primeiro elo é a posição direta que {linha.nome} informa
      no FRE dela (<Num n={linha.naInvestida} />), e não o percentual declarado pela Itaúsa (<Num n={linha.direta} />).
      O declarado pode incluir a parte indireta. Usar a posição direta como primeiro elo evita que essa fatia entre duas vezes no cálculo.</p>}
    <TabelaDados rotulo={`Sociedades abaixo de ${linha.nome}`} blocos={z}>
      <thead {...b.grupo}><tr {...b.linha}>
        <th scope="col" {...b.col}>Sociedade</th><th scope="col" className="numero" {...b.col}>Nível</th>
        <th scope="col" className="numero" {...b.col}>% declarado</th><th scope="col" className="numero" {...b.col}>Indireta (cálculo)</th>
        <th scope="col" className="numero" {...b.col}>Linha no arquivo</th>
      </tr></thead>
      <tbody {...b.grupo}>{linha.abaixo.map((x, k) => <tr key={k} {...b.linha}>
        <th scope="row" {...b.cab}>{x.sociedade?.nome ?? 'Sem nome'}{x.caminho.length > 2 && <small>Via {x.caminho.slice(0, -1).join(' → ')}</small>}</th>
        <td className="numero" {...b.cel('Nível')}>{x.nivel}</td>
        <td className="numero" {...b.cel('% declarado')}><Num n={x.percentual} /></td>
        <td className="numero" {...b.cel('Indireta (cálculo)')}><Num n={x.efetiva} casas={2} />
          {x.efetiva?.formula && <small className="z-itausa-formula" data-origem="api">{x.efetiva.formula}</small>}
          <EntregasDoCaminho caminho={x} /></td>
        <td className="numero" {...b.cel('Linha no arquivo')}>{x.percentual?.origem?.linha ?? 'Não informada'}</td>
      </tr>)}</tbody>
    </TabelaDados>
    {docs.map(o => <Origem key={o.documento} origem={o} prefixo="Documento" />)}
  </details>;
}

function Historico({ participacoes, z }) {
  const mudaram = historicoQueMudou(participacoes);
  const b = atributosDeBloco(z);
  if (!mudaram.length) return <p>Nenhum percentual mudou entre as versões do FRE com conteúdo.</p>;
  return mudaram.map(h => <div key={h.sociedade.cnpj ?? h.sociedade.nome} className="z-itausa-bloco">
    <h3>{nomeCurto(h.sociedade)}</h3>
    <TabelaDados rotulo={`Percentual declarado para ${nomeCurto(h.sociedade)} em cada FRE`} blocos={z}>
      <thead {...b.grupo}><tr {...b.linha}><th scope="col" {...b.col}>FRE</th>
        <th scope="col" {...b.col}>Entregue em</th><th scope="col" className="numero" {...b.col}>% declarado</th></tr></thead>
      <tbody {...b.grupo}>{h.pontos.map(p => <tr key={p.versao.documento} {...b.linha}>
        <th scope="row" {...b.cab}>{p.versao.dataReferencia?.slice(0, 4)}, versão {p.versao.versao}</th>
        <td {...b.cel('Entregue em')}>{data(p.versao.entregaEm)}</td>
        <td className="numero" {...b.cel('% declarado')}><NumComOrigem n={p.percentual} /></td>
      </tr>)}</tbody>
    </TabelaDados>
  </div>);
}

export default async function PaginaCadeia({ searchParams }) {
  const parametros = await searchParams;
  const [cadeia, participacoes, direcao] = await Promise.all([consultar(API.cadeia()), consultar(API.participacoes()),
    direcaoDaPagina(parametros)]);
  const z = direcao === 'z';
  const c = cadeia.modo === 'api' && cadeiaValida(cadeia.dados) ? cadeia.dados : null;
  const p = participacoes.modo === 'api' ? participacoes.dados : null;
  const v = c?.vigente;
  const linhas = c ? linhasDaCadeia(c) : [];
  const atualizacao = ultimaColeta(v?.coletadoEm);
  return <Moldura atualizacao={atualizacao} pagina="itausa" secoes={c ? SECOES : []} direcao={z ? 'z' : null}>
    <div className={'z-itausa' + (z ? ' z-itausa-z' : '')}>
      <AberturaHolding atual={ROTAS_HOLDING.cadeia} chapeu="Itaúsa · participações" titulo="Cadeia societária"
        resumo="Em que sociedades a Itaúsa tem participação, direta ou por meio de outra sociedade, como ela e as investidas declaram."
        datas={v ? `FRE ${v.dataReferencia?.slice(0, 4)}, versão ${v.versao}, entregue em ${data(v.entregaEm)}` : null} />
      <p className="z-itausa-legenda">O FRE (Formulário de Referência) é o cadastro anual que a companhia entrega à CVM
        (Comissão de Valores Mobiliários) e atualiza em novas versões. Cada sociedade aparece com o CNPJ, o número de
        registro na Receita Federal. O percentual indireto multiplica os elos de um caminho. O resultado é um cálculo,
        não uma posição declarada em data única. A data-base (dia a que os números se referem) pode ser diferente
        da data de entrega do formulário.</p>
      {!c ? <AvisoDaApi modo={cadeia.modo === 'api' ? 'erro' : cadeia.modo} oque="A cadeia societária" /> : <>
        <section id="documento" className="z-itausa-secao" aria-labelledby="titulo-documento">
          <h2 id="titulo-documento">Documento usado</h2>
          <dl className="z-itausa-pares">
            <div><dt>Formulário</dt><dd>FRE {v.dataReferencia?.slice(0, 4)}, versão {v.versao}</dd></div>
            <div><dt>Documento na CVM</dt><dd>{v.url ? <a href={v.url} target="_blank" rel="noreferrer">{v.documento}</a> : v.documento}</dd></div>
            <div><dt>Entregue em</dt><dd>{data(v.entregaEm)}</dd></div>
            <div><dt>Arquivo de dados abertos</dt><dd>{v.fonte ? <a href={v.fonte}>{nomeDoArquivo(v.fonte)}</a> : 'Não informado'}
              <small>coletado em {atualizacao ?? 'data não informada'}</small></dd></div>
          </dl>
          {p?.versoes?.length > 0 && <details className="z-itausa-details">
            <summary>Todas as versões entregues ({p.versoes.length})</summary>
            <p>Versão sem conteúdo é a que a CVM recebeu sem a tabela de participações. A vigente é a mais recente com conteúdo.</p>
            <ul className="z-itausa-versoes">{p.versoes.map(x => <li key={x.documento}>
              FRE {x.dataReferencia?.slice(0, 4)}, versão {x.versao}, entregue em {data(x.entregaEm)}:{' '}
              {x.url ? <a href={x.url} target="_blank" rel="noreferrer">documento {x.documento}</a> : 'documento ' + x.documento}
              {x.comConteudo ? ', com participações' : ', sem participações'}</li>)}</ul>
          </details>}
        </section>
        <section id="diagrama" className="z-itausa-secao" aria-labelledby="titulo-diagrama">
          <h2 id="titulo-diagrama">Diagrama</h2>
          <Diagrama cadeia={c} />
        </section>
        <section id="tabela" className="z-itausa-secao" aria-labelledby="titulo-tabela">
          <h2 id="titulo-tabela">Direta e indireta, lado a lado</h2>
          <p>A coluna da Itaúsa traz o que ela declara. A da investida traz a posição direta que a própria investida
            informa no seu FRE. O cálculo indireto pode combinar formulários entregues em dias diferentes.
            Isso não confirma uma data-base acionária comum. As colunas não se somam: o percentual declarado pode
            já incluir a parte indireta.</p>
          <Tabela linhas={linhas} z={z} />
          <Origem origem={linhas.find(l => l.direta?.origem)?.direta.origem} prefixo="Linhas da coluna da Itaúsa" />
        </section>
        <section id="abaixo" className="z-itausa-secao" aria-labelledby="titulo-abaixo">
          <h2 id="titulo-abaixo">Abaixo de cada investida</h2>
          <p>As sociedades que cada investida declara no FRE dela, até a profundidade {c.profundidade}.
            {c.truncada ? ' A árvore foi cortada nessa profundidade.' : ' A árvore não foi cortada.'}</p>
          {linhas.filter(l => l.abaixo.length).map(l => <Abaixo key={l.sociedade.cnpj ?? l.nome} linha={l} z={z} />)}
          <p>Sem sociedades declaradas abaixo: {linhas.filter(l => !l.abaixo.length).map(l => l.nome).join(', ') || 'nenhuma'}.</p>
        </section>
        <section id="historico" className="z-itausa-secao" aria-labelledby="titulo-historico-fre">
          <h2 id="titulo-historico-fre">Mudanças entre versões</h2>
          <p>Percentuais que mudaram entre os FRE com conteúdo. Cada versão fica guardada; nenhuma sobrescreve a anterior.</p>
          {p ? <Historico participacoes={p} z={z} /> : <AvisoDaApi modo={participacoes.modo === 'api' ? 'erro' : participacoes.modo} oque="O histórico de versões" />}
        </section>
        <section id="metodo" className="z-itausa-secao" aria-labelledby="titulo-metodo">
          <h2 id="titulo-metodo">Método</h2>
          <p data-origem="api">{c.metodo}</p>
          <p>{c.recusas?.length ? `Recusados: ${c.recusas.length} caminhos (ciclo, a sociedade nela mesma ou percentual fora de 0 a 100).`
            : 'Nenhum caminho recusado por ciclo, participação da sociedade nela mesma ou percentual fora de 0 a 100.'}</p>
        </section>
      </>}
    </div>
  </Moldura>;
}
