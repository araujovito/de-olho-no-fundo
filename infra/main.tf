# Infraestrutura de produção do De Olho no Fundo na AWS.
#
# SITUAÇÃO: aplicada em 06/12/2026 (opção B, instância própria; site no CloudFront). O estado,
# os recursos criados e o que conferir antes de um novo "apply" estão em docs/deploy-aws.md.
#
# Mesmo desenho do De Olho no Deputado, em instância própria: uma EC2 pequena rodando o
# compose.aws.yaml (página, API e PostgreSQL), sem porta aberta à internet, acesso de
# manutenção só pelo Session Manager e CloudFront na frente para HTTPS. Não há SQS nem S3:
# o arquivo original de cada documento fica no próprio PostgreSQL (docs/fontes.md).

terraform {
  required_version = ">= 1.6"
  required_providers {
    aws    = { source = "hashicorp/aws", version = "~> 5.0" }
    random = { source = "hashicorp/random", version = "~> 3.0" }
  }
}

provider "aws" {
  region = var.regiao
  default_tags {
    tags = { Projeto = "de-olho-no-fundo" }
  }
}

# O AWS Budgets é cobrado e configurado em us-east-1, mesmo para recursos de outra região.
provider "aws" {
  alias  = "cobranca"
  region = "us-east-1"
  default_tags {
    tags = { Projeto = "de-olho-no-fundo" }
  }
}

data "aws_caller_identity" "atual" {}

data "aws_ssm_parameter" "imagem" {
  # Amazon Linux 2023 mais recente, mantida pela própria AWS.
  name = "/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-x86_64"
}

# ---------- Alerta de cobrança ----------

# Avisa, não bloqueia gasto. Vazio = sem alerta.
resource "aws_budgets_budget" "mensal" {
  count        = var.email_do_alerta == "" ? 0 : 1
  provider     = aws.cobranca
  name         = "de-olho-no-fundo-mensal"
  budget_type  = "COST"
  limit_amount = tostring(var.limite_mensal_usd)
  limit_unit   = "USD"
  time_unit    = "MONTHLY"

  # Sem filtro por etiqueta: filtrar por "Projeto" exige ativar a etiqueta de alocação de
  # custo no console de cobrança, e sem isso o orçamento ficaria sempre em zero. O alerta
  # vale para a conta inteira, incluindo o De Olho no Deputado.

  # Conta o gasto antes do crédito. No padrão da AWS o crédito é descontado, e no plano
  # gratuito o crédito cobre tudo: o gasto ficaria em zero e o alerta nunca dispararia.
  cost_types {
    include_credit = false
  }

  notification {
    comparison_operator        = "GREATER_THAN"
    threshold                  = 80
    threshold_type             = "PERCENTAGE"
    notification_type          = "ACTUAL"
    subscriber_email_addresses = [var.email_do_alerta]
  }
}

# ---------- Segredo: só a senha do banco ----------

resource "random_password" "senha_do_banco" {
  length  = 32
  special = false
}

resource "aws_ssm_parameter" "senha_do_banco" {
  name  = "/${var.prefixo}/senha-do-banco"
  type  = "SecureString"
  value = random_password.senha_do_banco.result
}

# Endereço público do site (canonical e Open Graph da página, FUNDO_SITE_URL). Depende do CloudFront, que depende
# da instância: por isso vai por parâmetro, lido pelo script de subida quando aparece, e não pelo user_data (o que
# criaria um ciclo). Não é segredo.
# Ordem: domínio próprio (infra/dominio.tf), endereço informado à mão, domínio do CloudFront.
locals {
  endereco_do_site = (var.dominio != "" ? "https://${var.dominio}" :
  var.endereco_do_site != "" ? var.endereco_do_site : "https://${aws_cloudfront_distribution.site.domain_name}")
  nome_parametro_site = "/${var.prefixo}/endereco-do-site"
  arn_parametro_site  = "arn:aws:ssm:${var.regiao}:${data.aws_caller_identity.atual.account_id}:parameter${local.nome_parametro_site}"
}

resource "aws_ssm_parameter" "endereco_do_site" {
  name  = local.nome_parametro_site
  type  = "String"
  value = local.endereco_do_site

  lifecycle {
    precondition {
      condition     = var.dominio == "" || var.endereco_do_site == "" || var.endereco_do_site == "https://${var.dominio}"
      error_message = "dominio e endereco_do_site apontam para lugares diferentes; com dominio, deixe endereco_do_site vazio."
    }
  }
}

# ---------- Permissões da instância: ler o próprio segredo e o endereço do site, e aceitar o Session Manager ----------

resource "aws_iam_role" "instancia" {
  name = "${var.prefixo}-instancia"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "ec2.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
}

resource "aws_iam_role_policy" "segredo" {
  name = "${var.prefixo}-segredo"
  role = aws_iam_role.instancia.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Action = ["ssm:GetParameter"]
      # O ARN do endereço é montado pelo nome: referenciar o recurso criaria o ciclo instância → CloudFront → parâmetro.
      Resource = [aws_ssm_parameter.senha_do_banco.arn, local.arn_parametro_site]
    }]
  })
}

# Manutenção pelo Session Manager: sem chave SSH e sem porta 22.
resource "aws_iam_role_policy_attachment" "sessao" {
  role       = aws_iam_role.instancia.name
  policy_arn = "arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore"
}

resource "aws_iam_instance_profile" "instancia" {
  name = "${var.prefixo}-instancia"
  role = aws_iam_role.instancia.name
}

# ---------- Rede e instância ----------

data "aws_ec2_managed_prefix_list" "cloudfront" {
  name = "com.amazonaws.global.cloudfront.origin-facing"
}

resource "aws_security_group" "site" {
  name        = "${var.prefixo}-site"
  description = "Entrada so do CloudFront, na porta 80"

  ingress {
    description     = var.origem_https ? "HTTPS vindo do CloudFront" : "HTTP vindo do CloudFront"
    from_port       = var.origem_https ? 443 : 80
    to_port         = var.origem_https ? 443 : 80
    protocol        = "tcp"
    prefix_list_ids = [data.aws_ec2_managed_prefix_list.cloudfront.id]
  }

  egress {
    description = "Saida: CVM, Fundos.NET, GitHub, imagens Docker, Session Manager"
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}

resource "aws_instance" "site" {
  ami                    = data.aws_ssm_parameter.imagem.value
  instance_type          = var.tipo_da_instancia
  iam_instance_profile   = aws_iam_instance_profile.instancia.name
  vpc_security_group_ids = [aws_security_group.site.id]

  metadata_options {
    http_tokens = "required" # IMDSv2
    # Só o script de subida, no próprio host, pede credenciais ao serviço de metadados. Os
    # containers não usam a AWS, então o limite de um salto basta e os deixa sem acesso a ela.
    http_put_response_hop_limit = 1
  }

  root_block_device {
    volume_size = var.tamanho_do_disco_gb
    volume_type = "gp3"
    encrypted   = true
  }

  user_data = templatefile("${path.module}/subida.sh.tftpl", {
    regiao       = var.regiao
    repositorio  = var.repositorio
    ramo         = var.ramo
    prefixo      = var.prefixo
    nome_segredo = aws_ssm_parameter.senha_do_banco.name
    nome_site    = local.nome_parametro_site
  })
  user_data_replace_on_change = true

  # O script de subida lê o segredo logo no primeiro minuto de vida da instância.
  depends_on = [aws_iam_role_policy.segredo]

  tags = { Name = "de-olho-no-fundo" }
}

resource "aws_eip" "site" {
  domain = "vpc"
}

resource "aws_eip_association" "site" {
  instance_id   = aws_instance.site.id
  allocation_id = aws_eip.site.id
}

# ---------- CloudFront: HTTPS na frente da instância ----------

# Políticas gerenciadas pela AWS, buscadas pelo nome (a de cache não tem o prefixo "Managed-").
data "aws_cloudfront_cache_policy" "respeita_a_origem" {
  name = "UseOriginCacheControlHeaders-QueryStrings"
}

data "aws_cloudfront_origin_request_policy" "repassa_tudo" {
  name = "Managed-AllViewer"
}

resource "aws_cloudfront_distribution" "site" {
  enabled         = true
  comment         = "De Olho no Fundo"
  is_ipv6_enabled = true
  # O público é brasileiro; as classes 100 e 200 não incluem os pontos de presença da América do Sul.
  price_class = "PriceClass_All"
  # Domínio próprio (infra/dominio.tf); vazio, a distribuição responde só pelo *.cloudfront.net.
  aliases = local.com_dominio ? [var.dominio] : []

  origin {
    origin_id   = "instancia"
    domain_name = var.origem_https ? var.dominio_origem : aws_eip.site.public_dns
    dynamic "custom_header" {
      for_each = var.origem_https ? [1] : []
      content {
        name  = "X-Carteira-Origin"
        value = var.segredo_origem
      }
    }
    custom_origin_config {
      http_port              = 80
      https_port             = 443
      origin_protocol_policy = var.origem_https ? "https-only" : "http-only"
      origin_ssl_protocols   = ["TLSv1.2"]
    }
  }

  default_cache_behavior {
    target_origin_id       = "instancia"
    viewer_protocol_policy = "redirect-to-https"
    allowed_methods        = ["GET", "HEAD", "OPTIONS"]
    cached_methods         = ["GET", "HEAD"]
    compress               = true
    # A página é dinâmica (lê a API a cada visita); esta política guarda só o que o Next
    # marca como cacheável (os arquivos de /_next/static).
    cache_policy_id          = data.aws_cloudfront_cache_policy.respeita_a_origem.id
    origin_request_policy_id = var.origem_https ? data.aws_cloudfront_origin_request_policy.sem_host[0].id : data.aws_cloudfront_origin_request_policy.repassa_tudo.id

    # 301 do *.cloudfront.net para o domínio próprio, quando ligado (var.redirecionar_para_dominio).
    dynamic "function_association" {
      for_each = aws_cloudfront_function.canonico
      content {
        event_type   = "viewer-request"
        function_arn = function_association.value.arn
      }
    }
  }

  # CloudFront só oferece métodos agrupados; a função restringe o caminho e o método.
  dynamic "ordered_cache_behavior" {
    for_each = var.habilitar_post_piloto ? [1] : []
    content {
      path_pattern             = "/participar"
      target_origin_id         = "instancia"
      viewer_protocol_policy   = "https-only"
      allowed_methods          = ["GET", "HEAD", "OPTIONS", "PUT", "POST", "PATCH", "DELETE"]
      cached_methods           = ["GET", "HEAD"]
      cache_policy_id          = data.aws_cloudfront_cache_policy.sem_cache[0].id
      origin_request_policy_id = aws_cloudfront_origin_request_policy.piloto[0].id
      function_association {
        event_type   = "viewer-request"
        function_arn = aws_cloudfront_function.piloto[0].arn
      }
    }
  }

  web_acl_id = var.habilitar_post_piloto ? aws_wafv2_web_acl.piloto[0].arn : null

  lifecycle {
    precondition {
      condition     = !var.origem_https || (var.dominio_origem != "" && var.dominio_origem != var.dominio && can(regex("^[a-z0-9]{64}$", var.segredo_origem)))
      error_message = "HTTPS da origem requer nome DNS exclusivo e segredo de 64 caracteres alfanuméricos minúsculos."
    }
    precondition {
      condition     = !var.habilitar_post_piloto || var.origem_https
      error_message = "POST do piloto requer HTTPS até a origem."
    }
  }

  restrictions {
    geo_restriction { restriction_type = "none" }
  }

  # Sem domínio: o certificado *.cloudfront.net, como sempre foi (o TLS mínimo dele é fixado pela AWS). Com domínio:
  # o certificado do ACM, por SNI (o IP dedicado custa US$ 600/mês) e TLS 1.2 no mínimo.
  viewer_certificate {
    cloudfront_default_certificate = !local.com_dominio
    acm_certificate_arn            = local.com_dominio ? aws_acm_certificate_validation.site[0].certificate_arn : null
    ssl_support_method             = local.com_dominio ? "sni-only" : null
    minimum_protocol_version       = local.com_dominio ? "TLSv1.2_2021" : null
  }
}
