# Proteções de navegador do frontend

Primeiro incremento defensivo: cabeçalhos comuns em todas as páginas e rotas
do frontend, sem cookies, identificação de usuário, serviço externo ou custo.

- `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY` e CSP inicial
  com `frame-ancestors 'none'; object-src 'none'; base-uri 'self'`.
- `Referrer-Policy: strict-origin-when-cross-origin`: URL completa em
  navegação na mesma origem; origem, não caminho/query, em destino HTTPS externo.
- `Permissions-Policy`: câmera, microfone e localização desabilitados.
- Desativado o cabeçalho informativo `X-Powered-By`.

Não é CSP completa contra XSS: scripts e estilos SSR/Next precisam de
inventário e testes com nonces/hashes antes de uma política mais restritiva.
HSTS é uma decisão da borda TLS em domínio homologado, não de um servidor
local HTTP. Cabeçalhos não substituem autorização, validação de dados
ou dependências atualizadas. A política vale no Next.js; o proxy final
também deve preservar/verificar os cabeçalhos em homologação.

Validação local: teste Node do contrato aprovado; build Next.js e três
respostas HTTP reais (/sobre, /fundos-papel e /api/prontidao) com cabeçalhos
confirmados; script de navegação do catálogo em 1366 e 390 px aprovado com
API sintética. Nenhuma implantação ou alteração do domínio/infraestrutura.
