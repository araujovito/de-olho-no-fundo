mock_provider "aws" {}
mock_provider "aws" {
  alias = "cobranca"
}
mock_provider "aws" {
  alias = "certificado"
}
mock_provider "random" {}

run "padrao_sem_escrita" {
  command = plan
  assert {
    condition     = one(aws_cloudfront_distribution.site.origin).custom_origin_config[0].origin_protocol_policy == "http-only"
    error_message = "A migração TLS deve ser explícita."
  }
  assert {
    condition     = length(aws_cloudfront_distribution.site.ordered_cache_behavior) == 0 && length(aws_wafv2_web_acl.piloto) == 0
    error_message = "POST e custo WAF devem permanecer desligados."
  }
}
run "post_sem_tls_recusa" {
  command = plan
  variables {
    habilitar_post_piloto = true
  }
  expect_failures = [aws_cloudfront_distribution.site]
}
run "tls_sem_segredo_recusa" {
  command = plan
  variables {
    origem_https   = true
    dominio_origem = "origem.example.com"
  }
  expect_failures = [aws_cloudfront_distribution.site]
}
run "tls_e_post_isolados" {
  command = plan
  variables {
    origem_https          = true
    dominio_origem        = "origem.example.com"
    segredo_origem        = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
    habilitar_post_piloto = true
  }
  assert {
    condition     = one(aws_cloudfront_distribution.site.origin).custom_origin_config[0].origin_protocol_policy == "https-only"
    error_message = "A origem deve ser HTTPS-only."
  }
  assert {
    condition     = aws_cloudfront_distribution.site.ordered_cache_behavior[0].path_pattern == "/participar" && aws_cloudfront_distribution.site.ordered_cache_behavior[0].viewer_protocol_policy == "https-only"
    error_message = "Escrita deve ter behavior isolado e HTTPS obrigatório."
  }
  assert {
    condition     = !contains(aws_cloudfront_distribution.site.default_cache_behavior[0].allowed_methods, "POST") && length(aws_wafv2_web_acl.piloto) == 1
    error_message = "POST não pode passar pelo behavior padrão; WAF requerido."
  }
}
