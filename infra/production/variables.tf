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

variable "db_root_user" {
  description = "true only while the bootstrap grant runs (doc/cloud-runbook.md, section 3.2): TF_VAR_db_root_user=true, then an apply without it deletes root."
  type        = bool
  default     = false
}

variable "alert_email" {
  description = "Where alerts go: give it with TF_VAR_alert_email on every plan and apply, never in a file (the repository is public). null leaves the alerts without a notification channel."
  type        = string
  default     = null
}
