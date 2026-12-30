# Inventário gerencial de certificados de recebíveis imobiliários

Primeira rodada: **todas as linhas identificadas como CRI** dos três relatórios
gerenciais de novembro/2026 abaixo. Não são posições atuais, base CDA
trimestral, devedores jurídicos ou títulos únicos. Cada linha conserva código
como impresso (quando individual), rótulo original, emissor como impresso,
saldo marcado a mercado em milhões de reais, percentual da carteira conforme
gestor, documento, página e linha. O bloco Múltiplos³ não é um código: não
inventamos uma divisão nem presumimos identidade jurídica a partir do rótulo.

| Fundo | Documento FNET | Páginas PDF CRI | Linhas CRI | Com código literal | Múltiplos | Soma dos valores das linhas, milhões de reais |
| --- | --- | --- | --- | --- | --- | --- |
| KNCR11 | 1407672 | 7–9 | 105 | 105 | 0 | 9.798,6 |
| KNSC11 | 1407678 | 6–7 | 89 | 79 | 10 | 1.896,9 |
| KNUQ11 | 1407684 | 7–8 | 51 | 36 | 15 | 2.264,9 |

245 linhas de CRI, das quais 220 trazem código e 25 são agrupadas, **não**
220 códigos únicos no conjunto. Não incluímos FII, LCI nem caixa. A soma de
percentuais das linhas arredondadas é 77,1%, 87,8% e 88,3%, respectivamente;
não é percentual recalculado sobre patrimônio líquido e não pode ser somado
entre fundos. Conferência dos totais impressos e demais categorias feita
apenas como teste de completude, não como inclusão de outros ativos.

Fontes oficiais no FNET:
- KNCR11 [1407672, p.7](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1407672#page=7):
  PDF baixado, texto selecionável em dois modos de extração, 105 linhas.
  SHA-256 do PDF: 6ced9e193a715629f76c626e516262f63650991d2920aa9e820184af826941d4.
- KNSC11 [1407678, p.6](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1407678#page=6):
  texto selecionável e conferência visual das páginas 6–8. Não houve acesso
  ao binário PDF na extração; SHA-256 indisponível, não fabricado.
- KNUQ11 [1407684, p.7](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1407684#page=7):
  PDF baixado; comparação cruzada texto da fonte e pdftotext, 51 linhas.
  SHA-256: 64f21a20037af223ffbeee9600ce86e7d39d04b29ca20d28d4bb58155ecd9883.

## Serviço
- GET /api/inventario-cri, filtros opcionais ticker, cnpjClasse (exige ticker),
  codigo e identificacao (codigo-declarado, multiplos, nao-informado).
  Resposta só leitura, no-store, 200 declarado ou sem-registro; 400 entrada
  inválida, 404 fundo/classe fora do recorte, 503 acervo inconsistente.
- UI /fundos-papel/inventario, com 30 linhas por página. Fonte oficial por
  linha e link para investigação v1/v2 **apenas** quando código e fundo
  correspondem ao acervo conferido. A investigação v2 mostra as posições
  próprias de cada fundo e não tem cobertura integral.
- Validação fixa documento, páginas, identidade da classe, total de linhas,
  somas dos valores e percentuais arredondados, sequência e precisão.
  A validação não autentica semântica da fonte online; qualquer falha
  suspende o inventário inteiro, não há fallback.

## Ampliação
Transcrição manual de três relatórios Kinea, não importador universal.
Próximas rodadas: RECR11 (valor inteiro em reais, denominador ativo total,
99 operações anunciadas mas 98 linhas conferidas), IRIM11 (percentual do PL
sem valores por linha), outros fundos públicos. Revisar documentos específicos
e evoluir o contrato explicitamente por unidade, método e denominador.
Não transformar a CDA trimestral de setembro nas posições de novembro;
o backend já possui 1.330 linhas CRI/CRA de 9 FIIs, 1.050 com códigos,
280 sem código. Integrar as fontes sem descartar divergências, nunca por
nome. Encadear as evidências jurídicas individualmente.
