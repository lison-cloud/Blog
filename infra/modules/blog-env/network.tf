# Section 4 and appendix B: a VPC with no VMs and no ingress rules. Cloud Run sends only private
# ranges into it (Direct VPC egress), and reaches Cloud SQL through a Private Service Connect endpoint.

resource "google_compute_network" "blog" {
  project                 = var.project_id
  name                    = "blog-vpc"
  auto_create_subnetworks = false
  routing_mode            = "REGIONAL"
}

# Cloud Run Direct VPC egress: at least /26; Cloud Run reserves /28 blocks, about twice the instances.
resource "google_compute_subnetwork" "run_egress" {
  project                  = var.project_id
  name                     = "run-egress"
  ip_cidr_range            = var.egress_cidr
  region                   = var.region
  network                  = google_compute_network.blog.id
  private_ip_google_access = true
}

# Private Service Connect: Cloud SQL is reached through an endpoint address inside this VPC.
resource "google_compute_subnetwork" "psc" {
  project                  = var.project_id
  name                     = "psc-endpoints"
  ip_cidr_range            = var.psc_cidr
  region                   = var.region
  network                  = google_compute_network.blog.id
  private_ip_google_access = true
}

resource "google_compute_address" "sql_psc" {
  project      = var.project_id
  name         = "sql-psc"
  region       = var.region
  address_type = "INTERNAL"
  subnetwork   = google_compute_subnetwork.psc.id
  address      = var.psc_address
}

resource "google_compute_forwarding_rule" "sql_psc" {
  project               = var.project_id
  name                  = "sql-psc"
  region                = var.region
  network               = google_compute_network.blog.id
  ip_address            = google_compute_address.sql_psc.id
  load_balancing_scheme = "" # a PSC endpoint, not a load balancer
  target                = google_sql_database_instance.blog.psc_service_attachment_link
}

# The instance's DNS name resolves to the endpoint, so the driver can verify the certificate's name.
resource "google_dns_managed_zone" "sql" {
  project     = var.project_id
  name        = "sql-psc"
  dns_name    = "${var.region}.sql.goog."
  description = "Cloud SQL instance names to the PSC endpoint"
  visibility  = "private"
  labels      = local.labels
  private_visibility_config {
    networks {
      network_url = google_compute_network.blog.id
    }
  }
}

resource "google_dns_record_set" "sql" {
  project      = var.project_id
  managed_zone = google_dns_managed_zone.sql.name
  name         = "${local.db_host}."
  type         = "A"
  ttl          = 300
  rrdatas      = [google_compute_address.sql_psc.address]
}

# Egress rules apply to Direct VPC egress by network tag (ingress rules cannot); no rule logging there.
resource "google_compute_firewall" "run_to_sql" {
  project            = var.project_id
  name               = "allow-run-to-sql"
  network            = google_compute_network.blog.name
  direction          = "EGRESS"
  priority           = 1000
  target_tags        = [local.run_tag]
  destination_ranges = [var.psc_cidr]
  allow {
    protocol = "tcp"
    ports    = ["3306"]
  }
}

resource "google_compute_firewall" "run_deny_private" {
  project            = var.project_id
  name               = "deny-run-to-private"
  network            = google_compute_network.blog.name
  direction          = "EGRESS"
  priority           = 65000
  target_tags        = [local.run_tag]
  destination_ranges = ["10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16"]
  deny {
    protocol = "all"
  }
}
