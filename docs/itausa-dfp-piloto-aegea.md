# Itaúsa e investidas: piloto de balanços anuais da Aegea

Recorte conferido em 10/12/2026. A ficha `/itausa/aegea#exercicios` compara dois exercícios completos, sem atualizar o site público. O 3T25–3T26 continua separado.

| DRE consolidada, R$ milhões | 2024 na entrega anterior (DFP 2024 v3) | 2024 reapresentado (DFP 2025 v2) | 2025 (DFP 2025 v2) | 2025 vs. 2024 comparável |
| --- | ---: | ---: | ---: | ---: |
| 3.11 · Lucro líquido consolidado | 2.396,851 | 1.803,468 | 1.280,100 | −29,02% |
| 3.11.01 · Atribuível aos acionistas da Aegea | 773,875 | 104,025 | 712,952 | +585,37% |
| 3.11.02 · Atribuível a não controladores | 1.622,976 | 1.699,443 | 567,148 | — |

A base é baixa na parcela dos acionistas: ela aumentou R$ 608,927 mi, enquanto o consolidado caiu R$ 523,368 mi. Usar o DFP 2024 v3 como denominador daria −46,59% no consolidado e −7,87% na parcela dos acionistas. Essas duas variações não representam a comparação na mesma base. A DRE aqui não mede lucro recorrente/gerencial, caixa, contribuição à Itaúsa ou lucro pro forma do ecossistema.

## Linhagem e limites

- **Identidade:** Aegea Saneamento e Participações S.A., CNPJ 08.827.501/0001-58 e código CVM 023396, no escopo consolidado. Os códigos das contas, anos, colunas e versões são independentes.
- **2024, antes da reapresentação mais recente:** [DFP 2024 v3, documento 151964](https://www.rad.cvm.gov.br/ENET/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento=151964), enviado em 19/09/2025. Não é a primeira entrega: o catálogo lista as versões 1 e 2 de março, mas a DRE estruturada do ZIP consultado só contém a v3. A [nota explicativa do DFP 2024 v3](https://api.mziq.com/mzfilemanager/v2/d/9aa4d8c5-604a-4097-acc9-2d8be8f71593/ae76a70f-ac35-4474-5906-c6f785db928e?origin=1#page=90) registra valores ainda anteriores de R$ 2.048,870 mi no consolidado e R$ 483,199 mi na controladora; esses valores não foram extraídos como uma observação estruturada das primeiras entregas nem usados na ficha ou no cálculo.
- **2024 comparável e 2025:** ambos provêm do [DFP 2025 v2, documento 156163](https://www.rad.cvm.gov.br/ENET/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento=156163), recebido em 13/04/2026. Sua v2 é selecionada explicitamente porque a CVM registra erro de carga da DRE na v1. O exercício de 2024 reapresentado está na coluna penúltima, não no ZIP do ano de 2024.
- **Data pública é diferente da data de recebimento:** o [fato relevante de 11/04/2026](https://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&Tela=99&descTipo=IPE&numProtocolo=1504138&numSequencia=1028844&numVersao=1) declara que as demonstrações auditadas saíram em 10/04 e descreve ajustes de receita, perdas de crédito esperadas e equivalência patrimonial. A afirmação de que os ajustes não afetam a geração de caixa é da companhia, não verificação independente de liquidez.
- **Licença e lacunas:** [dados abertos CVM, DFP](https://dados.cvm.gov.br/dataset/cia_aberta-doc-dfp) sob ODbL. Os ZIPs não são redistribuídos; hashes e links estão em `dfp-aegea.json`. Não há preenchimento com zero, troca automática de versão, reconciliação com pro forma, acesso histórico completo por data nem séries anuais das outras sete fichas. Antes de usar em backtest, arquivar versões completas e carimbos de disponibilidade verificáveis; data de recebimento não substitui horário de publicação.

## Reprodução

Da raiz, Python 3.11+ e arquivos oficiais já baixados:

```sh
python3 -B -m unittest scripts.itausa.test_extrair_dfp
python3 -B -m scripts.itausa.extrair_dfp --dfp-2024 /caminho/dfp-2024.zip \
  --dfp-2025 /caminho/dfp-2025.zip > /tmp/aegea-dfp.json
diff -u frontend/app/itausa/dfp-aegea.json /tmp/aegea-dfp.json
```

A variação é calculada apenas a partir das colunas do mesmo documento, mesma rubrica e escopo, com base positiva e sem virar de lucro para prejuízo. O extrator checa se o lucro total fecha com controladores e não controladores e falha se o ZIP atualizado deixar de preservar as versões selecionadas. O próximo lote deve escolher, para cada empresa, versões e métricas justificadas, sem substituir lacunas por dados da holding.
