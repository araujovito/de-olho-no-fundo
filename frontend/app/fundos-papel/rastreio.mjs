// Acervo editorial de exemplos documentais históricos, conferidos manualmente.
// Não cruza o CDA vigente, não é cadastro geral de devedores nem uma consulta automática de eventos.
const FUNDO = Object.freeze({ ticker: 'KNCR11', cnpjClasse: '16706958000132' });
const df = 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1329253';
const rg = 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1345792';
const fonte = (titulo, url) => Object.freeze({ titulo, url });
export const FONTES_RASTREIO = Object.freeze({
  saldoJunho: fonte('Demonstrações financeiras de junho/2026, p. 15', df + '#page=15'),
  notaJunho: fonte('Notas explicativas de junho/2026, p. 19', df + '#page=19'),
  saldoSetembro: fonte('Relatório gerencial de setembro/2026, p. 7', rg + '#page=7'),
  escopoSetembro: fonte('Ressalva de período do relatório, p. 1', rg + '#page=1'),
  saldoNovembro: fonte('Relatório gerencial de novembro/2026, p. 7', 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1407672#page=7'),
  emissao584: fonte('Portal Opea: registro do título 26B4409996', 'https://app.opea.com.br/pt/emissoes/26B4409996'),
  fiduciario584: fonte('Vórtx: operação 97009', 'https://www.vortx.com.br/investidor/dcm/operacao?id=97009'),
  ata584: fonte('Opea: Ata da Assembleia de 25/11/2026, pp. 2–4, itens 5(i), 7(i–ii) e 8.2', 'https://app.opea.com.br/pt/emissoes/26B4409996'),
});
const relatos = Object.freeze([
  Object.freeze({
    codigo: '26B4409996', rotulo: 'JHSF Malls II',
    junho: Object.freeze({ data: '2026-06-30', emissor: 'Opea Securitizadora S.A.', valor: 425261000, fonte: FONTES_RASTREIO.saldoJunho }),
    setembro: Object.freeze({ periodo: '2026-09', emissor: 'Opea', valor: 423800000, percentualCarteira: 3.9, fonte: FONTES_RASTREIO.saldoSetembro }),
    novembro: Object.freeze({ periodo: '2026-11', emissor: 'Opea', valor: 417000000, percentualCarteira: 3.3, fonte: FONTES_RASTREIO.saldoNovembro }),
    instrumento: Object.freeze({ emissao: '584ª emissão, série única', isin: 'BRRBRACIR218', emitidoEm: '2026-02-23',
      vencimento: '2036-02-29', fonte: FONTES_RASTREIO.notaJunho, registro: FONTES_RASTREIO.emissao584, fiduciario: FONTES_RASTREIO.fiduciario584 }),
    devedor: Object.freeze({ nome: 'JHSF Malls S.A.', descricao: 'Nomeada como devedora na nota 1 da demonstração financeira.', fonte: FONTES_RASTREIO.notaJunho }),
    emissaoEstado: 'identidade-documentada',
    evento: Object.freeze({ codigo: '26B4409996', data: '2026-11-25', estado: 'aprovacao-documentada-eficacia-nao-verificada',
      titulo: 'Aprovação de liberação parcial de recebíveis',
      descricao: 'Os titulares aprovaram liberar parte dos recebíveis dados em garantia. A decisão alcança a fração da devedora em uma parcela mensal total de R$ 800 mil ligada à amortização de uma melhoria de loja.',
      condicoes: 'A eficácia depende da aprovação das séries 181, 182 e 183 da 1ª emissão da Opea e da assinatura dos instrumentos pelas partes competentes.',
      ressalva: 'O agente fiduciário alertou para possível redução das garantias e insuficiência em vencimento antecipado. Na assembleia, o risco não pôde ser mensurado.',
      fonte: FONTES_RASTREIO.ata584 }),

  }),
  Object.freeze({
    codigo: '19E0322333', rotulo: 'JHSF Malls',
    junho: Object.freeze({ data: '2026-06-30', emissor: 'True Securitizadora S.A.', valor: 323241000, fonte: FONTES_RASTREIO.saldoJunho }),
    setembro: Object.freeze({ periodo: '2026-09', emissor: 'Opea', valor: 315500000, percentualCarteira: 2.9, fonte: FONTES_RASTREIO.saldoSetembro }),
    novembro: Object.freeze({ periodo: '2026-11', emissor: 'Opea', valor: 310000000, percentualCarteira: 2.4, fonte: FONTES_RASTREIO.saldoNovembro }),
    instrumento: Object.freeze({ emissao: '1ª emissão, 181ª série (conforme nota 2 de junho)', isin: null, emitidoEm: '2019-05-29',
      vencimento: '2035-03-28', fonte: FONTES_RASTREIO.notaJunho, registro: null, fiduciario: null }),
    devedor: Object.freeze({ nome: 'JHSF Malls', descricao: 'Citada como devedora na nota 2 de junho. Identidade jurídica completa não confirmada neste recorte.', fonte: FONTES_RASTREIO.notaJunho }),
    emissaoEstado: 'sucessao-documentada-sem-data-exata',
    sucessao: Object.freeze({ dataDocumento: '2026-11-25', de: 'True Securitizadora S.A.', para: 'Opea Securitizadora S.A.',
      escopo: 'Séries 181, 182 e 183 da 1ª emissão', dataSucessao: null, fonte: FONTES_RASTREIO.ata584 }),

  }),
]);

// A ficha só aponta para os casos do fundo cuja identidade inteira foi confirmada.
export function caminhoRastreio(ticker, cnpjClasse) {
  return ticker === FUNDO.ticker && cnpjClasse === FUNDO.cnpjClasse ? '/fundos-papel/KNCR11/rastreio' : null;
}
export function acervoRastreio(ticker) {
  return ticker === FUNDO.ticker ? Object.freeze({ fundo: FUNDO, relatos }) : null;
}

/** Correspondência exata de código, sem juntar nomes semelhantes, sem inferir posição atual. */
export function selecionarRastreio(ticker, parametro) {
  const acervo = acervoRastreio(ticker);
  if (!acervo) return { estado: 'fora-escopo', relato: null };
  if (parametro === undefined) return { estado: 'documentado', relato: acervo.relatos[0], codigo: acervo.relatos[0].codigo };
  if (typeof parametro !== 'string' || !/^[A-Z0-9]{10}$/.test(parametro.trim().toUpperCase()))
    return { estado: 'entrada-invalida', relato: null, codigo: '' };
  const codigo = parametro.trim().toUpperCase();
  const relato = acervo.relatos.find(r => r.codigo === codigo) ?? null;
  return { estado: relato ? 'documentado' : 'sem-registro', relato, codigo };
}
