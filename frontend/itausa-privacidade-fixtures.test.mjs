import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import assert from 'node:assert/strict';

// A parte relacionada são duas pessoas físicas; a fonte traz tipo PJ em 2023 e tipo vazio em 2026.
// A API omite ambas; esta verificação cobre também a cópia do CSV que seria publicada no Git.
for (const [ano, linha, documento, tipo] of [[2023, 2, '136737', 'PJ'], [2026, 50, '162819', '']]) {
  test(`recorte FRE ${ano}: parte relacionada da Dexco versionada só com pseudônimos`, () => {
    const origem = new URL(
      `../backend/src/test/resources/itausa/i5-governanca/fre_cia_aberta_transacao_parte_relacionada_${ano}.csv`,
      import.meta.url,
    );
    const linhas = readFileSync(origem, 'latin1').split(/\r?\n/);
    // Só os oito primeiros campos são lidos; nenhum deles, nessas linhas documentadas, contém ponto e vírgula entre aspas.
    // Não usar assert.equal no valor do campo nominal, para não gravar um nome em caso de falha.
    const campos = linhas[linha - 1]?.split(';', 8) ?? [];
    assert.ok(campos[0] === '97.837.181/0001-47' && campos[3] === documento, 'a linha de referência mudou');
    assert.ok(campos[5] === 'PESSOA FISICA 001 e PESSOA FISICA 002', 'o recorte exige os dois pseudônimos');
    assert.ok(campos[6] === tipo && campos[7] === '', 'manter a classificação original sem acrescentar documento pessoal');
  });
}
