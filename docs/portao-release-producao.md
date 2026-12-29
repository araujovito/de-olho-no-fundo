# Portão de release de produção — proposta para revisão

Esta política é uma proposta de alteração no código; só entra em vigor depois
de aprovada e integrada à branch principal. A implementação local não ativa
configuração, não publica release e não muda a infraestrutura.

## Comportamento proposto

- A automação de deploy exige a opção explícita `DEPLOY_AUTOMATICO=true` nas
  variáveis do repositório, além dos requisitos de acesso já existentes. Ausência
  da variável ou qualquer outro valor mantém os deploys automáticos desabilitados.
- O disparo manual permanece disponível a partir da main. O SHA informado (ou o
  SHA do disparo, quando omitido) deve ser a ponta atual da main; se a main avançar,
  a solicitação antiga é rejeitada. Não se usa o disparo manual normal para
  implantar commits históricos: um rollback é uma operação separada que exige
  a política de recuperação e autorização correspondentes.
- Para ambos os modos, o workflow oficial de CI deve ter a execução mais recente
  concluída com êxito para aquele SHA, ramo `main`, evento `push` e mesmo
  repositório. Uma execução anterior verde não substitui uma mais recente em
  execução, cancelada ou reprovada. No modo automático, o evento também tem de
  corresponder ao ID e à tentativa daquela execução.
- O portão verifica a ponta da main antes e depois de consultar a CI e repete a
  verificação antes de obter credencial e antes do deploy. Respostas da API
  inválidas, incompletas ou não verificáveis interrompem o processo. Não adota
  um fallback permissivo.

Esta validação reduz o intervalo de corrida entre confirmação e deploy, mas
não congela a branch nem revoga um deploy já iniciado. Não substitui revisão
obrigatória da main, proteção de ambiente (incluindo aprovação humana quando
exigida), permissões mínimas, homologação, backup e plano de recuperação.
A adequação dessas proteções administrativas precisa de conferência separada,
sem alteração de configurações nesta proposta.

## Validação sem publicar

```bash
PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s scripts -p test_autorizar_release.py -v
```

As respostas GitHub usadas nos testes são sintéticas; o teste CLI usa um
executável `gh` simulado. Os casos incluem SHA lateral e antigo, origem
incorreta, CI antiga aprovada seguida de falha ou espera, evidência ausente,
opt-in automático, repetição de tentativa antiga e avanço da main durante a
verificação. Nenhum destes testes acessa AWS ou executa deploy. O lint do
workflow e a suite completa de CI também devem passar na revisão antes da
integração. Não se deve disparar um deploy real como critério de aceite desta
mudança.
