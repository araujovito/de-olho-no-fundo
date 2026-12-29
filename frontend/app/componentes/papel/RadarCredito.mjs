// Radar documental de crédito de um FII de papel, sobre a resposta de GET /api/fundos/papel/{ticker}/radar-credito.
// Um resumo à vista (as duas datas, o aviso da API, a situação do fundo, a cobertura da ligação e três contagens de
// posições) e as tabelas recolhidas em <details>: a lista pode passar de 150 posições. Nenhuma agregação por emissor
// ou devedor; montantes do lastro ficam numa tabela à parte, ditos como da emissão, sem soma nem percentual.
// Situação é palavra em carimbo com textura (cheia, tracejada, hachura): não há cor de alerta em nenhum estado.
import { h, AvisoDaApi, EstadoSemDados, Linha, NaoDivulgado, Proporcao, Proveniencia, Situacao, TabelaPeca } from './comum.mjs';
import { Fragment } from 'react';
import { Explica } from '../../glossario.mjs';
import { dia, inteiro, mes, plural, porcento, reais } from './fontes.mjs';
import { CAMPOS_DO_LASTRO, ESTADOS_DA_CLASSE, ESTADOS_DO_LASTRO, VINCULOS, VINCULO_NAO_RECONHECIDO, textosDoRadar, validarRadar } from './radar.mjs';

const ou = (v, formatar = x => x) => v === null ? h(NaoDivulgado) : formatar(v);
const codigo = p => p.codigo ? h('span', { className: 'mono-dado' }, p.codigo) : h(NaoDivulgado, null, 'sem código');
const selo = s => h(Situacao, { textura: s.textura }, s.rotulo);

function Contagem({ titulo, nota, linhas, vazio }) {
  return h('div', null,
    h('h3', null, titulo),
    linhas.length ? h('dl', { className: 'pontilhada' }, linhas.map(l =>
      h('div', { key: l.chave ?? 'outro' }, h('dt', null, h('span', null, selo(l))), h('dd', null, inteiro(l.posicoes)))))
      : h('p', null, h(NaoDivulgado, null, vazio)),
    h('p', { className: 'legenda' }, nota));
}

function Recolhida({ resumo, nota, children }) {
  return h('details', { className: 'peca-recolhida' }, h('summary', null, resumo), nota ? h('p', { className: 'legenda' }, nota) : null, children);
}

function Lacunas({ lacunas }) {
  return lacunas.length ? h('div', { className: 'peca-lacunas' }, h('p', { className: 'peca-rotulo' }, 'Lacunas informadas pela fonte'),
    h('ul', null, lacunas.map(l => h('li', { key: l.codigo }, l.frase)))) : null;
}

/**
 * O aviso do radar é texto do backend, reproduzido como veio. A linha do site, antes dele, diz isso e explica os dois
 * termos que o aviso usa sem explicar (a regra de leitura exige a explicação na primeira vez em que o termo aparece).
 */
/**
 * De onde saiu a declaração da posição ligada: informe mensal de CRI ou de CRA. Quando o código veio da conciliação
 * revisada do fundo (o informe trimestral não imprime o código), a célula diz isso, com a página e a linha do relatório.
 */
function origemDaLigacao(p) {
  const informe = 'Informe de ' + p.informe;
  if (!p.revisada) return informe;
  const onde = [p.revisada.pagina && 'página ' + p.revisada.pagina, p.revisada.linha && 'linha ' + p.revisada.linha].filter(Boolean).join(', ');
  const texto = 'código da conciliação revisada' + (onde ? ' (' + onde + ' do relatório)' : '');
  return h(Fragment, null, informe, h('small', null, p.revisada.url ? h('a', { href: p.revisada.url, rel: 'noopener noreferrer' }, texto) : texto));
}

function NotaDaFonte({ aviso }) {
  if (!aviso) return null;
  return h(Fragment, null,
    h('p', { className: 'legenda' }, 'Aviso que acompanha os dados do radar, reproduzido como veio. Nele aparecem ',
      h(Explica, { t: 'CRI' }), ' e ', h(Explica, { t: 'exposição' }), '.'),
    h(AvisoDaApi, null, aviso));
}

/**
 * @param {{ ticker: string, dados?: object|null, modo?: 'api'|'ausente'|'erro'|'sem-api' }} props `dados` é a resposta
 *   do endpoint; `modo` é o de consultar() (app/api.mjs). Sem `modo`, dados nulos valem como 'ausente' (404).
 */
export default function RadarCredito({ ticker, dados = null, modo, ficha, conciliacao }) {
  const r = validarRadar(dados, ticker, modo, ficha, conciliacao);
  if (r.estado !== 'com-dados') return h(EstadoSemDados, { estado: r.estado, textos: textosDoRadar(r) },
    r.estado === 'sem-informe' ? h(NotaDaFonte, { aviso: r.aviso }) : null,
    r.estado === 'sem-informe' ? h(Lacunas, { lacunas: r.lacunas }) : null);
  const { fonteFii: fii, fonteCri: cri, fonteCra: cra, cobertura: c } = r;
  const algumLote = Boolean(cri || cra);
  const fontesContestadas = r.lacunas.some(l => /^FONTE_(TRIMESTRAL|CRI|CRA)_CONTESTADA$/.test(l.codigo));
  const lote = (f, sigla) => f ? ['Informes mensais de ' + sigla + ' de ', h('time', { key: 't', dateTime: f.competencia }, mes(f.competencia))]
    : h(NaoDivulgado, null, 'informes de ' + sigla + ' do mês não importados');
  return h('div', { className: 'peca-radar', 'data-estado': r.estado },
    h('p', { className: 'peca-intro' }, 'O radar cruza cada posição em certificados de recebíveis imobiliários (CRI) com a declaração do mesmo título. ',
      'Faz o mesmo com os certificados de recebíveis do agronegócio (CRA). ',
      'A declaração vem no informe mensal do título, entregue todo mês pela securitizadora, a empresa que emite o título. ',
      'Os dois lados vêm da Comissão de Valores Mobiliários (CVM).'),
    h('dl', { className: 'peca-datas' },
      h('div', null, h('dt', null, 'Carteira do fundo'),
        h('dd', null, 'Informe trimestral de ', h('time', { dateTime: fii.dataReferencia }, dia(fii.dataReferencia)), ', versão ' + fii.versao)),
      h('div', null, h('dt', null, 'Declarações dos CRI'), h('dd', null, lote(cri, 'CRI'))),
      h('div', null, h('dt', null, 'Declarações dos CRA'), h('dd', null, lote(cra, 'CRA')))),
    h('p', { className: 'peca-limite' }, algumLote
      ? ['Os documentos são do mesmo mês, mas não são uma medição simultânea. ', 'A declaração do título não é a situação de hoje.']
      : 'As declarações dos títulos desse mês não foram importadas. Sem elas o radar não cruza nada, e nenhuma posição foi conferida.'),
    fontesContestadas ? h('p', { className: 'peca-limite' }, 'Fontes contestadas: os dados arquivados são históricos. Vínculos suspensos não provam ausência de risco nem exposição atual.') : null,
    h(NotaDaFonte, { aviso: r.aviso }),
    h('div', { className: 'peca-radar-corpo' },
      h('div', { className: 'peca-conciliacao-medida' },
        h('p', { className: 'peca-rotulo' }, 'Situação do fundo'),
        h('p', null, h(Situacao, { textura: 'tracejada' }, r.situacao)),
        h('p', { className: 'peca-denominador' }, 'O radar não conclui nada sobre o fundo: nem perda, nem atraso, nem pagamento.'),
        h('p', { className: 'peca-rotulo' }, 'Cobertura da ligação'),
        // sem o lote de CRI a fonte manda fração zero: é ausência de cruzamento, não medida, e não vira número nem barra
        !algumLote ? [h('p', { key: 'n' }, h(NaoDivulgado, null, 'não medida')),
          h('p', { key: 'd', className: 'peca-denominador' }, 'Os informes de CRI e de CRA do mês não foram importados.')]
          : c.fracao === null ? h('p', null, h(NaoDivulgado, null, 'fração não calculada pela fonte'))
          : [h('p', { key: 'n', className: 'peca-numero-grande' }, porcento(c.fracao)),
            h('p', { key: 'd', className: 'peca-denominador' }, 'do valor das posições em CRI e CRA do informe trimestral tem vínculo confirmado. ',
              'É cobertura da ligação documental, não medida de risco.'),
            h(Proporcao, { key: 'b', fracao: c.fracao, ligada: 'com vínculo confirmado', resto: 'sem vínculo confirmado' })]),
      h('dl', { className: 'pontilhada peca-conciliacao-numeros' },
        h(Linha, { rotulo: 'Posições em CRI e CRA', valor: inteiro(c.posicoes) }),
        h(Linha, { rotulo: 'Posições com vínculo confirmado', valor: algumLote ? inteiro(c.ligadas) : h(NaoDivulgado, null, 'não medido') }),
        h(Linha, { rotulo: 'Valor das posições no fundo', valor: reais(c.valorCriCra) }),
        h(Linha, { rotulo: 'Valor com vínculo confirmado', valor: algumLote ? reais(c.valorLigado) : h(NaoDivulgado, null, 'não medido') }))),
    h('div', { className: 'peca-contagens' },
      h(Contagem, { titulo: 'Vínculo documental', linhas: r.porVinculo, vazio: 'nenhuma posição em CRI ou CRA no informe',
        nota: 'Contagem de posições do informe, não de títulos únicos nem de devedores.' }),
      h(Contagem, { titulo: 'Classe: o que foi declarado', linhas: r.porClasse, vazio: 'nenhuma posição com vínculo confirmado',
        nota: 'Só entre as posições com vínculo confirmado. A declaração não prova pagamento ao fundo.' }),
      h(Contagem, { titulo: 'Lastro: o que os campos trazem', linhas: r.porLastro, vazio: 'nenhuma posição com vínculo confirmado',
        nota: 'Lastro são os créditos que pagam o título. Sem sinal nos campos não significa adimplência.' })),
    h(Lacunas, { lacunas: r.lacunas }),
    r.ligadas.length ? h(Recolhida, { resumo: 'Ver as ' + plural(r.ligadas.length, 'posição com vínculo confirmado', 'posições com vínculo confirmado'),
      nota: 'Emissor informado não é devedor. O valor é o da posição do fundo no informe trimestral. '
        + 'A coluna Declaração diz de qual informe mensal ela saiu.' },
      h(TabelaPeca, { legenda: 'Posições com vínculo confirmado e o que as declarações dizem',
        colunas: [{ titulo: 'Ordem no informe' }, { titulo: 'Código' }, { titulo: 'Emissor informado' }, { titulo: 'Valor no fundo (R$)', numero: true },
          { titulo: 'Declaração' }, { titulo: 'Classe: declaração' }, { titulo: 'Lastro: campos' }],
        linhas: r.ligadas.map(p => [inteiro(p.ordem), codigo(p), ou(p.emissor), reais(p.valorFii), origemDaLigacao(p),
          selo(ESTADOS_DA_CLASSE[p.evidencia.classe.estado]), selo(ESTADOS_DO_LASTRO[p.evidencia.lastro.estado])]) })) : null,
    r.ligadas.length ? h(Recolhida, { resumo: 'Ver os montantes declarados do lastro, por emissão',
      nota: 'Montantes da emissão inteira, em reais: não são do fundo nem da posição. Não se somam, e nenhum percentual é calculado.' },
      h(TabelaPeca, { legenda: 'Montantes do lastro declarados pela emissão de cada posição ligada (valores da emissão, não do fundo)',
        colunas: [{ titulo: 'Ordem no informe' }, { titulo: 'Código' }, ...CAMPOS_DO_LASTRO.map(([, titulo]) => ({ titulo: titulo + ' (R$)', numero: true }))],
        linhas: r.ligadas.map(p => [inteiro(p.ordem), codigo(p), ...CAMPOS_DO_LASTRO.map(([chave]) => ou(p.evidencia.lastro[chave], reais))]) })) : null,
    r.semVinculo.length ? h(Recolhida, { resumo: 'Ver as ' + plural(r.semVinculo.length, 'posição sem vínculo confirmado', 'posições sem vínculo confirmado'),
      nota: 'Sobre estas posições o radar não diz nada. Sem vínculo não significa que o título não existe nem que deixou de pagar.' },
      h(TabelaPeca, { legenda: 'Posições sem vínculo confirmado e o motivo',
        colunas: [{ titulo: 'Ordem no informe' }, { titulo: 'Código' }, { titulo: 'Tipo' }, { titulo: 'Emissor informado' },
          { titulo: 'Valor no fundo (R$)', numero: true }, { titulo: 'Vínculo' }],
        linhas: r.semVinculo.map(p => [inteiro(p.ordem), codigo(p), ou(p.tipo), ou(p.emissor), reais(p.valorFii),
          selo(p.vinculo ? VINCULOS[p.vinculo] : VINCULO_NAO_RECONHECIDO)]) })) : null,
    h('ul', { className: 'peca-fontes-lista' },
      h(Proveniencia, { rotulo: 'Carteira do fundo', titulo: 'informe trimestral de ' + dia(fii.dataReferencia), origem: 'Portal de Dados Abertos da CVM', fonte: fii }),
      cri ? h(Proveniencia, { rotulo: 'Declarações dos CRI', titulo: 'informes mensais de CRI de ' + mes(cri.competencia),
        origem: 'Portal de Dados Abertos da CVM', fonte: cri }) : null,
      cra ? h(Proveniencia, { rotulo: 'Declarações dos CRA', titulo: 'informes mensais de CRA de ' + mes(cra.competencia),
        origem: 'Portal de Dados Abertos da CVM', fonte: cra }) : null),
    h('p', { className: 'nota-rodape' }, 'O radar não faz análise de devedores. ',
      'Posição fora da lista de ligadas não está confirmada como em dia.'));
}
