locals {
  impersonate = var.impersonate_service_account == "" ? null : var.impersonate_service_account

  project_id     = "blog-staging-518810"
  ops_project_id = "blog-ops-518810"
  region         = "europe-central2"
}

provider "google" {
  project                     = local.project_id
  region                      = local.region
  impersonate_service_account = local.impersonate
}

module "env" {
  source = "../modules/blog-env"

  project_id  = local.project_id
  region      = local.region
  environment = "staging"

  ops_project_id   = local.ops_project_id
  image_repository = "${local.region}-docker.pkg.dev/${local.ops_project_id}/blog"
  attestor         = "projects/${local.ops_project_id}/attestors/built-by-ci"
  deployer_email   = "blog-deployer@${local.ops_project_id}.iam.gserviceaccount.com"

  # Section 4: staging's ranges.
  egress_cidr = "10.20.0.0/26"
  psc_cidr    = "10.20.1.0/28"
  psc_address = "10.20.1.2"

  # true only for the bootstrap grant (doc/cloud-runbook.md, section 3.2); done on 2026-12-27.
  db_root_user = false

  db_tier                     = "db-f1-micro"
  db_maintenance_update_track = "canary" # the plan's "week 1": staging gets updates first
  # Off in staging, so the environment can be destroyed and rebuilt; on in production (phase D).
  deletion_protection = false

  image              = var.image
  run_min_instances  = 0
  run_max_instances  = 2
  db_max_connections = 10
}
