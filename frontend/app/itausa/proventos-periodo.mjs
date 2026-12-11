// A transcrição por competência é um recorte fixo; o caixa precisa usar o mesmo fim de período, não o último importado.
import { consultar } from '../api.mjs';
import { API, ROTAS_HOLDING, ancoraDe, conciliacoesValidas, etapa, proventosEmCaixa } from './holding-dados.mjs';
import { COMPETENCIA } from './holding-competencia.mjs';

export async function consultarCaixaDeProventos(consulta = consultar) {
  const periodo = COMPETENCIA.dataBase;
  const resposta = await consulta(API.conciliacoes(periodo));
  if (resposta.modo !== 'api') return { modo: resposta.modo, caixa: null };
  if (!conciliacoesValidas(resposta.dados)) return { modo: 'erro', caixa: null };
  if (resposta.dados.periodo !== periodo) return { modo: 'ausente', caixa: null };

  const doPeriodo = c => etapa(c, 1)?.data === periodo && etapa(c, 2)?.data === periodo ? c : null;
  const { recebidos, pagos } = proventosEmCaixa(resposta.dados);
  const caixa = { recebidos: doPeriodo(recebidos), pagos: doPeriodo(pagos) };
  return caixa.recebidos || caixa.pagos ? { modo: 'api', caixa } : { modo: 'ausente', caixa: null };
}

export function linkDeConciliacaoDeCaixa(c) {
  return ROTAS_HOLDING.conciliacoes + '?periodo=' + encodeURIComponent(COMPETENCIA.dataBase) + '#' + ancoraDe(c);
}
