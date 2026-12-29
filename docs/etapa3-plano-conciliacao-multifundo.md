# Etapa 3 — conciliação de novas gestoras: início da expansão

Ponto de partida: etapa 2 `10cd831` validada. Nesta primeira fatia, estudamos documentos oficiais para não criar um novo gate desacoplado das evidências. Nenhuma associação nova foi publicada e os endpoints existentes permanecem intactos.

## Critério de entrada para um novo perfil

1. Confirmar CNPJ do fundo, versão vigente, data de referência no protocolo **e** data-base da carteira no documento. O caso MCCI mostra por que essas datas são campos distintos; a exceção do IRIM junho (29/06 em relatório protocolado como 30/06) mostra por que não devemos igualar competências automaticamente.
2. Manter documento bruto e hash na origem de coleta, referência do CSV oficial, registro lógico da linha, versão do certificado do título, código literal, CNPJ de emissão, série e unidade. Registrar colisões entre CRI/CRA quando o informe FII usa a categoria genérica sem código, e nunca inferir devedor da emissora.
3. O adaptador precisa conhecer a granularidade do relatório: valor inteiro em reais, milhões arredondados, peso no PL, grupos com várias séries. Não converter percentual em montante exato nem distribuir um valor agregado entre tranches; só comparar saldos quando as dimensões coincidem.
4. O resultado de um adaptador é candidato **pendente de revisão**, não aprovação. Cobertura significa fração da carteira direta declarada associável por evidência, não risco de crédito ou qualidade do fundo. Qualquer conflito de fonte ou retificação observada suspende os derivados já aprovados; replay antigo não reativa selo. Uma competência histórica válida não é invalidada apenas por existir outra competência posterior.
5. A publicação futura exige revisão por uma pessoa sobre hash e versão exatos de todas as evidências, não em função da aprovação de CI. Snapshot audível, valores em centavos/Decimal quando publicados com essa precisão e lacunas explícitas. Sem reconstruir posições atuais usando relatório histórico.

## Proposta de estrutura a integrar na próxima rodada

- Adaptadores versionados por gestor/formato, com manifesto de fontes (incluindo hashes e data-base) e evidências por linha/grupo; reutilizar a auditoria de setembro antes de expandir automaticamente.
- Serviço genérico de snapshot/revisão: chave fundo + data de referência + versão de fontes + versão do algoritmo; estado pendente, revisado, revogado, fonte divergente; preservar versões anteriores. Reaproveitar as invariantes testadas de `VigenciaInformeFii` e da integridade do MXRF11. Uma revisão nunca libera todos os períodos ou fundos.
- DTO de resumo isolado por competência: total e valor por estado, contagem de posições, contagem de grupos, fração sobre denominador declarado e unidade explícita; relatório por linha/grupo em estrutura distinta, sem somar bases diferentes. Radar só recebe código explicitamente associado, com certificação da identidade e revalidação do gate. Nenhum percentual deve ser usado para estimar probabilidade de calote.
- Testes de falha: hash, protocolo e competência divergentes, versão maior rejeitada, conflito de mesmo número, CNPJ/código/registro incoerente, grupo incompleto, bases/unidade incompatíveis, precisão decimal e duplicidade; verificação com API/PG real e UI honesta antes de publicação.

**Próximo candidato recomendado: PCIP11**, por tabela explícita de código e MTM e protocolo coincidente. O primeiro perfil pode usar as 72 identidades candidatas em 118 lotes, com segunda competência confirmada: junho tem 67 códigos candidatos em 116 lotes. Os dois perfis são explícitos e independentes, com 64 códigos candidatos em comum e seis códigos comuns que mudaram de estado. A aprovação de um trimestre não se estende ao outro. O MCCI11 exige resolver o protocolo de 28/10 versus a tabela de setembro. IRIM11 exige manter a modalidade peso no PL separada de valores; junho não é comparável. RECR11 exige distinguir o total mensal corroborado pelo PDF dos saldos trimestrais divergentes. Essas diferenças não invalidam as fontes, mas impedem um matching especulativo.

## Resultado da primeira fatia (offline)

| Fundo / competência | Candidatos estritos | Valor candidato | Base trimestral CRI/CRA direta | Cobertura documental |
| --- | ---: | ---: | ---: | ---: |
| IRIM11 set/2026 | 91 lotes | R$ 876.721.486,22 | R$ 2.304.560.181,43 | 38,04% |
| MCCI11 set/2026 (tabela interna) | 14 lotes | R$ 670.552.054,23 | R$ 1.268.164.768,73 | 52,88% |
| PCIP11 jun/2026 | 67 códigos / 116 lotes | R$ 1.003.030.993,57 | R$ 1.130.104.109,78 | 88,76% |
| PCIP11 set/2026 | 72 códigos / 118 lotes | R$ 1.009.901.235,97 | R$ 1.212.530.594,59 | 83,29% |
| RECR11 set/2026 | 73 grupos / 212 lotes | R$ 1.550.915.674,30 | R$ 2.214.069.365,75 | 70,05% |

O denominador é o valor declarado trimestral nesta classe direta, não o PL ou uma estimativa de perda. Cada método respeita a granularidade da fonte; percentuais não são ranking de fundos. MCCI tem protocolo 28/10, apesar da tabela de setembro, portanto permanece candidato offline. O PDF IRIM junho data de 29/06 e é recusado pelo perfil setembro. Para RECR, o total mensal/relatório gerencial difere da base trimestral em R$ 89.757.520,62, sem atribuição causal. Em PCIP, a divergência de Buriti e a duplicidade de registros de classe CRI 24D3314338 persistem em ambos os meses; as divergências de emissor e colisões também exigem revisão. Nenhum candidato habilita radar ou API por si só.

Fontes, hashes, registros e motivos de bloqueio são documentados nos arquivos específicos de cada fundo. Foram executados **49 testes Python**, todos aprovados, inclusive os que usam os arquivos oficiais baixados; CI executa os testes sintéticos sem rede e os testes reais só quando as respectivas fontes foram disponibilizadas. As suítes Java (871) e Node (485) aprovadas na etapa 2 não foram modificadas nesta fatia. Próximo passo é implementar e verificar o gate genérico versionado, sem publicação automática.
