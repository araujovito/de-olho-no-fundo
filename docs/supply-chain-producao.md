# Cadeia de dependências — primeiro incremento

O objetivo é saber o que cada build declara e o que o JAR efetivamente leva,
sem depender de um scanner externo. A ferramenta registra apenas metadados
e hashes. Não lê credenciais, ambientes, caches de usuário ou conteúdo de
configuração; não executa as bibliotecas inspecionadas e não consulta rede.

## Execução

```bash
python3 scripts/inventario_supply_chain.py --saida inventario-supply-chain.json
# Depois do mvn verify, incluir o JAR produzido no checkout:
python3 scripts/inventario_supply_chain.py --exigir-actions-fixas --jar backend/target/de-olho-no-fundo.jar --saida inventario-supply-chain.json
PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s scripts -p test_inventario_supply_chain.py -v
```

A primeira forma funciona sem instalar dependências e discrimina o JAR ausente.
A segunda exige o artefato Spring Boot no diretório `backend/target`, registra
o SHA-256 do JAR e das bibliotecas nele contidas, e inclui coordenadas Maven
quando seus metadados estão disponíveis. Não confunde dependências declaradas
(podem ter versão gerenciada pelo parent) com bibliotecas empacotadas.
A CI produz o inventário após o build e mantém o JSON como artefato por 30 dias
no mesmo repositório, permitindo comparar versões com os inventários anteriores.

## Constatações desta revisão

- Node já utiliza `npm ci`. As 150 entradas do lockfile têm versões concretas,
  tarballs npm HTTPS de origem esperada e hashes SHA-512. O novo verificador
  exige coerência entre o manifesto e o lockfile, verifica os hashes declarados
  (formato e comprimento) e rejeita troca da origem ou do pacote do tarball.
  A conferência dos bytes no download continua sendo responsabilidade do npm.
- O POM tem 13 dependências diretas, parte gerenciada pelo parent do Spring
  Boot. O inventário do JAR é separado para registrar bibliotecas reais,
  incluindo transitivas presentes no runtime, sem supor que todas as
  dependências declaradas são distribuídas.
- Imagens base, serviços e duas ferramentas de lint da CI usam tags; nenhuma
  das nove ocorrências inventariadas fixa digest. As 14 ocorrências de Actions
  externas nos dois workflows inventariados agora têm SHA de commit fixo.
  A CI rejeita regressão para tags mutáveis nesses arquivos; é uma checagem
  do checkout, não uma política administrativa do GitHub que impeça uma action
  maliciosa de executar antes da validação.
- Esta revisão não altera a política de deploy ou o ambiente real.

## Próximos incrementos e critérios

1. Resolver e conferir digests das imagens por plataforma em fontes oficiais;
   testar atualização e documentar rollback antes de substituir tags.
   Atualizações futuras de Actions devem validar novamente o SHA e a versão.
   Não inventar hashes nem substituir versões às cegas.
2. Gerar SBOM padrão (CycloneDX ou SPDX) de dependências de runtime **e** build,
   com evidência das imagens finais e das dependências Node de produção
   realmente instaladas. Comparar inventários e verificar procedência.
3. Verificar CVEs com base confiável, com data/versão da base, distinguir
   build/runtime, alcance e falsos positivos. Definir política de severidade,
   exceções temporárias e SLA só após evidência. O inventário atual não é
   verificador de vulnerabilidade e não prova ausência de CVEs.
4. Avaliar automatização de alertas/atualizações, aprovação mínima de branches,
   assinatura/atestação de proveniência, retenção e política de segredos. Se
   exigirem permissões, SaaS ou configuração administrativa do repositório,
   tratar em revisão separada com autorização.

O JSON é determinístico para os mesmos manifestos e o mesmo JAR. Não garante
builds byte a byte reproduzíveis, não inspeciona o sistema de arquivos de
imagens nem determina seus digests reais. O inventário Node inclui alternativas
opcionais de plataformas, portanto não equivale ao conjunto instalado no
container. Não inclui o grafo completo de plugins/transitivas Maven de build;
o POM não é um lockfile. O lint e a CI integrada precisam ser reexecutados
antes de integrar esta mudança. Nenhum deploy real é necessário para o aceite.

O teste local utiliza respostas e JAR sintéticos, além do checkout real;
não depende da rede, Maven, npm registry ou Docker.


## Evidência da fixação das Actions de CI (29/12/2026)

As referências flutuantes da CI foram consultadas na API GitHub dos próprios
repositórios `actions/*`, e o respectivo tag de versão completa foi confirmado
apontando ao mesmo commit. Não houve upgrade de major nem mudança de inputs.
As referências antigas de deploy já estavam fixadas e não foram alteradas.

| Action | Tag anterior | Tag confirmado | Commit fixado |
| --- | --- | --- | --- |
| [checkout](https://api.github.com/repos/actions/checkout/git/matching-refs/tags/v6) | v6 | v6.1.0 | `d23441a48e516b6c34aea4fa41551a30e30af803` |
| [setup-java](https://api.github.com/repos/actions/setup-java/git/matching-refs/tags/v4) | v4 | v4.9.1 | `cf277c60eb25467037889841efdb72551f06f6c3` |
| [setup-node](https://api.github.com/repos/actions/setup-node/git/matching-refs/tags/v4) | v4 | v4.4.0 | `49933ea5288caeca8642d1e84afbd3f7d6820020` |
| [upload-artifact](https://api.github.com/repos/actions/upload-artifact/git/matching-refs/tags/v4) | v4 | v4.6.2 | `ea165f8d65b6e75b540449e92b4886f43607fa02` |

A opção `--exigir-actions-fixas` usa o inventário dos arquivos definidos em
`FILES` (`ci.yml` e `deploy.yml`), não audita Actions transitivas ou futuros
workflows ainda não incluídos. Não substitui regras de revisão/branch
protection. A CI completa deve confirmar que as Actions fixadas funcionam no
runner. Fixar referências também requer um processo periódico de atualização;
SHA fixo não garante ausência de vulnerabilidades.
