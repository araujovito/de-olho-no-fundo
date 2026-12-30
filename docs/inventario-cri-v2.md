# Inventário documental — expansão v2 a nove fundos do piloto

Contrato v1 de três fundos permanece em GET /api/inventario-cri. Nova consulta
GET /api/inventario-cri/v2 mantém a base anterior e inclui seis transcrições
heterogêneas. O frontend usa v2. Resultado: 886 linhas de CRI, 803 com código
individual, 27 grupos (25 sem lista de códigos, dois com códigos associados)
e 56 linhas sem código. São linhas de documentos, não títulos únicos,
devedores ou posições atuais. 742 linhas de novembro e 144 de outubro.
Não comparamos nem somamos percentuais de unidades, períodos e denominadores
diferentes. Não repetimos a carteira trimestral CDA de setembro.

| Fundo | Mês | Linhas | Documento/páginas | Método / denominador |
|---|---|---:|---|---|
| KNCR11 | nov | 105 | FNET 1407672 pp7–9 | MTM milhões / carteira gestor |
| KNSC11 | nov | 89 | FNET 1407678 pp6–7 | MTM milhões / carteira gestor |
| KNUQ11 | nov | 51 | FNET 1407684 pp7–8 | MTM milhões / carteira gestor |
| RECR11 | nov | 98 | FNET 1403733 pp6–8 | valor BRL inteiro sem método explícito / ativo total |
| IRIM11 | nov | 150 | FNET 1409701 pp6–9 | valor/emissor ausentes / patrimônio líquido |
| MCCI11 | nov | 27 | [PDF gestor, edição dez](https://jivemaua.com.br/api/documents/fundos/mcci11/relatorio-mensal-12-2026.pdf), pp9–10 valor e pp12–20 percentual | milhões sem método explícito / patrimônio líquido |
| PCIP11 | nov | 222 | [Planilha oficial, Carteira B7:Q236](https://filemanager-cdn.mziq.com/published/a49e77b8-0515-486d-80d7-ef7bb0ea4d32/6a4ac2ab-a7ae-4bb1-a5f0-474422fcf85d) | MTM milhões / patrimônio líquido |
| MXRF11 | out | 88 | FNET 1399950 pp11–12 | volume milhões / patrimônio líquido |
| HCTR11 | out | 56 | FNET 1397571 pp9–11 | valor de mercado declarado em milhões / patrimônio líquido (sem presumir metodologia MTM) |

## Limites e proveniência
- RECR: 99 operações mencionadas na p.2, 98 linhas identificadas; total
  impresso R$2.410.643.043, soma de linhas R$2.410.643.046; percentuais
  91,7% e 91,3%, respectivamente. Preservamos divergências, sem preencher
  lacuna. IRIM: 76,58% impresso e 76,62% soma, sem valor ou emissor; não
  calculamos valor estimado nem tratamos 0,00% como ausência.
- MCCI: grupo Pirelli (23L1538459 / 25A1296532) e JALGP (26A2041608 /
  26A2042089) mantêm saldo integral por operação. Consultar qualquer código
  retorna a mesma linha, não duas posições. Fonte percentual separada.
- PCIP: planilha de 30/11 publicada 23/12, 222 CRI e oito outros ativos.
  A fonte preserva valor em milhões e fração original de patrimônio líquido,
  apresentada em percentual; interface arredonda, retorno v2 conserva
  números. Relatório FNET 1418941 tem 113 linhas detalhadas, Valora repetida
  e agregado; planilha tem 118 linhas sem detalhamento no PDF. Não somamos
  as duas fontes. Hash da planilha
  b886e2040cc0be98f717a42ad4b487a3c149906233bd5114db68402c0df74b81.
- MXRF: quatro códigos vencidos citados sem linha; aparecem só como
  referências, sem saldo ou posição criada. HCTR: 56 linhas sem código,
  estado histórico declarado visualmente pelo gestor; sem conclusão de
  default jurídico ou perda. Relatório gerencial de novembro desses dois
  não foi localizado nesta rodada; informes mensais não são equivalentes.
- Rótulo e identificação gerencial não são devedor jurídico confirmado.
  A fonte de cada campo e localizador vem do documento; em MCCI o percentual
  está em página distinta, PCIP tem célula própria D/E. Hash da transcrição
  normalizada fixa conteúdo editorial; não equivale ao hash do PDF.
  Canonicaliza chaves e decimais a 12 algarismos significativos apenas no
  hash, para tolerar representações binárias do compilador sem reduzir o
  conteúdo numérico de origem na transcrição.
  Campos de hash de arquivo são nulos quando não houve binário.
  Transcrição manual conferida, não importador universal ou serviço ao vivo.

## Uso
Filtros ticker, cnpjClasse (exige ticker), codigo, identificacao e periodo.
Entrada inválida 400, fundo/classe fora do recorte 404, acervo inconsistente
503 sem fallback. Busca exata reconhece um código associado a grupo sem
atribuir saldo individual. Não soma posições ou percentuais entre fundos.
UI /fundos-papel/inventario, 30 linhas por página; v1 permanece testado.
Os dados não são prova de cobertura jurídica integral. Próximas prioridades:
acervo de evidências, atualização por documento e migração Java, comparar
competência com CDA somente quando fonte e identidade comprovarem o vínculo.
