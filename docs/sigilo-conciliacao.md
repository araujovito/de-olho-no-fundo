# Sigilo na conciliação

A conciliação usa valores, taxas e combinações de posições da CDA. Suprimir a descrição de
um título só na resposta não evita inferências pela sobra, pelo histórico ou pelo pareamento.
Por isso a conciliação pública não usa uma CDA que marque qualquer posição como confidencial,
mesmo que o prazo indicado já tenha passado. O relatório gerencial, quando aceito e público,
continua disponível sem vínculo com os ativos daquela CDA.

A migração V12 preserva, mas deixa fora das rotas públicas, versões anteriores de conciliação,
exposição consolidada por devedor e rastreabilidade do comparador. Mesmo pedir explicitamente
o número da versão não as libera. Reexecutar a conciliação gera novas versões a partir dos
documentos elegíveis; a exposição consolidada exige tanto conciliação quanto look-through aptos.
A conciliação de fundos investidos e o comparador também ignoram CDAs restritas.

A V11 de companhias permanece intacta. A V12 é a próxima versão na main atual.
Se um banco de teste já executou a V11 de sigilo da branch antiga, restaure um backup
anterior a ela ou recrie esse banco descartável. Não use `flyway repair` para trocar o
histórico entre migrações que executam SQL diferente.

## Validação antes de publicar

1. Fazer backup e testar a restauração em banco isolado. Aplicar V12 fora de produção.
2. Rodar `scripts/importar-conciliacao.sh`, depois `scripts/importar-lookthrough.sh` com
   a coleta existente, e recalcular o comparador conforme o guia de deploy.
3. Verificar conciliação, divergências, comparador e exposição por devedor com CDAs conhecidas;
   verificar que uma versão antiga sem validação retorna 404 e que não há fallback de versão
   do trimestre protegido. A carteira pública e os relatórios não dependem da migração para ler
   os documentos originais já aprovados; páginas derivadas podem ficar vazias até a reimportação.
4. Se a versão anterior do aplicativo voltar a rodar, suas rotas não respeitam a nova coluna.
   Não reabrir as rotas derivadas com a versão anterior só porque a coluna já existe.

## Ensaio repetível de restauração

`mvn -f backend/pom.xml -Dit.test=RestauracaoSigiloIT verify` roda o
ensaio em PostgreSQL 16 descartável, via Testcontainers. O teste monta a
V11 com CDA e relatório sintéticos, faz `pg_dump`, restaura em outro
banco, aplica V12 pelo Flyway e volta a conciliar os documentos guardados.
A competência de teste mantém R$ 100 milhões de PL e R$ 90 milhões
conciliados; a versão 1 fica indisponível antes e depois de publicar a
versão 2. O banco de origem continua na V11.

Não substitui o ensaio de uma cópia autorizada do banco real. Para esse
ensaio, guardar a cópia fora da instância, sem expor o banco na internet;
comparar PL, cobertura, contagem de posições e estado de publicação por
competência. Diferenças esperadas por sigilo devem ser registradas como tal,
sem registrar detalhes de uma posição restrita.
