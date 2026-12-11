# Governança e controle da camada funda da Itaúsa (fase I5)

Esta fase cobre a fase I5 de `docs/ROTEIRO-itausa.md`. Ela lê da CVM, para a holding e para as investidas com registro, os
seguintes dados:

- partes relacionadas, remuneração por órgão e auditor (FRE);
- práticas do Informe de Governança (CGVN);
- negociação de administradores e controladores, agregada por cargo e classe (VLMO);
- programas de recompra;
- classes e códigos de negociação (FCA), para separar ON de PN.

A migração é a V24. A API está em `GET /api/companhias/{cnpj}/governanca`.

## Escopo

A lista está em `backend/src/main/resources/itausa/escopo-governanca.csv`, com o motivo de cada entrada. Ela parte do FRE
da Itaúsa (versão 2, documento 159348, entregue em 03/07/2026), cruzado com o cadastro da CVM, e tem 7 companhias:

- Itaúsa (61532644000115);
- Itaú Unibanco (60872504000123);
- Aegea (08827501000158);
- Motiva (02846056000197);
- Alpargatas (61079117000105);
- Dexco (97837181000147);
- NTS (04992714000184).

Ficam de fora, por não terem formulário na CVM:

- IUPAR e Águas do Rio Investimentos, que não estão no cadastro;
- Itautec, com registro cancelado em 15/08/2019;
- Copa Energia, sem registro;
- ITH Zux Cayman, sediada no exterior.

Um CNPJ válido fora da lista recebe 404 e um CNPJ inválido recebe 400.

## Fontes

| Conjunto | URL | Arquivos lidos |
|---|---|---|
| FRE | `https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/FRE/DADOS/fre_cia_aberta_AAAA.zip` | índice, `transacao_parte_relacionada`, `remuneracao_total_orgao`, `auditor` |
| FCA | `.../DOC/FCA/DADOS/fca_cia_aberta_AAAA.zip` | índice, `valor_mobiliario` |
| CGVN | `.../DOC/CGVN/DADOS/cgvn_cia_aberta_AAAA.zip` | índice, `praticas` |
| VLMO | `.../DOC/VLMO/DADOS/vlmo_cia_aberta_AAAA.zip` | índice, `con` (consolidado) |
| Recompras | `.../EVENTOS/RECOMPRA_ACOES/DADOS/cia_aberta_recompra_acoes.zip` | programas e quantidades |

Os dados são da CVM, sob a licença ODbL 1.0. O recorte de teste e os SHA-256 dos ZIPs coletados em 10/12/2026 estão em
`backend/src/test/resources/itausa/i5-governanca/README.md`.

## Regras de leitura

### Versões

- O índice lista todas as entregas, e cada entrega entra uma vez.
- O ZIP anual traz o detalhe só da versão mais recente. Esse detalhe é gravado uma vez, com o SHA-256 do conteúdo.
- Se a mesma leitura chega de novo, nada é gravado.
- Se a mesma versão chega com conteúdo diferente, ou a mesma entrega chega com outro link, a gravação falha e o que já
  estava gravado não muda.
- Um detalhe sem entrega no índice é recusado, porque sem o índice não há data nem link para citar.
- Duas entregas no índice com a mesma chave (companhia, data e versão) também são recusadas. É o caso de 07.857.093/0001-14
  no VLMO de 01/2026, que entra no teste por esse motivo.

### Ausente não vira zero

- Um campo vazio vira `valor: null`, com estado `nao-localizado` e um motivo.
- Saldo e montante de interesse de parte relacionada são texto livre na CVM. Alguns exemplos: "4.799.169,26", "Não há" e
  valores entre parênteses. Só os formatos sem ambiguidade (milhar brasileiro, vírgula decimal ou inteiro) viram número.
  Nos demais, o texto vem em `informado`.
- Recompra com quantidade vazia fica sem valor. Exemplo: o programa 1680 da Itaúsa não tem quantidade de ações ON, e
  ela aparece como ausente, não como zero.

### Pessoas físicas

- Nenhuma tabela da V24 tem coluna de CPF. A coluna `CPF_Auditor` nem é lida.
- O nome de parte relacionada, de auditor e de empresa do VLMO só aparece se tiver marca de pessoa jurídica. As marcas
  são S.A., S/A, Ltda, Cia, Fundação, Instituto, Fundo, Banco, Auditores e outras do mesmo tipo, e o `Tipo_Pessoa` não
  pode ser "PF". Um "sa" solto não conta, porque Sá é sobrenome.
- Quando o nome é omitido, também saem os textos livres da linha (objeto, natureza, garantia, duração e outros). Ficam
  a relação, a data e os valores.
- O campo `Tipo_Pessoa` não basta para a regra. Ele está vazio em 2024–2026, e no FRE 2023 da Dexco uma linha com
  dois nomes de pessoas físicas está marcada como PJ.
- A regra tem um custo: partes de empresas sem sufixo societário no nome também são omitidas. Isso acontece muito na
  Motiva, em nomes como "VLT x Invepar".
- `GovernancaApiIT` varre a resposta das 7 companhias atrás de CPF formatado, de texto com 11 dígitos e dos nomes de
  pessoa física do recorte.

### VLMO

- O arquivo consolidado já vem agregado por tipo de empresa, cargo, tipo de ativo e classe.
- A leitura descarta descrição, intermediário, data e preço de cada movimento. Ficam a operação (crédito ou débito), o
  tipo de movimentação e o volume.
- O saldo final é calculado como saldo inicial + créditos − débitos.
- Um mês é comparado com o seguinte, usando o saldo final calculado de um e o saldo inicial informado do outro. Toda
  diferença vira uma `descontinuidade`, mostrada como dado.
- O código de negociação (ITSA3/ITSA4) só é dado às ações da própria companhia. Ações de controlada ou controladora
  ficam sem código.

### Remuneração

A soma dos órgãos é comparada com o total que a companhia declarou para cada exercício, e o resultado é `CONFERE`,
`DIVERGE` ou `INCOMPLETO`. O exercício que termina depois da entrega é marcado como previsão.

## API

`GET /api/companhias/{cnpj}/governanca?meses=3`

- `meses` é o número de meses do VLMO, contados do mais recente para trás. O padrão é 3 e a faixa vai de 1 a 24.
- Os blocos da resposta são `companhia`, `criterio`, `classes`, `partesRelacionadas`, `remuneracao`, `auditores`, `cgvn`
  (resumo, histórico e práticas com explicação), `vlmo`, `recompras`, `documentos` e `lacunas`.
- Cada número traz `valor`, `unidade`, `estado` e `origem`. A origem tem arquivo, linha (ou linhas, em soma), versão,
  documento, data de entrega, SHA-256 do ZIP e link do documento na CVM.
- A URL do ZIP e a data da coleta aparecem uma vez em cada documento, para o JSON não repetir os mesmos dados.
- Uma companhia da lista sem dado importado responde 200, e as lacunas vêm descritas em `lacunas`.

As amostras estão em `frontend/scripts/amostras/itausa-i5-governanca-61532644000115.json` (Itaúsa) e
`itausa-i5-governanca-97837181000147.json` (Dexco). `GovernancaApiIT` gera as duas a partir do recorte, com
`-Damostras.atualizar=true`.

## O que os documentos mostram (recorte de 10/12/2026)

- **Partes relacionadas.** O FRE 2026 da Itaúsa tem 30 transações na versão 2 (documento 159348, entregue em 03/07/2026),
  como no roteiro. A versão 1 é o documento 158624, de 29/05/2026.
- **Remuneração da Itaúsa.** A soma dos órgãos é igual ao total declarado nos quatro exercícios:
  - 2023: R$ 46.355.136;
  - 2024: R$ 49.399.354;
  - 2025: R$ 51.469.626;
  - 2026, previsão: R$ 59.920.000.
- **Remuneração da Dexco.** A soma também confere nos quatro exercícios.
- **Auditor da Itaúsa.** BDO RCS Auditores Independentes (CNPJ 54.276.936/0001-79).
- **CGVN 2026.**
  - Itaúsa (documento 159892): 40 práticas adotadas, 4 parciais, 4 não adotadas e 6 que não se aplicam.
  - Dexco: 45 adotadas, 3 parciais, 0 não adotadas e 6 que não se aplicam.
  - Aegea e NTS não entregaram CGVN entre 2023 e 2026.
- **Classes.** No FCA, a ação ON da Itaúsa é a ITSA3 e a PN é a ITSA4, ambas no Nível 1.
- **VLMO da Dexco.** Entre 07/2026 e 08/2026 há 32 posições em que o saldo inicial de agosto é a metade do saldo final
  calculado de julho. Exemplo: o grupo controlador, em ações ON, termina julho com 1.049.288.770 e começa agosto com
  524.644.385. O arquivo não traz o motivo.
- **VLMO da Itaúsa.** Não há descontinuidade nos 10 meses importados.
- **Recompras da Itaúsa.** O programa mais recente é o 1680, deliberado em 15/05/2023, com prazo até 16/11/2024 e
  10.000.000 de ações PN.

## Como importar

```
scripts/importar-itausa-governanca.sh            # 2023 a 2026
scripts/importar-itausa-governanca.sh 2025 2026
GOVERNANCA_DADOS=/caminho scripts/importar-itausa-governanca.sh 2026
```

Sem `GOVERNANCA_DADOS`, o importador baixa os ZIPs da CVM durante a execução. Com essa variável, ele usa os ZIPs
existentes e monta o diretório apenas para leitura. Inclua também o ZIP de recompras, mesmo ao selecionar um único ano.
As recusas ficam no log e não interrompem a importação.

## Lacunas

- Controle e posição acionária vêm de `/controle`, implementado na fase I1; a tela `/itausa/governanca` combina
  essa rota com `/governanca`.
- A API de amostras cobre apenas os conjuntos de empresa e meses gravados. A ausência de amostra não comprova que a
  empresa deixou de entregar dados.
- A importação completa e a conferência pela API para as sete companhias do escopo ainda precisam ser validadas.
