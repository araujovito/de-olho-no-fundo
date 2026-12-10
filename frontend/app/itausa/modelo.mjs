import { EMPRESAS, ITAUSA } from './dados.mjs';

export const ROTA = '/itausa';
export const urlDaEmpresa = id => `${ROTA}/${id}`;
export const procurarEmpresa = id => EMPRESAS.find(empresa => empresa.id === id) ?? null;
export const somar = valores => valores.reduce((total, valor) => total + valor, 0);

export function desconto(mercado, patrimonio) {
  return Number.isFinite(mercado) && mercado >= 0 && Number.isFinite(patrimonio) && patrimonio > 0
    ? (1 - mercado / patrimonio) * 100 : null;
}

export function ponte(holding = ITAUSA) {
  const ajusteOficial = somar(holding.naoRecorrente.map(([, valor]) => valor));
  const excluidosDaSensibilidade = somar(holding.ajustesDentro.map(({ valor }) => valor));
  const reconstituido = holding.resultado.recorrente + ajusteOficial;
  return {
    ajusteOficial, excluidosDaSensibilidade,
    reconstituido,
    conciliado: reconstituido === holding.resultado.contabil,
    sensibilidade: holding.resultado.recorrente - excluidosDaSensibilidade,
  };
}

export function proventosComESemPontual({ declaradoPelasInvestidas, itautec, declaradoPelaHolding } = ITAUSA.proventos) {
  if (![declaradoPelasInvestidas, itautec, declaradoPelaHolding].every(Number.isFinite)
      || itautec < 0 || declaradoPelasInvestidas < itautec || declaradoPelaHolding <= 0) return null;
  return {
    com: declaradoPelasInvestidas / declaradoPelaHolding * 100,
    sem: (declaradoPelasInvestidas - itautec) / declaradoPelaHolding * 100,
  };
}

export function carteira() {
  const fotografia = ITAUSA.valores.at(-1);
  const linhas = [...EMPRESAS].sort((a, b) => b.valor - a.valor).map(empresa => ({
    ...empresa, peso: empresa.valor / fotografia.patrimonio * 100,
  }));
  return {
    linhas, fotografia,
    confere: somar(linhas.map(x => x.valor)) + ITAUSA.demais === fotografia.patrimonio,
  };
}

export function cenario(variacaoBanco = 0, variacaoAegea = 0) {
  if (![variacaoBanco, variacaoAegea].every(x => Number.isFinite(x) && x >= -100)) return null;
  const { mercado, patrimonio } = ITAUSA.valores.at(-1);
  const valor = patrimonio + (procurarEmpresa('itau-unibanco').valor * variacaoBanco
    + procurarEmpresa('aegea').valor * variacaoAegea) / 100;
  return { valor, desconto: desconto(mercado, valor) };
}
