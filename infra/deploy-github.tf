# Deploy automático pelo GitHub Actions (.github/workflows/deploy.yml, docs/deploy-aws.md "Deploy automático").
#
# Com var.deploy_github = false (padrão) nada deste arquivo é criado: o plano continua "No changes". Ligado, cria só
# IAM, que é global (nenhum recurso regional fora de us-east-2):
# - o provedor OIDC do GitHub, se a conta ainda não tiver um (em 07/12/2026 não tinha; se outro projeto criar antes,
#   passar o ARN em var.oidc_github_arn para reaproveitá-lo, porque a conta aceita um só por URL);
# - um papel que só o workflow do ramo main deste repositório assume, sem chave de acesso guardada no GitHub;
# - uma política que deixa o papel mandar comandos para ESTA instância, acompanhar o resultado e invalidar o cache
#   DESTA distribuição. Nada de EC2, IAM, S3 ou Parameter Store: o papel não cria nem apaga recurso.

locals {
  deploy_ligado   = var.deploy_github
  criar_oidc      = local.deploy_ligado && var.oidc_github_arn == ""
  oidc_github_arn = local.criar_oidc ? aws_iam_openid_connect_provider.github[0].arn : var.oidc_github_arn
  # "sub" do token do GitHub para um job rodando no ramo main. O workflow_run e o workflow_dispatch disparado no main
  # recebem este valor; push em outro ramo, pull request e fork recebem outro e são recusados pelo STS.
  sub_github_main = "repo:${var.repositorio_github}:ref:refs/heads/main"
}

resource "aws_iam_openid_connect_provider" "github" {
  count          = local.criar_oidc ? 1 : 0
  url            = "https://token.actions.githubusercontent.com"
  client_id_list = ["sts.amazonaws.com"]
  # Sem thumbprint: para este provedor a AWS confere o certificado pelas autoridades confiáveis dela, e o campo
  # virou opcional no provider aws 5.x.
}

resource "aws_iam_role" "deploy_github" {
  count                = local.deploy_ligado ? 1 : 0
  name                 = "${var.prefixo}-deploy-github"
  description          = "Deploy do De Olho no Fundo pelo GitHub Actions (ramo main): Run Command na instancia e invalidacao do CloudFront."
  max_session_duration = 3600
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Federated = local.oidc_github_arn }
      Action    = "sts:AssumeRoleWithWebIdentity"
      Condition = {
        # StringEquals, não StringLike: sem curinga, nenhum outro ramo, tag, pull request ou repositório passa.
        StringEquals = {
          "token.actions.githubusercontent.com:aud" = "sts.amazonaws.com"
          "token.actions.githubusercontent.com:sub" = local.sub_github_main
        }
      }
    }]
  })
}

resource "aws_iam_role_policy" "deploy_github" {
  count = local.deploy_ligado ? 1 : 0
  name  = "${var.prefixo}-deploy-github"
  role  = aws_iam_role.deploy_github[0].id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        # O SendCommand é avaliado contra o documento E contra cada instância alvo: as duas precisam estar aqui.
        # Documento da AWS (sem conta no ARN); instância só esta, então o Deputado, na mesma conta, fica de fora.
        Sid    = "ComandoSoNestaInstancia"
        Effect = "Allow"
        Action = "ssm:SendCommand"
        Resource = [
          "arn:aws:ssm:${var.regiao}::document/AWS-RunShellScript",
          aws_instance.site.arn,
        ]
      },
      {
        # Estas duas ações não aceitam recurso específico (Service Authorization Reference do SSM): o "*" é
        # obrigatório. Ficam presas à região do projeto. São só leitura do resultado de comandos.
        Sid      = "AcompanharComando"
        Effect   = "Allow"
        Action   = ["ssm:GetCommandInvocation", "ssm:ListCommandInvocations"]
        Resource = "*"
        Condition = {
          StringEquals = { "aws:RequestedRegion" = var.regiao }
        }
      },
      {
        Sid      = "InvalidarSoEstaDistribuicao"
        Effect   = "Allow"
        Action   = ["cloudfront:CreateInvalidation", "cloudfront:GetInvalidation"]
        Resource = aws_cloudfront_distribution.site.arn
      },
    ]
  })
}
