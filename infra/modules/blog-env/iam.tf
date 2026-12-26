# Section 5, "Service accounts": one account per workload; the default compute account is never used.

resource "google_service_account" "run" {
  project      = var.project_id
  account_id   = "blog-run"
  display_name = "Blog: Cloud Run service"
  description  = "Runs the service blog (${var.environment}); reads its two secrets."
}

resource "google_service_account" "migrate" {
  project      = var.project_id
  account_id   = "blog-migrate"
  display_name = "Blog: migration job"
  description  = "Runs the job blog-migrate (${var.environment}); a Cloud SQL IAM user."
}

# These two roles have no per-instance binding (IAM on Cloud SQL is project-level); the project holds
# one instance. cloudsql.instanceUser lets the token sign in (cloudsql.instances.login); cloudsql.client
# is kept as the plan's table has it, although the job connects with plain TLS through PSC, not through
# the Auth Proxy or a connector.
resource "google_project_iam_member" "migrate" {
  for_each = toset(["roles/cloudsql.client", "roles/cloudsql.instanceUser"])

  project = var.project_id
  role    = each.value
  member  = google_service_account.migrate.member
}

# The GitHub deployer (blog-ops) deploys revisions running as blog-run and executions running as
# blog-migrate, which needs actAs on both. Its run.developer on the service and the job (run.tf) also
# holds run.jobs.run, run.executions.get, run.operations.get and run.routes.invoke (the smoke tests
# through gcloud run services proxy), so it needs no project-level role here.
resource "google_service_account_iam_member" "deployer_acts_as" {
  for_each = {
    run     = google_service_account.run.name
    migrate = google_service_account.migrate.name
  }

  service_account_id = each.value
  role               = "roles/iam.serviceAccountUser"
  member             = "serviceAccount:${var.deployer_email}"
}
