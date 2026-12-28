// Exclusivo para testes de interface: valores inventados, marcados como fictícios.
// Não é fonte de investimento, não é usado pelas páginas nem pelo build de produção.
import { FUNDOS_PAPEL } from '../app/fundos-papel.mjs';
const fakeSha = 'a'.repeat(64);
const fonte = 'https://dados.cvm.gov.br/dados/FII/DOC/INF_';
function ficha(f) {
  const ausente = f.ticker === 'KNSC11';
  const semCodigo = f.ticker === 'MXRF11';
  const mensal = { competencia:'2026-11-01', versao:1, dataEntrega:'2026-12-01', nomeInformado:'Amostra fictícia',
    patrimonioLiquido:1230000000, valorAtivo:1240000000, numeroCotistas:2000, valorPatrimonialCota:100,
    fonteUrl:fonte+'MENSAL/DADOS/inf_mensal_fii_2026.zip', arquivoSha256:fakeSha,
    arquivosCsv:'amostra-ficticia.csv', coletadoEm:'2026-12-28T17:58:00Z' };
  const trimestral = ausente ? null : { dataReferencia:'2026-09-30', versao:1, dataEntrega:'2026-10-01',
    posicoes:1, valorTotal:10000, fonteUrl:fonte+'TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip',
    arquivoSha256:fakeSha, arquivosCsv:'amostra-ficticia-ativo.csv', coletadoEm:'2026-12-28T17:58:00Z' };
  return {...f,nome:'Amostra fictícia '+f.ticker,mensal,trimestral,
    lacunas:ausente ? ['SEM_INFORME_TRIMESTRAL_IMPORTADO'] : [],
    ativos:ausente ? [] : [{ordem:1,tipo:'CRI/CRA',emissor:'Emissor fictício',codigoTitulo:semCodigo?null:'26A1234567',
      quantidade:10,valor:10000,registroCsv:2}]};
}
export function amostraFiisPapel(caminho) {
  const dados = FUNDOS_PAPEL.map(ficha);
  if (caminho === '/api/fundos/papel') return dados.map(({ativos,...resumo})=>resumo);
  return dados.find(f => caminho === '/api/fundos/papel/'+f.ticker) ?? null;
}
