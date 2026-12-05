output "endereco_publico" {
  description = "Endereço do site. Sem a carga inicial (docs/deploy-aws.md), a página mostra a base vazia."
  value       = "https://${aws_cloudfront_distribution.site.domain_name}"
}

output "instancia" {
  description = "Para entrar: aws ssm start-session --region us-east-2 --target <este id>"
  value       = aws_instance.site.id
}
