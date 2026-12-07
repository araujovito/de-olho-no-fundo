output "endereco_publico" {
  description = "Endereço do site. Sem a carga inicial (docs/deploy-aws.md), a página mostra a base vazia."
  value       = "https://${aws_cloudfront_distribution.site.domain_name}"
}

output "endereco_do_site" {
  description = "FUNDO_SITE_URL da página (canonical e Open Graph): https://<dominio>, se houver domínio próprio; senão endereco_do_site, se definido; senão o domínio do CloudFront."
  value       = local.endereco_do_site
}

output "registros_dns_a_criar" {
  description = "Com domínio e sem zona no Route 53: os registros a criar no registrador. O de validação libera o certificado; o do site aponta o domínio para o CloudFront (no domínio raiz, o registrador precisa aceitar ALIAS/ANAME/CNAME flattening). Vazio sem domínio."
  value = local.com_dominio && !local.com_zona ? concat(
    [for o in aws_acm_certificate.site[0].domain_validation_options :
    { finalidade = "validacao do certificado", nome = o.resource_record_name, tipo = o.resource_record_type, valor = o.resource_record_value }],
    [{ finalidade = "site", nome = var.dominio, tipo = "CNAME/ALIAS", valor = aws_cloudfront_distribution.site.domain_name }]
  ) : []
}

output "papel_deploy_github" {
  description = "ARN do papel do deploy automático, para gh variable set AWS_DEPLOY_ROLE_ARN. Vazio com deploy_github = false."
  value       = local.deploy_ligado ? aws_iam_role.deploy_github[0].arn : ""
}

output "instancia" {
  description = "Para entrar: aws ssm start-session --region us-east-2 --target <este id>"
  value       = aws_instance.site.id
}
