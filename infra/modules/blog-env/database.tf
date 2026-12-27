# Decision C4: Cloud SQL for MySQL 8.4, Enterprise edition, zonal, no public IP, TLS only, reached
# through Private Service Connect (C5).

resource "random_password" "root" {
  length  = 32
  special = false # also typed into a mysql client by the bootstrap; 32 alphanumerics are ~190 bits
}

resource "google_sql_database_instance" "blog" {
  project             = var.project_id
  name                = "blog"
  database_version    = "MYSQL_8_4"
  region              = var.region
  deletion_protection = var.deletion_protection

  settings {
    edition                     = "ENTERPRISE" # MySQL 8.4 defaults to Enterprise Plus, which has no db-f1-micro
    tier                        = var.db_tier
    availability_type           = "ZONAL"
    disk_type                   = "PD_SSD"
    disk_size                   = var.db_disk_size_gb
    disk_autoresize             = true
    deletion_protection_enabled = var.deletion_protection
    retain_backups_on_delete    = var.deletion_protection
    user_labels                 = local.labels

    # The migration job signs in with an IAM token (decision C9).
    database_flags {
      name  = "cloudsql_iam_authentication"
      value = "on"
    }

    ip_configuration {
      ipv4_enabled   = false # no public IP
      ssl_mode       = "ENCRYPTED_ONLY"
      server_ca_mode = "GOOGLE_MANAGED_INTERNAL_CA"
      psc_config {
        psc_enabled               = true
        allowed_consumer_projects = [var.project_id]
      }
    }

    backup_configuration {
      enabled                        = true
      binary_log_enabled             = true # point-in-time recovery for MySQL
      start_time                     = var.db_backup_start_time
      transaction_log_retention_days = var.db_log_retention_days
      backup_retention_settings {
        retained_backups = var.db_retained_backups
      }
    }

    maintenance_window {
      day          = var.db_maintenance_day
      hour         = var.db_maintenance_hour
      update_track = var.db_maintenance_update_track
    }

    insights_config {
      query_insights_enabled = true
    }
  }
}

resource "google_sql_database" "blog" {
  project   = var.project_id
  name      = "blog"
  instance  = google_sql_database_instance.blog.name
  charset   = "utf8mb4"
  collation = "utf8mb4_unicode_ci"
}

resource "random_password" "app" {
  length  = 32
  special = false # it goes into an environment variable; 32 alphanumerics are ~190 bits
}

# The application's account. Privileges come from V002__grants.sql when the migration job first runs.
# The built-in user root, for the bootstrap only (phase C step 3): it grants blog-migrate its rights,
# then var.db_root_user is set to false and the user is deleted. Cloud SQL for MySQL 8.4 creates no
# root user from the instance's root_password (observed on 2026-12-27: the instance had no root), so
# it is a user of its own; a built-in user made through the API gets cloudsqlsuperuser, enough to grant.
resource "google_sql_user" "root" {
  count    = var.db_root_user ? 1 : 0
  project  = var.project_id
  name     = "root"
  host     = "%"
  instance = google_sql_database_instance.blog.name
  password = random_password.root.result
}

resource "google_sql_user" "app" {
  project  = var.project_id
  name     = "blog"
  host     = "%"
  instance = google_sql_database_instance.blog.name
  password = random_password.app.result
}

# The migration job's account: no password, an IAM token. The bootstrap (phase C step 3) grants it
# ALL PRIVILEGES ON blog.* WITH GRANT OPTION as root. For MySQL the API takes the full e-mail (the
# provider's trimsuffix example is for PostgreSQL) and no host; MySQL stores it as 'blog-migrate'@'%'.
resource "google_sql_user" "migrate" {
  project  = var.project_id
  name     = google_service_account.migrate.email
  instance = google_sql_database_instance.blog.name
  type     = "CLOUD_IAM_SERVICE_ACCOUNT"
}
