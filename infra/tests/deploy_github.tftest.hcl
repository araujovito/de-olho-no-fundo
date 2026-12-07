# Deploy automático (infra/deploy-github.tf) sem tocar na AWS: só provedores simulados.
# As políticas dependem dos ARNs da instância, da distribuição e do provedor OIDC, que no plano ficam "known after
# apply". Por isso os runs que leem as políticas usam "apply" contra os provedores simulados (nada vai à AWS), com os
# ARNs fixados abaixo. O override_during = plan resolveria no plano, mas só existe a partir do Terraform 1.11.
mock_provider "aws" {
  override_resource {
    target = aws_instance.site
    values = { arn = "arn:aws:ec2:us-east-2:111111111111:instance/i-0123456789abcdef0" }
  }
  override_resource {
    target = aws_cloudfront_distribution.site
    values = { arn = "arn:aws:cloudfront::111111111111:distribution/E1EXEMPLO" }
  }
  override_resource {
    target = aws_iam_openid_connect_provider.github
    values = { arn = "arn:aws:iam::111111111111:oidc-provider/token.actions.githubusercontent.com" }
  }
}
mock_provider "aws" {
  alias = "cobranca"
}
mock_provider "aws" {
  alias = "certificado"
}
mock_provider "random" {}

run "padrao_nao_cria_nada" {
  command = plan

  assert {
    condition = (length(aws_iam_openid_connect_provider.github) == 0 && length(aws_iam_role.deploy_github) == 0 &&
    length(aws_iam_role_policy.deploy_github) == 0)
    error_message = "Com deploy_github = false (padrão), nenhum recurso do deploy automático."
  }
  assert {
    condition     = output.papel_deploy_github == ""
    error_message = "Sem deploy, a saída do papel fica vazia."
  }
}

run "ligado_cria_provedor_papel_e_politica" {
  command = plan
  variables {
    deploy_github = true
  }

  assert {
    condition = (length(aws_iam_openid_connect_provider.github) == 1 && length(aws_iam_role.deploy_github) == 1 &&
    length(aws_iam_role_policy.deploy_github) == 1)
    error_message = "Ligado e sem provedor informado: cria provedor, papel e política."
  }
  assert {
    condition     = tolist(aws_iam_openid_connect_provider.github[0].client_id_list) == tolist(["sts.amazonaws.com"])
    error_message = "O provedor só emite para o STS."
  }
}

run "confianca_so_no_main_deste_repositorio" {
  command = apply
  variables {
    deploy_github = true
  }

  assert {
    condition     = length(jsondecode(aws_iam_role.deploy_github[0].assume_role_policy).Statement) == 1
    error_message = "Uma única declaração de confiança."
  }
  assert {
    condition = (jsondecode(aws_iam_role.deploy_github[0].assume_role_policy).Statement[0].Action == "sts:AssumeRoleWithWebIdentity" &&
    jsondecode(aws_iam_role.deploy_github[0].assume_role_policy).Statement[0].Principal.Federated == "arn:aws:iam::111111111111:oidc-provider/token.actions.githubusercontent.com")
    error_message = "Só o provedor OIDC do GitHub, por AssumeRoleWithWebIdentity."
  }
  assert {
    condition = (jsondecode(aws_iam_role.deploy_github[0].assume_role_policy).Statement[0].Condition.StringEquals["token.actions.githubusercontent.com:sub"] == "repo:araujovito/de-olho-no-fundo:ref:refs/heads/main" &&
    jsondecode(aws_iam_role.deploy_github[0].assume_role_policy).Statement[0].Condition.StringEquals["token.actions.githubusercontent.com:aud"] == "sts.amazonaws.com")
    error_message = "sub preso ao ramo main do repositório e aud ao STS, por igualdade exata."
  }
  assert {
    condition     = !can(jsondecode(aws_iam_role.deploy_github[0].assume_role_policy).Statement[0].Condition.StringLike)
    error_message = "Nada de StringLike (curinga) na confiança."
  }
}

run "politica_sem_curinga_desnecessario" {
  command = apply
  variables {
    deploy_github = true
  }

  # Só as ações de acompanhamento do SSM, que não aceitam recurso específico, podem usar "*", e presas à região.
  assert {
    condition = alltrue([
      for s in jsondecode(aws_iam_role_policy.deploy_github[0].policy).Statement :
      !contains(flatten([s.Resource]), "*") || (toset(flatten([s.Action])) == toset(["ssm:GetCommandInvocation", "ssm:ListCommandInvocations"]) &&
      try(s.Condition.StringEquals["aws:RequestedRegion"], "") == "us-east-2")
    ])
    error_message = "Recurso \"*\" só nas ações de leitura do SSM que não aceitam outro, e presas a us-east-2."
  }
  assert {
    condition = alltrue(flatten([
      for s in jsondecode(aws_iam_role_policy.deploy_github[0].policy).Statement :
      [for a in flatten([s.Action]) : !strcontains(a, "*")]
    ]))
    error_message = "Nenhuma ação com curinga."
  }
  assert {
    condition = alltrue([
      for s in jsondecode(aws_iam_role_policy.deploy_github[0].policy).Statement : s.Effect == "Allow" && (
        s.Sid != "ComandoSoNestaInstancia" || toset(flatten([s.Resource])) == toset([
          "arn:aws:ssm:us-east-2::document/AWS-RunShellScript",
          "arn:aws:ec2:us-east-2:111111111111:instance/i-0123456789abcdef0",
      ]))
    ])
    error_message = "SendCommand só com o AWS-RunShellScript e só nesta instância."
  }
  assert {
    condition = alltrue([
      for s in jsondecode(aws_iam_role_policy.deploy_github[0].policy).Statement :
      s.Sid != "InvalidarSoEstaDistribuicao" || flatten([s.Resource]) == ["arn:aws:cloudfront::111111111111:distribution/E1EXEMPLO"]
    ])
    error_message = "Invalidação só nesta distribuição."
  }
  assert {
    condition = toset(flatten([for s in jsondecode(aws_iam_role_policy.deploy_github[0].policy).Statement : s.Action])) == toset([
      "ssm:SendCommand", "ssm:GetCommandInvocation", "ssm:ListCommandInvocations",
      "cloudfront:CreateInvalidation", "cloudfront:GetInvalidation",
    ])
    error_message = "Exatamente as cinco ações do deploy, nenhuma a mais."
  }
}

run "reaproveita_provedor_existente" {
  command = plan
  variables {
    deploy_github   = true
    oidc_github_arn = "arn:aws:iam::111111111111:oidc-provider/token.actions.githubusercontent.com"
  }

  assert {
    condition     = length(aws_iam_openid_connect_provider.github) == 0 && length(aws_iam_role.deploy_github) == 1
    error_message = "Com o ARN informado, não cria outro provedor (a conta aceita um por URL)."
  }
}

run "repositorio_com_curinga_recusado" {
  command = plan
  variables {
    deploy_github      = true
    repositorio_github = "araujovito/*"
  }
  expect_failures = [var.repositorio_github]
}
