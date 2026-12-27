# Secret Manager: the application's database password, root's password (bootstrap only) and the
# server CA's trust store. Replicated only in the region, like everything else.

locals {
  secrets = {
    db_password      = "blog-db-password"
    db_root_password = "blog-db-root-password"
    db_truststore    = "blog-db-truststore"
  }
}

resource "google_secret_manager_secret" "this" {
  for_each = local.secrets

  project             = var.project_id
  secret_id           = each.value
  labels              = local.labels
  deletion_protection = var.deletion_protection

  replication {
    user_managed {
      replicas {
        location = var.region
      }
    }
  }
}

resource "google_secret_manager_secret_version" "db_password" {
  secret      = google_secret_manager_secret.this["db_password"].id
  secret_data = random_password.app.result

  # A new password gets its version before the old one is destroyed, so the service never points at
  # a destroyed version (it names the version by number, below).
  lifecycle {
    create_before_destroy = true
  }
}

resource "google_secret_manager_secret_version" "db_root_password" {
  secret      = google_secret_manager_secret.this["db_root_password"].id
  secret_data = random_password.root.result

  # The runbook disables this version after the bootstrap (phase C step 3); OpenTofu leaves it so.
  lifecycle {
    ignore_changes = [enabled]
  }
}

# The trust store has no version here: the runbook adds it, a PKCS#12 file that keytool builds from
# the output server_ca_cert, before the service and the job are created (infra/README.md).

resource "google_secret_manager_secret_iam_member" "run_db_password" {
  project   = var.project_id
  secret_id = google_secret_manager_secret.this["db_password"].id
  role      = "roles/secretmanager.secretAccessor"
  member    = google_service_account.run.member
}

resource "google_secret_manager_secret_iam_member" "run_db_truststore" {
  project   = var.project_id
  secret_id = google_secret_manager_secret.this["db_truststore"].id
  role      = "roles/secretmanager.secretAccessor"
  member    = google_service_account.run.member
}

# The job verifies the server with the same trust store.
resource "google_secret_manager_secret_iam_member" "migrate_db_truststore" {
  project   = var.project_id
  secret_id = google_secret_manager_secret.this["db_truststore"].id
  role      = "roles/secretmanager.secretAccessor"
  member    = google_service_account.migrate.member
}
