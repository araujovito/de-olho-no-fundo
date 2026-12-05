// Números do projeto para a página de case (/sobre e /en/about), com a fonte de cada um nos documentos do
// repositório (README, docs/conciliacao.md, docs/lookthrough.md, docs/decisoes.md). Importação de 05/12/2026.
// Ao reimportar, conferir e atualizar aqui; o teste confere que PT e EN dizem o mesmo número.
export const NUMEROS = [
  { pt: 'Meses na série do PL e da cota', en: 'Months in the NAV series', valor: '57',
    detalhePt: 'fev/2022 a out/2026, sem lacuna; informe FII até 05/2025 e Fiagro desde 06/2025 (README)',
    detalheEn: 'Feb 2022 to Oct 2026, no gaps; FII report until May 2025, Fiagro since June 2025 (README)' },
  { pt: 'Relatórios Gerenciais guardados', en: "Manager's reports stored", valor: '54',
    detalhePt: 'PDF original com SHA-256; cada um aceito ou recusado com o motivo (README, Fase 2)',
    detalheEn: 'original PDF with SHA-256; each accepted or rejected with the reason (README, phase 2)' },
  { pt: 'CDAs do RURA11', en: 'RURA11 portfolio filings (CDA)', valor: '6',
    detalhePt: 'jun/2025 a set/2026, todas aceitas (README, Fase 2)',
    detalheEn: 'June 2025 to Sept 2026, all accepted (README, phase 2)' },
  { pt: 'Trimestres conciliados', en: 'Quarters reconciled', valor: '4',
    detalhePt: 'dez/2025 a set/2026; de 94,54% a 100,00% do valor ligado a uma posição da CDA (docs/conciliacao.md)',
    detalheEn: 'Dec 2025 to Sept 2026; 94.54% to 100.00% of value matched to a CDA position (docs/conciliacao.md)' },
  { pt: 'Entradas no livro de divergências', en: 'Entries in the discrepancy log', valor: '71',
    detalhePt: '67 entre relatório e CDA (taxa, valor, %PL, linhas somadas) e 4 de par decidido pelo histórico, nos quatro trimestres',
    detalheEn: '67 between report and CDA (rate, value, % of NAV, merged lines) and 4 pairs decided by history, across four quarters' },
  { pt: 'PL que chega a um devedor com nome', en: 'NAV traced to a named obligor', valor: '54,0%',
    detalhePt: 'set/2026, tudo pela carteira direta (docs/lookthrough.md)',
    detalheEn: 'Sept 2026, all through direct holdings (docs/lookthrough.md)' },
  { pt: 'PL que para no emissor declarado', en: 'NAV that stops at the declared issuer', valor: '26,0%',
    detalhePt: 'set/2026: cotas de Fiagros investidos, que não publicam Relatório Gerencial (docs/lookthrough.md)',
    detalheEn: "Sept 2026: units of investee Fiagros, which publish no manager's report (docs/lookthrough.md)" },
  { pt: 'Fiagros no comparador', en: 'Fiagros compared', valor: '3',
    detalhePt: 'RURA11, KNCA11 e XPAG11, pela mesma métrica de rastreabilidade (docs/comparador.md)',
    detalheEn: 'RURA11, KNCA11 and XPAG11, by the same traceability measure (docs/comparador.md)' },
  { pt: 'Testes automatizados no backend', en: 'Automated backend tests', valor: '455',
    detalhePt: 'unidade, propriedade (jqwik), arquitetura (ArchUnit) e integração com PostgreSQL; mutação com limite de 91% (docs/decisoes.md)',
    detalheEn: 'unit, property-based (jqwik), architecture (ArchUnit) and PostgreSQL integration; mutation threshold 91% (docs/decisoes.md)' },
];

/** Os números em inglês usam ponto decimal: "54,0%" → "54.0%". */
export function valorEn(valor) {
  return String(valor).replace(/(\d),(\d)/g, '$1.$2');
}
