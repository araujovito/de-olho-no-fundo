// Companhias abertas (Fase 9, docs/companhias.md): o universo por critério público e a camada larga da DFP, como a
// API devolve (GET /api/companhias e /api/companhias/{cnpj}). Só apresenta: nenhum número é recalculado aqui, e o
// que falta nunca vira zero. A dívida bruta e a líquida vêm prontas da API, rotuladas como cálculo.
import { cnpjValido } from './minha-lista.mjs';
import { dataCurta, numeroFixo } from './componentes/formato.mjs';

/** O critério do universo em palavras; o texto exato que a API aplica vai ao lado (campo criterio). */
export const CRITERIO_EM_PALAVRAS = 'Entram as companhias que, no cadastro de companhias abertas da Comissão de Valores '
  + 'Mobiliários (CVM), têm registro '
  + 'ativo, categoria A e negociação em bolsa. Cada companhia é contada uma vez, pelo CNPJ, o número de registro na '
  + 'Receita Federal.';

/** Os sete números declarados, na ordem da DFP (balanço, depois resultado). */
export const INDICADORES = ['ATIVO_TOTAL', 'CAIXA_E_EQUIVALENTES', 'EMPRESTIMOS_CIRCULANTE', 'EMPRESTIMOS_NAO_CIRCULANTE',
  'PATRIMONIO_LIQUIDO', 'RECEITA', 'LUCRO_LIQUIDO'];

/** Rótulos curtos para cabeçalho de tabela; a página da companhia usa o rótulo completo que a API devolve. */
export const ROTULO_CURTO = {
  ATIVO_TOTAL: 'Ativo total', CAIXA_E_EQUIVALENTES: 'Caixa e equivalentes', EMPRESTIMOS_CIRCULANTE: 'Empréstimos, circulante',
  EMPRESTIMOS_NAO_CIRCULANTE: 'Empréstimos, não circulante', PATRIMONIO_LIQUIDO: 'Patrimônio líquido', RECEITA: 'Receita',
  LUCRO_LIQUIDO: 'Lucro ou prejuízo', DIVIDA_BRUTA: 'Dívida bruta (cálculo)', DIVIDA_LIQUIDA: 'Dívida líquida (cálculo)',
};

export const SITUACAO = {
  INFORMADO: 'Informado', NAO_SE_APLICA: 'Não se aplica', NAO_LOCALIZADO: 'Não localizado', CALCULADO: 'Calculado',
  INCOMPLETO: 'Incompleto',
};

export const PLANO = {
  EMPRESAS: 'empresas (comercial, industrial e outras)', INSTITUICAO_FINANCEIRA: 'instituição financeira',
  SEGURADORA: 'seguradora', NAO_IDENTIFICADO: 'não identificado',
};

export const BASE = { CONSOLIDADO: 'consolidada', INDIVIDUAL: 'individual' };

const ESCALA = { MIL: 'R$ mil', UNIDADE: 'R$' };

/** CNPJ do endereço da página (com ou sem pontuação) → 14 caracteres validados; outro texto → null. */
export function cnpjDaRota(valor) {
  if (typeof valor !== 'string' || valor.length > 32) return null;
  const c = valor.replace(/[./-]/g, '').toUpperCase();
  return cnpjValido(c) ? c : null;
}

/** 33000167000101 → 33.000.167/0001-01 (também alfanumérico). */
export function cnpjFormatado(cnpj) {
  const m = typeof cnpj === 'string' && /^([0-9A-Z]{2})([0-9A-Z]{3})([0-9A-Z]{3})([0-9A-Z]{4})(\d{2})$/.exec(cnpj);
  return m ? `${m[1]}.${m[2]}.${m[3]}/${m[4]}-${m[5]}` : (cnpj ?? '');
}

/** Rótulo guardado na Minha lista: a denominação social, em texto simples, até 80 caracteres. */
export function rotuloDaCompanhia(companhia) {
  const nome = String(companhia?.denominacaoSocial ?? '').replace(/[\p{Cc}<>]/gu, ' ').replace(/\s+/g, ' ').trim();
  return (nome || 'CNPJ ' + cnpjFormatado(companhia?.cnpj)).slice(0, 80).trim();
}

export const paginaDaCompanhia = cnpj => '/companhias/' + cnpj;

/** Link para documento da CVM (portal de dados abertos ou sistema de consulta de documentos); outro → null. */
export function linkCvm(url) {
  // Valida a autoridade literal (sem credenciais ou portas) antes de normalizar para HTTPS.
  if (typeof url !== 'string' || !/^https?:\/\/(dados\.cvm\.gov\.br|(?:www\.)?rad\.cvm\.gov\.br)\//i.test(url)) return null;
  try {
    const documento = new URL(url);
    documento.protocol = 'https:';
    return documento.toString();
  } catch {
    return null;
  }
}

const semAcento = texto => String(texto ?? '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();

/**
 * Filtra o universo pelo nome (denominação social, sem diferença de acento e de maiúscula) ou pelo CNPJ, e pelo setor
 * declarado (igual ao do cadastro). Busca e setor vazios devolvem tudo, na ordem recebida.
 */
export function filtrarUniverso(itens = [], { busca = '', setor = '' } = {}) {
  const termo = semAcento(busca).trim();
  const digitos = termo.replace(/[./\-\s]/g, '').toUpperCase();
  return itens.filter(({ companhia: c }) => {
    if (setor && c?.setorAtividade !== setor) return false;
    if (!termo) return true;
    return semAcento(c?.denominacaoSocial).includes(termo)
      || (digitos.length >= 2 && /^[0-9A-Z]+$/.test(digitos) && String(c?.cnpj ?? '').includes(digitos));
  });
}

/** Setores declarados no universo, em ordem alfabética, com quantas companhias cada um tem. Sem setor: fica de fora. */
export function setoresDoUniverso(itens = []) {
  const contagem = new Map();
  for (const { companhia: c } of itens) {
    if (c?.setorAtividade) contagem.set(c.setorAtividade, (contagem.get(c.setorAtividade) ?? 0) + 1);
  }
  return [...contagem].map(([setor, total]) => ({ setor, total })).sort((a, b) => a.setor.localeCompare(b.setor, 'pt-BR'));
}

export const numeroDe = (exercicio, indicador) => exercicio?.numeros?.find(n => n.indicador === indicador) ?? null;
export const calculoDe = (exercicio, indicador) => exercicio?.calculos?.find(n => n.indicador === indicador) ?? null;

const temValor = n => (n?.situacao === 'INFORMADO' || n?.situacao === 'CALCULADO') && Number.isFinite(n.valorReais);

/**
 * Célula em R$ milhões, uma casa (leitura da lista; o valor exato fica na página da companhia). Sem valor, a palavra
 * da situação: "não se aplica", "não localizado", "incompleto"; nunca zero. Zero declarado aparece como 0,0.
 */
export function emMilhoes(n) {
  if (!n) return { texto: '–', valor: null };
  if (temValor(n)) {
    const mi = n.valorReais / 1e6;
    // valor diferente de zero que arredondaria para 0,0 não aparece como zero
    const texto = mi !== 0 && Math.abs(mi) < 0.05 ? (mi > 0 ? 'menos de 0,1' : 'menos de 0,1, negativo') : numeroFixo(mi, 1);
    return { texto, valor: mi };
  }
  return { texto: (SITUACAO[n.situacao] ?? 'Não informado').toLowerCase(), valor: null };
}

const reaisInteiros = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 2 });

/** Valor exato em reais, como a API devolve: 1223389000000 → "1.223.389.000.000"; sem valor → null. */
export function reaisExatos(n) {
  return temValor(n) ? reaisInteiros.format(n.valorReais) : null;
}

/** "como veio: 1.223.389.000 em R$ mil" — o valor e a escala da linha da DFP, antes da conversão para reais. */
export function comoVeio(n) {
  if (n?.situacao !== 'INFORMADO' || !Number.isFinite(n.valorInformado) || !ESCALA[n.escala]) return null;
  return 'como veio: ' + reaisInteiros.format(n.valorInformado) + ' em ' + ESCALA[n.escala];
}

/** "DFP versão 2, entregue em 25/03/2026" */
export function entregaDoExercicio(e) {
  return e ? `DFP versão ${e.versao}, entregue em ${dataCurta(e.dataEntrega)}` : null;
}

/**
 * A entrega mais nova que o índice da CVM traz para a companhia, quando os números dela ainda não estão na página: de
 * um exercício sem camada numérica importada, ou versão mais nova que a dos números mostrados. Se a última entrega
 * indexada é a mesma (ou mais antiga) que a de algum exercício mostrado, devolve null. A página usa isso para não
 * apresentar números antigos como se fossem da entrega mais recente.
 */
export function entregaSemNumeros(detalhe) {
  const u = detalhe?.ultimaEntregaIndexada;
  if (!u?.dataReferencia || !Number.isSafeInteger(u.versao)) return null;
  const mostrado = (detalhe.exercicios ?? []).find(e => e.dataReferencia === u.dataReferencia);
  return mostrado && mostrado.versao >= u.versao ? null : u;
}

/**
 * Painel resumido de cada companhia do universo para a Minha lista, montado no servidor com a lista inteira (sem
 * depender do que alguém marcou). Seis dados da DFP mais recente, todos da mesma entrega, que vai uma vez no painel.
 * Chave: 'companhia:' + CNPJ (a mesma de chaveDoItem).
 */
export function paineisDeCompanhias(lista) {
  const paineis = {};
  for (const { companhia: c, ultimoExercicio: e } of Array.isArray(lista?.companhias) ? lista.companhias : []) {
    if (!cnpjValido(c?.cnpj)) continue;
    const dados = !e ? [] : [...['ATIVO_TOTAL', 'CAIXA_E_EQUIVALENTES', 'PATRIMONIO_LIQUIDO', 'RECEITA', 'LUCRO_LIQUIDO']
      .map(i => [i, numeroDe(e, i)]), ['DIVIDA_LIQUIDA', calculoDe(e, 'DIVIDA_LIQUIDA')]]
      .filter(([, n]) => n)
      .map(([i, n]) => temValor(n)
        ? { rotulo: ROTULO_CURTO[i], tipo: 'milhoes', valor: n.valorReais / 1e6 }
        : { rotulo: ROTULO_CURTO[i], tipo: 'texto', valor: SITUACAO[n.situacao] ?? 'Não informado' });
    paineis['companhia:' + c.cnpj] = {
      rotulo: rotuloDaCompanhia(c), nome: c.setorAtividade ?? null, pagina: paginaDaCompanhia(c.cnpj),
      textoLink: 'Abrir a página da companhia, com a linha de cada número na DFP',
      dados,
      fonte: e ? { data: 'Exercício encerrado em ' + dataCurta(e.dataReferencia), documento: entregaDoExercicio(e) + ' (CVM)',
        url: linkCvm(e.linkDocumento) } : null,
    };
  }
  return paineis;
}
