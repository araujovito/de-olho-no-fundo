// Qualidade do dividendo de UM fundo de papel: quanto o fundo gerou e quanto distribuiu, por competência. Três medidas
// que não se misturam: resultado contábil, caixa e provento declarado, cada número com a sua fonte. Lógica pura; o
// desenho está em QualidadeDividendo.mjs. Formato de `dados` e proposta de endpoint: docs/fundos-papel-pecas.md.
// Aqui não há preço de bolsa, rendimento percentual nem projeção, e nenhuma razão entre as medidas é calculada.
import { competenciaValida, conferirEnvelope, dia, numeroComFonte, textosComuns } from './fontes.mjs';

/** As três medidas, na ordem da tabela. Todas em reais por cota, como publicadas. */
export const MEDIDAS = Object.freeze([
  ['resultadoContabil', 'Resultado contábil'],
  ['caixa', 'Caixa gerado'],
  ['proventoDeclarado', 'Provento declarado'],
]);

/**
 * Estado: { estado: 'sem-fonte' | 'nao-publicado' | 'invalido' } ou
 * { estado: 'vazio-conferido' | 'com-dados', lidoAte, fontesLidas, competencias, descartados: { semFonte,
 * malformados, numerosSemFonte } }.
 *
 * Cada competência traz as três medidas como { valor, fonte } ou null (não divulgado: nunca zero). Número sem fonte
 * oficial é descartado e contado (numerosSemFonte); a competência que fica sem nenhum número com fonte é descartada
 * inteira (semFonte). Competência malformada ou repetida é descartada (malformados): não se escolhe uma das duas.
 * Provento não pode ser negativo; resultado e caixa podem.
 */
export function validarDividendo(dados, ticker) {
  const envelope = conferirEnvelope(dados, ticker);
  if (envelope.estado) return envelope;
  const { lidoAte, fontesLidas } = envelope;
  if (!Array.isArray(dados.competencias)) return { estado: 'invalido', motivo: 'formato' };
  const descartados = { semFonte: 0, malformados: 0, numerosSemFonte: 0 };
  const contagem = new Map();
  for (const c of dados.competencias) if (competenciaValida(c?.competencia)) contagem.set(c.competencia, (contagem.get(c.competencia) ?? 0) + 1);
  const competencias = [];
  for (const c of dados.competencias) {
    if (!competenciaValida(c?.competencia) || contagem.get(c.competencia) > 1) { descartados.malformados++; continue; }
    const linha = { competencia: c.competencia };
    let comNumero = 0, semFonte = 0;
    for (const [chave] of MEDIDAS) {
      const n = numeroComFonte(c[chave], { minimo: chave === 'proventoDeclarado' ? 0 : -Infinity });
      if (n.semFonte) semFonte++;
      linha[chave] = n.ausente || n.semFonte ? null : n;
      if (linha[chave]) comNumero++;
    }
    if (comNumero === 0) { descartados.semFonte++; continue; }
    descartados.numerosSemFonte += semFonte;
    competencias.push(linha);
  }
  competencias.sort((a, b) => b.competencia.localeCompare(a.competencia)); // mais recente primeiro
  return { estado: competencias.length ? 'com-dados' : 'vazio-conferido', lidoAte, fontesLidas, competencias, descartados };
}

/** Competências com resultado contábil ou provento declarado, da mais antiga para a mais recente: o que o gráfico desenha. */
export function serieGeradoDistribuido(competencias) {
  return competencias.filter(c => c.resultadoContabil || c.proventoDeclarado)
    .map(c => ({ competencia: c.competencia, resultado: c.resultadoContabil?.valor ?? null, provento: c.proventoDeclarado?.valor ?? null }))
    .sort((a, b) => a.competencia.localeCompare(b.competencia));
}

/** Texto dos estados sem números: { carimbo, paragrafos }. */
export function textosDoDividendo(resultado) {
  if (resultado.estado === 'sem-fonte') return { carimbo: 'Sem acompanhamento', paragrafos: [
    'O acompanhamento do que o fundo gerou e do que distribuiu ainda não existe para este fundo.',
    'Nenhum resultado, caixa ou provento foi lido para esta seção, e nada foi estimado.',
    'As fontes seriam as demonstrações financeiras, os avisos de rendimentos e os relatórios do gestor no Fundos.NET, o sistema em que os fundos publicam os documentos.',
    'Esta seção não mostra preço da cota em bolsa, rendimento percentual nem projeção.'] };
  if (resultado.estado === 'vazio-conferido') return { carimbo: 'Fontes lidas, sem números', paragrafos: [
    `Nenhum resultado, caixa ou provento por cota encontrado nas fontes lidas até ${dia(resultado.lidoAte)}.`,
    'Isso não significa que o fundo deixou de gerar resultado nem que deixou de distribuir.'] };
  return textosComuns(resultado.estado);
}
