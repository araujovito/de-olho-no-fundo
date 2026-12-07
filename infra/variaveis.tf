variable "regiao" {
  description = "Região da AWS. No projeto AWS do plano gratuito a região é fixa (us-east-2) e todo recurso regional precisa ficar nela."
  type        = string
  default     = "us-east-2"
}

variable "prefixo" {
  description = "Prefixo dos nomes (papel, grupo de segurança, segredo). Diferente do 'deolho' do De Olho no Deputado, que está na mesma conta."
  type        = string
  default     = "deolhofundo"
}

variable "tipo_da_instancia" {
  description = "2 GiB comportam API, página e PostgreSQL com folga para uma importação e para o build das imagens (docs/deploy-aws.md)."
  type        = string
  default     = "t3.small"
}

variable "tamanho_do_disco_gb" {
  description = "Disco gp3. Sistema, Docker, imagens e cache de build ocupam a maior parte; o banco tem dezenas de MB."
  type        = number
  default     = 20
}

variable "email_do_alerta" {
  description = "E-mail que recebe o aviso de gasto previsto acima de 80% do limite. Vazio = sem alerta. Não versionar: passar por -var ou por um .tfvars fora do Git."
  type        = string
  default     = ""
}

variable "limite_mensal_usd" {
  description = "Gasto mensal da conta inteira, em dólares e antes do crédito, que serve de base para o alerta (aviso a 80%). Com o Fundo ligado e o Deputado desligado (disco e IPv4 dele seguem cobrados), a conta dá cerca de US$ 26 por mês; o aviso em US$ 28 só dispara se algo fugir disso. Com as duas instâncias ligadas (~US$ 41), subir o limite."
  type        = number
  default     = 35
}

variable "repositorio" {
  description = "Repositório público clonado pela instância na primeira subida."
  type        = string
  default     = "https://github.com/araujovito/de-olho-no-fundo.git"
}

variable "ramo" {
  description = "Ramo clonado pela instância."
  type        = string
  default     = "main"
}

variable "endereco_do_site" {
  description = "Endereço público do site, com https e sem barra no fim (ex.: https://fundo.exemplo.com.br), usado no canonical e no Open Graph. Vazio = o domínio do CloudFront criado aqui."
  type        = string
  default     = ""
  validation {
    condition     = var.endereco_do_site == "" || can(regex("^https://[^/]+$", var.endereco_do_site))
    error_message = "Use https://domínio, sem caminho e sem barra no fim."
  }
}

variable "dominio" {
  description = "Domínio próprio do site, só o nome (ex.: carteiraaberta.com.br), sem https e sem barra. Vazio = o site fica no domínio do CloudFront com o certificado padrão dele, como hoje. Preenchido: certificado do ACM em us-east-1, alias no CloudFront e endereço canônico https://<dominio> (docs/deploy-aws.md, \"Domínio próprio\")."
  type        = string
  default     = ""
  validation {
    condition     = var.dominio == "" || can(regex("^([a-z0-9]([a-z0-9-]*[a-z0-9])?\\.)+[a-z]{2,}$", var.dominio))
    error_message = "Use só o nome do domínio, em minúsculas, sem https://, sem caminho e sem barra no fim."
  }
}

variable "zona_route53_id" {
  description = "ID de uma zona hospedada do Route 53 que responde pelo domínio. Preenchido, o Terraform cria o registro de validação do certificado e o apontamento do domínio para o CloudFront. Vazio = os dois registros são criados à mão no registrador (saída registros_dns_a_criar)."
  type        = string
  default     = ""
}

variable "redirecionar_para_dominio" {
  description = "Com domínio próprio, responde 301 do endereço *.cloudfront.net para https://<dominio> por uma CloudFront Function (Lambda@Edge não é permitido nesta conta). Ligar só depois de conferir que o domínio já abre o site: antes disso, o redirecionamento leva a um endereço que não responde."
  type        = bool
  default     = false
}

variable "deploy_github" {
  description = "Cria o provedor OIDC do GitHub, o papel e a política do deploy automático (infra/deploy-github.tf). false = nada é criado e o deploy segue manual (docs/deploy-aws.md, \"Atualizar\")."
  type        = bool
  default     = false
}

variable "oidc_github_arn" {
  description = "ARN de um provedor OIDC do GitHub (token.actions.githubusercontent.com) que já exista na conta. Vazio = criar um. A conta aceita um só provedor por URL: se outro projeto já tiver criado, informe o ARN dele aqui."
  type        = string
  default     = ""
}

variable "repositorio_github" {
  description = "dono/nome do repositório no GitHub cujo ramo main pode assumir o papel de deploy."
  type        = string
  default     = "araujovito/de-olho-no-fundo"
  validation {
    condition     = can(regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$", var.repositorio_github))
    error_message = "Use dono/nome, sem https:// e sem curinga."
  }
}
