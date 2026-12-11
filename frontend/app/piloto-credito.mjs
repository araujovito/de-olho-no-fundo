import { consultar } from './api.mjs';
import { DACALDA_CARTA_NOVEMBRO } from './rura-cartas.mjs';
import { dossieValido, fonteValida } from './dossie.mjs';

export const CASOS_PILOTO = Object.freeze([
  Object.freeze({ chave: 'dacalda', nome: 'Dacalda',
    verificar: 'Buscar na securitizadora confirmação de liquidação do resgate apenas anunciado.' }),
  Object.freeze({ chave: 'copagri', nome: 'Copagri',
    verificar: 'Separar o andamento da recuperação do Grupo Safras de pagamentos comprovados deste título.' }),
  Object.freeze({ chave: 'agronorte', nome: 'Agro Norte',
    verificar: 'Conferir quais valores são da série do fundo; o total da emissão não responde isso.' }),
]);

const tipoInforme = new Set(['adimplente_informado', 'em_atraso']);
const competenciaValida = v => typeof v === 'string' && /^\d{4}-(0[1-9]|1[0-2])$/.test(v);
const codigoValido = v => typeof v === 'string' && /^[0-9A-Z]{8,14}$/.test(v);
const diaValido = v => typeof v === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(v)
  && new Date(v + 'T00:00:00Z').toJSON()?.slice(0, 10) === v;

function exposicaoPublicavel(exp) {
  return competenciaValida(exp?.competencia) && Number.isFinite(exp.valorMilhoesSoma)
    && Number.isFinite(exp.percentualPlSoma) && Array.isArray(exp.fontes) && exp.fontes.length > 0
    && exp.fontes.every(fonteValida);
}

// O corte é de evidência, não a competência do relatório. Se data de entrega existir, também respeitamos essa data.
// Fatos sem data informada de entrega continuam explicitamente com a data-base do documento, não com uma data presumida.
export function resumirCasoPiloto(caso, resposta, corte) {
  if (!diaValido(corte)) throw new TypeError('Data de revisão inválida');
  const d = resposta?.dados;
  const atualizacaoGestora = caso.chave === 'dacalda' && corte >= DACALDA_CARTA_NOVEMBRO.conferidoEm
    ? DACALDA_CARTA_NOVEMBRO : null;
  const base = { ...caso, href: '/devedor/' + caso.chave, atualizacaoGestora,
    verificar: atualizacaoGestora ? 'Se necessário, conferir na securitizadora a data e os valores da liquidação.' : caso.verificar };
  if (resposta?.modo !== 'api' || !dossieValido(d) || d.chave !== caso.chave) {
    return { ...base, estado: resposta?.modo === 'ausente' ? 'ausente' : 'indisponivel' };
  }

  const eventos = d.eventos.filter(e => diaValido(e.dataBase) && e.dataBase <= corte
    && (!e.dataDocumento || (diaValido(e.dataDocumento) && e.dataDocumento <= corte)))
    .sort((a, b) => b.dataBase.localeCompare(a.dataBase));
  const codigos = [...new Set((Array.isArray(d.codigos) ? d.codigos : []).filter(codigoValido))];
  return {
    ...base, estado: 'disponivel', codigos,
    exposicao: exposicaoPublicavel(d.exposicao) && d.exposicao.competencia <= corte.slice(0, 7) ? d.exposicao : null,
    evento: eventos.find(e => !tipoInforme.has(e.tipo)) ?? null,
    informes: codigos.flatMap(c => {
      const i = eventos.find(e => e.codigo === c && tipoInforme.has(e.tipo));
      return i ? [i] : [];
    }),
  };
}

/** Três consultas independentes; resposta ausente de um caso não vira zero e não apaga os outros. */
export async function carregarPilotoCredito(corte, ler = consultar) {
  return Promise.all(CASOS_PILOTO.map(async c => {
    let r;
    try {
      r = await ler('/api/devedores/' + c.chave);
    } catch {
      r = { modo: 'erro' };
    }
    return resumirCasoPiloto(c, r, corte);
  }));
}
