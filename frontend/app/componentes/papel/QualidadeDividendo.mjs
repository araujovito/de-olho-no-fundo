// Qualidade do dividendo de um FII de papel: resultado contábil, caixa e provento declarado por competência, em reais
// por cota, cada número com a sua fonte. Não há preço de bolsa, rendimento percentual, razão entre as medidas nem
// projeção. Sem dados (a situação de hoje em todos os fundos), a peça diz que o acompanhamento ainda não existe.
import { h, Descartados, EstadoSemDados, FontesLidas, LinkFonte, NaoDivulgado } from './comum.mjs';
import { dia, mes, plural, reaisPorCota } from './fontes.mjs';
import { MEDIDAS, serieGeradoDistribuido, textosDoDividendo, validarDividendo } from './dividendo.mjs';
import { PecasGeradoDistribuido } from '../../graficos/papel/PecasGeradoDistribuido.mjs';

function Tabela({ competencias }) {
  const legenda = 'Resultado contábil, caixa e provento declarado por competência, em reais por cota';
  return h('div', { className: 'table-wrap', tabIndex: 0, role: 'region', 'aria-label': legenda },
    h('table', { className: 'densa peca-dividendo-tabela' },
      h('caption', null, legenda),
      h('thead', null, h('tr', null,
        h('th', { scope: 'col', className: 'fixa' }, 'Competência'),
        MEDIDAS.map(([chave, rotulo]) => h('th', { key: chave, scope: 'col', className: 'numero' }, rotulo)),
        h('th', { scope: 'col' }, 'Fonte de cada número'))),
      h('tbody', null, competencias.map(c => h('tr', { key: c.competencia },
        h('th', { scope: 'row', className: 'fixa' }, h('time', { dateTime: c.competencia }, mes(c.competencia))),
        MEDIDAS.map(([chave]) => h('td', { key: chave, className: 'numero' }, c[chave] ? reaisPorCota(c[chave].valor) : h(NaoDivulgado))),
        h('td', { className: 'peca-fontes-celula' }, h('ul', null, MEDIDAS.filter(([chave]) => c[chave]).map(([chave, rotulo]) =>
          h('li', { key: chave }, h(LinkFonte, { fonte: c[chave].fonte, rotulo })))))))))); 
}

/** @param {{ ticker: string, dados?: object|null }} props formato de `dados` em docs/fundos-papel-pecas.md */
export default function QualidadeDividendo({ ticker, dados = null }) {
  const r = validarDividendo(dados, ticker);
  if (r.estado !== 'com-dados') return h(EstadoSemDados, { estado: r.estado, textos: textosDoDividendo(r) },
    r.estado === 'vazio-conferido' ? h(FontesLidas, r) : null,
    r.estado === 'vazio-conferido' ? h(Descartados, { descartados: r.descartados, item: ['competência', 'competências'], feminino: true }) : null);
  const serie = serieGeradoDistribuido(r.competencias);
  return h('div', { className: 'peca-dividendo', 'data-estado': r.estado },
    h('p', null, plural(r.competencias.length, 'competência', 'competências'), ' com número e fonte, nas fontes lidas até ',
      h('time', { dateTime: r.lidoAte }, dia(r.lidoAte)), '. Competência é o mês a que o número se refere. ',
      'Os valores estão em reais por cota, como publicados.'),
    h('p', { className: 'legenda' }, 'Resultado contábil, caixa gerado e provento declarado são medidas diferentes e não se somam. ',
      'Provento declarado é o valor que o fundo anunciou distribuir por cota. ',
      'Nenhuma delas é preço de bolsa, rendimento percentual ou previsão.'),
    serie.length ? h(PecasGeradoDistribuido, { serie }) : null,
    h('h3', null, 'Os números e as fontes'),
    h(Tabela, { competencias: r.competencias }),
    h(Descartados, { descartados: r.descartados, item: ['competência', 'competências'], feminino: true }),
    h(FontesLidas, r),
    h('p', { className: 'nota-rodape' }, 'Competência sem um dos números aparece como não divulgado, nunca como zero. ',
      'Nenhuma razão entre resultado e provento é calculada aqui.'));
}
