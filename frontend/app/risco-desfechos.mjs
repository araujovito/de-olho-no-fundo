import { DESFECHO_LOT } from './risco-lot.mjs';

// Recorte documental. Datas são dias de Brasília, sem precisão de horário inventada.
const fnet = 'https://fnet.bmfbovespa.com.br/fnet/publico/';
const pdf = (id, pagina, rotulo) => ({
  url: fnet + 'exibirDocumento?cvm=true&id=' + id + '#page=' + pagina,
  rotulo,
});
const primeiraLeitura = (data, meio, retrospectiva = false) => ({ data, meio, retrospectiva });
const avisoLot = pdf(1397570, 1, 'Fato relevante da Opea, p. 1');
const desfechoLot = { url: DESFECHO_LOT.fonte, rotulo: 'Fato relevante da Opea de 16/12, p. 1' };
const ataLot = pdf(1406158, 2, 'Ata da Opea, pp. 1–2');
const avisoDacalda = pdf(1390449, 1, 'Fato relevante da Opea, p. 1');
const cartaDacalda = pdf(1407698, 4, 'Carta de novembro do RURA11, p. 4');
const ataAgrivale = pdf(1239601, 2, 'Ata da Eco, pp. 2–3');
const informeAgrivale = {
  url: 'https://dados.cvm.gov.br/dataset/securit-doc-inf_mensal_cra/resource/81591e13-aa53-43d4-a83a-1480a5f06666',
  rotulo: 'Registro mensal da emissão (julho de 2026)',
};
const contratoAgrivale = {
  url: 'https://ecoagro.agr.br/public/storage/Arquivo/1668690762CRA%20Agrivale%20-%20Termo%20de%20Securitiza%C3%A7%C3%A3o%286524749.12%29_compressed.pdf#page=71',
  rotulo: 'Termo da Eco, Anexo II, p. 71',
};

export const historicoDesfechos = [
  {
    id: 'lot', nome: 'Lot', codigo: DESFECHO_LOT.codigo,
    situacao: 'A Opea confirmou que o repasse de 15/12 não foi realizado',
    limite: DESFECHO_LOT.limite,
    eventos: [
      {
        id: 'lot-parcela-cra-novembro', titulo: 'Parcela do título não paga no prazo',
        ambito: 'Repasse aos titulares', tipo: 'nao-pagamento', parcelaId: DESFECHO_LOT.parcelaId,
        dataFato: '2026-11-27', dataDocumento: '2026-11-30',
        registro: primeiraLeitura('2026-12-08', 'Registro da pesquisa'),
        fonte: avisoLot,
      }, {
        id: 'lot-deliberacao-dezembro', titulo: 'Credores decidiram não antecipar o vencimento',
        ambito: 'Deliberação', tipo: 'deliberacao',
        dataFato: '2026-12-09', dataDocumento: '2026-12-09',
        registro: primeiraLeitura('2026-12-10', 'Registro da pesquisa'),
        fonte: ataLot,
      }, {
        id: 'lot-prazo-devedor', titulo: 'Prazo prorrogado para o devedor pagar',
        ambito: 'Devedor à securitizadora', tipo: 'previsto', prazo: '2026-12-11',
        dataDocumento: '2026-12-09', fonte: ataLot,
      }, {
        id: 'lot-prazo-titulares', titulo: 'Repasse previsto aos titulares do título',
        ambito: 'Repasse aos titulares', tipo: 'previsto', prazo: '2026-12-15',
        dataDocumento: '2026-12-09', fonte: ataLot,
      }, {
        id: 'lot-devedor-nao-pagou-prorrogacao', titulo: 'Devedor não pagou juros e amortização da CPR-F até o novo prazo',
        ambito: 'Devedor à securitizadora', tipo: 'nao-pagamento', parcelaId: DESFECHO_LOT.parcelaId,
        dataFato: DESFECHO_LOT.devedorNaoPagouEm, dataDocumento: DESFECHO_LOT.dataDocumento,
        registro: primeiraLeitura(DESFECHO_LOT.dataRegistro, 'Conferência do fato relevante'),
        fonte: desfechoLot,
      }, {
        id: 'lot-repasse-nao-realizado', titulo: 'Securitizadora não repassou juros e amortização aos titulares',
        ambito: 'Repasse aos titulares', tipo: 'nao-pagamento', parcelaId: DESFECHO_LOT.parcelaId,
        dataFato: DESFECHO_LOT.repasseNaoRealizadoEm, dataDocumento: DESFECHO_LOT.dataDocumento,
        registro: primeiraLeitura(DESFECHO_LOT.dataRegistro, 'Conferência do fato relevante'),
        fonte: desfechoLot,
      },
    ],
  }, {
    id: 'dacalda', nome: 'Dacalda', codigo: 'CRA02200AYH',
    situacao: 'Recebimento integral confirmado pela gestora',
    limite: 'O anúncio de resgate não era prova de liquidação. A gestora confirmou o recebimento, mas não informou o dia nem o valor exatos.',
    eventos: [
      {
        id: 'dacalda-juros-cra-novembro', titulo: 'Juros do título não foram pagos',
        ambito: 'Repasse aos titulares', tipo: 'nao-pagamento',
        dataFato: '2026-11-19', dataDivulgacao: '2026-11-23',
        registro: primeiraLeitura('2026-12-06', 'Registro da pesquisa'),
        fonte: avisoDacalda,
      }, {
        id: 'dacalda-resgate-anunciado', titulo: 'Resgate antecipado anunciado',
        ambito: 'Repasse aos titulares', tipo: 'previsto',
        prazo: '2026-11-24', dataDivulgacao: '2026-11-23',
        registro: primeiraLeitura('2026-12-06', 'Registro da pesquisa'),
        fonte: avisoDacalda,
      }, {
        id: 'dacalda-recebimento-fundo', titulo: 'Gestora confirmou o recebimento integral',
        ambito: 'Crédito ao fundo', tipo: 'recebimento-confirmado',
        dataDivulgacao: '2026-12-10',
        registro: primeiraLeitura('2026-12-11', 'Registro da pesquisa'),
        fonte: cartaDacalda,
      },
    ],
  }, {
    id: 'agrivale', nome: 'Agrivale', codigo: 'CRA02200BKP',
    situacao: 'Amortização de dezembro prevista; sem recebimento confirmado',
    limite: 'O pagamento registrado em julho é da série inteira. Não informa quanto o fundo recebeu nem confirma a parcela de dezembro.',
    eventos: [
      {
        id: 'agrivale-parcela-cra-junho', titulo: 'Em junho, os juros foram pagos e o principal foi adiado',
        ambito: 'Parcela da emissão', tipo: 'deliberacao', dataFato: '2026-06-30',
        dataDocumento: '2026-06-30', dataDivulgacao: '2026-07-03',
        registro: primeiraLeitura('2026-12-08', 'Dossiê do projeto', true),
        fonte: ataAgrivale,
      }, {
        id: 'agrivale-fluxo-julho', titulo: 'Informe de julho registra juros e amortização da série',
        ambito: 'Fluxo da emissão, sem valor individual do fundo', tipo: 'fluxo-da-emissao',
        competenciaFato: '2026-07',
        registro: primeiraLeitura('2026-12-11', 'Conferência do informe no projeto', true),
        fonte: informeAgrivale,
      }, {
        id: 'agrivale-prazo-dezembro', titulo: 'Juros e amortização contratual de dezembro',
        ambito: 'Parcela da emissão', tipo: 'previsto', prazo: '2026-12-29',
        registro: primeiraLeitura('2026-12-11', 'Agenda do projeto'),
        fonte: contratoAgrivale,
      },
    ],
  },
];

function leituraIso(data) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(data ?? '')) return null;
  const instante = new Date(data + 'T00:00:00Z');
  return Number.isFinite(+instante) && instante.toISOString().slice(0, 10) === data ? +instante : null;
}

const DIA = 86400000;
const ausente = () => ({ atrasoCapturaDias: null, diferencaCartaDias: null });

function documento(fonte) {
  if (typeof fonte?.documentoId !== 'string' || !/^[a-z0-9][a-z0-9:._-]{2,127}$/i.test(fonte.documentoId)) return null;
  let url;
  try { url = new URL(fonte.url); } catch { return null; }
  if (url.protocol !== 'https:' || url.username || url.password) return null;
  // Link de download, visualizador e páginas do mesmo PDF do Fundos.NET
  // não são provas independentes. O identificador editorial também une revisões e espelhos.
  const fundosNet = url.hostname === 'fnet.bmfbovespa.com.br' &&
    /^\/fnet\/publico\/(?:exibir|download)Documento$/i.test(url.pathname);
  const id = fundosNet ? url.searchParams.get('id') : null;
  if (fundosNet && !/^\d+$/.test(id ?? '')) return null;
  url.hash = '';
  url.searchParams.sort();
  return {
    id: fonte.documentoId.toLowerCase(),
    chave: fundosNet ? 'fundos.net:' + id.replace(/^0+(?=\d)/, '') : url.href,
    url,
  };
}

const mesmoDocumento = (a, b) => a.id === b.id || a.chave === b.chave;
const provaDoProjeto = ({ url }) => url.hostname === 'github.com' &&
  /^\/araujovito\/de-olho-no-fundo\/(?:commit\/[0-9a-f]{40}\/?$|blob\/[0-9a-f]{40}\/[^/])/i.test(url.pathname);

/**
 * Mede duas diferenças documentais em dias civis, não previsões.
 * O editor deve conferir a primeira publicação, o conteúdo e a data do registro
 * na evidência referenciada; o código só valida o contrato e a cronologia.
 */
export function medirDesfecho(caso, evento, carta = caso.cartaParaComparacao) {
  const { registro } = evento;
  if (!caso.codigo || !evento.id || !evento.tipo || !evento.ambito ||
    evento.tipo === 'previsto' || typeof registro?.meio !== 'string' ||
    !registro.meio.trim() || registro.retrospectiva !== false) return ausente();
  const fonte = documento(evento.fonte);
  const prova = documento(registro.evidencia);
  const publicado = leituraIso(evento.dataDivulgacao);
  const capturado = leituraIso(registro.data);
  const fato = leituraIso(evento.dataFato);
  if (!fonte || !prova || !provaDoProjeto(prova) || mesmoDocumento(fonte, prova) ||
    publicado === null || capturado === null || capturado < publicado ||
    (evento.dataFato != null && (fato === null || publicado < fato))) return ausente();

  const atrasoCapturaDias = (capturado - publicado) / DIA;
  const fonteCarta = documento(carta?.fonte);
  const dataCarta = leituraIso(carta?.dataDivulgacao);
  if (carta?.codigo !== caso.codigo || carta?.eventoId !== evento.id ||
    carta?.tipo !== evento.tipo || carta?.ambito !== evento.ambito ||
    !fonteCarta || mesmoDocumento(fonte, fonteCarta) || mesmoDocumento(prova, fonteCarta) ||
    dataCarta === null || (fato !== null && dataCarta < fato)) {
    return { atrasoCapturaDias, diferencaCartaDias: null };
  }
  return { atrasoCapturaDias, diferencaCartaDias: (dataCarta - capturado) / DIA };
}
