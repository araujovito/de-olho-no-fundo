# Etapa 3 — amostra documental de MCCI11, setembro de 2026

**Somente candidatos para revisão humana.** Nenhum vínculo foi gravado ou
publicado no radar; a cobertura direta permanece a do código existente.
Este recorte não mede inadimplência, risco, perdas, retorno ou pagamentos.

## Fontes congeladas

| Fonte | Referência | SHA-256 |
|---|---|---|
| [Informe trimestral FII CVM](https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip) | 30/09/2026, v1, CNPJ 23.648.935/0001-84, geral registro 684 | `7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe` |
| [Informe mensal CRI CVM](https://dados.cvm.gov.br/dados/SECURIT/DOC/INF_MENSAL_CRI/DADOS/inf_mensal_cri_2026.zip) | 01/09/2026, versões vigentes por certificado em geral/classe | `46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a` |
| [Informe mensal CRA CVM](https://dados.cvm.gov.br/dados/SECURIT/DOC/INF_MENSAL_CRA/DADOS/inf_mensal_cra_2026.zip) | 01/09/2026, versões vigentes por certificado em geral/classe | `f298d747f265f87db6dcd5f9aaf5e5063ca20fc266d8729ce06dd61b3fe0a96b` |
| [Relatório FNET 1360873](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1360873) | capa Outubro/2026; p.2 informa setembro/26; p.8 carteira no fechamento do mês; p.9–10 tabela de CRI | `d9e63792d5053d5ffbdbc8117a8fc62b8f535f1506b1183cd236f159c2e6f1bf` |

**Divergência de data documental:** o [protocolo oficial FNET](https://fnet.bmfbovespa.com.br/fnet/publico/visualizarProtocoloDocumentoCVM?idDocumento=1360873) identifica a versão 1, referência **28/10/2026**, entrega 28/10/2026 18:53. A tabela interna indica setembro, mas isso não torna os metadados do documento coincidentes com o trimestre 30/09. A auditoria offline registra ambos; não habilitar um perfil de gate vigente até resolver ou documentar e revisar uma política explícita de exceção para a competência de carteira. A capa identifica a edição, não a competência da carteira. A p.3 descreve
separadamente fato subsequente de outubro. A tabela p.9–10 tem 26 grupos e
28 códigos CETIP, com valores em milhões, arredondados a uma casa decimal.
A informação de que a gestão considerava os CRIs adimplentes na data de
publicação é declaração do gestor (p.3), não conclusão desta auditoria.
A tabela contém nomes abreviados dos emissores, códigos e valores, mas
não contém a chave CNPJ/emissão/série inteira: esta vem do CSV oficial.

## Procedimento e resultado

O script checa hashes, capa/competência, tabela completa, CNPJ do fundo e
versão vigente. Compara o código explícito do relatório ao registro de
classe e ao geral do mesmo certificado, mês e versão; exige emissor
corroborado, emissão/série positivas, uma única classe no conjunto
CRI **e** CRA para a chave, um único lote do fundo, código único e
corroboração do valor (tolerância de R$ 50 mil em uma linha arredondada a
R$ 0,1 milhão). Valor, quantidade ou nome isolados jamais criam vínculo.
Para uma linha com vários códigos, todos os códigos devem corresponder
a lotes distintos por chave e a soma deve corroborar o valor agregado;
nenhum valor individual é inferido do relatório. A unicidade é a dos
arquivos congelados, não uma garantia de completude nacional.

A parcela direta CRI/CRA declarada no CSV trimestral tem 28 lotes, todos
sem código explícito nos campos do fundo. O total de posições CRI/CRA é
R$ 1.268.164.768,73; a soma das 26 linhas arredondadas do relatório é
R$ 1.268,1 milhões. Nem esses totais nem o PL do fundo (R$ 1.611.186.191,29
na p.2) são iguais ao lastro da emissão. Não somar valores de emissão aos
valores do fundo.

| Estado da auditoria | Lotes | Valor declarado pelo FII |
|---|---:|---:|
| Candidato à revisão humana | 14 | R$ 670.552.054,23 |
| Chave incompleta (emissão 0) | 6 | R$ 265.142.969,90 |
| Colisão no registro combinado CRI/CRA | 7 | R$ 327.013.665,72 |
| Sem corroboração da chave no relatório | 1 | R$ 5.456.078,88 |
| Total | 28 | R$ 1.268.164.768,73 |

O recorte candidato equivale a 52,88% do **valor trimestral declarado
em CRI/CRA**, não de PL total, nem percentual de perda ou de risco, nem
cobertura confirmada do radar.

### Exemplos para revisão

- Pirelli, p.9: os códigos 23L1538459 (Canal, 69/1) e 25A1296532 (Canal,
  69/2) corroboram respectivamente lotes 5082 e 5034 do CSV, distintos,
  R$ 149.016.171,30 e R$ 8.813.447,14. Soma R$ 157.829.618,44
  compatível com o grupo de R$ 157,8 milhões. Não atribuir R$ 157,8 milhões
  a cada título. Revisar o grupo completo.
- Newport, p.9: 21E0514204, Opea 1/392, lote 5043, R$ 145.288.903,75,
  compatível com R$ 145,3 milhões. Geral/classe CRI registros 1538/2070.
- CRI Assaí II, p.9: 23L1437877, lote 5067, Opea 185/1. Registro possui
  simultaneamente 23L1437877, 23L1349378 e CRA02500CNL. **Não associar.**
  O valor de R$ 53,9 milhões do relatório não resolve a chave ambígua.
- Home Equity I, p.9: 21D0402879 é Opea 1/377 no CRI, porém o candidato
  por valor seria lote 5040 Opea 1/376, cujo código no registro é
  21D0402922. **Não corrigir série por aproximação de valor.**
- Emergent Cold, Lux, BRF: registros têm emissão positiva nos informes
  das securitizadoras, mas os lotes que parecem compatíveis em valor
  trazem emissão 0 no FII. Não associar.
- JALGP e SKR Maestro Cardim: códigos explícitos no relatório, sem
  chave exata no trimestral; não inventar ou repartir entre os lotes
  com chave incompleta.

## Reprodução

Baixar os quatro arquivos oficiais indicados, manter fora do Git.
Requer Python 3 e Poppler (`pdftotext`). Se uma fonte for retificada,
o hash será recusado até nova revisão documental.

```sh
python scripts/auditar_chave_mcci11.py \
  --fii /dados/inf_trimestral_fii_2026.zip \
  --cri /dados/inf_mensal_cri_2026.zip \
  --cra /dados/inf_mensal_cra_2026.zip \
  --pdf /dados/1360873.pdf > auditoria-mcci11.json
```

JSON inclui todos os lotes, respectivos estados e, nos candidatos,
registros do geral/classe por código, certificado, versão, página e
linha do relatório, valor individual original do FII e valor do grupo
no relatório. Inclui também motivos de recusas e todas as classes
vigentes encontradas para a mesma chave.

```sh
cd scripts
MCCI_AUDIT_FII=/dados/inf_trimestral_fii_2026.zip \
MCCI_AUDIT_CRI=/dados/inf_mensal_cri_2026.zip \
MCCI_AUDIT_CRA=/dados/inf_mensal_cra_2026.zip \
MCCI_AUDIT_PDF=/dados/1360873.pdf \
python -m unittest test_auditar_chave_mcci11 -v
```

Validado com os quatro arquivos congelados: seis testes adversariais
artificiais e um teste oficial, sete aprovados. Nenhum arquivo financeiro
integral ou JSON de produção foi versionado. Próxima revisão: reconciliar
as chaves faltantes/ambíguas por termo de securitização/posição de
custódia ou retificação oficial e confirmar o período/versão antes de
qualquer mudança de gate; a amostra não autoriza automatizar o radar.
