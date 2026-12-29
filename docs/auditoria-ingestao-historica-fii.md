# Revisão independente da ingestão histórica FII (2016–2026)

## Achados e correções

- **HTTP**: classificar pelo cabeçalho antes de consumir páginas de erro. Antes uma resposta 429/503 maior que o limite de ZIP era classificada como arquivo enorme (sem retentativa, sem observar Retry-After); 404 lento poderia ser classificado como timeout. Agora o corpo não-200 é cancelado e o código/Retry-After preservados. O limite de 16 MiB e o timeout de 90s permanecem para cada resposta 200; até 3 tentativas, espera inicial de 2s duplicada, máximo de 30s por espera (se servidor exige mais, falha), pausa de 1,5s por obtenção. O limite de 90s é por tentativa, não por ano. ZIP expandido mantém limite de 96 MiB.
- **Chave do informe**: data + versão numérica. Antes a ordem lexical v10 < v2 e grafias v01/v1 representavam duas chaves iguais no banco. Agora recusa duplicidade lógica e preserva a ordem de versões numéricas, inclusive cabeçalhos legados 2016–2020.
- **Precisão mensal**: valor patrimonial da cota que não cabe sem arredondar na escala de 16 casas é recusado explicitamente, não silenciosamente modificado.
- **Precisão trimestral**: a escala antiga V4 (`quantidade numeric(30,8)`, `valor/valor_total numeric(28,10)`) arredondava valores declarados sem erro. V33 remove a escala fixa dessas três colunas, sem afetar as tabelas do regime Fiagro. Não muda posições antigas por aproximação. A API entrega a representação numérica decimal; consumidores JS devem considerar limites do Number, e a fonte exata continua no ZIP e no banco.

## Evidência histórica e reparo explícito

Varredura dos 22 ZIPs oficiais 2016–2026 (nove classes do catálogo e RURA11 no regime FII) encontrou duas linhas acima das escalas antigas:

| Classe | Referência/v | Registro CSV | Campo | Declarado | Valor da escala antiga |
|---|---|---:|---|---:|---:|
| MXRF11, 97521225000125 | 2021-06-30 v1 | 23011 | valor | 0.00000000000027 | 0 |
| MXRF11, 97521225000125 | 2022-09-30 v1 | 29866 | quantidade | 783955.003802895 | 783955.00380290 |

ZIP [2021](https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2021.zip), SHA-256 `a099a3504addc22228b0c20a8ba591f7f6dbe3414626c0161f159409288df600`; ZIP [2022](https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2022.zip), SHA-256 `bb28ef3d7787a9b1cceb3c67a9560349f904908f81b1bbefaeb1d82006b37906`. São valores declarados pelo administrador, não confirmação independente de saldos. A fração ínfima do valor não foi reinterpretada como zero. Essa análise não comprova a precisão de todo fundo ou de todo arquivo fora do recorte.

Uma nova carga após V33 preserva os decimais. Em base anterior, a migração **não recupera os dígitos perdidos**; a repetição do importador normal pode reaproveitar o manifesto. Não afirmar exatidão enquanto não verificar essas linhas. Use somente banco de teste/migração revisado e ZIPs locais efetivamente originais; nenhuma carga automática de reparo. O comando opera em uma versão exata, sem baixar, sem alteração de ticker, e recusa recortes conflitantes:

```sh
java -jar backend/target/de-olho-no-fundo.jar \
  --spring.main.web-application-type=none \
  --fundo.reparar-precisao-fii=true \
  --reparo-fii.dir=/pasta/zip-oficial-original \
  --reparo-fii.ticker=MXRF11 \
  --reparo-fii.referencia=2021-06-30 \
  --reparo-fii.versao=1
# repetir com --reparo-fii.referencia=2022-09-30 (versão 1)
```

O reparo exige igualdade do SHA-256 do ZIP original, hash de conteúdo, fonte, data de entrega, nome informado, total de linhas, metadados de cada posição, ordem e registro CSV. Para cada quantidade/valor e total, o anterior precisa ser idêntico ao original ou ao resultado exato do arredondamento HALF_UP na escala antiga. Não compara por tolerância. Qualquer outro desvio recusa **toda** a transação. Não retoca classe/versão, não troca proveniência nem reabre manifesto. Se existir conciliação da mesma versão, recusa reparo para exigir revisão independente. Em operação já reparada, nova execução retorna zero. Em reparo aplicado, grava os valores anterior/exato de cada linha e total, hashes e timestamp na tabela `reparo_precisao_fii`. Não executar junto com o importador normal. Se o arquivo originalmente aceito não estiver disponível com o mesmo hash, parar e recuperar o acervo: não relaxar a validação para outro ZIP.

## Validação

Regressões HTTP e chaves reproduzidas antes da correção; nova suíte exercita 429 com corpo acima do limite, Retry-After longo, 404 com corpo acima do limite, v2/v9/v10 e v01/v1 em cabeçalho legado, precisão mensal e as duas linhas oficiais. Prova do reparo testada para valores antigos arredondados, recarga sem alteração, outro SHA, outro registro e valor não compatível com arredondamento. Testes históricos oficiais do RURA11 continuam passando. A migração/runner devem ser validados em PostgreSQL descartável (carga fresca e base migrada); não foram aplicados a produção.
