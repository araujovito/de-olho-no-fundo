// Demonstrações completas na ficha (/itausa/[empresa]#demonstracoes, fase I9 sobre a rota de I2): filtro por
// demonstração, escopo, período e data de corte (formulário GET, funciona sem JavaScript); as versões entregues; todas
// as contas por período com a linha do CSV; e a ponte quando outra publicação do mesmo período trouxe valor diferente.
// Sob a direção Z, as tabelas viram um bloco por linha no celular (z-blocos), sem rolar de lado.
import Aviso from '../componentes/Aviso';
import PainelOrigem from '../componentes/PainelOrigem';
import TabelaDados, { atributosDeBloco } from '../componentes/TabelaDados';
import {
  COLUNA, DEMONSTRACOES, ESCOPOS, LACUNA_COPA, colunasDasContas, dataBR, emMil, linhasDasContas, linkDaFicha,
  ponteDasVersoes, primeiraEntrega,
} from './ficha-modelo.mjs';

function Filtro({ ficha, filtros, periodos, direcaoNaUrl }) {
  return <form className="ita-ficha-filtro" method="get" action={`/itausa/${ficha.id}#demonstracoes`}>
    <div><label htmlFor="filtro-demonstracao">Demonstração</label>
      <select id="filtro-demonstracao" name="demonstracao" defaultValue={filtros.demonstracao}>
        {DEMONSTRACOES.map(([c, n]) => <option key={c} value={c}>{n}</option>)}</select></div>
    <div><label htmlFor="filtro-escopo">Escopo</label>
      <select id="filtro-escopo" name="escopo" defaultValue={filtros.escopo}>
        {ESCOPOS.map(([c, n]) => <option key={c} value={c}>{n}</option>)}</select></div>
    <div><label htmlFor="filtro-periodo">Período (fim)</label>
      {periodos.length
        ? <select id="filtro-periodo" name="periodo" defaultValue={filtros.periodo ?? periodos.at(-1)}>
          {[...periodos].reverse().map(p => <option key={p} value={p}>{dataBR(p)}</option>)}</select>
        : <input id="filtro-periodo" name="periodo" type="date" defaultValue={filtros.periodo ?? ''} />}</div>
    <div><label htmlFor="filtro-corte">Data de corte (opcional)</label>
      <input id="filtro-corte" name="corte" type="date" defaultValue={filtros.corte ?? ''}
        aria-describedby="filtro-corte-ajuda" /></div>
    {direcaoNaUrl && <input type="hidden" name="direcao" value={direcaoNaUrl} />}
    <button className="botao" type="submit">Mostrar</button>
    <p id="filtro-corte-ajuda" className="ita-nota">Com data de corte, a tabela mostra a versão que estava valendo
      naquele dia. Documento entregue depois não entra.</p>
  </form>;
}

function Versoes({ versoes, z }) {
  const b = atributosDeBloco(z);
  return <TabelaDados rotulo="Publicações do período" legenda="Publicações do período na CVM" blocos={z}>
    <thead {...b.grupo}><tr {...b.linha}>
      <th scope="col" {...b.col}>Publicação</th><th scope="col" {...b.col}>Entregue em</th>
      <th scope="col" {...b.col}>Coluna do arquivo</th><th scope="col" className="numero" {...b.col}>Contas nos dados abertos</th>
      <th scope="col" {...b.col}>Nesta tabela</th></tr></thead>
    <tbody {...b.grupo}>{versoes.map(v => <tr key={`${v.documento}-${v.coluna}`} {...b.linha}>
      <th scope="row" {...b.cab}><a href={v.url} target="_blank" rel="noreferrer">{v.formulario} {v.dataReferenciaDocumento?.slice(0, 4)},
        versão {v.versao}</a> <small>documento {v.documento}</small></th>
      <td {...b.cel('Entregue em')}>{dataBR(v.entregaEm) ?? 'não informada'}</td>
      <td {...b.cel('Coluna')}>{COLUNA[v.coluna] ?? v.coluna}</td>
      <td className="numero" {...b.cel('Contas')}>{v.conteudoPublicado ? v.contas
        : <span className="muted">sem contas nos dados abertos</span>}</td>
      <td {...b.cel('Nesta tabela')}>{v.selecionada ? 'Sim' : 'Não'}</td>
    </tr>)}</tbody>
  </TabelaDados>;
}

/** Arquivos de onde vieram as contas mostradas (em geral um só), com SHA-256 e coleta. */
function Origens({ contas, titulo }) {
  const grupos = new Map();
  for (const c of contas) {
    const o = c.origem ?? {};
    const k = [o.arquivo, o.sha256, o.documento, o.versao].join('|');
    const g = grupos.get(k) ?? { o, linhas: [] };
    if (Number.isSafeInteger(o.linha)) g.linhas.push(o.linha);
    grupos.set(k, g);
  }
  return [...grupos.values()].map(({ o, linhas }) => <PainelOrigem key={o.arquivo + o.documento + o.versao}
    rotulo={`ver origem: ${o.formulario ?? 'documento'} ${o.documento}, linhas ${Math.min(...linhas)} a ${Math.max(...linhas)}`}
    descricao={titulo}
    origem={{ linha: null, coletadoEm: o.coletadoEm, sha256: o.sha256, url: o.url }}
    extras={[
      { rotulo: 'Arquivo', valor: o.arquivo, href: o.fonteUrl, mono: true },
      { rotulo: 'Publicação', valor: `${o.formulario ?? ''} ${o.dataReferenciaDocumento?.slice(0, 4) ?? ''}, versão ${o.versao}, documento ${o.documento}`.trim() },
      { rotulo: 'Entregue em', valor: dataBR(o.entregaEm) },
    ]} />);
}

function Contas({ dados, z }) {
  const colunas = colunasDasContas(dados.contas);
  const linhas = linhasDasContas(dados.contas, colunas);
  const b = atributosDeBloco(z);
  const titulo = `${dados.nomeDemonstracao ?? dados.demonstracao}, ${dados.escopo === 'ind' ? 'individual' : 'consolidado'}, período até ${dataBR(dados.periodo)}`;
  return <>
    <TabelaDados rotulo={titulo} legenda={titulo + ', em R$ mil'} blocos={z} densa={!z}>
      <thead {...b.grupo}><tr {...b.linha}><th scope="col" className="fixa" {...b.col}>Conta</th>
        {colunas.map(c => <th key={c.chave} scope="col" className="numero" {...b.col}>{c.rotulo}
          <span className="unidade-inline"> (R$ mil)</span></th>)}</tr></thead>
      <tbody {...b.grupo}>{linhas.map(l => <tr key={l.chave} {...b.linha}>
        <th scope="row" className={`fixa quebra ita-nivel-${Math.min(l.nivel, 4)}`} {...b.cab}>
          <code>{l.codigo}</code> {l.descricao}
          {l.colunaDf && <small className="ita-linha">{l.colunaDf}</small>}</th>
        {l.celulas.map((c, i) => <td key={colunas[i].chave} className="numero" {...b.cel(colunas[i].curto + ', R$ mil')}>
          {c ? <>{emMil(c.valor) ?? <span className="muted">não informado</span>}
            <small className="ita-linha">linha {c.origem?.linha ?? 'não informada'}</small></>
            : <span className="muted">sem a conta</span>}</td>)}
      </tr>)}</tbody>
    </TabelaDados>
    <p className="legenda">Valores em R$ mil, como a companhia entregou à CVM. A linha é a do arquivo CSV dentro do ZIP
      da CVM, com o cabeçalho como linha 1; ela vale para o arquivo com o SHA-256 da origem.</p>
    <Origens contas={dados.contas} titulo={titulo} />
  </>;
}

function Ponte({ dados, z }) {
  const itens = ponteDasVersoes(dados.contas);
  if (!itens.length) return null;
  const b = atributosDeBloco(z);
  const pub = o => `${o.formulario ?? ''} ${o.dataReferenciaDocumento?.slice(0, 4) ?? ''} v${o.versao}`.trim();
  return <div className="ita-ficha-ponte" id="ponte">
    <h3>Ponte entre publicações do mesmo período</h3>
    <p>Em {itens.length} {itens.length === 1 ? 'conta' : 'contas'}, outra publicação do mesmo período trouxe valor
      diferente do desta tabela. As duas ficam à vista; a diferença é cálculo do site.</p>
    <TabelaDados rotulo="Ponte entre publicações" legenda="Ponte entre publicações do mesmo período, em R$ mil" blocos={z} densa={!z}>
      <thead {...b.grupo}><tr {...b.linha}><th scope="col" className="fixa" {...b.col}>Conta</th>
        <th scope="col" className="numero" {...b.col}>Nesta tabela (R$ mil)</th>
        <th scope="col" className="numero" {...b.col}>Outra publicação (R$ mil)</th>
        <th scope="col" className="numero" {...b.col}>Diferença, cálculo (R$ mil)</th></tr></thead>
      <tbody {...b.grupo}>{itens.map(p => <tr key={p.chave} {...b.linha}>
        <th scope="row" className="fixa quebra" {...b.cab}><code>{p.codigo}</code> {p.descricao}
          {p.colunaDf && <small className="ita-linha">{p.colunaDf}</small>}
          <small>{p.inicio ? `${dataBR(p.inicio)} a ` : 'Em '}{dataBR(p.fim)}</small></th>
        <td className="numero" {...b.cel('Nesta tabela (R$ mil)')}>{emMil(p.leitura.valor) ?? 'não informado'}
          <small className="ita-linha">{pub(p.leitura.origem)}, entregue em {dataBR(p.leitura.origem?.entregaEm)}, linha {p.leitura.origem?.linha}</small></td>
        <td className="numero" {...b.cel('Outra publicação (R$ mil)')}>{emMil(p.outra.valor) ?? 'não informado'}
          <small className="ita-linha"><a href={p.outra.origem?.url} target="_blank" rel="noreferrer">{pub(p.outra.origem)}</a>,
            entregue em {dataBR(p.outra.origem?.entregaEm)}, linha {p.outra.origem?.linha} de {p.outra.origem?.arquivo}</small></td>
        <td className="numero" {...b.cel('Diferença, cálculo (R$ mil)')}>{emMil(p.diferenca.valor) ?? 'não calculada: falta um dos valores'}</td>
      </tr>)}</tbody>
    </TabelaDados>
  </div>;
}

function Lacuna({ motivo, daApi }) {
  return <Aviso bloco titulo="Lacuna declarada.">
    <p data-origem={daApi ? 'api' : undefined}>{motivo}</p>
    <p className="ita-nota">Conferido no <a href={LACUNA_COPA.url} target="_blank" rel="noreferrer">cadastro de companhias
      abertas da CVM</a> ({LACUNA_COPA.arquivo}, SHA-256 <code className="ita-hash">{LACUNA_COPA.sha256}</code>). O site não
      estima número para a lacuna.</p>
  </Aviso>;
}

const AVISO = {
  ausente: 'O servidor de dados do projeto não tem esta combinação de demonstração, escopo e período para a companhia. Outra escolha no filtro acima pode ter.',
  erro: 'Não foi possível consultar as demonstrações agora.',
  'sem-api': 'As demonstrações vêm do servidor de dados do projeto, que não está configurado aqui.',
};

/** Seção inteira. resposta: { modo, dados } de consultar(); filtros: de lerFiltros(). */
export default function Demonstracoes({ ficha, filtros, resposta, z = false, direcaoNaUrl = null }) {
  const dados = resposta?.modo === 'api' ? resposta.dados : null;
  const lacuna = dados?.estado === 'nao-localizado' && dados.companhia?.lacuna ? dados.companhia.lacuna : null;
  // "como divulgado na época" só faz sentido quando o período tem mais de uma publicação
  const publicacoes = dados ? dados.versoes.length : 0;
  const corteDaEpoca = dados && !filtros.corte && publicacoes > 1 ? primeiraEntrega(dados.versoes, dados.periodo) : null;
  return <section className="ita-secao" id="demonstracoes" aria-labelledby="titulo-demonstracoes">
    <p className="ita-chapeu">Dados abertos da CVM · DFP e ITR</p>
    <h2 id="titulo-demonstracoes">Demonstrações completas</h2>
    {ficha.semRegistro || lacuna
      ? <Lacuna motivo={lacuna ?? LACUNA_COPA.motivo} daApi={!!lacuna} />
      : <>
        <p>Todas as contas que a companhia entregou, por período, com a linha do arquivo de origem. A tabela abre na
          última versão de cada período, reapresentação incluída.</p>
        {filtros.ignorados.length > 0 && <Aviso>Parâmetros fora do formato ({filtros.ignorados.join(', ')}): a página
          usou o padrão.</Aviso>}
        <Filtro ficha={ficha} filtros={filtros} periodos={dados?.periodosDisponiveis ?? []} direcaoNaUrl={direcaoNaUrl} />
        {!dados ? <Aviso>{AVISO[resposta?.modo] ?? AVISO.erro}</Aviso> : <>
          <h3>{dados.nomeDemonstracao}, {dados.escopo === 'ind' ? 'individual' : 'consolidado'}, até {dataBR(dados.periodo)}</h3>
          <p className="ita-leitura"><strong>{dados.leitura === 'vigente-no-corte'
            ? `Como estava em ${dataBR(dados.corte)}` : 'Última versão'}.</strong>{' '}
            {dados.leitura === 'vigente-no-corte'
              ? <a href={linkDaFicha(ficha.id, { ...filtros, periodo: dados.periodo, corte: null })}>Ver a última versão</a>
              : corteDaEpoca && <a href={linkDaFicha(ficha.id, { ...filtros, periodo: dados.periodo, corte: corteDaEpoca })}>
                Ver como divulgado na época (versão vigente em {dataBR(corteDaEpoca)})</a>}</p>
          <details className="ita-criterio"><summary>Critério da leitura</summary>
            <p data-origem="api">{dados.criterio}</p></details>
          {(dados.avisos ?? []).map((a, i) => <Aviso key={i} bloco titulo="Publicação posterior sem contas.">
            <p data-origem="api">{a}</p></Aviso>)}
          {dados.estado === 'nao-localizado'
            ? <Aviso bloco titulo="Sem contas nesta leitura."><p data-origem="api">{dados.motivo}</p></Aviso>
            : <Contas dados={dados} z={z} />}
          <Ponte dados={dados} z={z} />
          <h3>Publicações do período</h3>
          <p>Os arquivos da CVM só trazem as contas da última versão de cada documento. As versões anteriores ficam
            listadas com data e link, sem contas.</p>
          <Versoes versoes={dados.versoes} z={z} />
        </>}
      </>}
  </section>;
}

