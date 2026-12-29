import { DACALDA_CARTA_NOVEMBRO } from './rura-cartas.mjs';

// Transcrição revisada de um recorte da DF. Valores originais em milhares de reais.
const df = 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258';
const dataBase = '2026-06-30';
const posicao = (codigo, nota, pagina, emissor, devedor, vencimento, valorMil) => Object.freeze({
  codigo, nota, documento: df, dataBase, emissor, devedor, vencimento,
  valor: valorMil * 1000, fonte: df + '#page=' + pagina,
});
export const posicoesDocumentadas = Object.freeze([
  posicao('CRA02300LWZ', 2, 22, 'True Securitizadora S.A.', 'Höhl Máquinas Agrícolas Ltda.', '2029-10-18', 66117),
  posicao('CRA02300A6P', 3, 22, 'Virgo Companhia de Securitização', 'Mineração Morro Verde Ltda.', '2030-11-19', 52811),
  posicao('CRA024006HE', 6, 22, 'Virgo Companhia de Securitização', 'Avivar Alimentos S.A.', '2030-06-19', 37856),
  posicao('CRA02300I7L', 7, 22, 'Eco Securitizadora de Direitos Creditórios do Agronegócio S.A.', 'Vale Grande Indústria e Comércio de Alimentos S.A.', '2029-12-10', 37669),
  posicao('CRA026001JL', 9, 22, 'Eco Securitizadora de Direitos Creditórios do Agronegócio S.A.', 'Lar Cooperativa Agroindustrial', '2031-03-17', 35640),
  posicao('CRA024002S4', 1, 22, 'Canal Companhia de Securitização', 'Pessoa física', '2030-05-06', 72218),
  posicao('CRA02200AYH', 31, 23, 'Opea Securitizadora S.A.', 'Dacalda Açúcar e Álcool Ltda.', '2028-10-19', 10659),
  posicao('CRA021005QS', 43, 23, 'Vert Companhia Securitizadora', 'Usinas Itamarati S.A.', '2027-12-28', 2424),
  // Grafia da DF ("Paranaesnse"), não corrigida: é o que o documento imprime.
  posicao('CRA022007KK', 29, 23, 'Opea Securitizadora S.A.', 'Copagri Comercial Paranaesnse Agrícola S.A.', '2026-11-18', 12305),
]);

const notaDf = (nota, pagina, estado, tipos = []) => Object.freeze({
  nota, documento: df, dataBase, fonte: df + '#page=' + pagina, estado, tipos: Object.freeze(tipos),
});
const notas = Object.freeze([
  notaDf(1, 25, 'DESCRITA', ['Aval', 'Alienação fiduciária']),
  notaDf(2, 25, 'DESCRITA', ['Aval', 'Alienação fiduciária']),
  notaDf(3, 25, 'DESCRITA', ['Aval', 'Garantias reais (sem detalhamento)']),
  notaDf(6, 25, 'DESCRITA', ['Aval', 'Cessão fiduciária']),
  notaDf(7, 25, 'SEM_DETALHE'),
  notaDf(9, 25, 'SEM_GARANTIA_DECLARADA'),
  notaDf(29, 28, 'DESCRITA', ['Aval', 'Cessão fiduciária']),
  notaDf(31, 28, 'DESCRITA', ['Fiança', 'Cessão fiduciária', 'Alienação fiduciária']),
  notaDf(43, 29, 'DESCRITA', ['Aval', 'Penhor', 'Alienação fiduciária']),
]);

const anexo = 'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=671448#page=177';
const quadros = Object.freeze([
  Object.freeze({ codigo: 'CRA02300LWZ', emissao: 74, serie: 1, vencimento: '2029-10-18', fonte: anexo }),
  Object.freeze({
    codigo: 'CRA024002S4', emissao: 89, serie: 1, vencimento: '2030-05-06',
    fonte: 'https://www.canalsecuritizadora.com.br/emissao/cra024002s4',
    operacao: 'Consentini',
    leituraGestora: Object.freeze({
      dataBase, valor: 75800000, garantia: 'Alienação fiduciária de terras',
      fonte: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1244447#page=11',
    }),
    evento: Object.freeze({
      mes: '08/2026',
      texto: 'A gestora informou que o CRA saiu da carteira e foi substituído por cotas de um Fiagro destinado à consolidação da garantia.',
      fonte: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1316908#page=4',
    }),
  }),
  Object.freeze({ codigo: 'CRA02300M2H', emissao: 74, serie: 2, vencimento: '2033-10-18', fonte: anexo }),
]);

// Competência da carta, não necessariamente a data do acontecimento.
const cartasPorPosicao = Object.freeze([
  Object.freeze({
    codigo: 'CRA02200AYH', documento: df, dataBase, nota: 31, competenciaCarta: '2026-09',
    texto: 'A gestora registrou provisão para perda após atraso de juros e informou o recebimento dos juros no início de outubro.',
    fonte: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1350030#page=4',
  }),
  Object.freeze({
    codigo: 'CRA02200AYH', documento: df, dataBase, nota: 31, competenciaCarta: '2026-10',
    texto: 'A gestora registrou pagamento de juros e amortização. A operação seguia em acompanhamento.',
    fonte: 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1385016#page=4',
  }),
  Object.freeze({
    codigo: 'CRA02200AYH', documento: df, dataBase, nota: 31, competenciaCarta: DACALDA_CARTA_NOVEMBRO.mes,
    texto: DACALDA_CARTA_NOVEMBRO.texto + ' ' + DACALDA_CARTA_NOVEMBRO.limite,
    fonte: DACALDA_CARTA_NOVEMBRO.fonte,
  }),
]);

// Sem substring, aliases, troca de caracteres ou ligação por nome/valor.
function codigoNormalizado(valor) {
  if (typeof valor !== 'string' || !/^CRA[0-9A-Za-z]{8}$/i.test(valor.trim())) return null;
  return valor.trim().toUpperCase();
}

export function conciliarEvidencia(codigo, competencia = dataBase, base = {
  posicoes: posicoesDocumentadas, notas, quadros, cartas: cartasPorPosicao,
}) {
  const chave = codigoNormalizado(codigo);
  if (!chave) return { estado: 'CODIGO_INVALIDO' };
  const linhas = base.posicoes.filter(p => p.dataBase === competencia && p.codigo === chave);
  if (linhas.length > 1) return { estado: 'AMBIGUO' };
  if (linhas.length === 0) return { estado: 'NAO_CONFIRMADO' };
  const [linha] = linhas;
  const notasDaLinha = base.notas.filter(n =>
    n.documento === linha.documento && n.dataBase === linha.dataBase && n.nota === linha.nota);
  const quadrosDoCodigo = base.quadros.filter(q => q.codigo === chave);
  const quadro = quadrosDoCodigo.length === 1 && quadrosDoCodigo[0].vencimento === linha.vencimento
    ? quadrosDoCodigo[0] : null;
  return {
    estado: 'DOCUMENTADO_NA_DF', linha,
    garantia: notasDaLinha.length === 1 ? notasDaLinha[0] : null,
    garantiaAmbigua: notasDaLinha.length > 1,
    quadro,
    cartas: (base.cartas ?? []).filter(c => c.codigo === chave && c.documento === linha.documento &&
      c.dataBase === linha.dataBase && c.nota === linha.nota),
    quadroAmbiguo: quadrosDoCodigo.length > 0 && !quadro,
  };
}
