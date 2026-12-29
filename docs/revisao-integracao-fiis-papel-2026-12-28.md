# Revisão independente da integração dos FIIs de papel — 28/12/2026

Base congelada para reproduzir a entrega, sem modificar os ramos de desenvolvimento:

- catálogo `1e47f9826d5d549e64963ea8d714e24c80eff6cf`;
- backend Codex `73641246b5bd7837a7ba3a64b18ac611cd749621` (V26);
- frontend Claude `3eac8ae0fb587242e6bb1440aa9ff9173ab532ac`.

Merge local sem conflito. O trabalho posterior publicado em outras pontas não está contemplado nesta validação. Nenhum deploy, merge remoto ou alteração em dados de produção.

## Ambiente e dados do teste

Java 21, PostgreSQL 16.12 descartável, Spring Boot real e Next.js em modo de produção, Chromium headless em 1366×900 e 390×844. O navegador consulta HTTP real; nenhuma resposta JavaScript simulada substitui a API.

- ZIPs oficiais de informes mensais e trimestrais de 2026 (ver [expansão](expansao-fiis-papel-nove.md)); novembro para mensal, setembro para carteira. 99 informes mensais, 27 trimestrais, 1.453 linhas.
- ZIP oficial de [CRI](api-radar-credito-fiis-papel.md) da competência setembro de 2026: 2.490 emissões/5.036 classes.
- PDFs oficiais KNCR11 `1345792` e KNSC11 `1345803`. Metadados de teste mínimos baseados nos documentos já conferidos; snapshot KNCR11 aprovado **exclusivamente no banco descartável por fixture de integração**, KNSC11 pendente. Não constitui revisão humana comercial/publicável, nem nova aprovação de dados em produção.

## Resultado real

| Fundo | Posições na carteira | CRI/CRA | Vínculos confirmados no radar CRI |
|---|---:|---:|---:|
| HCTR11 | 98 | 90 | 90 |
| IRIM11 | 181 | 154 | 0 |
| KNCR11 | 159 | 153 | 115 |
| KNSC11 | 150 | 149 | 119 |
| KNUQ11 | 172 | 171 | 121 |
| MCCI11 | 50 | 28 | 0 |
| MXRF11 | 135 | 98 | 0 |
| PCIP11 | 179 | 165 | 130 |
| RECR11 | 329 | 322 | 232 |

As contagens não são títulos únicos, devedores, atrasos ou perdas. A API mantém situação do fundo não verificada. O navegador confirma 18 renderizações de ficha (9×2), comparador, competência independente, contagem integral de posições, percentual do radar, conciliação correta e ausência de dados de dividendo. Rotas excluídas retornam 404. Sem transbordamento da largura da página; tabelas possuem rolagem própria. O teste não comprova solvência nem receita.

## Como reproduzir

Importar os ZIPs originais em banco **novo e descartável** usando os comandos de [importação](importacao-fiis-papel.md) e [radar](api-radar-credito-fiis-papel.md). Para o estado revisado/pendente, preparar o mesmo fixture local de `ResumoConciliacaoFiiPapelTest` com os PDFs citados; não executar aprovação artificial em produção. Inicie Spring em `127.0.0.1:4351` e Next com `FUNDO_API_URL=http://127.0.0.1:4351`, porta `4352`. O verificador apenas realiza GET, não escreve, limita URLs a loopback e exige exatamente o recorte de novembro/setembro.

```sh
cd frontend
npm ci
npm run build
CHROME_PATH=/caminho/chromium node scripts/papel-api-real-navegador.mjs http://127.0.0.1:4352 http://127.0.0.1:4351
```

Se a competência ou o catálogo mudar, atualize as expectativas do teste deliberadamente, não esconda falhas de identidade ou origem. A comparação com fixtures isolados permanece útil, mas não substitui esse ensaio real.

## Correções e pendências

- Texto de cobertura sem CRI ultrapassava a tela móvel (`white-space: nowrap`); correção localizada, com regressão no navegador, sem `overflow:hidden` global.
- Provas e cobertura do radar e da conciliação: validação adversarial da classe, referência, versão, proveniência, somas e fração; rejeição segura de fonte diferente da ficha. Ver [auditoria de contrato](revisao-contrato-fiis-papel.md).
- Resultado da suíte frontend integrada: 425/425; build e verificador HTTP real aprovados.
- O caso de composição com valores de posição negativos permanece aberto: o teste sintético documentado não ocorreu no ZIP oficial do recorte. Não é justificativa para transformar valores negativos em zero.

### Gate de vigência documental do backend

Foi reproduzido no PostgreSQL (CVM oficial, PDF 1345792, alteração **sintética** de R$ 1 em uma posição mantendo a versão do informe): a carga corretamente recusava a modificação e preservava o original, mas o GET ainda retornava `REVISADO`. A correção registra a contradição trimestral tipada e torna o gate sensível a versões posteriores observadas mesmo quando o lote não foi aplicado. Repetir a fonte antiga ou tentar reaprovar não libera a contradição. O histórico não é sobrescrito. Testes também distinguem falta de informe mensal de contradição trimestral.

**Limites**: um conflito mensal abortado antes de comparar o trimestre ainda pode ocultar uma contradição de mesma versão; manifestos antigos sem marcador tipado exigem conferência. O ramo posterior do Codex `452e0241522aeafc1e3255e1c4525652a5cd4587` adicionou MXRF11 com gate separado: revisão estática aponta o mesmo problema em caso de evidência CVM não aplicada. Reutilizar `VigenciaInformeFii.evidenciaDivergente` com `considerarDataPosterior=false` para a consulta de competência histórica, testar conflito de mesma versão, versão nova não aplicada e replay, e verificar bytes do PDF/linhas reconstituídas antes de servir resultado. Não confundir isso com a validação já executada do gate Kinea.

Suíte integrada: 812 testes backend bem-sucedidos de 833 encontrados (1 ignorado e 20 abortados por condições/fixtures opcionais); 14 testes adicionais de integração real bem-sucedidos (2 abortados por fixtures opcionais); 425 frontend; 22 Python (1 amostra opcional de junho não disponível). Zero falhas. Spotless validou os 50 arquivos Java alterados frente à main; compilação após formatação aprovada. O launcher JUnit foi utilizado diretamente porque uma dependência do plugin Surefire não estava disponível nesta sessão. Isso não representa execução do CI da branch local.
