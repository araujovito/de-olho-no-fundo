// Alertas por código (docs/alertas.md): documentos novos do Fundos.NET que citam um código vigiado. Só o que a API
// gravou: categoria, data, trecho literal e link. Nada aqui interpreta o documento (pago, não pago, atrasado):
// a leitura é de quem abre o link.
const FNET = 'https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=';
const BRASILIA = new Intl.DateTimeFormat('pt-BR', { timeZone: 'America/Sao_Paulo', day: '2-digit', month: '2-digit', year: 'numeric' });

const rotulosStatus = { AC: 'Ativo', IC: 'Versão substituída', CC: 'Cancelado' };
const rotulosCriterio = {
  INADIMPLENCIA_DOCUMENTADA: 'inadimplência documentada',
  VENCIDO_SEM_LIQUIDACAO_CONFIRMADA: 'vencido sem liquidação confirmada',
};

/** Data e hora da API (ISO com fuso) como dia de Brasília; texto inválido vira "Não informado". */
export function diaEmBrasilia(iso) {
  const data = typeof iso === 'string' ? new Date(iso) : null;
  return data && !Number.isNaN(data.getTime()) ? BRASILIA.format(data) : 'Não informado';
}

const inteiroPositivo = v => Number.isInteger(v) && v > 0;

function alertaValido(a) {
  return a && inteiroPositivo(a.documentoId) && typeof a.codigo === 'string' && typeof a.categoria === 'string'
    && typeof a.trecho === 'string' && a.trecho.length > 0 && inteiroPositivo(a.versao) && inteiroPositivo(a.ocorrencias);
}

/** A resposta de /api/alertas tem a forma esperada? Forma estranha é erro, não "nenhum alerta". */
export function respostaValida(dados) {
  return !!dados && typeof dados.criterio === 'string' && Array.isArray(dados.acompanhados) && Array.isArray(dados.alertas)
    && dados.acompanhados.every(c => c && typeof c.codigo === 'string' && Number.isInteger(c.documentosVerificados))
    && dados.alertas.every(alertaValido);
}

/**
 * O que a ficha mostra para um código, a partir da consulta à API ({ modo, dados }). Estados:
 *   sem-api | erro            a API não respondeu ou respondeu fora da forma;
 *   fora-da-lista             o código não é vigiado (404 da API);
 *   nada-verificado           vigiado, mas nenhum documento foi verificado ainda;
 *   sem-citacao               documentos verificados, nenhum cita o código;
 *   com-citacao               ao menos um documento cita o código.
 */
export function alertasDoCodigo(consulta, codigo) {
  if (consulta?.modo === 'sem-api') return { estado: 'sem-api', alertas: [] };
  if (consulta?.modo === 'ausente') return { estado: 'fora-da-lista', alertas: [] };
  if (consulta?.modo !== 'api' || !respostaValida(consulta.dados)) return { estado: 'erro', alertas: [] };
  const { criterio, acompanhados, alertas } = consulta.dados;
  const acompanhado = acompanhados.find(c => c.codigo === codigo);
  if (!acompanhado) return { estado: 'fora-da-lista', alertas: [] };
  const doCodigo = alertas.filter(a => a.codigo === codigo).map(a => ({
    documentoId: a.documentoId,
    documento: [a.categoria, a.tipo].filter(Boolean).join(' · '),
    entrega: diaEmBrasilia(a.dataEntrega),
    versao: a.versao,
    status: rotulosStatus[a.status] ?? (a.status || 'Não informado'),
    substituida: a.status === 'IC',
    ocorrencias: a.ocorrencias,
    trecho: a.trecho,
    vistoEm: diaEmBrasilia(a.vistoEm),
    // O link é montado pelo id: sempre o endereço público do Fundos.NET, qualquer que seja a base da API
    fonte: FNET + a.documentoId,
  }));
  const estado = doCodigo.length ? 'com-citacao' : acompanhado.documentosVerificados > 0 ? 'sem-citacao' : 'nada-verificado';
  return {
    estado, criterio, alertas: doCodigo,
    criterios: (acompanhado.criterios ?? []).map(c => rotulosCriterio[c] ?? c),
    desde: acompanhado.desde ?? null,
    origens: Array.isArray(acompanhado.origens) ? acompanhado.origens : [],
    documentosVerificados: acompanhado.documentosVerificados,
    ultimaVerificacao: acompanhado.ultimaVerificacao ? diaEmBrasilia(acompanhado.ultimaVerificacao) : null,
  };
}
