# Itaúsa: piloto de caixa por investida

O quadro novo em [/itausa/proventos](/itausa/proventos#caixa-investidas) responde a duas perguntas diferentes: quanto
entrou na **controladora individual** e quanto foi reconhecido no resultado da participação. A primeira versão cobre
**01/01 a 30/09/2026 (9M26)**. Não é um valor trimestral isolado nem um dado em tempo real; não estima períodos
ausentes. Não muda a API, a ingestão, as fichas ou os números do bloco de competência.

## Fonte e método

- [Demonstrações da Itaúsa 3T26](https://filemanager-cdn.mziq.com/published/afd9200b-9b01-4d1c-bdd9-9b2c1e9b3b4d/ef6eda31-91e8-4bc5-829e-a33b244f4ead#page=61),
  [ITR v1, documento 162174 na CVM](https://www.rad.cvm.gov.br/ENETWeb/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento=162174),
  entregue em 09/11/2026. O PDF publicado no RI tem 98 páginas e SHA-256
  `165de1a4f074fcd20f8d73d9581e14bfe5026ae4822f01f2ebfaefe8aad1e0d5`. As páginas abaixo são as desse PDF,
  não as da exportação de 91 páginas. Conferência visual das tabelas em 11/12/2026. Não foi identificada licença de
  redistribuição no PDF; o piloto guarda as referências e os números transcritos, não redistribui o documento.
- **Caixa:** nota 8, p. 61, linha *Recebimentos* da controladora, após o saldo de 31/12/2025. O sinal negativo na nota
  é baixa do valor a receber; na tela vira entrada positiva de caixa. O total fecha em R$ 5.503 mi na conta 6.02.07
  do fluxo de caixa individual na p. 15. O recebimento da Aegea (R$ 1 mi) aparece na coluna Aegea, não nas colunas
  de Águas do Rio. O traço da Dexco não vira número.
- **Resultado:** nota 12.2, p. 67, linha de resultado de participação depois de 31/12/2025. Soma R$ 15.039 mi;
  não é receita de caixa nem o lucro integral das investidas. NTS aparece nos recebimentos, mas não está na
  equivalência: a Itaúsa a reconhece como ativo financeiro (Relatório da Administração no ITR, p. 47).
- **Duas vias financeiras:** Itaú direto e IUPAR aparecem como linhas distintas. Somam R$ 4.069 mi de caixa, sem
  repetir a cifra combinada na tabela. Itautec não compõe as sete fichas principais, mas aparece como linha
  separada no caixa individual. NTS, Dexco, Alpargatas, Aegea, Copa Energia, Motiva e Itaú ficam explícitas.
- **Diferença de caixa:** o gráfico gerencial (p. 36) reporta R$ 5.564 mi em vez de R$ 5.503 mi. A diferença de
  R$ 61 mi fica toda no subtotal não financeiro (R$ 1.495 mi gerencial vs. R$ 1.434 mi na nota). Não se atribui
  essa diferença a uma empresa. O relatório individual e o gerencial não são somados.
- **Eventos no resultado:** a tabela gerencial classifica os efeitos da Itautec e da Motiva como não recorrentes
  (p. 35). O efeito de R$ 275 mi da capitalização da Aegea está incluído no recorrente gerencial (p. 31) e não é
  um recebimento de proventos. Os R$ 851 mi que aparecem no resultado da Itautec não classificam a recorrência dos
  R$ 911 mi que entraram em caixa. Os destaques não formam uma ponte completa do lucro e não estimam caixa recorrente.

## Aceite e próximos recortes

- Os valores devem manter unidade, versão, período, escopo e origem; a tela não exibe a tabela se seus totais não
  fecharem com a DFC e a linha da nota 12.2.
- `frontend/itausa-caixa-investidas.test.mjs` compara os totais com a DFC e o detalhamento de resultado com o recorte
  versionado. Também confere os estados ausentes, a separação de efeitos e os erros de dupla contagem.
- O roteiro do frontend verifica valores e links das páginas no HTML de ambas as direções visuais.
- Próximo passo: obter as notas equivalentes de 1T26 e 2T26 e verificar mesmas rubricas, janela, versão e escopo
  antes de derivar trimestres pela diferença entre acumulados. Lacuna permanece lacuna. Não usar valor declarado na
  visão por competência como substituto do pagamento.
