// Transcrição da DRE consolidada, p. 20 impressa, DFP 2024 v1 da Aegea.
// A v1 consta no catálogo CVM, mas suas contas não estão no CSV da coleta.
// Conferida no XML oficial da v1 e na nota 5 da v3.
const fonte = {
  documento: 145563,
  versao: 1,
  recebidoEm: '2025-03-19',
  dataBaseDocumento: '2024-12-31',
  inicio: '2024-01-01',
  fim: '2024-12-31',
  escopo: 'consolidado',
  ordemExercicio: 'ÚLTIMO',
  href: 'https://www.rad.cvm.gov.br/ENET/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento=145563',
  pagina: 20,
};

export const primeiraDfpAegea = Object.fromEntries([
  ['lucroConsolidado', '3.11', 2048870],
  ['atribuidoControladores', '3.11.01', 483199],
  ['atribuidoNaoControladores', '3.11.02', 1565671],
].map(([chave, conta, milReais]) => [chave, { ...fonte, conta, valor: milReais / 1000 }]));
