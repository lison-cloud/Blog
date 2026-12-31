# Decision C3 and section 3: the service blog and the job blog-migrate, from the same image.
#
# Both exist only once var.image is set (an attested image; infra/README.md). After that deploy.yml
# owns the image, the revisions and the traffic: OpenTofu ignores them, and an apply that changes
# anything else makes a new revision with the image that is running.

locals {
  create_run = var.image != null

  truststore_volume = "db-truststore"
}

resource "google_cloud_run_v2_service" "blog" {
  count = local.create_run ? 1 : 0

  project              = var.project_id
  name                 = "blog"
  location             = var.region
  description          = "The blog (${var.environment})"
  ingress              = var.run_ingress
  default_uri_disabled = var.run_default_uri_disabled
  # Production: ingress admits only the load balancer, and readers need no IAM (no allUsers binding).
  invoker_iam_disabled = var.run_invoker_iam_disabled
  deletion_protection  = var.deletion_protection
  # Only the image's attestation is checked; the project's policy (binauthz.tf) says which.
  binary_authorization {
    use_default = true
  }

  template {
    service_account                  = google_service_account.run.email
    execution_environment            = "EXECUTION_ENVIRONMENT_GEN2"
    max_instance_request_concurrency = var.run_concurrency
    session_affinity                 = false # sessions live in MySQL (decision C8)

    scaling {
      min_instance_count = var.run_min_instances
      max_instance_count = var.run_max_instances
    }

    vpc_access {
      egress = "PRIVATE_RANGES_ONLY"
      network_interfaces {
        network    = google_compute_network.blog.id
        subnetwork = google_compute_subnetwork.run_egress.id
        tags       = [local.run_tag]
      }
    }

    volumes {
      name = local.truststore_volume
      secret {
        secret = google_secret_manager_secret.this["db_truststore"].secret_id
        items {
          path    = local.truststore_file
          version = "latest"
        }
      }
    }

    containers {
      image = var.image

      ports {
        container_port = 8080
      }

      resources {
        limits = {
          cpu    = var.run_cpu
          memory = var.run_memory
        }
        cpu_idle          = true # request-based billing
        startup_cpu_boost = true
      }

      env {
        name  = "BLOG_DB_URL"
        value = local.app_jdbc_url
      }
      env {
        name  = "BLOG_DB_USERNAME"
        value = google_sql_user.app.name
      }
      env {
        name = "BLOG_DB_PASSWORD"
        value_source {
          secret_key_ref {
            secret  = google_secret_manager_secret.this["db_password"].secret_id
            version = google_secret_manager_secret_version.db_password.version
          }
        }
      }
      env {
        name  = "BLOG_DB_MAX_CONNECTIONS"
        value = tostring(var.db_max_connections)
      }
      dynamic "env" {
        # The load balancer's addresses (edge.tf) plus var.trusted_proxies.
        for_each = length(local.trusted_proxies) > 0 ? [join(",", local.trusted_proxies)] : []
        content {
          name  = "BLOG_TRUSTED_PROXIES"
          value = env.value
        }
      }

      volume_mounts {
        name       = local.truststore_volume
        mount_path = local.truststore_dir
      }

      # /health/ready borrows a connection: a revision that cannot reach the database gets no traffic.
      # 24 × 5 s gives Tomcat and the first TLS connection two minutes.
      startup_probe {
        period_seconds    = 5
        timeout_seconds   = 5
        failure_threshold = 24
        http_get {
          path = "/health/ready"
          port = 8080
        }
      }

      # /health/live skips the database, so an outage does not restart instances.
      liveness_probe {
        period_seconds    = 10
        timeout_seconds   = 1
        failure_threshold = 3
        http_get {
          path = "/health/live"
          port = 8080
        }
      }
    }
  }

  lifecycle {
    precondition {
      condition     = startswith(var.image, "${var.image_repository}/") && strcontains(var.image, "@sha256:")
      error_message = "image must be a digest from ${var.image_repository}."
    }
    # deploy.yml deploys by digest, splits traffic and labels revisions (google-github-actions/deploy-cloudrun).
    ignore_changes = [
      client,
      client_version,
      labels,
      traffic,
      template[0].revision,
      template[0].labels,
      template[0].annotations,
      template[0].containers[0].image,
    ]
  }

  depends_on = [
    google_secret_manager_secret_iam_member.run_db_password,
    google_secret_manager_secret_iam_member.run_db_truststore,
    google_binary_authorization_policy.this,
  ]
}

resource "google_cloud_run_v2_job" "migrate" {
  count = local.create_run ? 1 : 0

  project             = var.project_id
  name                = "blog-migrate"
  location            = var.region
  deletion_protection = var.deletion_protection
  binary_authorization {
    use_default = true
  }

  template {
    task_count  = 1
    parallelism = 1

    template {
      service_account       = google_service_account.migrate.email
      execution_environment = "EXECUTION_ENVIRONMENT_GEN2"
      timeout               = var.migrate_task_timeout
      # A failed script is recorded as failed and blocks later runs until a person has looked
      # (MigrationPlan), so a retry could only fail the same way.
      max_retries = 0

      vpc_access {
        egress = "PRIVATE_RANGES_ONLY"
        network_interfaces {
          network    = google_compute_network.blog.id
          subnetwork = google_compute_subnetwork.run_egress.id
          tags       = [local.run_tag]
        }
      }

      volumes {
        name = local.truststore_volume
        secret {
          secret = google_secret_manager_secret.this["db_truststore"].secret_id
          items {
            path    = local.truststore_file
            version = "latest"
          }
        }
      }

      containers {
        image = var.image
        # The runner's plain java reads no JAVA_OPTS; java expands the class path's * itself (no shell).
        command = ["java"]
        args = [
          "-cp",
          "/usr/local/tomcat/webapps/ROOT/WEB-INF/classes:/usr/local/tomcat/webapps/ROOT/WEB-INF/lib/*",
          "by.bsuir.blog.migrate.Migrate",
        ]

        resources {
          limits = {
            cpu    = "1"
            memory = "512Mi"
          }
        }

        env {
          name  = "BLOG_MIGRATE_URL"
          value = local.migrate_jdbc_url
        }
        env {
          name  = "BLOG_MIGRATE_USERNAME"
          value = local.migrate_db_user
        }
        env {
          name  = "BLOG_MIGRATE_AUTH"
          value = "iam"
        }
        env {
          name  = "BLOG_MIGRATE_LOCK_TIMEOUT_SECONDS"
          value = tostring(var.migrate_lock_timeout_seconds)
        }

        volume_mounts {
          name       = local.truststore_volume
          mount_path = local.truststore_dir
        }
      }
    }
  }

  lifecycle {
    precondition {
      condition     = startswith(var.image, "${var.image_repository}/") && strcontains(var.image, "@sha256:")
      error_message = "image must be a digest from ${var.image_repository}."
    }
    ignore_changes = [
      client,
      client_version,
      labels,
      template[0].labels,
      template[0].annotations,
      template[0].template[0].containers[0].image,
    ]
  }

  depends_on = [
    google_secret_manager_secret_iam_member.migrate_db_truststore,
    google_project_iam_member.migrate,
    google_binary_authorization_policy.this,
  ]
}

# The deployer may change and run only these two (section 5), not other Cloud Run resources.
resource "google_cloud_run_v2_service_iam_member" "deployer" {
  count = local.create_run ? 1 : 0

  project  = var.project_id
  location = var.region
  name     = google_cloud_run_v2_service.blog[0].name
  role     = "roles/run.developer"
  member   = "serviceAccount:${var.deployer_email}"
}

resource "google_cloud_run_v2_job_iam_member" "deployer" {
  count = local.create_run ? 1 : 0

  project  = var.project_id
  location = var.region
  name     = google_cloud_run_v2_job.migrate[0].name
  role     = "roles/run.developer"
  member   = "serviceAccount:${var.deployer_email}"
}
