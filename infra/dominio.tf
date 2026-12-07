# Domínio próprio, opcional. Com var.dominio vazio nada deste arquivo é criado e o CloudFront segue com o certificado
# padrão (*.cloudfront.net). O plano com dominio="" precisa dar "No changes": é a garantia de que este arquivo não
# mexe no site que está no ar.
#
# Por que us-east-1: o CloudFront só aceita certificado do ACM emitido nessa região. É a única exceção à região única
# do projeto (us-east-2); nenhum outro recurso regional vai para lá.

provider "aws" {
  alias  = "certificado"
  region = "us-east-1"
  default_tags {
    tags = { Projeto = "de-olho-no-fundo" }
  }
}

locals {
  com_dominio  = var.dominio != ""
  com_zona     = local.com_dominio && var.zona_route53_id != ""
  redirecionar = local.com_dominio && var.redirecionar_para_dominio
}

resource "aws_acm_certificate" "site" {
  count             = local.com_dominio ? 1 : 0
  provider          = aws.certificado
  domain_name       = var.dominio
  validation_method = "DNS"

  # Trocar de domínio emite o certificado novo antes de soltar o antigo: o CloudFront nunca fica sem certificado.
  lifecycle {
    create_before_destroy = true
  }
}

# Registro de validação no Route 53, só se houver zona. Sem zona, o registro (um CNAME) é criado no registrador a
# partir da saída registros_dns_a_criar, e a validação abaixo espera ele aparecer.
resource "aws_route53_record" "validacao" {
  for_each = local.com_zona ? {
    for o in aws_acm_certificate.site[0].domain_validation_options : o.domain_name => o
  } : {}
  zone_id         = var.zona_route53_id
  name            = each.value.resource_record_name
  type            = each.value.resource_record_type
  records         = [each.value.resource_record_value]
  ttl             = 300
  allow_overwrite = true
}

# Espera o ACM emitir o certificado (até 75 min). O CloudFront usa o ARN que sai daqui, e não o do certificado direto:
# assim o alias só entra na distribuição quando o certificado já vale.
resource "aws_acm_certificate_validation" "site" {
  count                   = local.com_dominio ? 1 : 0
  provider                = aws.certificado
  certificate_arn         = aws_acm_certificate.site[0].arn
  validation_record_fqdns = local.com_zona ? [for r in aws_route53_record.validacao : r.fqdn] : null
}

# Apontamento do domínio para o CloudFront (registro ALIAS, IPv4 e IPv6), só se houver zona no Route 53.
resource "aws_route53_record" "site" {
  for_each = local.com_zona ? toset(["A", "AAAA"]) : toset([])
  zone_id  = var.zona_route53_id
  name     = var.dominio
  type     = each.key
  alias {
    name                   = aws_cloudfront_distribution.site.domain_name
    zone_id                = aws_cloudfront_distribution.site.hosted_zone_id
    evaluate_target_health = false
  }
}

# Redirecionamento *.cloudfront.net → domínio próprio, na borda e sem Lambda@Edge. Desligado por padrão: ver
# var.redirecionar_para_dominio. O código fica em arquivo próprio para os testes da página (frontend/) o exercitarem.
resource "aws_cloudfront_function" "canonico" {
  count   = local.redirecionar ? 1 : 0
  name    = "${var.prefixo}-endereco-canonico"
  runtime = "cloudfront-js-2.0"
  comment = "301 para o dominio canonico"
  publish = true
  code    = replace(file("${path.module}/endereco-canonico.js"), "__DOMINIO__", var.dominio)
}
