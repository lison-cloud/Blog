locals {
  impersonate = var.impersonate_service_account == "" ? null : var.impersonate_service_account

  project_id     = "blog-prod-518810"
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
  environment = "production"

  ops_project_id   = local.ops_project_id
  image_repository = "${local.region}-docker.pkg.dev/${local.ops_project_id}/blog"
  attestor         = "projects/${local.ops_project_id}/attestors/built-by-ci"
  deployer_email   = "blog-deployer@${local.ops_project_id}.iam.gserviceaccount.com"

  # Section 4: production's ranges.
  egress_cidr = "10.10.0.0/26"
  psc_cidr    = "10.10.1.0/28"
  psc_address = "10.10.1.2"

  db_root_user = var.db_root_user

  db_tier                     = "db-f1-micro"
  db_maintenance_update_track = "week5" # the plan's "week 5": after staging's canary updates
  deletion_protection         = true

  image              = var.image
  run_min_instances  = 1
  run_max_instances  = 2 # 2 × 10 + 1 + 2 = 23 connections, far below max_connections (280 on staging's db-f1-micro)
  db_max_connections = 10

  # Decision C6: readers come only through the load balancer, which needs no IAM; no run.app address.
  run_ingress              = "INGRESS_TRAFFIC_INTERNAL_LOAD_BALANCER"
  run_default_uri_disabled = true
  run_invoker_iam_disabled = true

  domain      = "blog.crutches.cloud"
  alert_email = var.alert_email
}
