variable "impersonate_service_account" {
  description = <<-EOT
    The account OpenTofu acts as, for the provider, the state bucket and the state key. Set it to ""
    (TF_VAR_impersonate_service_account="") to use your own Application Default Credentials instead.
    Give the same value to init, plan and apply: the backend and the encryption read it too.
  EOT
  type        = string
  default     = "blog-tofu@blog-ops-518810.iam.gserviceaccount.com"
}

variable "image" {
  description = "The first attested image by digest (infra/README.md, \"The first image\"); null until it exists."
  type        = string
  default     = null
}
