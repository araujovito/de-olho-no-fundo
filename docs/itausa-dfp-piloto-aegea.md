# Itaúsa e investidas: ponte de reapresentações da Aegea

Recorte conferido em 11/12/2026. A ficha `/itausa/aegea#exercicios` separa a revisão contábil do exercício de 2024 da variação entre 2024 e 2025. O 3T25–3T26 continua em outro quadro.

| DRE consolidada, R$ milhões | 2024: primeira entrega (DFP 2024 v1) | 2024: revisão de setembro (DFP 2024 v3) | 2024 reapresentado (comparativo na DFP 2025 v2) | 2025 (DFP 2025 v2) | 2025 vs. 2024 comparável |
| --- | ---: | ---: | ---: | ---: | ---: |
| 3.11 · Lucro líquido consolidado | 2.048,870 | 2.396,851 | 1.803,468 | 1.280,100 | −523,368 (−29,02%) |
| 3.11.01 · Atribuível aos acionistas da Aegea | 483,199 | 773,875 | 104,025 | 712,952 | +608,927 (+585,37%) |
| 3.11.02 · Atribuível a não controladores, conferência | 1.565,671 | 1.622,976 | 1.699,443 | 567,148 | — |

A primeira revisão selecionada alterou o número de **2024** em **+R$ 347,981 mi** no consolidado e **+R$ 290,676 mi** na parcela atribuível aos acionistas da Aegea. A publicação seguinte alterou **o mesmo exercício de 2024**, em **−R$ 593,383 mi** e **−R$ 669,850 mi**, respectivamente. São diferenças entre publicações, não a queda ou a alta de 2025. A [nota explicativa 5 da DFP 2024 v3][nota5] e o [anexo do fato relevante de abril de 2026, p. 7][nota6] detalham essas pontes.

Em 2025, a parcela dos acionistas subiu sobre uma base baixa, enquanto o consolidado caiu. Usar a revisão de setembro como denominador daria −46,59% no consolidado e −7,87% na parcela dos acionistas. Essas duas variações não medem o desempenho na mesma base. A DRE aqui não mede lucro recorrente/gerencial, caixa, contribuição à Itaúsa ou lucro pro forma do ecossistema.

## Linhagem e limites

- **Identidade:** Aegea Saneamento e Participações S.A., CNPJ 08.827.501/0001-58 e código CVM 023396, escopo consolidado. Códigos das contas, anos, colunas e versões são independentes.
- **Primeira entrega de 2024:** [DFP 2024 v1, documento 145563][v1], enviada à CVM em 19/03/2025. Transcrição da DRE consolidada, p. 20 numerada do documento, conferida no XML CVM `023396DFP31-12-2024v1.xml` (DFs consolidadas, DRE, coluna do último exercício, em R$ mil). [Download do documento][download-v1]. SHA-256 do XML: `a93170a001ae07a9adfcfa57690b584200100fab90db23ae59915916760cbb7f`. A entrada XML estava completa e passou na checagem de tamanho e CRC; a transferência do ZIP inteiro foi interrompida. Os números também batem com os valores anteriores preservados na [nota 5][nota5] da v3. A v1 não consta na DRE estruturada da coleta via CSV; a transcrição não altera o resultado do extrator.
- **Revisão de setembro:** [DFP 2024 v3, documento 151964][v3], enviada em 19/09/2025. Segundo a [nota 5][nota5], houve revisão do tratamento do lucro não realizado em operações com partes relacionadas e dos tributos diferidos ligados a benefícios pós-emprego. Não apresentamos a DFP 2024 v2: não é uma sequência exaustiva de versões.
- **2024 comparável e 2025:** ambos provêm da [DFP 2025 v2, documento 156163][dfp25], enviada em 13/04/2026. Essa v2 foi selecionada explicitamente porque a CVM registra erro de carga da DRE na v1. O exercício de 2024 reapresentado está na coluna penúltima da DFP de 2025. **Não é uma versão nova da DFP 2024.**
- **Entrega, divulgação e caixa:** o [fato relevante de 11/04/2026][nota6] informa que as demonstrações auditadas saíram em 10/04/2026 e descreve mudanças de reconhecimento de receitas, perdas de crédito esperadas, capitalização de juros e equivalência patrimonial. A afirmação de que esses ajustes não afetam a geração de caixa operacional é da companhia. A ficha informa a data de envio à CVM, não um histórico auditado do horário de disponibilidade ao mercado.
- **Licença e lacunas:** [dados abertos CVM, DFP](https://dados.cvm.gov.br/dataset/cia_aberta-doc-dfp) sob ODbL. Os documentos originais não são redistribuídos; hashes e links para a coleta dos CSVs estão em `dfp-aegea.json`. A ficha não preenche lacunas com zero, não troca automaticamente de versão nem apresenta aqui séries anuais das outras empresas. Antes de usar em backtest, arquive versões e disponibilidade pública verificáveis.

## Reprodução

Da raiz, Python 3.11+ e arquivos oficiais já baixados:

```sh
python3 -B -m unittest scripts.itausa.test_extrair_dfp
python3 -B -m scripts.itausa.extrair_dfp --dfp-2024 /caminho/dfp-2024.zip \
  --dfp-2025 /caminho/dfp-2025.zip > /tmp/aegea-dfp.json
diff -u frontend/app/itausa/dfp-aegea.json /tmp/aegea-dfp.json
node --test frontend/itausa.test.mjs
```

O extrator checa se a soma de controladores e não controladores fecha com o lucro total e falha se o ZIP atualizado perder as versões selecionadas. Para reproduzir a primeira coluna, aponte a DRE consolidada do XML arquivado para as contas `3.11`, `3.11.01` e `3.11.02`, coluna `UltimoExercicio`, em R$ mil, e confira `frontend/app/itausa/aegea-primeira-dfp.mjs`. Os ajustes das revisões exigem rubrica, escopo e exercício iguais; o crescimento anual exige meses completos, rubrica, escopo, documento e respectiva versão iguais.

[v1]: https://www.rad.cvm.gov.br/ENET/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento=145563
[download-v1]: https://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&NumeroSequencialDocumento=145563
[v3]: https://www.rad.cvm.gov.br/ENET/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento=151964
[dfp25]: https://www.rad.cvm.gov.br/ENET/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento=156163
[nota5]: https://api.mziq.com/mzfilemanager/v2/d/9aa4d8c5-604a-4097-acc9-2d8be8f71593/ae76a70f-ac35-4474-5906-c6f785db928e?origin=1#page=88
[nota6]: https://www.rad.cvm.gov.br/ENETCONSULTA/frmDownloadDocumento.aspx?CodigoInstituicao=1&Tela=99&descTipo=IPE&numProtocolo=1504138&numSequencia=1028844&numVersao=1#page=7
