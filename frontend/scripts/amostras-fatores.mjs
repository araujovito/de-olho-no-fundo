// Respostas sintéticas para a prévia e o CI. Não são uma coleta nem entram no site publicado.
function fonte(nome, pagina, licenca, url) { return [{ nome, pagina }, { nome: licenca, url }]; }
const noaa = fonte('NOAA CPC', 'https://www.cpc.ncep.noaa.gov/products/analysis_monitoring/enso/roni/',
  'Domínio público', 'https://www.weather.gov/disclaimer');
const banco = fonte('Banco Mundial', 'https://www.worldbank.org/en/research/commodity-markets',
  'CC BY 4.0', 'https://creativecommons.org/licenses/by/4.0/');
const anp = fonte('ANP', 'https://www.gov.br/anp/pt-br/centrais-de-conteudo/dados-abertos/serie-historica-de-precos-de-combustiveis',
  'Dados abertos federais', 'https://www.planalto.gov.br/ccivil_03/_ato2015-2018/2016/decreto/d8777.htm');
const conab = fonte('Conab', 'https://portaldeinformacoes.conab.gov.br/download-arquivos.html',
  'CC BY-ND 3.0', 'https://creativecommons.org/licenses/by-nd/3.0/deed.pt_BR');
const aviso = 'Amostra sintética, sem efeito medido no devedor.';
const infos = [
  ['enso-roni', 'Índice relativo de El Niño e La Niña', '°C', noaa, [0.2, 0.4]],
  ['pink-ureia', 'Ureia', 'US$/t', banco, [400, 390]],
  ['pink-dap', 'DAP (fosfato diamônico)', 'US$/t', banco, [710, 740]],
  ['pink-brent', 'Petróleo Brent', 'US$/barril', banco, [100, 95]],
  ['anp-diesel-s10', 'Diesel S10', 'R$/litro', anp, []],
  ['conab-producao', 'Produção de grãos', 'mil t', conab, []],
];
const porCodigo = new Map(infos.map(([codigo, nome, unidade, [fonte, licenca], valores]) => {
  const pontos = valores.map((valor, i) => ({ valor, referencia: '2026-' + (10 + i) + '-01',
    periodo: codigo === 'enso-roni' ? ['ASO 2026', 'SON 2026'][i] : '2026M' + (10 + i),
    recorte: '', rotulo: codigo === 'enso-roni' ? 'Neutro' : null, observacoes: null, versao: i + 1,
    documento: { url: fonte.pagina, coletadoEm: '2026-12-01T00:00:00Z', sha256: '0'.repeat(64), licenca: licenca.nome } }));
  const ultimo = pontos.at(-1);
  return [codigo, { aviso, serie: { codigo, nome, unidade, fonte, licenca, pontos: pontos.length,
    ultimaReferencia: ultimo?.referencia ?? null, ultimoPeriodo: ultimo?.periodo ?? null }, pontos }];
}));
export function amostraFatores(caminho) {
  if (caminho === '/api/fatores') return { aviso, series: [...porCodigo.values()].map(r => r.serie),
    lacunas: [{ assunto: 'Safra mais recente', motivo: 'Recorte sem observação na amostra.' }] };
  return porCodigo.get(caminho.slice('/api/fatores/'.length)) ?? null;
}
