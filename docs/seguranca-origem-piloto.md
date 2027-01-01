# P0: origem HTTPS e escrita isolada — proposta local, não publicada

## O que muda
O código mantém os valores atuais por padrão (CloudFront GET/HEAD/OPTIONS, origem HTTP,
porta 80, WAF ausente). NÃO significa que HTTP seja aceitável para coleta.
`origem_https=true` exige um nome DNS separado, certificado publicamente confiável
**na origem** e segredo de 64 caracteres alfanuméricos minúsculos; CloudFront passa a
HTTPS-only/TLS 1.2 e SG aceita 443 do prefixo origin-facing. O SG existente conserva
a descrição histórica para não forçar substituição. A política sem Host do visitante
faz o certificado corresponder ao nome da origem. O header X-Carteira-Origin inserido
pela distribuição bloqueia outro CloudFront que tente alcançar o mesmo IP. O proxy
rejeita header incorreto/ausente e não o passa ao Next; não há log de acesso.
O segredo não é credencial de usuário; manter o arquivo de configuração root 0600,
o estado/plan Terraform cifrado e restrito, não versionar ou imprimir o valor.
Rotação requer janela aprovada e coordenação proxy/distribuição.

`habilitar_post_piloto=true` requer TLS e uma aprovação futura específica de custos,
privacidade e persistência. Inclui WAF global (provedor us-east-1) com rate limiting
por IP da própria borda e escopo exato POST /participar, regra de 100 por janela
padrão de 5 minutos (limite aproximado, não contador exato). Sem log/amostragem
por requisição, apenas métricas agregadas da regra. O WAF pode gerar cobrança de
ACL, regra, requisições, métricas; confirmar disponibilidade/custo na conta
com aprovação prévia. A função viewer-request recusa todo método exceto POST
e qualquer query/caminho alternativo; CacheDisabled e HTTPS-only no behavior
isolado. Origin e Content-Type seguem para o app, sem cookies/query.
O proxy Nginx tem segunda barreira: escrita desativada por padrão, limite global
(2/s, burst 5, 429), corpo 1 KiB e cache-control no-store no POST. A taxa global
sacrifica disponibilidade do convite sob abuso, não afeta páginas comuns.
Não usar X-Forwarded-For de visitante como identidade; sem log de IP de usuário.
GET /testar continua no behavior padrão; aplicação tem seu próprio gate default-off
e verifica origem/corpo/persistência; transporte não habilita coleta.
Se houver qualificação para excluir, o POST exato usa o mesmo limite e gate.

## Migração e rollback, somente depois de autorização
1. Preparar nome DNS dedicado da origem, certificado completo confiável e sua
renovação automática (DNS-01 externo sem abrir 80). Nada comprado, nenhum DNS
alterado. Proxy local em 443 deve falar com Next publicado apenas em loopback:
FUNDO_BIND_FRONTEND=127.0.0.1:3000 via .env no host. Não mudar user_data
(substituir EC2 apagaria o volume do banco). Guardar backup e provar restauração.
2. Validar proxy (`nginx -t`, TLS com cadeia/SNI, header correto e errado),
configuração de segredo, body limit, rejeições, renovação e frontend.
Manter escrita desativada nas três camadas. Planejar janela de manutenção:
atualizar SG e distribuição não é atômico. Se aprovado, pode requerer uma
transição temporária com 80/443 aceitos só pelo prefixo CloudFront, depois remover
80 ao confirmar propagação. Plano real exige inspeção humana: sem substituição
da instância, sem destruição do EBS/banco e sem mudança imprevista no domínio.
3. Validar site e API pública em CloudFront, TLS origem e visitante, tentativa de
HTTP e de acesso por outra distribuição sem segredo, canonical/OG. Conferir que
o hostname/IP de origem não é alternativa pública e que a porta 80 está fechada.
4. Somente em homologação isolada com app/DB sintéticos, configurar o behavior
e o proxy POST mantendo produção off. Verificar POST válido e replay/exclusão
com falhas, PUT/PATCH/DELETE/GET no endpoint, POST em outras rotas, variantes
de caminho, origem externa, query, excesso de corpo e carga, sem dados pessoais.
5. Se ocorrer falha: primeiro desligar escrita no app/proxy e remover behavior
e WAF mediante plano autorizado. Se TLS precisar de reversão, voltar a configuração
de transporte anterior exclusivamente em modo leitura; não aceitar POST com HTTP.
Não usar estado de teste como estado real; nenhuma etapa de apply neste trabalho.

## Provas e limitações
Node testa a função CloudFront em VM JS (method/path/query e ausência de cache
na rejeição), e guardas estáticos do proxy. Terraform test usa provedores mock
e command=plan. Ainda exige executar em ambiente que permita RPC de plugins.
Proxy real, AWS, WAF, propagação, certificado e DNS ainda não ensaiados.

## Integração de persistência
O aplicativo confirma o contrato: POST exato /participar (cadastro, exclusão e
quatro eventos de métrica com consentimento separado); GET /testar é página
dinâmica e 404 quando desligado. A rota usa CA_ORIGEM (endereço público do
visitante, não o DNS da origem TLS), Content-Type application/json e até 1024
bytes reais. O proxy/edge usam o mesmo limite e método. O formulário usa
method=post e action=/participar mesmo sem hidratação JS, para nunca enviar
e-mail ou chave pela URL; nesse fallback, formato não JSON é recusado.
CA_PILOTO_ATIVO ausente e o transporte de escrita desativado preservam modo leitura.
Não conectamos jornadas a métricas nem alteramos Java.
