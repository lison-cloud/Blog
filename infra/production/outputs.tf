# The module's outputs, one by one, so `tofu output -raw <name>` works in scripts and the runbook.

output "service_name" {
  value = module.env.service_name
}

output "service_uri" {
  value = module.env.service_uri
}

output "job_name" {
  value = module.env.job_name
}

output "region" {
  value = module.env.region
}

output "instance_name" {
  value = module.env.instance_name
}

output "instance_connection_name" {
  value = module.env.instance_connection_name
}

output "instance_dns_name" {
  value = module.env.instance_dns_name
}

output "psc_endpoint" {
  value = module.env.psc_endpoint
}

output "server_ca_cert" {
  value = module.env.server_ca_cert
}

output "truststore" {
  value = module.env.truststore
}

output "secret_ids" {
  value = module.env.secret_ids
}

output "db_root_password_version" {
  value = module.env.db_root_password_version
}

output "app_jdbc_url" {
  value = module.env.app_jdbc_url
}

output "migrate_jdbc_url" {
  value = module.env.migrate_jdbc_url
}

output "db_users" {
  value = module.env.db_users
}

output "service_accounts" {
  value = module.env.service_accounts
}

output "network" {
  value = module.env.network
}

output "ops_grants_needed" {
  value = module.env.ops_grants_needed
}

output "edge" {
  value = module.env.edge
}

output "uptime_check_id" {
  value = module.env.uptime_check_id
}

output "dns_records" {
  value = module.env.dns_records
}
