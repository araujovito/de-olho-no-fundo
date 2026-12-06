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
