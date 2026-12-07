# Domínio próprio sem tocar na AWS: provedores simulados, só "plan". Rodar com "terraform test" (docs/deploy-aws.md).
# Não substitui o plano real contra o state; garante a lógica das variáveis antes dele.
mock_provider "aws" {}
mock_provider "aws" {
  alias = "cobranca"
}
mock_provider "aws" {
  alias = "certificado"
}
mock_provider "random" {}

run "sem_dominio_fica_como_hoje" {
  command = plan

  assert {
    condition     = aws_cloudfront_distribution.site.viewer_certificate[0].cloudfront_default_certificate == true
    error_message = "Sem domínio, o CloudFront segue com o certificado *.cloudfront.net."
  }
  assert {
    condition     = length(aws_cloudfront_distribution.site.aliases) == 0
    error_message = "Sem domínio, nenhum alias."
  }
  assert {
    condition     = length(aws_acm_certificate.site) == 0 && length(aws_cloudfront_function.canonico) == 0 && length(aws_route53_record.site) == 0
    error_message = "Sem domínio, nada de certificado, função ou registro DNS."
  }
}

run "com_dominio_sem_zona" {
  command = plan
  variables {
    dominio = "exemplo-carteira-aberta.com.br"
  }

  assert {
    condition     = aws_ssm_parameter.endereco_do_site.value == "https://exemplo-carteira-aberta.com.br"
    error_message = "Com domínio, o endereço canônico é https://<dominio>."
  }
  assert {
    condition     = tolist(aws_cloudfront_distribution.site.aliases) == tolist(["exemplo-carteira-aberta.com.br"])
    error_message = "O domínio entra como alias do CloudFront."
  }
  assert {
    condition = (aws_cloudfront_distribution.site.viewer_certificate[0].ssl_support_method == "sni-only" &&
    aws_cloudfront_distribution.site.viewer_certificate[0].minimum_protocol_version == "TLSv1.2_2021")
    error_message = "Certificado próprio por SNI e TLS 1.2 no mínimo."
  }
  assert {
    condition     = length(aws_route53_record.validacao) == 0 && length(aws_route53_record.site) == 0
    error_message = "Sem zona, nenhum registro no Route 53."
  }
  assert {
    condition     = length(aws_cloudfront_function.canonico) == 0
    error_message = "O redirecionamento só liga com redirecionar_para_dominio."
  }
}

run "redirecionamento_ligado" {
  command = plan
  variables {
    dominio                   = "exemplo-carteira-aberta.com.br"
    redirecionar_para_dominio = true
  }

  assert {
    condition     = strcontains(aws_cloudfront_function.canonico[0].code, "'exemplo-carteira-aberta.com.br'") && !strcontains(aws_cloudfront_function.canonico[0].code, "__DOMINIO__")
    error_message = "A função recebe o domínio no lugar do marcador."
  }
}

run "dominio_invalido_recusado" {
  command = plan
  variables {
    dominio = "https://exemplo-carteira-aberta.com.br/"
  }
  expect_failures = [var.dominio]
}

run "dominio_e_endereco_divergentes_recusados" {
  command = plan
  variables {
    dominio          = "exemplo-carteira-aberta.com.br"
    endereco_do_site = "https://outro.com.br"
  }
  expect_failures = [aws_ssm_parameter.endereco_do_site]
}
