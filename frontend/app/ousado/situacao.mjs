// Linguagem de selos de situação de crédito (docs/design/direcoes-2026-12.md, "Rodada 2"). Três níveis, cada um com
// palavra e forma, nunca só cor; a cor de destaque (uma só) marca o que pede atenção, o resto é neutro:
//   - "alerta": um fato de crédito que um documento afirma (inadimplência documentada, execução informada; no dossiê
//     por devedor que vem aí: em atraso, vencimento antecipado). Fundo claro de destaque, quadrado cheio.
//   - "acompanhar": um processo em curso que o documento descreve (reestruturação, renegociação, recuperação pela
//     garantia, pagamentos retomados, liquidação não confirmada). Borda de destaque, quadrado vazado.
//   - "registro": um registro contábil ou de calendário (provisão na DF, vencimento informado). Borda neutra.
// Modificador "provavel": a ligação do registro ao devedor não é confirmada pelo documento (borda tracejada e a
// palavra "vínculo provável" no texto). Todo selo leva a fonte (documento, data-base e página) no nome do link.
//
// Regras: o selo diz o que o documento informa, com a data; não é nota de risco nem previsão; exposição não é perda.
import { casos, situacoes, relatorios } from '../risco.mjs';
import { NOTA_21, DF_JUNHO } from '../abertura.mjs';
import { linkPagina } from '../devedores.mjs';
import { competencia } from '../componentes/formato.mjs';

export const NIVEIS = Object.freeze({ alerta: 'alerta', acompanhar: 'acompanhar', registro: 'registro' });

export const NIVEL_DO_CASO = Object.freeze({ execucao: 'alerta', pagamentos: 'acompanhar', encerrado: 'registro', reestruturacao: 'acompanhar', garantia: 'acompanhar' });

/**
 * Caso das cartas (risco.mjs) → chave do devedor no Relatório Gerencial de 10/2026. Tabela explícita, conferida pelos
 * valores impressos: "Operação Consentini" são as cotas de Fiagro de R$ 50,2 mi + R$ 11,8 mi, que somam os R$ 62,0 mi
 * da linha "Fiagro Consentini"; os outros quatro têm o mesmo nome nas duas fontes.
 */
export const CHAVE_DO_CASO = Object.freeze({
  leal: 'leal', dacalda: 'dacalda', 'portal-agro': 'portalagro', consentini: 'fiagroconsentini', lot: 'josedomingoslot',
});

/** Selos de cada devedor, por chave: casos das cartas e provisões da nota 21 da DF de 30/06/2026. */
export function selosPorDevedor() {
  const mapa = new Map();
  const add = (chave, selo) => mapa.set(chave, [...(mapa.get(chave) ?? []), selo]);
  for (const c of casos) {
    const chave = CHAVE_DO_CASO[c.id];
    if (!chave) continue;
    const ultimo = c.fatos[c.fatos.length - 1];
    add(chave, { nivel: NIVEL_DO_CASO[c.situacao] ?? 'acompanhar', texto: situacoes[c.situacao], quando: competencia(ultimo.mes),
      href: ultimo.fonte, fonte: `carta do Relatório Gerencial de ${competencia(ultimo.mes)} (Fundos.NET, documento ${relatorios[ultimo.mes]}), página 4`,
      detalhe: ultimo.texto });
  }
  for (const n of NOTA_21) {
    add(n.chave, { nivel: 'registro', texto: 'Provisão na DF', quando: '06/2026', provavel: n.vinculo === 'provavel',
      href: linkPagina({ documentoId: DF_JUNHO.documentoId, pagina: DF_JUNHO.paginaNota21 }),
      fonte: `nota ${n.item} da DF de 30/06/2026 (Fundos.NET, documento ${DF_JUNHO.documentoId}), página ${DF_JUNHO.paginaNota21}`,
      detalhe: n.comoLiga });
  }
  return mapa;
}

/** Nome acessível do selo: começa pelo texto visível (WCAG 2.5.3), depois de onde vem. */
export function rotuloDoSelo(s) {
  return `${s.texto}${s.provavel ? ' · vínculo provável' : ''} ${s.quando}: abrir a ${s.fonte}`;
}
