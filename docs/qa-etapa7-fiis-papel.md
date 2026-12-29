# Etapa 7 — auditoria operacional e critérios de encerramento

Escopo: testes com base descartável e fontes públicas, versões e contratos verificáveis. Nenhum deploy, merge, coleta paga ou alteração de dados em produção. Testes de acesso não promovem snapshots reais para publicação.

## Como reproduzir a auditoria adicional

1. Obtenha localmente os 22 ZIPs mensais/trimestrais de 2016–2026 e confira os hashes de [Etapa 2](etapa2-revisao-historico-fiis-2026-12-28.md). Não substitua um arquivo histórico por nova coleta sem comparar a identidade/versão; se o hash mudou, interrompa esta reprodução e analise a nova fonte. Não há PDFs ou ZIPs brutos novos no Git.
2. Suba um PostgreSQL 16 **descartável**. Na rotina de teste local, o usuário `testador`, banco `carteira_teste` e host `127.0.0.1` são obrigatórios. Não aponte para dados de produção, nem para uma cópia que contenha dados privados.
3. As variáveis `FUNDO_PG_TEST_URL` e `FUNDO_FIXTURE_CVM_PAPEL_DIR` habilitam `MigracaoFinalFiiPapelPgTest`. O teste cria um schema exclusivo, aplica V33, carrega os nove FIIs oficiais de 2026 e os recortes de RURA11 já existentes. Inclui dois registros **sintéticos** legados em universos CRI/CRA, com o mesmo certificado, para preservar a separação. Executa as migrações pendentes, valida Flyway, compara todas as linhas financeiras e as origens antes/depois, prova que os hashes semânticos dos lotes anteriores não são fabricados e repete as cargas; elimina somente seu próprio schema. Também verifica HCTR11 com precisão decimal, alias CVBI11, exclusão de qualificados, RURA11 e ausência de criação de registros de observação.
4. Execute `mvn -B -ntp -f backend/pom.xml verify` com JDK 21 e Docker disponíveis. Use também `python3 -m unittest discover -s scripts -p 'test_*.py'` e `npm test && npm run build` em frontend. Anote testes opcionais abortados/ignorados e o motivo; não os conte como aprovados. Quando usar PostgreSQL local em vez de Testcontainers, registre o recorte de IT efetivamente executado.
5. Em outro banco local vazio, execute o importador opt-in da etapa 2 para os 11 anos e nove FIIs, e o importador de resultados trimestrais para as mesmas classes e anos. Repita ambos: nenhuma nova versão financeira na segunda carga. Importe os ZIPs CRI e CRA oficiais de setembro de 2026 usando os comandos do [radar](api-radar-credito-fiis-papel.md). Não aprove conciliações e não registre eventos neste banco.
6. Inicie o backend local, por exemplo HTTP em `127.0.0.1:8797`. Execute, sem `python -O`:

    ```sh
    python3 scripts/qa_http_fiis_papel.py --api http://127.0.0.1:8797 --repeticoes 10
    ```

   O script recusa host não local, não segue redirects, não usa proxy, testa somente GET, não cria eventos nem faz revisão. Confere o catálogo, as nove fichas, HCTR/PCIP, o contrato separado RURA11, todas as páginas com 17 posições, ordem, duplicação, somas e cobertura em Decimal, filtros sem truncar totais, página muito distante, radar/lastro sem inferir risco, comparação setembro/2026 e dezembro/2016, estado ausente e erros 400/404. Requer o banco da amostra oficial especificada e eventos vazios; não deve ser executado contra a instalação de uso real.
7. Verifique o navegador com o backend real e o frontend buildado; abra as nove fichas, comparador e pelo menos uma consulta histórica em desktop e celular. Valide ausência de números falsos, vazamento entre fundos, overflow, página de erro e lacunas. Execute axe/teclado/contratos do CI; delimite a verificação de leitor de tela e Safari se os dispositivos não estiverem disponíveis.

## Baseline antes da integração final

Ponto de partida auditado: `dafa370` (mesma árvore do remoto `4d1f028`, CI push 52492817153 aprovado). As duas correções/testes locais de QA desta rodada incluem o teste de upgrade V33 e regressão de lacunas herdadas de Object. Não confundir esta medição com a ponta integrated posterior.

- Os 22 ZIPs oficiais restaurados coincidem integralmente com os hashes pré-existentes; JRE 21.0.13.1, compilação ECJ 3.41 e PostgreSQL 16.16 local. Os nove PDFs oficiais Kinea também coincidiram com SHA-256 já documentado; as execuções que usam estas fixtures devem ser registradas na rodada final.
- Suíte Java local: 837 de 869 `*Test` aprovados, 31 abortados por fixtures opcionais e 1 ignorado; 35 de 37 IT nas cinco classes compatíveis com PostgreSQL local aprovados, 2 abortados; 0 falhas. Inclui upgrade V33→V35. O CI Maven do SHA remoto usou configuração do repo, inclusive Testcontainers; localmente esse comando não foi reproduzido por ausência de JDK completo/Docker, e não se afirma que todas as IT rodaram localmente.
- Regressão frontend: falhou corretamente antes de corrigir códigos de lacuna que coincide com propriedades herdadas de Object, passou após a correção. Códigos incomuns nunca viram funções ou objetos na renderização.
- HTTP real: nove fundos, 1.330 linhas CRI/CRA (não devedores) no recorte de 30/09/2026, 9 comparáveis nessa data e 2 em 31/12/2016; nenhuma associação baseada em aprovação artificial. Carga CVM inicial 35,6 s e replay 9,2 s; resultados trimestrais 16,2 s e replay 13,5 s, com JVM/partida incluídas. CRI mensal 2.490 emissões/5.036 classes e CRA 656 emissões/1.194 classes. Não equivalem a risco, devedores ou perda.
- Consulta local, chamada sequencial HTTP sem TLS, amostra pequena e concorrência com outros testes no mesmo ambiente: a carteira paginada (89 chamadas) teve mediana 8,23 ms/p95 18,63 ms; comparador dos nove (11 chamadas) 9,61/20,48 ms; radar KNCR11 (10 chamadas de repetição) 10,24/27,51 ms; RECR11 paginado (10) 10,87/21,16 ms. Não são limites de produção nem garantia de desempenho em caso de mais fundos.

## Portões de aceite da ponta final

| Frente | Evidência mínima |
|---|---|
| Integridade documental | Cada tipo de fonte/competência/versionamento explicitamente isolado. Ausente ou contestado não vira prova positiva. |
| Carteira e comparador | Números conservam unidade e origem; totais exatos; versão contestada indica lacuna e não vira comparação enganosa. A data literal do CSV histórico é preservada. |
| Radar | Registros revogados/contestados não aparecem como vínculo válido; versão antiga não é reativada por replay; categoria, página e filtro não vazam declaração suprimida. Cobertura não é score de risco. |
| Qualidade da distribuição | Regime contábil e caixa explícitos; janela, unidade e bases comparáveis; fato editorial/documental e ausência/pagamento distinguíveis. |
| Operação | Upgrade de banco ocupado, FK/constraints, reimportação, prova de hashes, API/PG e suíte frontend local. O CI do SHA final só pode ser declarado aprovado após publicação autorizada e confirmação. |

Os testes acima são uma prova da amostra auditada, não uma conclusão sobre todos os fundos ou o estado completo do mercado.
