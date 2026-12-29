# IRIM11 — candidato de conciliação documental (setembro de 2026)

**Situação: pendente de revisão humana; não publicado no radar ou no endpoint de conciliação.** Primeiro perfil independente da etapa 3, com fontes pinadas e teste negativo. Não é avaliação de solvência, risco, pagamento ou perda.

## Fontes e identidade

IRIM11, CNPJ 41.076.564/0001-95, referência trimestral 30/09/2026, versão 1. Informe mensal da mesma competência setembro, v1, PL R$ 2.916.513.511,19. Relatório gerencial [FNET 1349876](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1349876), [protocolo](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarProtocoloDocumentoCVM?idDocumento=1349876) entregue em 14/10/2026 às 18:26, v1, referência 30/09/2026. O PDF tem 16 páginas: p.2 exibe PL em milhões, arredondado R$ 2.916,51 milhões; p.6–9 traz 154 códigos de títulos CRI explicitamente enumerados com peso no PL. Este arquivo foi verificado pelo texto `pdftotext -layout`, não por aproximação de nomes do devedor.

Cinco fontes oficiais com SHA256 conferido:

- FII trimestral `7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe`.
- FII mensal `560adc15b4ac316057b70ec9200816fb4ffcc244004582e5ad9707fafd81c91d`.
- CRI mensal `46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a`.
- CRA mensal `f298d747f265f87db6dcd5f9aaf5e5063ca20fc266d8729ce06dd61b3fe0a96b`.
- PDF `25e23a7cb1fba7b2a28c84d0f459783f189578d91f041555bbaebcaf1dbbc885`.

## Resultado estrito da auditoria independente

O trimestre tem 154 posições CRI/CRA que somam R$ 2.304.560.181,43. Relatório tem 154 códigos distintos, soma pesos PL 79,06% (pesos arredondados de cada linha, não soma de valores do informe). O candidato exige simultaneamente: chave CNPJ emissora/emissão/série completa e única no FII, código único no cadastro CRI do mesmo mês na versão vigente com registro de classe e geral, código explícito no PDF, ausência de colisão com o cadastro CRA, e coerência do peso de PL arredondado a duas casas. O peso nunca escolhe identidade; é só controle adicional após a associação inequívoca pelos identificadores.

| Estado | Lotes | Valor declarado no FII (R$) |
|---|---:|---:|
| Candidato documental, não aprovado | 91 | 876.721.486,22 |
| Colisão CRI/CRA de mesma chave | 23 | 430.383.785,68 |
| Chave incompleta | 12 | 428.879.412,25 |
| Colisão dentro do cadastro CRI | 14 | 314.893.334,02 |
| Código ausente do relatório | 5 | 114.659.476,23 |
| Chave repetida no FII | 4 | 92.634.146,29 |
| Chave sem cadastro CRI | 4 | 25.831.902,04 |
| Peso divergente | 1 | 20.556.638,70 |
| **Total** | **154** | **2.304.560.181,43** |

**91/154 lotes (59,09%), 38,04% do valor CRI/CRA**, são candidatos baseados nas cinco fontes, não posições aprovadas para publicação. A presença de 23 chaves também no CRA é razão para não assumir que uma linha genérica CRI/CRA pertence ao CRI identificado. Nenhum título sem candidato é inferido como inexistente, inadimplente ou sem risco. Uma posição é uma linha de informe, não necessariamente um devedor único. Preserve referências, versões, página/linha do PDF e registros do cadastro; nunca agregue lastro ou calcule exposição usando saldo da emissão.

## Reprodução e limites

Use os quatro ZIPs e PDF oficiais nos hashes acima; não coloque os arquivos brutos no Git. `python scripts/auditar_irim11_setembro.py --fii ... --mensal ... --cri ... --cra ... --pdf ...` devolve JSON de auditoria com estado `CANDIDATOS_PENDENTES_REVISAO` e provas por candidato. `FUNDO_FIXTURE_IRIM_DIR` aponta para pasta com nomes canônicos (ZIPs 2026 e `1349876.pdf`) para executar `python -m unittest discover -s scripts -p 'test_auditar_irim11_setembro.py'`. Três testes passaram com fonte real: candidatos exigem evidências, colisões não são resolvidas por peso, e amostra oficial reproduzida. SHA da saída JSON conferida `db05debad501faf2763ac8242d6e832181e476a0beb9c7a263b98f1a707beff2`.

O passo seguinte é conferir uma segunda competência e integrar o perfil em uma conciliação genérica versionada que guarde o resultado, faça revisão explícita, revalide fontes no acesso e iniba radar quando a evidência mudar. Não copiar o gate MXRF por ticker sem generalizar o contrato e provar o comportamento. Frações e pesos publicados pelo gestor não são montantes exatos; não reconstruir reais por multiplicação inversa. Sem alteração no backend, banco de produção, API pública, main ou outras branches nesta rodada.

### Verificação da segunda competência: junho não é comparável automaticamente

O [relatório gerencial junho, FNET 1246365, p.2](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1246365#page=2) informa explicitamente que os dados foram preparados em **29/06/2026**, apesar do protocolo de referência 30/06. PDF oficial SHA256 `eb42eb647dd7719c5447aa0bec6b52122106789568e12b242e7611ed1f457326`, baixado e conferido localmente. Portanto a foto gerencial de junho não é uma segunda fonte contemporânea para conciliar 30/06. Não copiar o perfil setembro, nem atribuir divergências a compras, vendas ou pagamentos. O teste de identidade do perfil recusa esse PDF; buscar documento da data-base exata ou manter lacuna.
