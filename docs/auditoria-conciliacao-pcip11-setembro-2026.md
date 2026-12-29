# PCIP11 — diagnóstico de conciliação, setembro/2026 (não publicado)

## Fontes fixadas

- [Relatório gerencial FNET 1356052](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1356052), [PDF original](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1356052), 27 páginas, 2.769.897 bytes, SHA-256 `318c1db5ad10c6923ee80e270cfdcfc5c5bfdc9de46cb2f437db41c05b121a03`. Capa: setembro/2026; p.2: PCIP11, CNPJ 28.729.197/0001-13; p.8: 88 CRIs e cinco operações estruturadas; pp.13–18: linhas numeradas com código B3, emissor abreviado, montante MTM em R$ milhões com uma casa decimal. O [protocolo oficial FNET](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarProtocoloDocumentoCVM?idDocumento=1356052) confirma versão 1, referência 30/09/2026 e entrega em 21/10/2026 às 18:32.
- [Informe trimestral CVM 2026](https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip), SHA-256 `7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe`: referência **30/09/2026 v1**, CNPJ confirmado, entrega 13/11/2026, registro lógico 847 em `inf_trimestral_fii_geral_2026.csv`; posições em `inf_trimestral_fii_ativo_2026.csv`.
- [Cadastro mensal CRI CVM 2026](https://dados.cvm.gov.br/dados/SECURIT/DOC/INF_MENSAL_CRI/DADOS/inf_mensal_cri_2026.zip), SHA-256 `46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a`; competência **01/09/2026**, versões mais altas das declarações da mesma competência/CNPJ/certificado. Junção geral/classe pela identidade completa; conservamos referências aos registros lógicos e cada versão.

Não usar a carta de novembro pós-consolidação como substituta para setembro. O relatório de setembro pp.3–4 descreve o calendário de aprovação ainda em curso; o de novembro [FNET 1418941 p.6](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1418941) informa outra composição após consolidação. Não juntar automaticamente fundos predecessores ou códigos distintos.

## Método e resultado

Agrupamento de lotes **somente por código B3 explícito** do campo Emissor no trimestral. Todos os lotes do grupo precisam compartilhar CNPJ válido, emissão e série numérica; a chave inversa do FII não pode identificar outro código. Um grupo tem de corresponder a exatamente uma linha gerencial com código igual e emissora compatível, e o registro CRI precisa provar, nos dois sentidos, **um código, uma chave e um único registro lógico de classe** na competência. O CNPJ do emissor é validado por dígito verificador, podendo apenas restaurar zero inicial, nunca dígito interno. As abreviaturas de emissora no PDF são conferidas por Companhia_Emissora e CNPJ no CSV oficial. Só **depois** dessa identidade, verifica-se a diferença entre valor agregado CVM e MTM da carta: até R$50.000, correspondente a meia unidade impressa de R$0,1 milhão, não é tolerância para identificar título. Sem rateio, sem aproximação pelo nome, pelo peso ou pelo valor, sem inferir devedor.

A extração é perfil documental específico: hash fixo, `pdftotext -layout`, seis páginas, 93 linhas numeradas em sequência e 88 códigos CRI únicos; rejeita ausência/ambiguidade de linha/código, alias desconhecido e somas diferentes. Não é parser provado para qualquer relatório futuro. As cinco operações estruturadas são excluídas da associação direta; não transformamos cotas de FIIs em créditos subjacentes. A carta imprime R$1.441,7 milhões do conjunto; soma das 88 linhas CRI R$1.223,0 milhões e cinco operações R$218,6 milhões, total R$1.441,6 milhões. O impresso agregado e a soma das linhas arredondadas são mantidos distintos.

| Métrica | Resultado |
|---|---:|
| Carteira trimestral completa | 179 linhas / R$ 1.599.599.903,24 |
| CRI/CRA direto declarado | 165 lotes / R$ 1.212.530.594,59 |
| Códigos distintos da parcela direta | 90 |
| Códigos no relatório gerencial | 88 |
| Candidatos estritos | **72 códigos / 118 lotes** |
| Valor CVM dos candidatos | **R$ 1.009.901.235,97** |
| Fração da parcela direta CVM candidata | **83,2887%** |
| Não conciliados | 18 códigos / 47 lotes / R$ 202.629.358,62 |

Este é um diagnóstico candidato, **não revisão/publicação da conciliação**. Os 83,2887% são sobre a parcela direta CVM em setembro; não equivalem a percentual do PL, títulos atuais, perda, inadimplência ou exposição confirmada por devedor. Dois códigos só existentes no trimestral (19H0263644, 22K0643655) declaram valor zero; mantidos no denominador de contagem, não significam inexistência jurídica nem encerramento.

## Lacunas preservadas

| Grupo de evidência | Códigos | Valor CVM (R$) |
|---|---:|---:|
| Cadastro CRI não confirma código/chave bidirecional e/ou CNPJ inválido | 14 | 64.573.253,81 |
| Divergência da emissora abreviada gerencial | 1 | 106.616.922,13 |
| Diferença de valor além da unidade de impressão | 1 | 31.439.182,68 |
| Sem linha correspondente no relatório | 2 | 0,00 |

A classificação por problema no JSON é não exclusiva. Exemplos exatos para investigar documentos, não adivinhar:

- **26F3683226**: relatório p.13 nº 1 declara Opea, R$106,6 milhões. CVM lotes 8226, 8298, 8312 totalizam R$106.616.922,13 com Província (CNPJ 04.200.649/0001-07, emissão 171 série 1); registro CRI geral 12568/classe 22196 v1 (certificado BRPVSCCRIAB4) confirma essa chave. Não presumir mudança de securitizadora nem aceitar pelo valor.
- **24L1786760 (Buriti)**: relatório p.13 nº 5, R$41,9 milhões; lotes 8218/8290 somam R$31.439.182,68, diferença de -R$10.460.817,32. Emissão 225 série 1, Riza, registro geral 15547/classe 28056 v1 (BRIMWLCRIL07) confirma identidade; não confirma causa da diferença, nem ratear sobra.
- **24J2922844**: relatório p.16 nº 60, Vert; trimestral registro 8274 traz CNPJ literal `2500568300109` (dígitos não conferem), R$5.062.311,64; registro CRI geral 21074/classe 41571 v1 declara 25.005.683/0001-09, emissão 134 série 12. Não reconstruir zero interno.
- **24D3314338**: relatório p.16 nº 53 MTM R$6,6 milhões; sete lotes somam R$6.608.494,82. Embora associados ao mesmo código, chave Canal 41.811.375/0001-19 93/1 e certificado BRCASCCRI3G9, o cadastro contém dois registros de classe Sênior na mesma versão 1 (geral 23308, classes 46437 e 46438). Divergem em Valor_Certificados (R$28.929.004,11 e R$28.929.616,38) e Rendimentos (R$0 e R$615.205,13). Nenhum registro é escolhido. A revisão independente excluiu o grupo da cobertura candidata; não é prova de perda nem de pagamento pelo fundo.
- **23H0190135**: PDF p.15 nº 43 e 15 lotes CVM totalizando R$8.775.473,55, chave Opea 186/1; registro classe 5131 (geral 3172, v1) traz série 2 para código, e classe 5130 traz 23H0190188 na série 1. Não substituir código ou chave.
- **23C2829803**: relatório p.18 nº 83, CVM série 2 (emissão 146); registro CRI classe 4627 declara série 3, e a série 2 tem códigos 23C2830001/23F2354336 nos registros 4628/13126. Bloquear conflito sem atribuir culpa ou identificar devedor.

## Execução repetível

```sh
python scripts/auditar_conciliacao_pcip11.py \
  --fii /pasta/inf_trimestral_fii_2026.zip \
  --cri /pasta/inf_mensal_cri_2026.zip \
  --pdf /pasta/1356052.pdf > auditoria-pcip11.json
```

O JSON conserva as posições/lotes, códigos, chave, referência, montante, diferença, responsáveis institucionais declarados, provas do registro geral/classe inclusive alternativas conflitantes e lacunas, sem gravação em banco. A auditoria não altera gate ou API, não envia arquivos nem publica dados. Requer Python 3 e Poppler. Os testes sintéticos e o teste de fontes exatas são executados com:

```sh
PCIP11_FII=/pasta/inf_trimestral_fii_2026.zip \
PCIP11_CRI=/pasta/inf_mensal_cri_2026.zip \
PCIP11_PDF=/pasta/1356052.pdf \
PYTHONPATH=scripts python -m unittest -v scripts/test_auditar_conciliacao_pcip11.py
```

Se algum hash mudar, revisar fontes antes de reprocessar. Para uma futura conciliação versionada, decidir com revisão independente se os 72 grupos podem entrar como cobertura parcial; não extrapolar lacunas e não inferir alterações de emissor ou devedor.
