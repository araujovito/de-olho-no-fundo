# Radar documental de FIIs de papel — informes mensais de CRI e CRA

## Contrato para o frontend

`GET /api/fundos/papel/{ticker}/radar-credito?dataReferencia=2026-09-30`

- Aceita os fundos do catálogo; fora do catálogo (inclusive RURA11) retorna 404. Sem data explícita, usa o último informe trimestral importado, por data e maior versão nessa data. Com data explícita usa precisamente aquela referência, sem retroceder.
- `fonteFii` contém a data, versão, data de entrega, URL, CSVs, SHA-256 e coleta do trimestre. `fonteCri` e `fonteCra` descrevem os respectivos lotes mensais quando disponíveis. Cada objeto informa competência mensal (primeiro dia do mês), URL, SHA-256, coleta e contagens de documentos/CSV. A data da posição continua em `fonteFii`.
- Os documentos são do mesmo mês, mas não são uma medição simultânea. Não apresentar a situação da classe como atual; manter as datas à vista.
- `posicoes`: linhas do informe trimestral do tipo CRI, CRA ou CRI/CRA, sem agregar por emissor/devedor. Cada linha preserva a ordem, registro CSV, código direto, tipo, emissor, CNPJ, emissão, série e valor **do FII**.
- `vinculo`: `CONFIRMADO_CODIGO_CHAVE`, `SEM_CODIGO_DIRETO`, `SEM_LOTE_CRI`, `SEM_REGISTRO_CRI`, `SEM_LOTE_CRA`, `SEM_REGISTRO_CRA`, `CODIGO_AMBIGUO` ou `IDENTIDADE_DIVERGENTE`. O código precisa constar no campo emissor do informe FII, com número de registro. Deve haver exatamente um registro de classe da competência, do tipo correspondente ao código, com o mesmo CNPJ válido e números positivos e coincidentes de emissão e série. Com um vínculo confirmado, `tipoInforme` indica `CRI` ou `CRA` e identifica a fonte mensal usada. Se o tipo explícito do informe FII contradiz o código, a posição fica sem vínculo. A classe de posição `CRI/CRA` só é resolvida pelo código direto. Valor, nome e similaridade ficam fora dos critérios. Mesmo código em vários documentos ou classes é uma colisão e fica sem escolha automática.
- `evidencia` é nula quando não há vínculo. Quando há, registra CNPJ securitizadora, identificador certificado, emissão, série, versão, entrega, registro geral, `classe` e `lastro`. A classe declara o ISIN, tipo, situação como veio e número de registro CSV. Lastro registra campos de ativo/passivo e de créditos com o número de registro de cada CSV. **Montantes do lastro são da emissão, não do fundo, nem necessariamente da classe.** Não somá-los entre classes ou posições.
- `classe.estado` é `ADIMPLENTE_DECLARADO`, `EM_ATRASO_DECLARADO` ou `NAO_VERIFICADO`. A declaração não prova repasse ou recebimento de parcela pelo FII.
- `lastro.estado` é `SINAL_DECLARADO` (valores positivos em ambos os demonstrativos nos campos de atraso/não pagamento), `SEM_SINAL_NOS_CAMPOS` (zeros explícitos nesses campos com créditos positivos), `NAO_VERIFICADO` (valor ausente/negativo ou saldo zero sem sinal) ou `NAO_VERIFICADO_DIVERGENCIA` (um conjunto de campos informa sinal, outro não, ou a decomposição do saldo de créditos não reconcilia a dois centavos). Os valores numéricos de conjuntos diferentes não são tratados como a mesma métrica. Nenhum percentual de atraso é inferido; "sem sinal" não significa adimplência.
- `situacaoFundo` permanece `NAO_VERIFICADO`, inclusive se todos os CRI estiverem ligados. Não inferir perda, risco, calote, recuperação ou quantum de recebimento do fundo.
- `cobertura`: quantidade de posições CRI/CRA, quantidade de posições ligadas, valores FII total e ligado, fração ligada (0–1, não percentual de risco). Nula quando não há informe; fração nula quando denominador zero/negativo ou há valor negativo. Vários lotes podem pertencer a um código; valores de posição do FII preservados, não somar MONTANTES DA EMISSÃO.
- `lacunas`: sem informe, sem lote CRI do mês, sem lote CRA do mês quando há posição CRA explícita ou com código CRA direto, sem posições CRI/CRA, posições sem vínculo e declarações limitadas/divergentes. A interface mantém o `aviso` visível.

### Filtros e paginação de posições

```text
GET /api/fundos/papel/KNCR11/radar-credito?dataReferencia=2026-09-30&vinculo=CONFIRMADO_CODIGO_CHAVE&pagina=2&tamanhoPagina=10
```

- Filtros opcionais combinados por interseção: `codigo` direto (CRI ou CRA na grafia oficial maiúscula), `vinculo`, `estadoClasse` e `estadoLastro`. Filtrar por estado exige evidência correspondente. Posições sem evidência podem ser isoladas pelo estado do vínculo.
- Sem filtro e sem parâmetros de página, todas as posições são retornadas como no contrato anterior e `paginacao` vale null. Quando solicitado, o recorte usa `pagina` inicial 1 e `tamanhoPagina` padrão 50, com limite de 100. Valores fora do domínio retornam 400.
- A ordem é a do informe (`ordem` ascendente). Página posterior à última retorna lista vazia e preserva os totais. `paginacao` informa `pagina`, `tamanhoPagina`, `totalPaginas`, `totalPosicoes`, `coberturaFiltrada` e `filtro`. Os totais filtrados cobrem todo o filtro antes de paginar. Sem informe, a cobertura filtrada é nula. Com informe e zero correspondências, as contagens e valores são zero e a fração é nula.
- A `cobertura`, as `lacunas` e as fontes no primeiro nível sempre descrevem todo o informe da competência. O filtro ou a página não muda a interpretação da ausência de vínculo.

Os eventos de atos e comunicados oficiais ficam na [API de eventos documentais](api-eventos-credito-fiis-papel.md), separada do estado declarado no informe mensal.

### O que não está no radar

Análises de devedores, recebimentos específicos da classe FII, provisões, risco futuro e vínculos baseados na auditoria MXRF11. O relatório MXRF11 foi auditado à parte (três fontes) e os vínculos experimentais não viraram dados publicados. Nenhuma estrutura de RURA11 foi modificada.

## Operação

Fontes primárias: [informes mensais CRI](https://dados.cvm.gov.br/dataset/securit-doc-inf_mensal_cri) e [informes mensais CRA](https://dados.cvm.gov.br/dataset/securit-doc-inf_mensal_cra), da CVM. A importação é opt-in, sem coleta de rede durante GET ou num boot normal. Origem local é responsabilidade do operador; só usar ZIP original CVM. Dados sintéticos nos testes jamais devem ser importados em ambiente público.

```sh
java -jar backend/target/de-olho-no-fundo.jar \
  --spring.main.web-application-type=none \
  --fundo.importar-radar-cri=true \
  --radar-cri.competencia=2026-09 \
  --radar-cri.dir=/caminho/arquivos-oficiais

java -jar backend/target/de-olho-no-fundo.jar \
  --spring.main.web-application-type=none \
  --fundo.importar-radar-cra=true \
  --radar-cra.competencia=2026-09 \
  --radar-cra.dir=/caminho/arquivos-oficiais
```

Omitir o diretório do importador escolhido baixa o ZIP oficial com limite de tamanho, tempo e sem redirecionamento. O leitor confere largura literal de todas as linhas dos quatro CSVs (aspas literais no formato conferido), chaves de emissão, competência, documentos gerais e versão correspondente. Escolhe maior versão do geral por CNPJ e identificador do certificado; não faz fallback de classe/ativo/passivo/crédito de versão antiga. Guarda todos os documentos do recorte mensal, não só os títulos dos fundos piloto, para detectar colisões de código antes de vincular. A transação é atômica. A repetição do mesmo SHA não duplica o lote; um novo ZIP para competência já importada é bloqueado para evitar revisão silenciosa. Retificações e atualização do lote serão uma extensão explícita futura. Não existe endpoint de escrita ou atualização automática.

Amostra de 30/09/2026: ZIP FII SHA-256 `7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe`; ZIP CRI SHA-256 `46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a`. 2.490 documentos gerais e 5.036 linhas de classe do mês, após seleção de maior versão disponível na amostra. Para CRA, foi usado o [ZIP CVM mensal de 2026](https://dados.cvm.gov.br/dados/SECURIT/DOC/INF_MENSAL_CRA/DADOS/inf_mensal_cra_2026.zip), SHA-256 `f298d747f265f87db6dcd5f9aaf5e5063ca20fc266d8729ce06dd61b3fe0a96b`. O recorte de setembro tem 656 documentos gerais e 1.194 linhas de classe vigentes. O parser CRA lê as abas `geral`, `classe`, `ativo_passivo` e `direitos_creditorios`. O campo agregado `lastro.creditos` representa `Direitos_Creditorios` no ativo/passivo do CRA e `Creditos` no do CRI. A V28 separa os lotes, as classes e as emissões no banco por tipo de certificado. Os arquivos originais não entram no Git.

O teste `RadarCreditoFiiPapelApiIT` usa PostgreSQL 16 + MockMvc, com casos sintéticos e ZIPs oficiais opcionais (`FUNDO_FIXTURE_MXRF_DIR`, `FUNDO_FIXTURE_CVM_PAPEL_DIR` e `FUNDO_FIXTURE_CVM_CRA_DIR`, diretórios dos arquivos CRI, FII e CRA, respectivamente). Teste isolado com `FUNDO_PG_TEST_RADAR_URL=jdbc:postgresql://127.0.0.1:55456/carteira_radar_teste` e usuário testador; CI usa Testcontainers.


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


A validação do CRA no recorte oficial conferiu a importação das 1.194 classes,
a evidência de classe do certificado `CRA020001P7` e as 98 posições MXRF11 sem
vínculo. A posição usada para provar o cruzamento positivo com esse CRA é
sintética. No recorte trimestral oficial FII conferido não apareceu código CRA
direto no campo emissor, então o teste não comprova exposição real de um FII
àquele certificado. O estado do fundo permanece `NAO_VERIFICADO`.

### MXRF11 com vínculo da conciliação revisada

Quando a conciliação MXRF11 da referência trimestral tem revisão vigente,
o radar pode usar os códigos comprovados pelas três fontes mesmo quando o
CSV trimestral não imprime o código individual. O fallback exige o hash do ZIP
trimestral, a versão e o número exato do registro. O cadastro mensal do radar
precisa confirmar de novo a chave e a linha de classe usada na prova. Um código
direto existente no CSV tem precedência.

O campo opcional `conciliacaoRevisada` da posição ligada informa
`codigo`, `snapshotSha256`, `relatorioUrl`, `pagina`, `linha` e
`registrosClasseCri`. Sem revisão, depois de revogação ou com fonte divergente,
o radar mantém as lacunas originais. O valor exibido continua sendo o da
posição trimestral do fundo. A associação também habilita o cruzamento
documental na consulta de eventos por fundo.

O [OpenAPI 3.1](openapi-radar-credito-fiis-papel.yaml) reúne os esquemas dos
endpoints de radar mensal e de eventos com exemplos sintéticos.

## Vigência da fonte
Observação mensal divergente ou pendente de leitura suspende somente o vínculo do tipo (CRI ou CRA) e competência correspondentes; recorte idêntico não suspende. Uma divergência no informe trimestral suspende toda a carteira naquela referência. O estado `FONTE_CONTESTADA` preserva valores históricos, origem e código literal (não código inferido), sem classe, lastro ou conciliação revisada. As lacunas `FONTE_TRIMESTRAL_CONTESTADA`, `FONTE_CRI_CONTESTADA` e `FONTE_CRA_CONTESTADA` distinguem contestação de ausência de lote. A cobertura mede ligação documental, não exposição atual ou ausência de risco.
