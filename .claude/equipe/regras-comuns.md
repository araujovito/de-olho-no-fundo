# Regras comuns da equipe de frontend (lidas por todos os papéis)

Este arquivo não é um agente: cada papel em `.claude/agents/` manda lê-lo antes de começar.

- Projeto: Carteira Aberta (`frontend/`, Next.js; testes `node --test` em `frontend/*.test.mjs`; build `npm run build`).
  Sistema de design em `docs/design/` (sistema, gráficos, qualidade-visual, briefing); roteiro de leitura em
  `docs/ROTEIRO-leitura.md`.
- Dados: ausente nunca vira zero; vínculo provável nunca vira confirmado; exposição não é estimativa de perda; cada
  número leva a fonte (documento, id, data-base). Texto público nunca diz que o autor tem cotas de algum fundo.
- Pessoas físicas devedoras: só o que os documentos do fundo trazem.
- Acessibilidade é critério de aceite, não etapa final: axe sem violações em computador (1366 px) e celular (375 px),
  foco visível, ordem de Tab coerente, funciona sem JavaScript onde a página é estática.
- Medir antes e depois (altura, posição do primeiro gráfico, paradas de Tab, contraste) e guardar capturas fora do
  repositório, no scratchpad da sessão.
- Site local para medir: `node scripts/api-amostras.mjs <porta-api>` e
  `FUNDO_API_URL=http://127.0.0.1:<porta-api> npx next start --hostname 127.0.0.1 --port <porta>` depois do build;
  use portas livres (confira com `ss -ltn`). Chromium em container: `zenika/alpine-chrome:with-puppeteer --network host`.
- Git: trabalhar em branch próprio; commits pequenos em português que explicam a decisão e o porquê (o repositório é
  peça de portfólio); nunca `Co-Authored-By` nem menção a ferramentas de IA; sem push, merge, deploy ou AWS.
- Relatar fatos, riscos e opções, sem juízo de valor.
