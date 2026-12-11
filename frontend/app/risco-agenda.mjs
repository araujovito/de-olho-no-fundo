const dataIso = /^\d{4}-\d{2}-\d{2}$/;

function dataValida(data) {
  if (typeof data !== 'string' || !dataIso.test(data)) return false;
  const d = new Date(data + 'T00:00:00Z');
  return Number.isFinite(d.getTime()) && d.toISOString().slice(0, 10) === data;
}

export function hojeEmBrasilia(agora = new Date()) {
  const campos = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo',
    year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(agora);
  const p = Object.fromEntries(campos.map(x => [x.type, x.value]));
  return [p.year, p.month, p.day].join('-');
}

/** Janela inclusiva: hoje até D+90. Passar da data não muda o estado contratual do evento. */
export function agenda90(eventos, referencia) {
  if (!dataValida(referencia)) throw new TypeError('Referência inválida');
  const fim = new Date(referencia + 'T00:00:00Z');
  fim.setUTCDate(fim.getUTCDate() + 90);
  const ate = fim.toISOString().slice(0, 10);
  const comData = eventos.filter(e => dataValida(e.data)).sort((a, b) => a.data.localeCompare(b.data));
  return {
    ate,
    naJanela: comData.filter(e => e.data >= referencia && e.data <= ate),
    // Uma data passada sem atualização continua com o texto de origem, não muda para atraso ou inadimplência.
    datasPassadas: comData.filter(e => e.data < referencia),
    semData: eventos.filter(e => !dataValida(e.data)),
  };
}

const ata = 'https://ecoagro.agr.br/public/storage/Arquivo/1793305603AGTCRA_CRA%20Nativa%20185%C2%AA%20Emiss%C3%A3o_Delibera%C3%A7%C3%A3o.pdf#page=2';
const demonstracoes = 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=23';
const termoAgrivale = 'https://ecoagro.agr.br/public/storage/Arquivo/1668690762CRA%20Agrivale%20-%20Termo%20de%20Securitiza%C3%A7%C3%A3o%286524749.12%29_compressed.pdf#page=71';
const cartaNovembro = 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?cvm=true&id=1407698#page=11';
const informeCra = 'https://dados.cvm.gov.br/dataset/securit-doc-inf_mensal_cra/resource/81591e13-aa53-43d4-a83a-1480a5f06666';
const agrivale = { nome: 'Agrivale', codigo: 'CRA02200BKP' };
const fonteTermoAgrivale = { titulo: 'Termo do CRA, Anexo II, p. 71', url: termoAgrivale };
export const eventosPiloto = [{
  id: 'nativa-cra022008c4-vencimento-informado',
  nome: 'Nativa Agrícola (GO)',
  codigo: 'CRA022008C4',
  data: '2026-12-30',
  rotulo: 'Vencimento informado no documento; cronograma vigente não confirmado',
  contexto: 'As demonstrações de junho identificam o título e a data. A carta de outubro separa Nativa (GO) de Nativa MT, sem mostrar os códigos. Não atribuímos este evento à linha de Mato Grosso.',
  fontes: [
    { titulo: 'Demonstrações do RURA11 de junho, p. 23', url: demonstracoes },
    { titulo: 'Cadastro da emissão, Ecoagro', url: 'https://ecoagro.agr.br/emissoes-integra/354' },
    { titulo: 'Carta de outubro, p. 11', url: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1385016#page=11' },
  ],
}, {
  id: 'nativa-cra022008c4-renegociacao',
  nome: 'Nativa Agrícola (GO)',
  codigo: 'CRA022008C4',
  data: null,
  rotulo: 'Renegociação condicionada; nova data de pagamento não confirmada',
  contexto: 'A ata de 29/10 registra pagamento parcial da parcela de 30/06 do CDCA. A deliberação de não acelerar e renegociar dependia de um memorando até 16/11. Não há confirmação, nas fontes do piloto, de memorando assinado ou novo calendário de pagamentos.',
  fontes: [{ titulo: 'Ata de 29/10/2026, Ecoagro, pp. 2–3', url: ata }],
}, {
  ...agrivale,
  id: 'agrivale-cra02200bkp-amortizacao-prevista',
  data: '2026-12-29',
  rotulo: 'Juros e amortização de 50% do saldo nominal, previstos no contrato',
  contexto: 'Os R$ 9,2 mi da carta de novembro são o valor da posição do fundo. Os 50% não se aplicam a esse valor. Não há confirmação de pagamento.',
  fontes: [
    fonteTermoAgrivale,
    { titulo: 'Carta de novembro do RURA11, p. 11', url: cartaNovembro },
    { titulo: 'Demonstrações do RURA11 de junho, p. 23', url: demonstracoes },
  ],
}, {
  ...agrivale,
  id: 'agrivale-cra02200bkp-vencimento-final',
  data: '2027-06-29',
  rotulo: 'Vencimento final contratual',
  contexto: 'O termo prevê juros e pagamento do saldo nominal restante. Não é a mesma parcela de dezembro.',
  fontes: [fonteTermoAgrivale, { titulo: 'Demonstrações do RURA11 de junho, p. 23', url: demonstracoes }],
}, {
  ...agrivale,
  id: 'agrivale-cra02200bkp-repasse-julho',
  data: '2026-07-14',
  rotulo: 'Data prevista para repasse; amortização informada no mês',
  contexto: 'Os juros de junho foram pagos e a amortização foi adiada. O informe à Comissão de Valores Mobiliários (CVM) registra R$ 4,52 mi de principal pagos em julho, somando toda a série. O relatório da Eco classifica o lançamento de 14/07 como remuneração. As fontes não identificam quanto o RURA11 recebeu.',
  fontes: [
    { titulo: 'Ata de 30/06, pp. 2–3', url: 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1239601#page=2' },
    { titulo: 'Informe de julho, fluxo da emissão na CVM', url: informeCra },
    { titulo: 'Relatório da Eco, setembro de 2026', url: 'https://ecoagro.agr.br/public/storage/Arquivo/1793383149208%C2%AA%20Emiss%C3%A3o_S%C3%A9ries1_1_Agrivale_Setembro_2026-Relatorio%20Mensal.pdf' },
  ],
}];
