// Resultado trimestral oficial de um FII de papel, sobre a resposta de
// GET /api/v1/fundos/papel/{ticker}/dividendos/trimestral. Uma linha por trimestre com as sete rubricas do informe
// trimestral da CVM, a versão e o arquivo de cada uma; os trimestres sem resultado ficam numa lista à parte, com o
// motivo por extenso. Complementa a série mensal (DistribuicaoMensal), que vem do relatório do gestor: são documentos
// e bases diferentes, e esta peça não soma, não compara nem calcula cobertura entre elas.
import { h, EstadoSemDados, NaoDivulgado, Proveniencia, TabelaPeca } from './comum.mjs';
import { dia, plural, reais, textosComuns } from './fontes.mjs';
import { CAMPOS_DO_TRIMESTRE, validarResultadoTrimestral } from './resultado-trimestral.mjs';

const data = d => h('time', { dateTime: d }, dia(d));

/** Trimestres sem número, um por linha, com o motivo. */
function Lacunas({ lacunas }) {
  return h('ul', { className: 'peca-lacunas-mes' }, lacunas.map(t => h('li', { key: t.dataReferencia },
    'Trimestre encerrado em ', data(t.dataReferencia), t.versao ? ', versão ' + t.versao : null, ': ', t.frase, '.')));
}

function Descartados({ n }) {
  return n ? h('p', { className: 'legenda' }, plural(n, 'trimestre veio', 'trimestres vieram'), ' sem arquivo oficial ou fora do formato e ',
    n === 1 ? 'não é mostrado.' : 'não são mostrados.') : null;
}

function textos(r) {
  if (r.estado === 'nao-disponivel') return { carimbo: 'Sem resultado trimestral', paragrafos: [
    'O resultado do informe trimestral não está disponível para este fundo.',
    'O informe trimestral é o documento que o fundo entrega à Comissão de Valores Mobiliários (CVM).',
    'Nada foi estimado.'] };
  if (r.estado === 'sem-resultado') return { carimbo: 'Sem resultado trimestral declarado', paragrafos: [
    'Nenhum dos trimestres consultados tem resultado declarado e importado.',
    'Nenhum valor é exibido, e nada foi estimado nem trazido de versão anterior.',
    'A falta do resultado aqui não diz que o fundo deixou de ter resultado nem que deixou de distribuir.'] };
  return textosComuns(r.estado);
}

function Documento({ t }) {
  // O nome do arquivo e o SHA-256 ficam na lista de fontes, no fim da peça: aqui, só o que muda de linha para linha.
  const partes = ['versão ' + t.versao, t.fonte.registro && 'registro ' + t.fonte.registro].filter(Boolean).join(', ');
  return h('span', null, h('a', { href: t.fonte.url, rel: 'noopener noreferrer' }, 'informe'), h('small', null, partes));
}

/**
 * @param {{ ticker: string, dados?: object|null, modo?: 'api'|'ausente'|'erro'|'sem-api', nivel?: 3|4 }} props `dados`
 *   é a resposta do endpoint; `modo` é o de consultar() (app/api.mjs). `nivel` é o nível do subtítulo interno: 3
 *   quando a peça ocupa um caderno inteiro, 4 quando entra sob um h3 de outro caderno.
 */
export default function ResultadoTrimestral({ ticker, dados = null, modo, nivel = 3 }) {
  const r = validarResultadoTrimestral(dados, ticker, modo);
  if (r.estado !== 'com-dados') return h(EstadoSemDados, { estado: r.estado, textos: textos(r) },
    r.estado === 'sem-resultado' && r.lacunas.length ? h(Lacunas, { lacunas: r.lacunas }) : null,
    r.estado === 'sem-resultado' ? h(Descartados, { n: r.descartados }) : null);
  // A unidade vai no título da coluna e na legenda da tabela; a célula traz só o número, para a tabela larga caber melhor.
  const valor = v => (v === null ? h(NaoDivulgado, null, 'em branco no informe') : reais(v).replace('R$ ', ''));
  return h('div', { className: 'peca-trimestral', 'data-estado': r.estado },
    h('p', { className: 'peca-intro' }, plural(r.declarados.length, 'trimestre', 'trimestres'), ' com resultado declarado, de ', data(r.de), ' a ', data(r.ate), '. ',
      'Os números são do informe trimestral, o documento que o fundo entrega à Comissão de Valores Mobiliários (CVM). ',
      'Estão em reais e valem para o fundo inteiro, não por cota.'),
    h('p', { className: 'peca-limite' }, 'Esta tabela e a série mensal vêm de documentos diferentes. ',
      'A série mensal sai do relatório do gestor e só existe para parte dos fundos. ',
      'Os números de uma não se somam nem se comparam com os da outra.'),
    h('p', { className: 'legenda' }, 'No mesmo informe, o resultado do trimestre, o acumulado e os rendimentos podem cobrir períodos diferentes. ',
      'Por isso nenhuma cobertura é calculada aqui. ',
      'Valor negativo aparece com o sinal publicado. Campo em branco no informe não vira zero.'),
    h(TabelaPeca, { className: 'peca-trimestral-tabela', legenda: 'Resultado do informe trimestral de ' + ticker + ', por trimestre, em reais (R$)',
      colunas: [{ titulo: 'Trimestre encerrado em' }, ...CAMPOS_DO_TRIMESTRE.map(([, titulo]) => ({ titulo: titulo + ' (R$)', numero: true })),
        { titulo: 'Documento' }],
      linhas: r.declarados.map(t => [data(t.dataReferencia), ...CAMPOS_DO_TRIMESTRE.map(([chave]) => valor(t.valores[chave])), h(Documento, { t })]) }),
    r.lacunas.length ? h('h' + nivel, null, 'Trimestres sem resultado') : null,
    r.lacunas.length ? h(Lacunas, { lacunas: r.lacunas }) : null,
    r.lacunas.length ? h('p', { className: 'legenda' }, 'Eles não aparecem como zero, e nada foi estimado no lugar.') : null,
    h(Descartados, { n: r.descartados }),
    h('ul', { className: 'peca-fontes-lista' }, r.arquivos.map(f => h(Proveniencia, { key: f.url + f.sha256, rotulo: 'Informe trimestral',
      titulo: f.arquivo ?? 'arquivo da CVM', origem: 'Portal de Dados Abertos da CVM', fonte: f }))),
    h('p', { className: 'nota-rodape' }, 'Cada trimestre mostra a versão mais recente do informe que foi importada. ',
      'Os números são os publicados: nada é recalculado, somado entre trimestres nem dividido por cota.'));
}
