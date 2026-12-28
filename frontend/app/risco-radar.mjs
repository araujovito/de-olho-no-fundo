import { DESFECHO_LOT } from './risco-lot.mjs';
import { DACALDA_CARTA_NOVEMBRO } from './rura-cartas.mjs';
import { eventosPiloto } from './risco-agenda.mjs';

export const CORTE_RADAR = DESFECHO_LOT.dataRegistro;
const fonteLot = { titulo: 'Ata da Opea de 09/12, pp. 1–2', url: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1406158#page=2' };
const agrivale = eventosPiloto.find(e => e.id === 'agrivale-cra02200bkp-amortizacao-prevista');
const encerramentoDacalda = DACALDA_CARTA_NOVEMBRO;

// O radar guarda estados documentais fixos. A passagem do tempo muda só o rótulo do prazo, nunca a situação do título.
export const radarCredito = Object.freeze([
  {
    id: 'lot', nome: 'José Domingos Lot', codigo: DESFECHO_LOT.codigo,
    estado: 'repasse-nao-realizado', rotulo: 'Repasse de 15/12 não realizado',
    evento: 'A Opea confirmou que o devedor não pagou juros e amortização da CPR-F até 11/12. Por insuficiência de recursos, não houve repasse de juros e amortização do CRA aos titulares em 15/12.',
    limite: DESFECHO_LOT.limite,
    prazos: [],
    fontes: [{ titulo: 'Fato relevante da Opea de 16/12, p. 1', url: DESFECHO_LOT.fonte }, fonteLot],
  }, {
    id: 'agrivale', nome: agrivale.nome, codigo: agrivale.codigo,
    estado: 'previsto', rotulo: 'Amortização prevista',
    evento: 'O contrato prevê juros e amortização de 50% do saldo nominal. Isso não significa receber metade do valor da posição.',
    prazos: [{ data: agrivale.data, rotulo: 'Juros e amortização contratual' }],
    fontes: agrivale.fontes,
  }, {
    id: 'dacalda', nome: 'Dacalda', codigo: 'CRA02200AYH',
    estado: 'recebimento-confirmado', rotulo: 'Recebimento confirmado pela gestora',
    evento: encerramentoDacalda.texto,
    limite: encerramentoDacalda.limite,
    prazos: [],
    fontes: [
      { titulo: 'Carta de novembro, p. 4', url: encerramentoDacalda.fonte },
      { titulo: 'Demonstrações de junho, p. 23', url: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=23' },
    ],
  },
]);

export function comPrazosNoRadar(corte, casos = radarCredito) {
  return casos.map(c => ({
    ...c,
    prazos: c.prazos.map(p => ({ ...p, passou: p.data < corte })),
  }));
}
