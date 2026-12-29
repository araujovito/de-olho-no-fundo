# Planejamento local de atualização anual CVM FII

O calendário de atualização não é a data das cotas nem a última entrega de
informe. Os arquivos CVM são anuais e um novo ZIP pode alterar qualquer
competência daquele ano. Em uma inspeção de catálogo, ambos os ZIPs
(mensal/trimestral) de 2022 a 2026 mostravam metadado de modificação em
26/12/2026. Isso, por si só, não identifica retificação, conteúdo diferente,
novos informes nem competência vigente.

O planejador **somente leitura/offline** utiliza a exportação dos manifestos
existentes (ver [triagem operacional](monitor-manifestos-fii.md)), a fotografia
do catálogo fornecida pelo operador e os arquivos da cópia local. Não toca
no banco, não baixa, não abre os ZIPs para interpretação de conteúdo, não
chama a CLI Java e não altera a vigência de qualquer informe. A validação
de conteúdo, versão, identidade e persistência continua na
[CLI existente](importacao-fiis-papel.md#atualização-incremental-e-reprocessamento-por-competência).

## Entradas/execução

Fotografia normalizada de exemplo, não um catálogo real:

```json
{
  "formato": 1,
  "verificado_em": "2027-01-01T03:00:00Z",
  "arquivos": [
    {"nome": "inf_mensal_fii_2026.zip", "modificado_em": "2026-12-26T12:00:00Z"},
    {"nome": "inf_trimestral_fii_2026.zip", "modificado_em": "2026-12-26T12:00:00Z"}
  ]
}
```

Fotografe ambos os diretórios oficiais mensal/trimestral para todos os anos
do recorte. Normalize somente nomes exatos e metadado observado (em ISO
8601 com fuso explicitamente conhecido; use `null` se desconhecido).
Não transforme timestamp de listagem em data de coleta, versão de informe,
data de publicação ou confirmação de arquivo íntegro. Uma fotografia
parcial pode criar aparentes ausências: informe e confira o escopo antes
de interpretar. `--catalogo-anterior` opcional compara somente metadados.
O catálogo não contém URL, comandos nem credenciais.

```sh
python3 scripts/planejar_atualizacao_fii.py \
  --catalogo catalogo.json --catalogo-anterior catalogo-anterior.json \
  --manifestos manifestos-2022-2026.jsonl --dir /dados/cvm-laboratorio \
  --ticker KNCR11 --ticker PCIP11 --ano-inicial 2022 \
  --avaliado-em 2027-01-01T03:00:00Z > plano.json
```

Os manifestos seguem formato v2 JSONL; o exemplo de exportação somente leitura
deve incluir todos os anos e tickers escolhidos. O diretório local deve
conter a cópia congelada dos pares fornecidos explicitamente (sem links
simbólicos para os ZIPs). O hash do arquivo local não certifica que seus
bytes ainda correspondem aos bytes remotos anunciados. Arquivos acima de
16 MiB, vazios ou catálogos malformados bloqueiam o plano; o formato/estrutura
interna do ZIP permanece responsabilidade do importador. Metadados divergentes exigem reconferência dos bytes, não classificação
automática. Mesmo se o arquivo local antigo ainda tiver o hash da base,
a mudança de mtime entre fotografias bloqueia argumentos de importação até
o operador obter os bytes novamente e registrar a conferência.

Após a obtenção manual autorizada, registre o SHA-256 observado dos bytes
obtidos (não o mtime do arquivo local) e o horário real em que foram
conferidos. Vincule o registro à fotografia atual e passe
`--conferencia conferencia.json` ao planejador. Exemplo fictício:

```json
{
  "formato": 1,
  "catalogo_verificado_em": "2027-01-01T03:00:00Z",
  "arquivos": [
    {
      "nome": "inf_mensal_fii_2026.zip",
      "origem": "DOWNLOAD_MANUAL",
      "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
      "conferido_em": "2027-01-01T03:10:00Z"
    }
  ]
}
```

Ajuste `--avaliado-em` para instante não anterior à conferência.
O registro deve ser posterior (ou no mesmo instante) à fotografia atual,
não futuro em relação à execução, e o digest declarado deve corresponder
aos bytes locais. Registro inválido para a fotografia falha explicitamente;
digest que deixa de corresponder bloqueia o par. Isso é um vínculo auditável
com a obtenção informada pelo operador, não uma prova criptográfica de origem
oficial ou de que o arquivo remoto permaneceu estável após o download.
Sem fotografia anterior não há comparação temporal de mtime; a análise
então se restringe aos hashes locais e à base anual, não comprova que a cópia
local corresponde ao catálogo atual. O formato v1 anterior do catálogo
continua aceito; a conferência v1 é uma entrada separada e opcional.

A saída contém uma entrada por ano e ticker, sempre incluindo o ano
imediatamente anterior e o ano atual de São Paulo. A base comparável exige
o último manifesto anual validado, com os dois hashes registrados;
`CLASSE_AUSENTE` mantém sua distinção de `APLICADA`. Carga seletiva não
substitui a base anual. Se existe falha posterior, ela permanece visível.

| Situação | Próxima revisão |
|---|---|
| `AINDA_NAO_LISTADO_ANO_INICIADO` | Janeiro ainda não terminou e ambos os arquivos do ano recém-iniciado não aparecem. Espera normal na fotografia; não é falha confirmada. |
| `PAR_NAO_LISTADO` | Um ou ambos os nomes não aparecem; conferir completude da listagem. Sem importação de par incompleto. |
| `RECONFERIR_BYTES_APOS_CATALOGO` | Mtime anunciado mudou e falta digest local confirmado após a fotografia; conservar a base anterior e não emitir argumentos. |
| `CONFERIR_BYTES_LOCAIS` | Ambos aparecem na fotografia, mas falta a cópia local do par. |
| `CARGA_ANUAL_SEM_BASE_COMPARAVEL` | Sem manifesto anual validado com os dois hashes; preparar revisão anual local. |
| `REPROCESSAR_ANO_HASH_DIFERENTE` | Pelo menos um hash local difere da base anual, inclusive ano histórico; avaliar todo o ano, não somente último mês. Não afirma retificação. |
| `REAVALIAR_COBERTURA_ANUAL_HASH_IGUAL` | Virou a competência de avaliação; para os anos recentes cuja avaliação não alcançou o encerramento do ano, atualizar lacunas pela CLI anual, sem presumir novos dados. |
| `REVISAR_FALHA_ANUAL_POSTERIOR` | Existe tentativa anual posterior falha, mesmo que o par tenha voltado ao hash de base. Verificar histórico. |
| `REVISAR_TENTATIVA_ANUAL_SEM_BASE` | Tentativa anual posterior não tem os hashes exigidos para a comparação. |
| `HASH_IGUAL_NA_BASE_ANUAL` | Hash local idêntico à base anual. Não modifica data de avaliação nem avança competência de dados. |
| `HASH_IGUAL_CLASSE_AUSENTE` | Hash idêntico à base anual validada sem aquela classe; não é carga aplicada. |

As entradas com fila incluem **argumentos sugeridos, nunca executados**,
para a CLI anual existente com diretório local obrigatório. Não há URL nem
comando shell. Se o operador decidir fazer um ensaio, valide os hashes do
par novamente, confirme ticker/ano permitidos pelo importador e use
exclusivamente o banco descartável. A configuração de banco não consta
dos argumentos emitidos: não os cole em uma sessão com credenciais de
produção. Nenhum manifesto ou data de competência é criado pelo plano.
Código 0 significa emissão de plano (mesmo com pendências), não execução;
código 2 indica erro/entrada inválida.

Na virada de 2026 para 2027, 2026 continua no escopo: dezembro recém-encerrado
pode precisar nova avaliação de cobertura, inclusive se o ZIP ainda for igual.
O novo catálogo não prova que dezembro foi publicado. Hash alterado em 2022
a 2025 vai à fila anual. Hash igual de um ano histórico com mtime alterado não libera conclusão
enquanto a nova cópia não for explicitamente conferida. Mesmo após reconferir
hash igual, não há alteração de competência nem prova de nova versão.

Testes com ZIPs sintéticos, sem rede, via entrypoint real:
`PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s scripts -p test_planejar_atualizacao_fii.py -v`.
O runner seguro (lock global por rodada, manifesto de tentativas interrompidas,
timeout e orçamento de chamadas, configuração do banco local isolada) permanece
pendente; não confundir planejamento com execução ou automação de produção.
