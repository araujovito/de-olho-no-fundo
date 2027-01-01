# Opt-in. Sem estes valores o site existente permanece somente leitura, sem WAF.
variable "origem_https" {
  type        = bool
  default     = false
  description = "Somente após provisionar e verificar TLS público no proxy da origem."
}
variable "dominio_origem" {
  type        = string
  default     = ""
  description = "Nome DNS dedicado da origem, coberto pelo certificado do proxy (não o alias do CloudFront)."
  validation {
    condition     = var.dominio_origem == "" || can(regex("^([a-z0-9]([a-z0-9-]*[a-z0-9])?\\.)+[a-z]{2,}$", var.dominio_origem))
    error_message = "Use um nome DNS sem protocolo ou caminho."
  }
}
variable "segredo_origem" {
  type        = string
  sensitive   = true
  default     = ""
  description = "64 caracteres em minúsculas; deve coincidir com o proxy. Nunca em Git, saída de comando ou log."
}
variable "habilitar_post_piloto" {
  type        = bool
  default     = false
  description = "Opt-in futuro de transporte, não ativa coleta na aplicação. Implica cobrança WAF; aprovação separada."
}
data "aws_cloudfront_origin_request_policy" "sem_host" {
  count = var.origem_https ? 1 : 0
  name  = "Managed-AllViewerExceptHostHeader"
}
data "aws_cloudfront_cache_policy" "sem_cache" {
  count = var.habilitar_post_piloto ? 1 : 0
  name  = "Managed-CachingDisabled"
}
resource "aws_cloudfront_origin_request_policy" "piloto" {
  count = var.habilitar_post_piloto ? 1 : 0
  name  = "${var.prefixo}-piloto-post"
  cookies_config { cookie_behavior = "none" }
  query_strings_config { query_string_behavior = "none" }
  headers_config {
    header_behavior = "whitelist"
    headers { items = ["Origin", "Content-Type"] }
  }
}
resource "aws_cloudfront_function" "piloto" {
  count   = var.habilitar_post_piloto ? 1 : 0
  name    = "${var.prefixo}-piloto-post"
  runtime = "cloudfront-js-2.0"
  publish = true
  code    = file("${path.module}/piloto-post.js")
}
# Escopo CloudFront exige o provedor us-east-1. WAF limita pelo IP visto pela borda,
# não por X-Forwarded-For do visitante. Sem logs, amostragem ou dados da requisição.
resource "aws_wafv2_web_acl" "piloto" {
  count    = var.habilitar_post_piloto ? 1 : 0
  provider = aws.certificado
  name     = "${var.prefixo}-piloto-post"
  scope    = "CLOUDFRONT"
  default_action {
    allow {}
  }
  visibility_config {
    cloudwatch_metrics_enabled = true
    metric_name                = "${var.prefixo}-piloto"
    sampled_requests_enabled   = false
  }
  rule {
    name     = "limita-post-piloto"
    priority = 0
    action {
      block {}
    }
    statement {
      rate_based_statement {
        limit              = 100
        aggregate_key_type = "IP"
        scope_down_statement {
          and_statement {
            statement {
              byte_match_statement {
                positional_constraint = "EXACTLY"
                search_string         = "POST"
                field_to_match {
                  method {}
                }
                text_transformation {
                  priority = 0
                  type     = "NONE"
                }
              }
            }
            statement {
              byte_match_statement {
                positional_constraint = "EXACTLY"
                search_string         = "/participar"
                field_to_match {
                  uri_path {}
                }
                text_transformation {
                  priority = 0
                  type     = "NONE"
                }
              }
            }
          }
        }
      }
    }
    visibility_config {
      cloudwatch_metrics_enabled = true
      metric_name                = "limita-post-piloto"
      sampled_requests_enabled   = false
    }
  }
}
