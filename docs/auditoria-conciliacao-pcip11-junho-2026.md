# PCIP11 — validação independente de segunda competência (junho/2026)

**Diagnóstico local, candidato; não publicado.** Fonte específica de junho, sem extrapolação de setembro ou de novembro após consolidação.

## Fontes

- [FNET 1261593](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1261593), [PDF original](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1261593), 24 páginas, 1.582.641 bytes, SHA-256 `407bd082f9035f108afbef306bc45929dd8723d176a1da1cc9535e8fac22115c`. Protocolo referência 30/06/2026, entrega 21/07/2026 às 19:39; capa junho/2026 e p.2 ticker PCIP11 CNPJ 28.729.197/0001-13. P.5 declara 81 CRIs e cinco operações estruturadas. A tabela detalhada está **pp.11–16**, linhas 1–86. Não usamos códigos das notas de watchlist, comentários ou assembleias (p.5, 19, 21).
- [Trimestral CVM 2026](https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip), SHA-256 `7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe`: CNPJ da classe, **30/06/2026 v1**, entrega 13/08/2026, registro lógico 846 em `inf_trimestral_fii_geral_2026.csv`.
- [Cadastro mensal CRI 2026](https://dados.cvm.gov.br/dados/CRI/DOC/INF_MENSAL/DADOS/inf_mensal_cri_2026.zip), SHA-256 `46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a`: **01/06/2026**, versões mais altas da mesma competência/CNPJ/certificado, nunca as versões observadas em setembro. Referências próprias de Companhia_Emissora/alias (registro lógico Opea 332, Província 11157, Riza 12627, Habitasec 16346, Bari 17907, Vert 20282, Canal 22738, Leverage 24131).

O mesmo algoritmo de [setembro](auditoria-conciliacao-pcip11-setembro-2026.md) foi aplicado sem alterar os critérios de associação, sem ratear e sem usar valor como identidade. Um novo perfil com PDF, páginas, contagens, somas e competência fixados mantém a revisão explícita por fonte. A associação por código explícito e chave completa bidirecional exige emissora compatível; depois valida o MTM gerencial pela margem de arredondamento de R$50 mil. A revisão independente posterior tornou explícito o requisito de um único registro lógico de classe CRI na competência: o conflito de 24D3314338 foi excluído nos dois recortes. Os novos JSONs são determinísticos para os mesmos hashes das fontes e substituem apenas o diagnóstico candidato, não as fontes.

## Resultado por competência

| Métrica | Junho/2026 | Setembro/2026 |
|---|---:|---:|
| Carteira trimestral, linhas | 158 | 179 |
| Carteira trimestral, valor (R$) | 1.571.734.160,00 | 1.599.599.903,24 |
| CRI/CRA direto: lotes | 144 | 165 |
| CRI/CRA direto: códigos distintos | 83 | 90 |
| CRI/CRA direto: valor CVM (R$) | 1.130.104.109,78 | 1.212.530.594,59 |
| CRIs com código no relatório | 81 | 88 |
| MTM CRI: soma das linhas impressas (R$ mi) | 1.140,0 | 1.223,0 |
| Operações estruturadas excluídas | 5 | 5 |
| MTM estruturadas: soma das linhas (R$ mi) | 212,4 | 218,6 |
| Candidatos estritos: códigos / lotes | **67 / 116** | **72 / 118** |
| Candidatos estritos: valor CVM (R$) | **1.003.030.993,57** | **1.009.901.235,97** |
| Fração do valor direto candidata | **88,7556%** | **83,2887%** |
| Não conciliado: códigos / lotes | 16 / 28 | 18 / 47 |
| Não conciliado: valor CVM (R$) | 127.073.116,21 | 202.629.358,62 |

O total gerencial impresso de junho é R$1.353,0 milhões (p.16). A soma das 86 linhas arredondadas é R$1.352,4 milhões; preservar a diferença de R$0,6 milhão, não distribuir pelos títulos e não confundir com o valor do trimestral. Nenhum código gerencial ficou completamente sem lote CVM em nenhum dos dois recortes; em ambos, os códigos 19H0263644/22K0643655 aparecem somente no trimestral, valor declarado zero, sem inferir encerramento.

Há 83 códigos do trimestral comuns aos dois recortes, mais sete observados somente em setembro; dos grupos candidatos estritos, 64 satisfazem ambos os recortes. Em seis códigos comuns o critério estrito mudou de resultado (três a cada direção). A cobertura documental de valor direto diminuiu 5,47 pontos percentuais apesar do maior número de códigos candidatos. Não se trata de evidência de compra, venda, amortização, calote, risco ou mudança intraperíodo; são duas fotografias com documentos e chaves próprios. Em setembro 23C2830001, 23C2830002 e 23C2830574 deixam de passar; 24K1726028 e 25H3737685/6 passam após divergências no registro de junho. **Não propagar automaticamente vínculos de um trimestre ao próximo.**

## Lacunas específicas de junho

- **24K1726028:** relatório p.13 nº 33: Província R$13,3 milhões. CVM lotes 8053, 8135 somam R$13.286.529,25 e registram Canal, CNPJ 41.811.375/0001-19, emissão 85/1. Registro CRI geral 11829/classe 20924 v1 aponta Província, 04.200.649/0001-07 85/1; chave Canal aponta 24B1905156 (geral 23245/classe 46292). Não presumir cessão ou erro confirmado.
- **24L1786760 (Buriti):** p.11 nº 6 MTM R$42,1 milhões; CVM 8069, 8141, soma R$31.602.650,23. Diferença -R$10.497.349,77; registro CRI geral 15544/classe 28053 v2 confirma Riza 225/1 e código, não o valor da posição. Divergência também observada em setembro, sem atribuir causa.
- **25H3737685/25H3737686:** p.11 nº16 e p.13 nº41, R$20,7 e R$9,6 milhões; CVM registros 8081 e 8071, R$20.699.203,53 e R$9.570.317,00, Bari 54/1 e 54/2. Registro CRI geral 18583/classe 33897 e 33898 v1 associa **ambas** as séries ao mesmo código 25H3737685; 25H3737686 não consta com chave correspondente. Não corrigir um código com base no vizinho. Ambos ficam bloqueados em junho.
- **24D3314338:** relatório p.13 nº48 MTM R$8,1 milhões; sete lotes somam R$8.115.242,27. O cadastro CRI da mesma competência e versão contém duas classes lógicas, registros 46428/46429 (geral 23305, certificado BRCASCCRI3G9, chave Canal 93/1, classe Sênior), com Valor_Certificados de R$35.076.817,80 e R$35.078.055,10 e Rendimentos de R$0 e R$692.222,68. Não escolher uma das duas; o grupo é excluído também em setembro.
- Outros doze grupos não conciliados positivos, excluídos os dois grandes casos Buriti e Província/Canal, somam R$82.183.936,73; incluem as duas séries Bari acima e demais chaves/colisões do cadastro. Os problemas no JSON são não exclusivos.

## Teste e execução

```sh
python scripts/auditar_conciliacao_pcip11.py --competencia=2026-06 \
  --fii /pasta/inf_trimestral_fii_2026.zip \
  --cri /pasta/inf_mensal_cri_2026.zip \
  --pdf /pasta/1261593.pdf > auditoria-pcip11-junho.json
```

O perfil anterior, por compatibilidade, permanece padrão (`--competencia=2026-09`). Escolher junho com PDF de setembro (ou vice-versa) falha no hash **antes** de associar. A regra de estruturadas respeita os cinco itens próprios de cada perfil; em junho há códigos de cotas não CRI nessa seção, que ficam fora do agrupamento. Exigimos seis páginas consecutivas nos dois perfis e a sequência integral das posições.

```sh
PCIP11_FII=/pasta/inf_trimestral_fii_2026.zip \
PCIP11_CRI=/pasta/inf_mensal_cri_2026.zip \
PCIP11_PDF=/pasta/1356052.pdf \
PCIP11_PDF_JUNHO=/pasta/1261593.pdf \
PYTHONPATH=scripts python -m unittest -v scripts/test_auditar_conciliacao_pcip11.py
```

Nove testes aprovados com os dois PDFs e ZIPs oficiais, inclusive rejeição de troca de perfil, separação de operações estruturadas, margens/colisões de identidade e resultados de ambos os recortes. Isso prova que o método funcionou em **dois perfis específicos**, não que seja seguro generalizar automaticamente para outros PDFs, datas e fundos. Não há aprovação de revisão, gate público, migração, gravação de banco ou alteração de UI nesta fase.
