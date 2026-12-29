// Eventos documentais de crédito de um FII de papel, sobre a resposta de
// GET /api/fundos/papel/{ticker}/radar-credito/eventos. Lista cronológica de atos e comunicados oficiais ligados a
// títulos da carteira: data, o que o documento registra, título afetado, documento (link oficial) e versão do
// registro. Fica SEPARADA do radar (RadarCredito), que mostra o estado declarado no informe mensal do título.
// Evento é fato documental, não classificação de risco: nenhuma cor de alerta, nenhuma ordenação por gravidade,
// nenhuma soma de valores. Situação de revisão (registro original, retificado, cancelado) e natureza (ocorrido,
// previsto) são palavra em carimbo com textura. Sobre o devedor, só o trecho literal do documento.
import { h, AvisoDaApi, EstadoSemDados, Fragment, NaoDivulgado, Proveniencia, Situacao } from './comum.mjs';
import { Explica } from '../../glossario.mjs';
import { dia, inteiro, mes, plural, reais } from './fontes.mjs';
import { ACOES, ACAO_NAO_RECONHECIDA, ESCOPOS, NATUREZAS, NATUREZA_NAO_RECONHECIDA, textosDosEventos, validarEventos } from './eventos.mjs';

const data = d => h('time', { dateTime: d }, dia(d));
const cnpj = c => c.replace(/^(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})$/, '$1.$2.$3/$4-$5');

/** O aviso é texto do backend, reproduzido como veio; a linha do site explica o termo que ele usa sem explicar. */
function NotaDaFonte({ aviso }) {
  return h(Fragment, null,
    h('p', { className: 'legenda' }, 'Aviso que acompanha os eventos, reproduzido como veio. Nele aparece ', h(Explica, { t: 'exposição' }), '.'),
    h(AvisoDaApi, null, aviso));
}

function Lacunas({ lacunas }) {
  return lacunas.length ? h('div', { className: 'peca-lacunas' }, h('p', { className: 'peca-rotulo' }, 'Lacunas informadas pela fonte'),
    h('ul', null, lacunas.map(l => h('li', { key: l.codigo }, l.frase)))) : null;
}

/** Informe de onde saíram as posições e quantas delas entram na busca: sem isso, "nenhum evento" não diz nada. */
function Quadro({ fonte, cobertura }) {
  return h('dl', { className: 'peca-datas' },
    h('div', null, h('dt', null, 'Carteira considerada'),
      h('dd', null, 'Informe trimestral de ', data(fonte.dataReferencia), ', versão ' + fonte.versao)),
    h('div', null, h('dt', null, 'Posições consultadas'),
      h('dd', null, inteiro(cobertura.ligadas) + ' de ' + plural(cobertura.posicoes, 'posição', 'posições') + ' com vínculo confirmado')));
}

function Recorte({ r }) {
  const f = r.filtro, partes = [f.codigo && 'título ' + f.codigo, f.categoria && 'categoria ' + f.categoria.toLowerCase(),
    f.de && 'a partir de ' + dia(f.de), f.ate && 'até ' + dia(f.ate)].filter(Boolean);
  const exibidos = r.datados.length + r.ocultos.length;
  return h(Fragment, null,
    partes.length ? h('p', { className: 'legenda' }, 'Consulta filtrada: ', partes.join(', '), '. Eventos fora do filtro não aparecem.') : null,
    r.total > exibidos ? h('p', { className: 'legenda' }, 'A consulta traz ', plural(exibidos, 'evento', 'eventos'), ' de ', inteiro(r.total),
      ' cadastrados, a partir do mais recente.') : null,
    r.descartados ? h('p', { className: 'legenda' }, plural(r.descartados, 'evento veio', 'eventos vieram'), ' sem documento oficial ou fora do formato e ',
      r.descartados === 1 ? 'não é mostrado.' : 'não são mostrados.') : null);
}

function Titulo({ ativo }) {
  const partes = [ativo.tipo, ativo.emissao && 'emissão ' + ativo.emissao, ativo.serie && 'série ' + ativo.serie].filter(Boolean).join(', ');
  return h(Fragment, null, h('span', { className: 'mono-dado' }, ativo.codigo), partes ? h('small', null, partes) : null);
}

/** Linha de proveniência do evento: o documento no Fundos.NET e o lote mensal que deu a identidade do título. */
function Fontes({ e }) {
  const d = e.documento;
  return h('ul', { className: 'peca-fontes-lista peca-evento-fontes' },
    h(Proveniencia, { rotulo: 'Documento', titulo: 'documento ' + d.documentoId + (d.pagina ? ', página ' + d.pagina : ''), origem: 'Fundos.NET',
      fonte: { url: d.url, coletadoEm: d.coletadoEm, sha256: d.sha256 } }),
    e.identidade.url && e.identidade.competencia ? h(Proveniencia, { rotulo: 'Identidade do título',
      titulo: 'informes mensais de ' + (e.ativo.tipo ?? 'títulos') + ' de ' + mes(e.identidade.competencia), origem: 'Portal de Dados Abertos da CVM',
      fonte: { url: e.identidade.url } }) : null);
}

function Revisao({ e }) {
  const acao = e.acao ? ACOES[e.acao] : ACAO_NAO_RECONHECIDA;
  return h(Situacao, { textura: acao.textura }, acao.rotulo + ', versão ' + e.versao);
}

function Evento({ e, referencia }) {
  const d = e.declaracao, natureza = d.natureza ? NATUREZAS[d.natureza] : NATUREZA_NAO_RECONHECIDA;
  return h('div', { className: 'peca-evento', role: 'listitem', 'data-evento': e.id },
    h('p', { className: 'peca-evento-cab' }, data(d.data), h('strong', null, d.rotuloDaCategoria)),
    h('p', { className: 'peca-evento-selos' }, h(Situacao, { textura: natureza.textura }, natureza.rotulo), ' ', h(Revisao, { e })),
    e.cancelado ? h('p', { className: 'peca-limite' }, 'Este registro foi cancelado. A declaração abaixo é a que foi cancelada; ela fica à vista como histórico.')
      : e.acao === 'RETIFICACAO' ? h('p', { className: 'peca-limite' }, 'Este registro foi retificado. A declaração abaixo é a da versão vigente.') : null,
    h('dl', { className: 'peca-evento-dados' },
      h('div', null, h('dt', null, 'Título afetado'), h('dd', null, h(Titulo, { ativo: e.ativo }))),
      h('div', null, h('dt', null, 'O documento se refere a'), h('dd', null, d.escopo ? ESCOPOS[d.escopo] : h(NaoDivulgado, null, 'alcance não reconhecido'))),
      d.lastro ? h('div', null, h('dt', null, 'Lastro, como o documento o identifica'),
        h('dd', { className: 'linha-fonte peca-literal', 'data-origem': 'api' }, d.lastro)) : null,
      e.ativo.cnpjEmissora ? h('div', null, h('dt', null, 'Securitizadora (registro na Receita Federal)'),
        h('dd', null, h('span', { className: 'mono-dado' }, cnpj(e.ativo.cnpjEmissora)))) : null,
      h('div', null, h('dt', null, 'Posição do fundo no informe de ', data(referencia)),
        h('dd', null, e.posicoes.map((p, i) => h(Fragment, { key: p.ordem }, i ? '; ' : null, 'ordem ' + p.ordem + ', ', h('span', { className: 'numero' }, reais(p.valorFii))))))),
    h('p', { className: 'peca-rotulo' }, e.cancelado ? 'Trecho literal do documento que sustenta o cancelamento' : 'Trecho literal do documento',
      e.documento.pagina ? ', página ' + e.documento.pagina : null),
    // Texto do documento, não da página: fica fora da regra de leitura, como as linhas de fonte.
    h('p', { className: 'linha-fonte peca-trecho', 'data-origem': 'api' }, '“' + e.trecho + '”'),
    h(Fontes, { e }));
}

function Oculto({ e }) {
  return h('div', { className: 'peca-evento', role: 'listitem', 'data-evento': e.id },
    h('p', { className: 'peca-evento-selos' }, h(Situacao, { textura: 'hachura' },
      e.motivoOculto === 'identidade-contestada' ? 'Identidade contestada: declaração oculta'
        : e.motivoOculto === 'fonte-divergente' ? 'Fonte divergente: declaração oculta' : 'Verificação não reconhecida: declaração oculta'), ' ', h(Revisao, { e })),
    h('dl', { className: 'peca-evento-dados' },
      h('div', null, h('dt', null, 'Título afetado'), h('dd', null, h(Titulo, { ativo: e.ativo })))),
    h('p', null, e.motivoOculto === 'identidade-contestada'
      ? 'A fonte da identidade do título está contestada. A data, a categoria e o trecho não são mostrados.'
      : e.motivoOculto === 'fonte-divergente'
      ? 'O documento deste evento mudou depois da coleta. A data, a categoria e o trecho ficam ocultos até nova conferência.'
      : 'A tela não reconhece a situação de verificação deste evento. A data, a categoria e o trecho não são mostrados.'),
    h(Fontes, { e }));
}

/**
 * @param {{ ticker: string, dados?: object|null, modo?: 'api'|'ausente'|'erro'|'sem-api', nivel?: 3|4 }} props `dados`
 *   é a resposta do endpoint; `modo` é o de consultar() (app/api.mjs). `nivel` é o nível dos subtítulos internos: 3
 *   quando a peça ocupa um caderno inteiro, 4 quando entra sob um h3 de outro caderno.
 */
export default function EventosCredito({ ticker, dados = null, modo, nivel = 3, ficha, radar }) {
  const r = validarEventos(dados, ticker, modo, ficha, radar);
  const intro = 'Evento é um ato ou comunicado oficial sobre um título da carteira, cadastrado com o documento que o prova.';
  if (r.estado !== 'com-dados' && r.estado !== 'sem-eventos') return h(EstadoSemDados, { estado: r.estado, textos: textosDosEventos(r), intro },
    r.estado === 'sem-informe' ? h(NotaDaFonte, { aviso: r.aviso }) : null,
    r.estado === 'sem-informe' ? h(Lacunas, { lacunas: r.lacunas }) : null);
  const H = 'h' + nivel;
  return h('div', { className: 'peca-eventos', 'data-estado': r.estado },
    h('p', { className: 'peca-intro' }, intro, ' ',
      'Os títulos são certificados de recebíveis imobiliários (CRI) e certificados de recebíveis do agronegócio (CRA). ',
      'O documento vem do Fundos.NET, o sistema em que os fundos publicam os documentos oficiais.'),
    h('p', { className: 'peca-limite' }, 'Evento é fato documental: não é classificação de risco. ',
      'Também não é o estado declarado no informe mensal do título, entregue todo mês pela securitizadora, a empresa que emite o título. ',
      'Esse estado fica no radar de crédito, que lê outra fonte.'),
    h(Quadro, { fonte: r.fonte, cobertura: r.cobertura }),
    h('p', { className: 'legenda' }, 'Só as posições com vínculo confirmado entram na busca. ',
      'Lista curta ou vazia não quer dizer que nada ocorreu: só entram documentos coletados e conferidos um a um.'),
    h(NotaDaFonte, { aviso: r.aviso }),
    r.estado === 'sem-eventos' ? h(EstadoSemDados, { estado: r.estado, textos: textosDosEventos(r) },
      r.descartados ? h('p', { className: 'legenda' }, plural(r.descartados, 'evento veio', 'eventos vieram'), ' sem documento oficial ou fora do formato e ',
        r.descartados === 1 ? 'não é mostrado.' : 'não são mostrados.') : null) : null,
    r.estado === 'com-dados' ? h(Recorte, { r }) : null,
    r.estado === 'com-dados' && r.datados.length ? h(H, null, 'Atos e comunicados, do mais recente para o mais antigo') : null,
    r.estado === 'com-dados' && r.datados.length ? h('div', { className: 'peca-eventos-lista', role: 'list' },
      r.datados.map(e => h(Evento, { key: e.id, e, referencia: r.fonte.dataReferencia }))) : null,
    r.estado === 'com-dados' && r.ocultos.length ? h(H, null, 'Eventos com declaração oculta') : null,
    r.estado === 'com-dados' && r.ocultos.length ? h('div', { className: 'peca-eventos-lista', role: 'list' },
      r.ocultos.map(e => h(Oculto, { key: e.id, e }))) : null,
    h(Lacunas, { lacunas: r.lacunas }),
    h('ul', { className: 'peca-fontes-lista' },
      h(Proveniencia, { rotulo: 'Carteira do fundo', titulo: 'informe trimestral de ' + dia(r.fonte.dataReferencia), origem: 'Portal de Dados Abertos da CVM', fonte: r.fonte })),
    h('p', { className: 'nota-rodape' }, 'A posição do fundo é a do informe trimestral, uma foto daquela data. ',
      'Evento posterior a ela não prova posição atual nem pagamento recebido pelo fundo. ',
      'Securitizadora não é devedor: sobre o devedor, a tela só reproduz o trecho do documento.'));
}
