// Lógica do catálogo de FIIs de papel (/fundos-papel): leitura da URL, recorte da lista, textos do verbete e os dados
// do gráfico de patrimônio. Tudo puro, para node:test. Nada aqui depende do ticker: a lista é a que a API serve.
// Regra das ausências: o que a fonte não trouxe volta null (a tela escreve "não divulgado"), nunca zero.
import { numeroFixo } from '../componentes/formato.mjs';
import { reaisEmMilhoes } from '../graficos/base.mjs';
import { filtrarFundosPapel, tickerValido } from '../fundos-papel.mjs';
import { FILTROS_CATALOGO, ORDENS_CATALOGO, classificarCatalogo, fonteContestada, metricasDoFundo } from '../papel-metricas.mjs';

export const FILTRO_PADRAO = 'todos';
export const ORDEM_PADRAO = 'ticker';
const TAMANHO_BUSCA = 100;
const texto = v => (typeof v === 'string' ? v : '');

/**
 * Recorte pedido na URL (?busca=&filtro=&ordem=). Valor desconhecido, repetido ou de outro tipo cai no padrão.
 * `recortado` diz se há algo a limpar (a tela mostra o link "limpar").
 */
export function recorteDaUrl(params) {
  const busca = texto(params?.busca).trim().slice(0, TAMANHO_BUSCA);
  const filtro = Object.hasOwn(FILTROS_CATALOGO, texto(params?.filtro)) ? params.filtro : FILTRO_PADRAO;
  const ordem = Object.hasOwn(ORDENS_CATALOGO, texto(params?.ordem)) ? params.ordem : ORDEM_PADRAO;
  return { busca, filtro, ordem, recortado: busca !== '' || filtro !== FILTRO_PADRAO || ordem !== ORDEM_PADRAO };
}

/**
 * Códigos de negociação antigos do fundo (`identidade.aliases` da API, campo opcional): só tickers bem formados,
 * diferentes do atual e sem repetição. Alias não é outro fundo nem tem ficha própria.
 */
export function tickersAntigos(fundo) {
  const lista = Array.isArray(fundo?.identidade?.aliases) ? fundo.identidade.aliases : [];
  return [...new Set(lista.map(a => texto(a?.ticker).toUpperCase()).filter(t => tickerValido(t) && t !== fundo.ticker))];
}

/**
 * Busca do catálogo: ticker, nome ou CNPJ (filtrarFundosPapel) e também o ticker antigo, para quem procura o código
 * que o fundo já teve achar o fundo atual. A ordem dos itens é mantida.
 */
export function buscarFundos(itens, busca) {
  const q = texto(busca).trim().toUpperCase();
  const diretos = new Set(filtrarFundosPapel(itens, busca));
  return itens.filter(f => diretos.has(f) || (q !== '' && tickersAntigos(f).some(t => t.includes(q))));
}

/**
 * Fundos exibidos. Sem os números da API (`comDados` falso) só a busca vale: filtrar por "sem carteira" ou ordenar por
 * patrimônio um cadastro sem informes diria que todos os fundos estão sem informe, o que a tela não sabe.
 */
export function fundosExibidos(itens, recorte, comDados = true) {
  const achados = buscarFundos(itens, recorte.busca);
  return classificarCatalogo(achados, comDados ? recorte : {});
}

/** "1 de 4 fundos"; "4 fundos" quando nada foi recortado; singular quando o total é um. */
export function contagemDeFundos(exibidos, total) {
  const nome = total === 1 ? 'fundo' : 'fundos';
  return exibidos === total ? `${total} ${nome}` : `${exibidos} de ${total} ${nome}`;
}

/** CNPJ com a pontuação de leitura (numérico ou alfanumérico); fora do formato, null. */
export function cnpjDeLeitura(cnpj) {
  const m = typeof cnpj === 'string' && /^([0-9A-Z]{2})([0-9A-Z]{3})([0-9A-Z]{3})([0-9A-Z]{4})(\d{2})$/.exec(cnpj);
  return m ? `${m[1]}.${m[2]}.${m[3]}/${m[4]}-${m[5]}` : null;
}

const milhoes = v => (v === null ? null : reaisEmMilhoes(v));
const inteiro = v => (v === null ? null : numeroFixo(v, 0));

/**
 * O verbete de um fundo no caderno: identidade e dois grupos de linhas, cada um sob a data do seu informe (o mensal e
 * o trimestral têm calendários independentes). Valor ausente é null. Com `comDados` falso (API fora do ar) não há
 * grupos: a tela mostra só a identidade conferida.
 */
export function verbeteDoFundo(fundo, comDados = true) {
  const identidade = { ticker: fundo.ticker, nome: texto(fundo.nome).trim() || null, cnpj: cnpjDeLeitura(fundo.cnpjClasse),
    antigos: tickersAntigos(fundo) };
  if (!comDados) return { ...identidade, grupos: null };
  const { mensal: m, trimestral: t } = metricasDoFundo(fundo);
  return { ...identidade, grupos: [
    { tipo: 'mensal', informe: fundo.mensal ?? null, ...(fonteContestada(fundo, 'mensal') && { contestada: true }), itens: [
      { rotulo: 'Patrimônio líquido', valor: milhoes(m?.patrimonioLiquido ?? null) },
      { rotulo: 'Cotistas', valor: inteiro(m?.numeroCotistas ?? null) }] },
    { tipo: 'trimestral', informe: fundo.trimestral ?? null, ...(fonteContestada(fundo, 'trimestral') && { contestada: true }), itens: [
      { rotulo: 'Posições declaradas', valor: inteiro(t?.posicoes ?? null),
        // a API diz isso no campo lacunas; a contagem zero é a mesma informação quando o campo não vem
        ...((t?.posicoes === 0 || (Array.isArray(fundo.lacunas) && fundo.lacunas.includes('INFORME_TRIMESTRAL_SEM_POSICOES')))
          && { nota: 'informe sem posições: não prova carteira vazia' }) },
      { rotulo: 'Soma das posições', valor: milhoes(t?.valorTotal ?? null) }] },
  ] };
}

/** Linhas do gráfico de patrimônio, na ordem da lista: sem informe mensal, competência e valor ficam null. */
export function patrimoniosDosFundos(fundos) {
  return fundos.map(f => {
    const m = metricasDoFundo(f).mensal;
    return { ticker: f.ticker, nome: texto(f.nome).trim() || null, competencia: m?.competencia ?? null,
      patrimonioLiquido: fonteContestada(f, 'mensal') ? null : m?.patrimonioLiquido ?? null, semInforme: !m,
      ...(fonteContestada(f, 'mensal') && { contestada: true }) };
  });
}
