# Radar documental de FIIs de papel — informes mensais de CRI

## Contrato para o frontend

`GET /api/fundos/papel/{ticker}/radar-credito?dataReferencia=2026-09-30`

- Aceita os fundos do catálogo; fora do catálogo (inclusive RURA11) retorna 404. Sem data explícita, usa o último informe trimestral importado, por data e maior versão nessa data. Com data explícita usa precisamente aquela referência, sem retroceder.
- `fonteFii` contém a data, versão, data de entrega, URL, CSVs, SHA-256 e coleta do trimestre. `fonteCri` contém a competência mensal (primeiro dia do mês, **não data da posição**), URL, SHA-256, coleta e contagens de documentos/CSV.
- Os documentos são do mesmo mês, mas não são uma medição simultânea. Não apresentar a situação da classe como atual; manter as datas à vista.
- `posicoes`: linhas do informe trimestral do tipo CRI, CRA ou CRI/CRA, sem agregar por emissor/devedor. Cada linha preserva a ordem, registro CSV, código direto, tipo, emissor, CNPJ, emissão, série e valor **do FII**.
- `vinculo`: `CONFIRMADO_CODIGO_CHAVE`, `SEM_CODIGO_DIRETO`, `FORA_ESCOPO_CRA`, `SEM_LOTE_CRI`, `SEM_REGISTRO_CRI`, `CODIGO_AMBIGUO` ou `IDENTIDADE_DIVERGENTE`. Código confirmado por extração direta no campo emissor do informe FII, com número de registro e exatamente um registro de classe CRI da competência com aquele CETIP, mesmo CNPJ válido, emissão e série positivas e coincidentes. Nunca vínculo apenas por valor, nome ou similaridade. Mesmo código em vários documentos ou classes é colisão e não tem escolha automática.
- `evidencia` é nula quando não há vínculo. Quando há, registra CNPJ securitizadora, identificador certificado, emissão, série, versão, entrega, registro geral, `classe` e `lastro`. A classe declara o ISIN, tipo, situação como veio e número de registro CSV. Lastro registra campos de ativo/passivo e de créditos com o número de registro de cada CSV. **Montantes do lastro são da emissão, não do fundo, nem necessariamente da classe.** Não somá-los entre classes ou posições.
- `classe.estado` é `ADIMPLENTE_DECLARADO`, `EM_ATRASO_DECLARADO` ou `NAO_VERIFICADO`. A declaração não prova repasse ou recebimento de parcela pelo FII.
- `lastro.estado` é `SINAL_DECLARADO` (valores positivos em ambos os demonstrativos nos campos de atraso/não pagamento), `SEM_SINAL_NOS_CAMPOS` (zeros explícitos nesses campos com créditos positivos), `NAO_VERIFICADO` (valor ausente/negativo ou saldo zero sem sinal) ou `NAO_VERIFICADO_DIVERGENCIA` (um conjunto de campos informa sinal, outro não, ou a decomposição do saldo de créditos não reconcilia a dois centavos). Os valores numéricos de conjuntos diferentes não são tratados como a mesma métrica. Nenhum percentual de atraso é inferido; "sem sinal" não significa adimplência.
- `situacaoFundo` permanece `NAO_VERIFICADO`, inclusive se todos os CRI estiverem ligados. Não inferir perda, risco, calote, recuperação ou quantum de recebimento do fundo.
- `cobertura`: quantidade de posições CRI/CRA, quantidade de posições ligadas, valores FII total e ligado, fração ligada (0–1, não percentual de risco). Nula quando não há informe; fração nula quando denominador zero/negativo ou há valor negativo. Vários lotes podem pertencer a um código; valores de posição do FII preservados, não somar MONTANTES DA EMISSÃO.
- `lacunas`: sem informe, sem lote CRI do mês, sem posições CRI/CRA, posições sem vínculo e declarações limitadas/divergentes. `aviso` é obrigatório na tela.

### O que não está no radar

CRA, análises de devedores, recebimentos específicos da classe FII, provisões, risco futuro e vínculos baseados na auditoria MXRF11. O relatório MXRF11 foi auditado à parte (três fontes) e os vínculos experimentais não viraram dados publicados. Nenhuma estrutura de RURA11 foi modificada.

## Operação

Fonte primária: [dados abertos da CVM, informes mensais CRI](https://dados.cvm.gov.br/dados/SECURIT/DOC/INF_MENSAL_CRI/DADOS/inf_mensal_cri_2026.zip). A importação é opt-in, sem coleta de rede durante GET ou num boot normal. Origem local é responsabilidade do operador; só usar ZIP original CVM. Dados sintéticos nos testes jamais devem ser importados em ambiente público.

```sh
java -jar backend/target/de-olho-no-fundo.jar \
  --spring.main.web-application-type=none \
  --fundo.importar-radar-cri=true \
  --radar-cri.competencia=2026-09 \
  --radar-cri.dir=/caminho/arquivos-oficiais
```

Omitir `--radar-cri.dir` baixa o ZIP oficial com limite de tamanho, tempo e sem redirecionamento. O leitor confere largura literal de todas as linhas dos quatro CSVs (aspas literais no formato conferido), chaves de emissão, competência, documentos gerais e versão correspondente. Escolhe maior versão do geral por CNPJ e identificador do certificado; não faz fallback de classe/ativo/passivo/crédito de versão antiga. Guarda todos os documentos do recorte mensal, não só os títulos dos fundos piloto, para detectar colisões de código antes de vincular. A transação é atômica. A repetição do mesmo SHA não duplica o lote; um novo ZIP para competência já importada é bloqueado para evitar revisão silenciosa. Retificações e atualização do lote serão uma extensão explícita futura. Não existe endpoint de escrita ou atualização automática.

Amostra de 30/09/2026: ZIP FII SHA-256 `7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe`; ZIP CRI SHA-256 `46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a`. 2.490 documentos gerais e 5.036 linhas de classe do mês, após seleção de maior versão disponível na amostra. Os arquivos originais não entram no Git.

O teste `RadarCreditoFiiPapelApiIT` usa PostgreSQL 16 + MockMvc, com casos sintéticos e ZIPs oficiais opcionais (`FUNDO_FIXTURE_MXRF_DIR`, `FUNDO_FIXTURE_CVM_PAPEL_DIR`). Teste isolado com `FUNDO_PG_TEST_RADAR_URL=jdbc:postgresql://127.0.0.1:55456/carteira_radar_teste` e usuário testador; CI usa Testcontainers.


### Cobertura documental no recorte testado

| Fundo | Posições CRI/CRA | Ligadas | Valor total (R$) | Valor ligado (R$) | Fração ligada |
|---|---:|---:|---:|---:|---:|
| KNCR11 | 153 | 115 | 8.869.439.363,73 | 6.611.319.428,15 | 74,540443% |
| KNSC11 | 149 | 119 | 2.021.670.501,09 | 1.356.591.881,43 | 67,102521% |
| MXRF11 | 98 | 0 | 3.892.924.050,08 | 0 | 0% |

KNCR11: 36 divergências de identidade, 1 código ambíguo, 1 sem registro no CRI. KNSC11: 29 divergências de identidade e 1 sem registro. MXRF11: 98 posições sem código direto. São contagens de lotes, não de títulos únicos ou de devedores. Não significam que os ativos não existam ou estejam inadimplentes.

Três exemplos documentais do KNCR11 em setembro de 2026, validados no teste de integração:

- CRI 24K1883748: classe declarada adimplente; emissão com campos positivos de créditos a vencer com atraso (R$ 97.330.081,40), créditos vencidos (R$ 24.601.326,95), parcelas em atraso e não pagos também positivos. Sinal no **lastro declarado**, sem inferência de atraso da classe ou do fundo.
- CRI 24C1475908: classe declarada em atraso, campos de lastro com total de créditos zero, logo lastro não verificado. Não inferir saldo não pago ao fundo.
- CRI 25B3552755: classe declarada adimplente; crédito declarado de R$ 314.637.432,01, sem sinal nos campos consultados. Isso não demonstra solvência nem pagamento ao fundo.
