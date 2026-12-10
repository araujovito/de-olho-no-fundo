// Home na direção Z, "Relatório": cabeçalho corrido, título leve, "Informações gerais" como ficha técnica (linhas
// rótulo | valor com filete, data-base no canto), "Devedores" com a tabela densa dos 10 maiores e a faixa de números
// no pé (como na página de carteira do relatório), a nota da auditoria, a exposição por UF e o aviso. As seções de sempre vêm depois, numeradas pelo CSS na ordem do índice.
import BotaoLista from '../componentes/BotaoLista';
import { DF_JUNHO, NotaAuditoria } from '../abertura.mjs';
import { competencia, linkDocumento, ordenar, pontos } from '../devedores.mjs';
import { Corrido, Fonte, MapaUF, Numeros, Q, Secao, TabelaZ } from './relatorio';

/** Títulos das seções de sempre sob Z: nominais, como no sumário do relatório, no lugar das perguntas do site padrão. */
export const TITULOS_Z = Object.freeze({
  concentracao: 'Concentração',
  pl: 'Composição do PL',
  mudou: 'Mudanças no trimestre',
  divergencias: 'Divergências entre relatório e CDA',
  fontes: 'Fontes dos números',
  historico: 'Evolução do patrimônio',
});

const mi = v => (Number.isFinite(v) ? 'R$ ' + (v / 1e6).toLocaleString('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 }) + ' milhões' : null);

/** Fontes do topo da página, uma vez cada. */
export function fontesDaFicha(exposicao, informe, modoInforme) {
  const rel = exposicao.relatorio ?? {};
  return {
    rel: { texto: `Relatório Gerencial ${competencia(exposicao.competencia)}, documento ${rel.documentoId ?? 'não informado'}`,
      href: rel.url ?? linkDocumento(rel.documentoId) },
    inf: informe ? { texto: `Informe Mensal ${competencia(informe.competencia?.slice(0, 7))}${modoInforme === 'amostra' ? ' (amostra)' : ''}`,
      href: informe.fonteUrl } : null,
    cda: exposicao.ligacao?.cda ? { texto: `CDA ${competencia(exposicao.ligacao.competenciaCda)}`, href: exposicao.ligacao.cda.url } : null,
  };
}

function Form({ meses, selecionada }) {
  if (!(meses?.length > 1)) return null;
  return <form className="tools z-form" method="get" action="/#devedores">
    <div><label htmlFor="competencia">Mês do relatório</label>
      <select id="competencia" name="competencia" defaultValue={selecionada}>
        {meses.map(m => <option key={m.competencia} value={m.competencia}>{competencia(m.competencia)}{m.temCda ? ' (com CDA)' : ''}</option>)}
      </select></div>
    <button type="submit" className="botao">Consultar</button>
  </form>;
}

export function AberturaZ({ exposicao, informe, modoInforme, livro, selos, meses, selecionada, item }) {
  const comp = competencia(exposicao.competencia);
  const f = fontesDaFicha(exposicao, informe, modoInforme);
  const lista = ordenar(exposicao.devedores);
  const maior = lista[0];
  const top5 = exposicao.top5?.maiores === 5 ? exposicao.top5 : null;
  const top10 = exposicao.top10?.maiores === 10 ? exposicao.top10 : null;
  return <>
    <Corrido dados={'dados de ' + comp} />
    <header className="z-titulo" id="panorama">
      <h1 id="titulo-panorama">RURA11 <span>Itaú Asset Rural Fiagro</span></h1>
      <p className="z-lede">Fiagro (fundo do agronegócio) com cotas em bolsa, lido nos documentos oficiais de {comp}, o mês a que
        os números se referem.</p>
    </header>

    <Secao id="informacoes" titulo="Informações gerais" canto={'dados de ' + comp}>
      <dl className="z-pares">
        <div><dt>Patrimônio líquido (PL)</dt><dd><Q href={informe?.fonteUrl} rotulo={informe && `${mi(informe.patrimonioLiquido)}: patrimônio líquido, abrir o Informe Mensal ${competencia(informe.competencia?.slice(0, 7))}`}>{mi(informe?.patrimonioLiquido) ?? 'Não informado'}</Q></dd></div>
        <div><dt>Cota patrimonial</dt><dd><Q href={informe?.fonteUrl} rotulo={informe && `R$ ${informe.valorPatrimonialCota?.toLocaleString('pt-BR', { minimumFractionDigits: 2 })}: cota patrimonial, abrir o Informe Mensal`}>
          {Number.isFinite(informe?.valorPatrimonialCota) ? 'R$ ' + informe.valorPatrimonialCota.toLocaleString('pt-BR', { minimumFractionDigits: 2 }) : 'Não informada'}</Q>
          <small>patrimônio dividido pelo número de cotas</small></dd></div>
        <div><dt>Cotistas</dt><dd><Q href={informe?.fonteUrl} rotulo={informe && `${informe.numeroCotistas?.toLocaleString('pt-BR')}: cotistas, abrir o Informe Mensal`}>
          {Number.isFinite(informe?.numeroCotistas) ? informe.numeroCotistas.toLocaleString('pt-BR') : 'Não informado'}</Q></dd></div>
        <div><dt>Devedores</dt><dd><Q href={f.rel.href} rotulo={`${lista.length} devedores: abrir o Relatório Gerencial ${comp}`}>{lista.length}</Q>
          <small>no Relatório Gerencial, o relatório mensal da gestora</small></dd></div>
        <div><dt>Carteira declarada (CDA)</dt><dd>{exposicao.ligacao ? <Q href={f.cda?.href} rotulo={'CDA de ' + competencia(exposicao.ligacao.competenciaCda) + ': abrir na CVM'}>
          {competencia(exposicao.ligacao.competenciaCda)}</Q> : 'Não há'}<small>a cada trimestre, entregue à CVM (Comissão de Valores Mobiliários)</small></dd></div>
        <div><dt>Demonstrações financeiras (DF)</dt><dd><Q href={DF_JUNHO.url} rotulo={`DF de 30/06/2026: abrir no Fundos.NET, documento ${DF_JUNHO.documentoId}`}>30/06/2026</Q>
          <small>provisão: o que o fundo separa porque pode não receber tudo</small></dd></div>
      </dl>
      <Fonte partes={[f.inf, f.rel, f.cda, { texto: 'DF de 30/06/2026, documento ' + DF_JUNHO.documentoId, href: DF_JUNHO.url }]} />
    </Secao>

    <Secao id="devedores" titulo="Devedores" canto={'Relatório Gerencial ' + comp}>
      <TabelaZ exposicao={exposicao} livro={livro} selos={selos} limite={10} rotulo="Os 10 maiores devedores" resumida />
      <p className="z-legenda">Exposição: quanto o fundo tem aplicado em cada devedor; não é estimativa de perda. Barra: % do PL
        na mesma escala para todos, a partir do zero. Situação: o que a carta da gestora ou a DF informam, com a data e o link.
        Tipo de título e taxa de cada devedor estão na lista completa.</p>
      <Numeros rotulo="Números da carteira" itens={[
        { rotulo: 'Os 5 maiores', valor: top5 ? pontos(top5.percentualPl) : '–', unidade: 'do PL' },
        { rotulo: 'Os 10 maiores', valor: top10 ? pontos(top10.percentualPl) : '–', unidade: 'do PL' },
        { rotulo: 'Maior devedor', valor: maior ? pontos(maior.percentualPl) : '–', unidade: 'do PL' },
        { rotulo: 'Com caso nas cartas', valor: lista.filter(x => (selos.get(x.chave) ?? []).some(s => s.nivel !== 'registro')).length },
      ]} />
      <p className="z-mais"><a href={'/devedores?competencia=' + exposicao.competencia}>Os {lista.length} devedores, com a origem de cada linha</a></p>
      <p className="z-mais"><a href="/risco#piloto-credito">Painel de crédito: o que acompanhar</a></p>
      <Fonte partes={[{ ...f.rel, texto: f.rel.texto + ', tabela da carteira' }, { texto: 'situação: cartas dos Relatórios Gerenciais e DF de 30/06/2026, nota 21, um link em cada selo' }]} />
      <Form meses={meses} selecionada={selecionada} />
    </Secao>

    <NotaAuditoria exposicao={exposicao} />

    <Secao id="uf" titulo="Exposição por UF" canto={'Relatório Gerencial ' + comp}>
      <MapaUF exposicao={exposicao} fonte={<Fonte partes={[f.rel]} nota="Soma dos percentuais impressos por UF, sem recálculo" />} />
    </Secao>
    <div className="z-rodape">
      <p><BotaoLista item={item} /></p>
      <p className="z-legenda">Não é material da gestora, nem recomendação de investimento ou avaliação de crédito. O site mostra o
        que os documentos declaram, com a fonte; não dá nota de risco e não mostra preço de bolsa.</p>
    </div>
  </>;
}
