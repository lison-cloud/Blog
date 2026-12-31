# What differs between staging and production. Everything else is the same in both.

variable "project_id" {
  description = "The environment's project, e.g. blog-staging-518810."
  type        = string
}

variable "region" {
  description = "Region of every regional resource (decision C2)."
  type        = string
  default     = "europe-central2"
}

variable "environment" {
  description = "staging or production, used in labels and descriptions."
  type        = string
  validation {
    condition     = contains(["staging", "production"], var.environment)
    error_message = "environment must be staging or production."
  }
}

# --- The hand-made project blog-ops (decision C16): read only, nothing is created there. ---

variable "ops_project_id" {
  description = "The project with the registry, the attestor and the state, made by hand."
  type        = string
}

variable "image_repository" {
  description = "The Artifact Registry repository the images come from, without a trailing slash."
  type        = string
}

variable "attestor" {
  description = "Full name of the attestor whose attestation Binary Authorization requires."
  type        = string
}

variable "deployer_email" {
  description = "The GitHub deployer's service account (in blog-ops), used through Workload Identity."
  type        = string
}

# --- Network (section 4) ---

variable "egress_cidr" {
  description = "Subnet run-egress for Cloud Run Direct VPC egress; at least /26."
  type        = string
}

variable "psc_cidr" {
  description = "Subnet psc-endpoints for the Private Service Connect endpoint."
  type        = string
}

variable "psc_address" {
  description = "The PSC endpoint's address, inside psc_cidr."
  type        = string
}

# --- Cloud SQL (decision C4) ---

variable "db_tier" {
  description = "Cloud SQL machine tier; db-g1-small is the step up (section 8)."
  type        = string
  default     = "db-f1-micro"
}

variable "db_disk_size_gb" {
  description = "Initial SSD size in GB; the disk grows by itself."
  type        = number
  default     = 10
}

variable "db_maintenance_update_track" {
  description = "Order of maintenance: canary (the plan's \"week 1\", staging), stable, or week5 (production)."
  type        = string
  validation {
    condition     = contains(["canary", "stable", "week5"], var.db_maintenance_update_track)
    error_message = "db_maintenance_update_track must be canary, stable or week5."
  }
}

variable "db_maintenance_day" {
  description = "Day of the maintenance window, 1 (Monday) to 7 (Sunday)."
  type        = number
  default     = 7
}

variable "db_maintenance_hour" {
  description = "Hour of the maintenance window, UTC."
  type        = number
  default     = 2
}

variable "db_backup_start_time" {
  description = "Start of the daily backup window, HH:MM UTC."
  type        = string
  default     = "01:00"
}

variable "db_retained_backups" {
  description = "Number of daily backups kept."
  type        = number
  default     = 7
}

variable "db_log_retention_days" {
  description = "Days of binary logs kept for point-in-time recovery (section 2: 7 days)."
  type        = number
  default     = 7
}

variable "db_root_user" {
  description = "Whether the built-in user root exists: true until the bootstrap grant has run (doc/cloud-runbook.md, section 3.2), then false."
  type        = bool
  default     = false
}

variable "deletion_protection" {
  description = "Protects the instance (in OpenTofu and in Cloud SQL), the secrets and the Cloud Run service and job from deletion; backups are kept after the instance is deleted."
  type        = bool
}

# --- Cloud Run (decision C3, section 3) ---

variable "image" {
  description = <<-EOT
    The first image of the service and the job, by digest, from image_repository and attested by
    the CI. null (the default) creates everything but the service and the job: Binary
    Authorization would refuse any image before the first attested one exists (infra/README.md).
    Later images are deployed by deploy.yml; OpenTofu ignores this value once they exist.
  EOT
  type        = string
  default     = null
}

variable "run_ingress" {
  description = "INGRESS_TRAFFIC_ALL (staging, no public invoker) or INGRESS_TRAFFIC_INTERNAL_LOAD_BALANCER (production, decision C6)."
  type        = string
  default     = "INGRESS_TRAFFIC_ALL"
}

variable "run_default_uri_disabled" {
  description = "Turns the run.app address off (production, behind the load balancer)."
  type        = bool
  default     = false
}

variable "run_invoker_iam_disabled" {
  description = "Lets anyone call the service without IAM (production, where ingress admits only the load balancer); false keeps IAM, as staging does."
  type        = bool
  default     = false
}

variable "run_min_instances" {
  description = "Minimum instances: 0 in staging, 1 in production."
  type        = number
}

variable "run_max_instances" {
  description = "Maximum instances; max × db_max_connections + 1 + 2 must stay below the instance's max_connections (CLAUDE.md, \"Pool × instances\")."
  type        = number
}

variable "run_concurrency" {
  description = "Requests per instance."
  type        = number
  default     = 80
}

variable "run_cpu" {
  description = "vCPUs per instance."
  type        = string
  default     = "1"
}

variable "run_memory" {
  description = "Memory per instance."
  type        = string
  default     = "1Gi"
}

variable "db_max_connections" {
  description = "BLOG_DB_MAX_CONNECTIONS: the pool's size in each instance."
  type        = number
  default     = 10
}

variable "trusted_proxies" {
  description = "BLOG_TRUSTED_PROXIES beyond the load balancer's own addresses, which edge.tf adds by itself; empty adds nothing."
  type        = list(string)
  default     = []
}

variable "migrate_lock_timeout_seconds" {
  description = "BLOG_MIGRATE_LOCK_TIMEOUT_SECONDS: how long a run waits for another one."
  type        = number
  default     = 60
}

variable "migrate_task_timeout" {
  description = "Longest run of the migration job."
  type        = string
  default     = "600s"
}

# --- The edge: load balancer, certificate, Cloud CDN, Cloud Armor, public DNS (decisions C6, C7,
# C14, C15; production) and monitoring (phase D step 5). ---

variable "domain" {
  description = "The blog's public host name, e.g. blog.crutches.cloud, whose DNS records the owner keeps at Hostinger (output dns_records). null (staging) creates no load balancer, Cloud Armor, CDN or monitoring; monitoring also waits for var.image."
  type        = string
  default     = null
}

variable "armor_waf_preview" {
  description = "Cloud Armor's SQL-injection and XSS rules only log (preview) while true; the plan enforces them after a week of logs."
  type        = bool
  default     = true
}

variable "armor_post_limit" {
  description = "POSTs to /controller (log-in, sign-up, comments, every form) per minute and client address before a ban."
  type        = number
  default     = 20
}

variable "armor_ban_seconds" {
  description = "How long an address that exceeded armor_post_limit is refused."
  type        = number
  default     = 600
}

variable "armor_throttle_per_minute" {
  description = "Requests per minute and client address beyond which other requests are refused with 429."
  type        = number
  default     = 300
}

variable "alert_email" {
  description = "The address alerts go to. Give it at apply time (TF_VAR_alert_email), never in a committed file; null creates the alert policies without a notification channel."
  type        = string
  default     = null
}
