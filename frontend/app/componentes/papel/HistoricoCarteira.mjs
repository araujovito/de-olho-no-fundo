// Histórico da carteira trimestral de um FII de papel: as datas de referência e versões importadas, o valor total
// declarado em cada data (gráfico só com duas datas ou mais) e, para a data escolhida na URL (?historico=AAAA-MM-DD),
// os totais por tipo, a cobertura de código de CRI/CRA e as lacunas que a API informa. Funciona sem JavaScript: cada
// data da tabela é um link. Regras e conferência das respostas em historicoCarteira.mjs.
//
// Não lista as posições das datas antigas: a carteira linha por linha da ficha continua a do informe mais recente.
import { h, EstadoSemDados, Linha, NaoDivulgado, Proveniencia, Situacao, TabelaPeca } from './comum.mjs';
import { dia, inteiro, plural, textosComuns } from './fontes.mjs';
import { escolherData, pontosDoHistorico, validarCarteiraDaData, validarCompetencias } from './historicoCarteira.mjs';
import { ValorDeclaradoPorData } from '../../graficos/papel/ValorDeclaradoPorData.mjs';
import { numero } from '../../graficos/base.mjs';

/** Âncora do informe aberto: o link de cada data volta para cá, não para o topo da página. */
export const ANCORA_DO_INFORME = 'historico-informe';
const milhoes = valor => numero(valor / 1e6, 2);
const posicoes = n => plural(n, 'posição', 'posições');

function textosDaLista(r) {
  if (r.estado === 'sem-informes') return { carimbo: 'Sem informes trimestrais', paragrafos: [
    'Nenhum informe trimestral deste fundo foi importado para esta base.',
    'Por isso não há datas para escolher nem carteira anterior para mostrar. Nada foi estimado.',
    'A falta do informe aqui não diz que o fundo deixou de entregá-lo.'] };
  if (r.estado === 'nao-disponivel') return { carimbo: 'Histórico não disponível', paragrafos: [
    'O histórico da carteira trimestral não está disponível para este fundo.', 'Nada foi estimado.'] };
  return textosComuns(r.estado);
}

function textosDoInforme(r, data) {
  if (r.estado === 'sem-informe-na-data') return { carimbo: 'Sem informe nesta data', paragrafos: [
    'A fonte dos dados respondeu que não há informe trimestral importado exatamente em ' + dia(data) + '.',
    'Nenhum total foi estimado a partir de outra data.'] };
  if (r.estado === 'nao-disponivel') return { carimbo: 'Informe não disponível', paragrafos: [
    'Os totais deste informe não estão disponíveis agora.', 'Nada foi estimado.'] };
  return textosComuns(r.estado);
}

function Lacunas({ lacunas, vazio }) {
  return h('div', { className: 'peca-lacunas' },
    h('h4', { className: 'historico-subtitulo' }, 'O que a fonte diz que falta'),
    lacunas.length ? h('ul', null, lacunas.map(l => h('li', { key: l.codigo }, l.frase[0].toUpperCase() + l.frase.slice(1) + '.')))
      : h('p', { className: 'legenda' }, vazio));
}

function situacaoDaVersao(i) {
  if (i.fonteContestada) return h(Situacao, { textura: 'tracejada' }, 'fonte contestada');
  if (!i.vigente) return h(Situacao, { textura: 'tracejada' }, 'substituída pela versão ' + i.substituidaPor);
  return i.versoesDaData > 1 ? h(Situacao, null, 'mais recente das ' + i.versoesDaData) : 'única versão';
}

function TabelaDeInformes({ ticker, lista, pagina, aberta }) {
  const data = i => {
    const rotulo = h('time', { dateTime: i.dataReferencia }, dia(i.dataReferencia));
    // só a versão vigente abre o informe: é ela que a API devolve para a data
    if (!i.vigente) return rotulo;
    const link = h('a', { key: 'a', href: pagina + '?historico=' + i.dataReferencia + '#' + ANCORA_DO_INFORME,
      'aria-current': i.dataReferencia === aberta ? 'true' : undefined }, rotulo);
    return i.dataReferencia === aberta ? [link, h('span', { key: 's', className: 'historico-aberta' }, ' aberto abaixo')] : link;
  };
  return h(TabelaPeca, { className: 'historico-informes', legenda: 'Informes trimestrais importados de ' + ticker + ': posições e valor total declarados, por data de referência e versão',
    colunas: [{ titulo: 'Data de referência' }, { titulo: 'Versão', numero: true }, { titulo: 'Situação' }, { titulo: 'Entregue em' },
      { titulo: 'Posições', numero: true }, { titulo: 'Valor total (R$ mi)', numero: true }, { titulo: 'Arquivo' }],
    linhas: lista.informes.map(i => [data(i), String(i.versao), situacaoDaVersao(i), h('time', { dateTime: i.dataEntrega }, dia(i.dataEntrega)),
      inteiro(i.posicoes), i.posicoes === 0 ? h(NaoDivulgado, null, 'informe sem posições') : milhoes(i.valorTotal),
      h('span', { className: 'linha-fonte peca-fonte' }, h('a', { href: i.fonteUrl, target: '_blank', rel: 'noreferrer' }, 'arquivo da CVM'))]) });
}

function AvisoDaEscolha({ escolha }) {
  if (!escolha.aviso) return null;
  const motivo = escolha.aviso === 'inexistente'
    ? 'O endereço pediu ' + dia(escolha.pedido) + ', e não há informe trimestral importado nessa data.'
    : 'O endereço pediu uma data que não foi reconhecida.';
  return h('p', { className: 'peca-descartados', 'data-aviso': escolha.aviso }, motivo, ' Por isso aparece abaixo o informe mais recente, de ', dia(escolha.data), '.');
}

function Cobertura({ c }) {
  if (c.posicoes === 0) return h('p', null, h(NaoDivulgado, null, 'não se aplica'), ': este informe não declara linhas de CRI ou CRA.');
  const linha = (n, valor) => [h('span', { key: 'v' }, 'R$ ' + milhoes(valor) + ' mi'), h('small', { key: 'n' }, posicoes(n))];
  return h('dl', { className: 'pontilhada' },
    h(Linha, { rotulo: 'Linhas de CRI e CRA declaradas', valor: linha(c.posicoes, c.valor) }),
    h(Linha, { rotulo: 'Com código identificado', valor: linha(c.comCodigo, c.valorComCodigo) }),
    h(Linha, { rotulo: 'Sem código identificado', valor: c.semCodigo === 0 ? 'nenhuma linha' : linha(c.semCodigo, c.valorSemCodigo) }));
}

function Informe({ ticker, r, versoes }) {
  const i = r.informe;
  const totais = r.totais.map(t => [t.tipo ?? h(NaoDivulgado, null, 'tipo não informado'), inteiro(t.posicoes), milhoes(t.valor)]);
  totais.push(['Total gravado no informe', inteiro(i.posicoes), milhoes(i.valorTotal)]);
  if (r.divergente) totais.push(['Soma das linhas disponíveis (cálculo)', inteiro(r.linhas.posicoes), milhoes(r.linhas.valor)]);
  return h('div', { className: 'historico-informe', 'data-estado': r.estado, 'data-referencia': i.dataReferencia, 'data-versao': i.versao },
    i.fonteContestada ? h('p', { className: 'legenda' }, 'Fonte contestada. Valores da declaração importada, não confirmação atual.') : null,
    h('p', null, 'Versão ' + i.versao + ', ', versoes > 1 ? 'a mais recente das ' + versoes + ' importadas desta data' : 'a única importada desta data',
      '. Entregue em ', h('time', { dateTime: i.dataEntrega }, dia(i.dataEntrega)), '.'),
    r.semPosicoes ? h('p', null, 'Este informe foi importado sem linhas de posições. Isso não prova que a carteira estivesse vazia. ',
      'Por isso não há totais por tipo nem cobertura de código para esta data.')
      : h('div', { className: 'colunas-2 historico-colunas' },
        h('div', null,
          h('h4', { className: 'historico-subtitulo' }, 'Totais por tipo declarado'),
          h(TabelaPeca, { legenda: 'Totais por tipo declarado por ' + ticker + ' em ' + dia(i.dataReferencia),
            colunas: [{ titulo: 'Tipo declarado' }, { titulo: 'Posições', numero: true }, { titulo: 'Valor (R$ mi)', numero: true }], linhas: totais }),
          h('p', { className: 'legenda' }, 'O tipo é o texto que o fundo escreveu em cada linha. ',
            r.divergente ? 'A soma das linhas é conta do site e difere do total do informe; os dois ficam à vista.'
              : 'O total é o que consta no informe, sem conta do site.')),
        h('div', null,
          h('h4', { className: 'historico-subtitulo' }, 'Código dos títulos de crédito'),
          h(Cobertura, { c: r.cobertura }),
          h('p', { className: 'legenda' }, 'Conta só o código escrito no próprio informe. ',
            'Linha sem código não é título sem código: ele só não foi identificado nessa linha.'))),
    h(Lacunas, { lacunas: r.lacunas, vazio: 'Nenhuma lacuna informada para este informe.' }),
    h('ul', { className: 'peca-fontes-lista' }, h(Proveniencia, { rotulo: 'Fonte', titulo: 'Informe trimestral de ' + dia(i.dataReferencia),
      origem: 'Portal de Dados Abertos da CVM', fonte: { url: i.fonteUrl, versao: i.versao, dataEntrega: i.dataEntrega, coletadoEm: i.coletadoEm, sha256: i.arquivoSha256 } })));
}

/**
 * @param {object} props
 * @param {string} props.ticker
 * @param {{dados?: object|null, modo?: string}|null} props.competencias resposta de consultar() para a lista de datas
 * @param {{dados?: object|null, modo?: string}|null} props.carteira resposta de consultar() para a data escolhida
 *   (a de escolherData); resposta de outra data é recusada
 * @param {string|string[]|undefined} props.parametro valor cru de ?historico=
 * @param {string} props.pagina caminho da ficha, base dos links de data
 */
export default function HistoricoCarteira({ ticker, competencias = null, carteira = null, parametro, pagina }) {
  const lista = validarCompetencias(competencias?.dados ?? null, ticker, competencias?.modo);
  if (lista.estado !== 'com-dados') return h(EstadoSemDados, { estado: lista.estado, textos: textosDaLista(lista) });
  const escolha = escolherData(parametro, lista.datas);
  const r = validarCarteiraDaData(carteira?.dados ?? null, ticker, carteira?.modo, escolha.data);
  const pontos = pontosDoHistorico(lista.datas);
  const versoesDaData = lista.datas.find(d => d.dataReferencia === escolha.data)?.versoes ?? 1;
  const retificadas = lista.datas.filter(d => d.versoes > 1).length;
  return h('div', { className: 'peca-historico', 'data-estado': lista.estado },
    h('h3', null, 'Informes trimestrais importados'),
    h('p', null, plural(lista.datas.length, 'data de referência', 'datas de referência'), ' em ', plural(lista.informes.length, 'informe', 'informes'), '. ',
      retificadas ? plural(retificadas, 'data tem', 'datas têm') + ' mais de uma versão. ' : 'Nenhuma data tem mais de uma versão. ',
      'Quando o fundo entrega de novo o informe de uma data, a versão sobe.'),
    h('p', { className: 'legenda' }, 'A maior versão é a mais recente e é a que abre ao escolher a data. ',
      'As versões anteriores continuam na lista, marcadas como substituídas. Fonte contestada sinaliza divergência ou versão posterior observada, não confirmação atual.'),
    h(TabelaDeInformes, { ticker, lista, pagina, aberta: escolha.data }),
    lista.temMais ? h('p', { className: 'legenda' }, 'A lista mostra os ', inteiro(lista.informes.length), ' informes mais recentes de ',
      inteiro(lista.totalItens), ' importados.') : null,
    lista.descartados ? h('p', { className: 'legenda' }, plural(lista.descartados, 'informe veio', 'informes vieram'),
      ' sem data, versão ou arquivo oficial reconhecidos e ', lista.descartados === 1 ? 'não é mostrado.' : 'não são mostrados.') : null,
    pontos.length ? h(ValorDeclaradoPorData, { pontos, titulo: 'Valor total declarado por ' + ticker + ' em cada informe trimestral',
      nota: 'Cada coluna é um informe da tabela acima, na maior versão importada. A altura é a soma das posições declaradas.' })
      : h('p', { className: 'legenda' }, 'Com uma data só não há gráfico: um ponto não é série.'),
    h('h3', { id: ANCORA_DO_INFORME, className: 'historico-titulo-informe' }, 'Informe de ',
      h('time', { dateTime: escolha.data }, dia(escolha.data))),
    h(AvisoDaEscolha, { escolha }),
    r.estado === 'com-dados' ? h(Informe, { ticker, r, versoes: versoesDaData })
      : h(EstadoSemDados, { estado: r.estado, textos: textosDoInforme(r, escolha.data) }),
    h('p', { className: 'nota-rodape' }, 'Este caderno mostra os totais de cada informe, não as linhas. ',
      'A carteira linha por linha desta ficha é sempre a do informe mais recente.'));
}
