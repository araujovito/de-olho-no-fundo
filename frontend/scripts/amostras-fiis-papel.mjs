// Exclusivo para testes de interface: valores inventados, marcados como fictícios.
// Não é fonte de investimento, não é usado pelas páginas nem pelo build de produção.
//
// Cada fundo exercita um estado diferente da tela, para o teste de navegador e o axe verem todos:
// - KNCR11: os dois informes, carteira com vários tipos, todos os CRI/CRA com código, vencimentos em parte das linhas;
// - KNSC11: só o informe mensal (sem carteira trimestral importada);
// - MXRF11: CRI/CRA sem código reconhecido e tipos variados;
// - os demais do cadastro conferido: carteira e informe mensal derivados dos modelos acima por um fator fixo por
//   fundo (números diferentes entre si, para ordenação e gráficos; continuam inventados);
// - FICT11: fundo que NÃO está no cadastro conferido do frontend (app/fundos-papel.mjs), com informe mensal de outra
//   competência e sem cota patrimonial: prova que catálogo, ficha e comparador aceitam um fundo novo servido pela
//   API sem mudança no código, e exercita "competências diferentes" e "não divulgado". CNPJ fictício de documentação.
import { FUNDOS_PAPEL } from '../app/fundos-papel.mjs';
const fakeSha = 'a'.repeat(64);
const fonte = 'https://dados.cvm.gov.br/dados/FII/DOC/INF_';
const coletadoEm = '2026-12-28T17:58:00Z';
const FUNDO_NOVO = Object.freeze({ ticker: 'FICT11', cnpjClasse: '11222333000181' });

// [tipo, valor em R$, vencimento ou null, nome do ativo ou null]: a ordem é a "do informe", de propósito fora da ordem
// de valor, para a ordenação da tela ser testada.
const CARTEIRAS = {
  KNCR11: [['CRI/CRA', 180e6, '2031-03-15'], ['CRI/CRA', 420e6, '2029-08-20'], ['CRI/CRA', 95e6, '2034-01-10'],
    ['FII', 60e6, null, 'Cotas de fundo fictício'], ['CRI/CRA', 260e6, '2030-11-05'], ['CRI/CRA', 75e6, null],
    ['LCI', 40e6, '2027-06-30'], ['CRI/CRA', 130e6, '2032-09-12'], ['CRI/CRA', 55e6, '2029-02-01'],
    ['CRI/CRA', 310e6, '2033-05-25'], ['CRI/CRA', 48e6, '2031-12-01'], ['Outros', 12e6, null, 'Ativo fictício sem classe']],
  MXRF11: [['CRI/CRA', 90e6, '2030-04-10'], ['FII', 150e6, null, 'Cotas de fundo fictício A'], ['CRI/CRA', 210e6, null],
    ['Ações', 35e6, null, 'Sociedade fictícia'], ['CRI/CRA', 64e6, '2028-10-18'], ['FII', 44e6, null, 'Cotas de fundo fictício B'],
    ['CRI/CRA', 120e6, '2032-07-07'], ['Outros', 9e6, null, 'Ativo fictício sem classe']],
  FICT11: [['CRI/CRA', 300e6, '2030-01-15'], ['CRI/CRA', 50e6, '2031-02-15'], ['CRI/CRA', 25e6, null], ['LCI', 15e6, '2027-03-01']],
};
const MENSAIS = {
  KNCR11: { patrimonioLiquido: 1685e6, valorAtivo: 1702e6, numeroCotistas: 60350, valorPatrimonialCota: 101.37 },
  KNSC11: { patrimonioLiquido: 512e6, valorAtivo: 520e6, numeroCotistas: 27470, valorPatrimonialCota: 9.12 },
  MXRF11: { patrimonioLiquido: 722e6, valorAtivo: 760e6, numeroCotistas: 163650, valorPatrimonialCota: 9.48 },
  // valorAtivo é o único número do informe mensal que o banco aceita nulo (V4): é o campo ausente desta amostra
  FICT11: { competencia: '2026-10-01', dataEntrega: '2026-11-03', patrimonioLiquido: 390e6, valorAtivo: null,
    numeroCotistas: 12040, valorPatrimonialCota: 97.5 },
};

// Fundos sem modelo próprio: fator fixo pela posição no cadastro, alternando o modelo de carteira.
const fator = ticker => 0.35 + 0.17 * FUNDOS_PAPEL.findIndex(f => f.ticker === ticker);
const SEM_CARTEIRA = 'KNSC11';
function carteira(ticker) {
  if (ticker === SEM_CARTEIRA) return [];
  if (CARTEIRAS[ticker]) return CARTEIRAS[ticker];
  const i = FUNDOS_PAPEL.findIndex(f => f.ticker === ticker);
  return CARTEIRAS[i % 2 ? 'MXRF11' : 'KNCR11'].map(([tipo, valor, ...resto]) => [tipo, Math.round(valor * fator(ticker)), ...resto]);
}
function mensalDe(ticker) {
  if (MENSAIS[ticker]) return MENSAIS[ticker];
  const k = fator(ticker);
  return { patrimonioLiquido: Math.round(1100e6 * k), valorAtivo: Math.round(1125e6 * k), numeroCotistas: Math.round(48000 * k),
    valorPatrimonialCota: Math.round(9500 * k) / 100 };
}

function ativos(ticker) {
  const semCodigo = ticker === 'MXRF11';
  return carteira(ticker).map(([tipo, valor, dataVencimento, nomeAtivo], i) => {
    const credito = tipo === 'CRI/CRA';
    return { ordem: i + 1, tipo, emissor: credito ? 'Emissor fictício ' + String.fromCharCode(65 + (i % 5)) : null,
      cnpjEmissorInformado: null, cnpjEmissor: null, emissao: credito ? String(i + 1) : null, serie: credito ? '1' : null,
      codigoAcao: null, nomeAtivo: nomeAtivo ?? null, dataVencimento,
      quantidade: valor / 1000, valor,
      codigoTitulo: credito && !semCodigo && !(ticker === 'FICT11' && i === 2) ? '26A' + String(1000000 + i * 7919).slice(0, 7) : null,
      registroCsv: i + 2 };
  });
}

function ficha(f) {
  const lista = ativos(f.ticker);
  const mensal = { competencia: '2026-11-01', versao: 1, dataEntrega: '2026-12-01', nomeInformado: 'Amostra fictícia',
    fonteUrl: fonte + 'MENSAL/DADOS/inf_mensal_fii_2026.zip', arquivoSha256: fakeSha,
    arquivosCsv: 'amostra-ficticia.csv', coletadoEm, ...mensalDe(f.ticker) };
  const trimestral = lista.length === 0 ? null : { dataReferencia: '2026-09-30', versao: 1, dataEntrega: '2026-10-01',
    posicoes: lista.length, valorTotal: lista.reduce((s, a) => s + a.valor, 0),
    fonteUrl: fonte + 'TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip',
    arquivoSha256: fakeSha, conteudoSha256: 'b'.repeat(64), arquivosCsv: 'amostra-ficticia-ativo.csv', coletadoEm };
  // Identidade no formato do contrato (docs/api-fiis-papel.md): o backend manda o campo em todo fundo do cadastro dele.
  // O fundo de fora do cadastro fica sem, para a tela ser testada nos dois casos. Só PCIP11 tem alias histórico de
  // verdade; o ISIN e as datas daqui são inventados.
  const identidade = !FUNDOS_PAPEL.some(c => c.ticker === f.ticker) ? undefined : { cnpjClasse: f.cnpjClasse,
    fonteTicker: 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=0', competenciaTriagem: '2026-11-01',
    publicoAlvoNaTriagem: 'INVESTIDORES EM GERAL', fonteTriagem: fonte + 'MENSAL/DADOS/inf_mensal_fii_2026.zip',
    ordemTriagem: 1 + FUNDOS_PAPEL.findIndex(c => c.ticker === f.ticker),
    aliases: f.ticker !== 'PCIP11' ? []
      : [{ ticker: 'CVBI11', fimExclusivo: '2025-09-24', fonteUrl: 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=0' }],
    isinNegociacaoConfirmado: f.ticker === 'PCIP11' ? 'BRFICTCTF000' : null,
    observacao: f.ticker === 'PCIP11' ? 'Amostra fictícia: observação de identidade.' : null };
  // Cotas emitidas vêm sempre, como número e como texto exato (o texto preserva as casas que o número perde).
  const cotas = (mensal.patrimonioLiquido / mensal.valorPatrimonialCota).toFixed(3);
  Object.assign(mensal, { cotasEmitidas: Number(cotas), cotasEmitidasTexto: cotas, dataInformacaoCotistas: mensal.competencia,
    cotaCoerente: true, observacao: f.ticker === 'KNCR11' ? 'Amostra fictícia: observação da base.' : null });
  return { ...f, nome: 'Amostra fictícia ' + f.ticker, ...(identidade && { identidade }), mensal, trimestral,
    lacunas: trimestral ? [] : ['SEM_INFORME_TRIMESTRAL_IMPORTADO'], ativos: lista };
}

export function amostraFiisPapel(caminho) {
  const dados = [...FUNDOS_PAPEL, FUNDO_NOVO].map(ficha);
  if (caminho === '/api/fundos/papel') return dados.map(({ ativos, ...resumo }) => resumo);
  return dados.find(f => caminho === '/api/fundos/papel/' + f.ticker) ?? null;
}
