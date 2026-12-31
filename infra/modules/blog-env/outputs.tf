output "service_name" {
  description = "The Cloud Run service (null until var.image is set)."
  value       = one(google_cloud_run_v2_service.blog[*].name)
}

output "service_uri" {
  description = "The service's run.app address (null until var.image is set)."
  value       = one(google_cloud_run_v2_service.blog[*].uri)
}

output "job_name" {
  description = "The migration job (null until var.image is set)."
  value       = one(google_cloud_run_v2_job.migrate[*].name)
}

output "region" {
  value = var.region
}

output "instance_name" {
  value = google_sql_database_instance.blog.name
}

output "instance_connection_name" {
  description = "project:region:instance, for gcloud sql commands."
  value       = google_sql_database_instance.blog.connection_name
}

output "instance_dns_name" {
  description = "The instance's DNS name without the final dot; resolves to the PSC endpoint inside blog-vpc."
  value       = local.db_host
}

output "psc_endpoint" {
  description = "The PSC endpoint's address."
  value       = google_compute_address.sql_psc.address
}

output "server_ca_cert" {
  description = "The instance's server CA (PEM; public), from which the runbook builds the PKCS#12 trust store."
  # The provider marks the whole server_ca_cert block sensitive; the CA certificate itself is
  # public (every client gets it in the TLS handshake), so it is unwrapped for `tofu output -raw`.
  value = nonsensitive(google_sql_database_instance.blog.server_ca_cert[0].cert)
}

output "truststore" {
  description = "Where the trust store goes: its secret, the file the service and the job read, and its (non-secret) password for keytool."
  value = {
    secret_id  = google_secret_manager_secret.this["db_truststore"].secret_id
    mount_path = "${local.truststore_dir}/${local.truststore_file}"
    password   = local.truststore_password
  }
}

output "secret_ids" {
  description = "Secret Manager secret ids in this project."
  value       = { for key, secret in google_secret_manager_secret.this : key => secret.secret_id }
}

output "db_root_password_version" {
  description = "The root password's secret version, which the runbook disables after the bootstrap."
  value       = google_secret_manager_secret_version.db_root_password.name
}

output "app_jdbc_url" {
  description = "BLOG_DB_URL of the service (no secret in it)."
  value       = local.app_jdbc_url
}

output "migrate_jdbc_url" {
  description = "BLOG_MIGRATE_URL of the job (no secret in it)."
  value       = local.migrate_jdbc_url
}

output "db_users" {
  description = "MySQL accounts: the application's and the migration job's IAM user."
  value = {
    app     = google_sql_user.app.name
    migrate = local.migrate_db_user
  }
}

output "service_accounts" {
  description = "The workloads' service accounts."
  value = {
    run     = google_service_account.run.email
    migrate = google_service_account.migrate.email
  }
}

output "network" {
  value = {
    vpc        = google_compute_network.blog.name
    run_egress = google_compute_subnetwork.run_egress.name
    tag        = local.run_tag
  }
}

output "ops_grants_needed" {
  description = "Roles this project's service agents need in blog-ops, granted by hand there (infra/README.md)."
  value = {
    (local.run_service_agent)      = "roles/artifactregistry.reader on the repository ${var.image_repository}"
    (local.binauthz_service_agent) = "roles/binaryauthorization.attestorsVerifier on ${var.attestor}, and roles/containeranalysis.notes.occurrences.viewer on its note"
  }
}

output "edge" {
  description = "The load balancer's addresses, the certificate and the Cloud Armor policy (null without var.domain)."
  value = local.edge ? {
    domain       = var.domain
    ipv4         = google_compute_global_address.lb_ipv4[0].address
    ipv6         = google_compute_global_address.lb_ipv6[0].address
    certificate  = google_certificate_manager_certificate.blog[0].id
    armor_policy = google_compute_security_policy.edge[0].name
  } : null
}

output "uptime_check_id" {
  description = "The uptime check of /health/ready (null without var.domain or before var.image)."
  value       = one(google_monitoring_uptime_check_config.ready[*].uptime_check_id)
}

output "dns_records" {
  description = "The records the owner keeps in Hostinger's zone for the domain (null without var.domain)."
  value = local.edge ? [
    { name = "${var.domain}.", type = "A", data = google_compute_global_address.lb_ipv4[0].address },
    { name = "${var.domain}.", type = "AAAA", data = google_compute_global_address.lb_ipv6[0].address },
    {
      name = google_certificate_manager_dns_authorization.blog[0].dns_resource_record[0].name
      type = google_certificate_manager_dns_authorization.blog[0].dns_resource_record[0].type
      data = google_certificate_manager_dns_authorization.blog[0].dns_resource_record[0].data
    },
  ] : null
}
