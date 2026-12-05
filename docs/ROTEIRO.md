# De Olho no Fundo | Roteiro v2

**Objetivo:** abrir o RURA11 no celular e, em até 30 segundos, entender o que há na carteira de crédito, quem deve o dinheiro quando a fonte permite identificar, qual é a exposição e de quando são os dados. O projeto é independente, usa dados públicos e também serve como portfólio Java para a vaga-alvo da ANBIMA. Não é recomendação de investimento.

**Recorte inicial:** um FIAGRO (RURA11), uma competência mensal para validar dados patrimoniais e uma competência de carteira para validar exposições. As competências podem ser diferentes e devem aparecer separadas. Sem misturar dados da Walprint ou do Ecalc. Sem login, ranking geral, alertas ou AWS no MVP.

## Fases e critérios de aceite

### 0. Fundação | parcialmente validada

- [x] Java 21 e Spring Boot com Maven, PostgreSQL 16 e migração Flyway.
- [x] API respondeu `UP`; migração aplicada e duas verificações de integração passaram contra PostgreSQL real na nuvem, com inicialização independente do Docker.
- [x] Compose, Redis 7 disponível para uso futuro e definição de CI preparados.
- [ ] Validar a subida ponta a ponta por Docker Compose. Publicar no repositório pessoal `araujovito/de-olho-no-fundo` e confirmar a execução verde no GitHub Actions. Não incluir dados pessoais, arquivos crus desnecessários ou segredos.

**Pronto quando:** o app sobe pelo README a partir de ambiente limpo, aplica a migração e o CI executa o teste original com Testcontainers e o teste de subida. Não confundir a validação local do banco com CI verde.

### 1. Informe mensal do RURA11 | importação manual validada

- [x] Usar o [Informe Mensal FIAGRO da CVM](https://dados.cvm.gov.br/dataset/fiagro-doc-inf_mensal). Validar o ZIP e o dicionário antes de fixar o layout. Identificar o fundo por CNPJ e preservar os identificadores de classe/subclasse quando a fonte os trouxer; não usar o ticker como chave do informe.
- [x] Importar uma competência e comparar patrimônio líquido, valor patrimonial por cota e número de cotistas com o informe oficial do mesmo recorte. Registrar competência, URL, hash do arquivo, data de coleta e data de publicação ou entrega quando disponíveis.
- [x] Gravar com chave única e escrita transacional. Repetir o mesmo arquivo não duplica; reapresentação validada substitui a versão vigente, mantendo a trilha anterior. Arquivo inválido ou falha da CVM mantém os últimos dados válidos e registra a falha.
- [x] Preparar o comando para revisitar os 12 meses publicados sem fabricar cotas diárias.
- [ ] Homologar o Compose e executar uma rodada da janela completa antes de instalar o agendamento semanal; não está ativado.

**Pronto quando:** os três números batem com a fonte oficial; duas importações idênticas mantêm a mesma quantidade de registros; o teste de reapresentação altera só a observação correta; falha de leitura não vira zero.

### 2. Carteira de crédito e primeira API útil

- [ ] Inspecionar o arquivo estruturado do [CDA da CVM](https://dados.cvm.gov.br/dataset/fi-doc-cda) para FIAGRO antes de definir chave de posição ou automatizar. A obrigação é trimestral, em até 45 dias, conforme o [Anexo VI, art. 33](https://conteudo.cvm.gov.br/export/sites/cvm/legislacao/resolucoes/anexos/100/resol175consolid_Anexo06.pdf). Um ZIP por mês não significa carteira nova todo mês.
- [ ] Conciliar uma competência do RURA11 com o [CDA oficial de setembro de 2026](https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1348746): conferir patrimônio, valor de uma posição e seu peso no patrimônio da **mesma** competência e série. Não presumir que o CSV reproduz todos os detalhes sem verificar.
- [ ] Preservar **emissor**, **devedor/lastro** e **instrumento** como papéis distintos. Somente vincular um devedor quando houver evidência com identificador e data; o [CRA das demonstrações financeiras do fundo](https://fnet.bmfbovespa.com.br/fnet/publico/downloadDocumento?id=1329258#page=22) é um exemplo. Não juntar pelo nome da securitizadora. Permitir múltiplos devedores sem atribuir a exposição integral a cada um; manter “devedor não identificado” ou “exposição indireta” quando não houver base para detalhar.
- [ ] Entregar API Spring Boot de perfil e carteira por fundo e competência. Retornar estado de divulgação, fonte e datas junto com os valores. Tratar posição confidencial, não disponível e valor zero como casos distintos.

**Pronto quando:** um cliente consulta a carteira, consegue rastrear ao menos uma posição à origem oficial e os testes cobrem atribuição de papéis, competência, campo faltante e ausência de dupla contagem.

### 3. Página do RURA11 | MVP

- [ ] Fazer uma página Next.js/React simples, mobile primeiro. Mostrar patrimônio, valor patrimonial por cota e maiores exposições divulgadas. Exibir competência, última coleta e fonte em cada bloco. Se o relatório é parcial, sinalizar que a lista não representa a carteira inteira.
- [ ] Mostrar comparações entre competências apenas quando ambas as observações forem comparáveis. Não tratar posição confidencial ou ausente como saída de carteira.
- [ ] Fazer teste de uso no celular: identificar as maiores exposições, dizer de quando são e abrir a documentação oficial.

**Pronto quando:** Vitor consegue cumprir as três ações sem ajuda em 30 segundos. Thoth revisa a evidência, demonstra o fluxo e aguarda aprovação antes de avançar.

### 4. Cotação de bolsa, posição pessoal e comparador

- [ ] Trazer preço de fechamento por arquivo oficial ou provedor autorizado; sem robô no site. Mostrar data de pregão e manter o preço separado do valor patrimonial. Se houver ágio/deságio, exibir as duas datas e não supor contemporaneidade.
- [ ] Separar variação do preço de retorno total. Para calcular retorno total, validar proventos, amortizações e ajustes; se faltarem dados, omitir o cálculo. [B3: COTAHIST](https://www.b3.com.br/pt_br/market-data-e-indices/servicos-de-dados/market-data/historico/mercado-a-vista/cotacoes-historicas/).
- [ ] Guardar a quantidade de cotas apenas no navegador. Nunca colocar a posição ou meta real do Vitor no repositório, no servidor ou nos testes públicos.
- [ ] Incluir dois ou três FIAGROs de crédito comparáveis. Só fazer ranking quando houver período, método de cálculo e cobertura comparáveis. Adiar a watchlist maior.

**Pronto quando:** a tela distingue as séries e uma comparação explica o período, a metodologia e o que não pode ser comparado.

### 5. Publicação e portfólio

- [ ] Antes de publicar dados ou derivadas, registrar condições de reutilização e atribuição da fonte. No README, incluir diagrama, comandos, evidência do CI e uma demo curta.
- [ ] Definir versão suportada do framework, monitoramento, capacidade de restauração e orçamento antes de provisionar AWS. Não tratar plano gratuito ou alerta de orçamento como trava de cobrança. Ativar cache, fila, alertas ou serviços extras apenas com necessidade demonstrada.
- [ ] Preparar uma demo de entrevista: importar o mesmo arquivo duas vezes, explicar chave única/transação, simular reapresentação e mostrar por que emissor e devedor não são a mesma entidade. Descrever em termos honestos o trabalho em Java, SQL, Maven, testes e CI; não listar tecnologias não usadas como se tivessem sido implementadas. Post no LinkedIn só após aprovação do rascunho.

## Como trabalhar

- **Vitor:** dono do produto, aprova a direção e o aceite de fase.
- **Thoth (P.O.):** organiza o backlog, define o aceite e revisa as entregas.
- **Dados e domínio:** validam fontes, layout, identificação de série e papéis de crédito. **Backend:** Java, SQL e contratos. **Frontend:** tela mobile. **QA:** compara com fontes e testa reapresentação/falhas. **DevOps:** busca reprodução local e CI antes do deploy. As funções entram quando a fase precisa, sem criar trabalho paralelo duplicado.
- Uma fase por vez. Em cada entrega: mostrar o que mudou, teste executado e o que ainda falta. Não inventar dados; usar exemplos fictícios apenas em testes identificados.

**Validação já feita:** importação real de outubro (1 versão nova, 0 na repetição) e setembro (1 versão), API conferida com as fichas oficiais e oito testes aprovados com PostgreSQL 16 isolado, usando inicialização independente do Docker.

**Próxima ação:** homologar o Compose no computador de casa e validar o CI depois de publicar no repositório pessoal. A carteira fica para a próxima fase, após aceite.
