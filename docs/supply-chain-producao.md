# Cadeia de dependências — primeiro incremento

O objetivo é saber o que cada build declara e o que o JAR efetivamente leva,
sem depender de um scanner externo. A ferramenta registra apenas metadados
e hashes. Não lê credenciais, ambientes, caches de usuário ou conteúdo de
configuração; não executa as bibliotecas inspecionadas e não consulta rede.

## Execução

```bash
python3 scripts/inventario_supply_chain.py --saida inventario-supply-chain.json
# Depois do mvn verify, incluir o JAR produzido no checkout:
python3 scripts/inventario_supply_chain.py --jar backend/target/de-olho-no-fundo.jar --saida inventario-supply-chain.json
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
  das nove ocorrências inventariadas fixa digest. As Actions de CI usam tags
  mutáveis; algumas referências no workflow de deploy já usam commit fixo.
  O inventário destaca ambas as situações para correção posterior.
- Esta revisão não altera a política de deploy ou o ambiente real.

## Próximos incrementos e critérios

1. Resolver e conferir digests das imagens por plataforma e SHAs de cada action
   em fontes oficiais; testar atualização e documentar rollback antes de
   substituir tags. Não inventar hashes nem substituir versões às cegas.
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
