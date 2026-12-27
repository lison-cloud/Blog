data "google_project" "this" {
  project_id = var.project_id
}

locals {
  # The network tag that the egress firewall rules match (Direct VPC egress of the service and the job).
  run_tag = "blog-run"

  # The instance's DNS name (it ends with a dot), which the private zone resolves to the PSC endpoint.
  # The server certificate names it with the final dot too (SAN "DNS:<name>.", seen on 2026-12-27),
  # and a client compares the name it connects to exactly: without the dot, the mysql client's
  # VERIFY_IDENTITY failed with "hostname mismatch", with it the check passed. So the JDBC URLs
  # connect to the absolute name, dot included (db_host_absolute).
  db_host          = trimsuffix(google_sql_database_instance.blog.dns_name, ".")
  db_host_absolute = "${local.db_host}."

  # The server CA as a PKCS#12 trust store, a version of the secret db-truststore added by the runbook
  # with keytool (OpenTofu cannot build PKCS#12), mounted read-only into the service and the job.
  truststore_dir  = "/etc/blog/db-ca"
  truststore_file = "truststore.p12"
  # Not a secret: the store holds only the server's public CA certificate, and the password exists
  # because PKCS#12 and keytool require one. The runbook's keytool command must use the same value.
  truststore_password = "public-ca"

  # TLS against the instance's own CA and name (decision C5). The three parameters jdbc.MysqlUrl
  # requires come first. Every value here is URL-safe, so nothing needs percent-encoding.
  jdbc_base = join("&", [
    "jdbc:mysql://${local.db_host_absolute}:3306/${google_sql_database.blog.name}?connectionTimeZone=UTC",
    "forceConnectionTimeZoneToSession=true",
    "characterEncoding=UTF-8",
    "connectTimeout=5000",
    "sslMode=VERIFY_IDENTITY",
    "trustCertificateKeyStoreUrl=file:${local.truststore_dir}/${local.truststore_file}",
    "trustCertificateKeyStoreType=PKCS12",
    "trustCertificateKeyStorePassword=${local.truststore_password}",
  ])
  # The application's URL: socketTimeout as in db.properties (no query of the app takes 10 s).
  app_jdbc_url = "${local.jdbc_base}&socketTimeout=10000"
  # The runner's URL has no socketTimeout: its SELECT GET_LOCK waits up to the lock timeout (60 s) for
  # another run, and DDL may take long; the job's task timeout bounds a run instead.
  migrate_jdbc_url = local.jdbc_base

  # MySQL user names are at most 32 characters, so Cloud SQL names an IAM service account's user by
  # the part of the e-mail before the @ (blog-migrate).
  migrate_db_user = google_service_account.migrate.account_id

  # Google-managed service agents of this project, which need roles in blog-ops (granted by hand there).
  run_service_agent      = "service-${data.google_project.this.number}@serverless-robot-prod.iam.gserviceaccount.com"
  binauthz_service_agent = "service-${data.google_project.this.number}@gcp-sa-binaryauthorization.iam.gserviceaccount.com"

  labels = {
    app         = "blog"
    environment = var.environment
    managed-by  = "opentofu"
  }
}
