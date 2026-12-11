import { DACALDA_CARTA_NOVEMBRO } from './rura-cartas.mjs';
import { eventosPiloto } from './risco-agenda.mjs';

export const CORTE_RADAR = '2026-12-11';
const fonteLot = { titulo: 'Ata da Opea de 09/12, pp. 1–2', url: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1406158#page=2' };
const agrivale = eventosPiloto.find(e => e.id === 'agrivale-cra02200bkp-amortizacao-prevista');
const encerramentoDacalda = DACALDA_CARTA_NOVEMBRO;

// O radar guarda estados documentais fixos. A passagem do tempo muda só o rótulo do prazo, nunca a situação do título.
export const radarCredito = Object.freeze([
  {
    id: 'lot', nome: 'José Domingos Lot', codigo: 'CRA023006BT',
    estado: 'repasse-nao-confirmado', rotulo: 'Repasse não confirmado',
    evento: 'A parcela de novembro não foi paga no prazo. Em 09/12, os credores decidiram não antecipar o vencimento e deram novo prazo.',
    prazos: [
      { data: '2026-12-11', rotulo: 'Prazo prorrogado para o devedor pagar' },
      { data: '2026-12-15', rotulo: 'Repasse previsto aos titulares' },
    ],
    fontes: [fonteLot],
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
