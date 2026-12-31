# The edge of production (decisions C6, C7, C14, C15; section 4): a global external Application Load
# Balancer with IPv4 and IPv6 addresses, a Google-managed certificate, Cloud CDN for the static files,
# Cloud Armor, and the public Cloud DNS zone that Hostinger delegates to. Only when var.domain is set:
# staging has none of it and is reached with an ID token.

locals {
  edge = var.domain != null

  # The load balancer's addresses, which Tomcat's RemoteIpValve must trust to take the client's
  # address from X-Forwarded-For (phase B part 2, BLOG_TRUSTED_PROXIES).
  edge_proxies = local.edge ? [
    "${google_compute_global_address.lb_ipv4[0].address}/32",
    "${google_compute_global_address.lb_ipv6[0].address}/128",
  ] : []
  trusted_proxies = concat(var.trusted_proxies, local.edge_proxies)

  # Cloud Armor's preconfigured rules at their lowest sensitivity (fewest false positives). Posts are
  # Markdown that may hold code, SQL included, so they run in preview first (var.armor_waf_preview).
  waf_rules = {
    1000 = { expression = "evaluatePreconfiguredWaf('sqli-v33-stable', {'sensitivity': 1})", description = "SQL injection" }
    1100 = { expression = "evaluatePreconfiguredWaf('xss-v33-stable', {'sensitivity': 1})", description = "Cross-site scripting" }
  }
}

# --- Addresses ---

resource "google_compute_global_address" "lb_ipv4" {
  count = local.edge ? 1 : 0

  project    = var.project_id
  name       = "blog-lb-ipv4"
  ip_version = "IPV4"
}

resource "google_compute_global_address" "lb_ipv6" {
  count = local.edge ? 1 : 0

  project    = var.project_id
  name       = "blog-lb-ipv6"
  ip_version = "IPV6"
}

# --- Backend: the Cloud Run service through a serverless NEG ---

# It names the service, which need not exist yet (the service comes with the first image).
resource "google_compute_region_network_endpoint_group" "run" {
  count = local.edge ? 1 : 0

  project               = var.project_id
  name                  = "blog-run"
  region                = var.region
  network_endpoint_type = "SERVERLESS"
  cloud_run {
    service = "blog"
  }
}

resource "google_compute_backend_service" "run" {
  count = local.edge ? 1 : 0

  project               = var.project_id
  name                  = "blog-run"
  description           = "The Cloud Run service blog, with Cloud CDN and Cloud Armor"
  load_balancing_scheme = "EXTERNAL_MANAGED"
  protocol              = "HTTPS"
  security_policy       = google_compute_security_policy.edge[0].id

  backend {
    group = google_compute_region_network_endpoint_group.run[0].id
  }

  # Decision C15: the CDN follows the app's own headers. Only /css, /js and /fonts send
  # Cache-Control: public (StaticCacheFilter); pages, the feed, the sitemap and the health checks
  # send private or no-store and are never cached. No negative caching: a 404 is not stored.
  enable_cdn = true
  cdn_policy {
    cache_mode       = "USE_ORIGIN_HEADERS"
    negative_caching = false
    cache_key_policy {
      include_host         = true
      include_protocol     = true
      include_query_string = true
    }
  }

  log_config {
    enable      = true
    sample_rate = 1.0
  }
}

# --- Routing: HTTPS to the service, HTTP redirected to HTTPS ---

resource "google_compute_url_map" "https" {
  count = local.edge ? 1 : 0

  project         = var.project_id
  name            = "blog-https"
  default_service = google_compute_backend_service.run[0].id
}

resource "google_compute_url_map" "http_redirect" {
  count = local.edge ? 1 : 0

  project = var.project_id
  name    = "blog-http-redirect"
  default_url_redirect {
    https_redirect         = true
    redirect_response_code = "MOVED_PERMANENTLY_DEFAULT"
    strip_query            = false
  }
}

# TLS 1.2 and later with the MODERN profile's ciphers.
resource "google_compute_ssl_policy" "modern" {
  count = local.edge ? 1 : 0

  project         = var.project_id
  name            = "blog-modern"
  profile         = "MODERN"
  min_tls_version = "TLS_1_2"
}

resource "google_compute_target_https_proxy" "blog" {
  count = local.edge ? 1 : 0

  project    = var.project_id
  name       = "blog-https"
  url_map    = google_compute_url_map.https[0].id
  ssl_policy = google_compute_ssl_policy.modern[0].id
  # A global external Application Load Balancer takes Certificate Manager certificates only through
  # a map ("Cloud certificate reference is not supported for TargetHttpsProxy creation", 2026-12-31).
  certificate_map = "//certificatemanager.googleapis.com/${google_certificate_manager_certificate_map.blog[0].id}"
}

resource "google_compute_target_http_proxy" "redirect" {
  count = local.edge ? 1 : 0

  project = var.project_id
  name    = "blog-http-redirect"
  url_map = google_compute_url_map.http_redirect[0].id
}

# Four forwarding rules: HTTPS and the HTTP redirect, each on IPv4 and IPv6.
resource "google_compute_global_forwarding_rule" "edge" {
  for_each = local.edge ? {
    https-ipv4 = { address = google_compute_global_address.lb_ipv4[0].id, port = "443", target = google_compute_target_https_proxy.blog[0].id }
    https-ipv6 = { address = google_compute_global_address.lb_ipv6[0].id, port = "443", target = google_compute_target_https_proxy.blog[0].id }
    http-ipv4  = { address = google_compute_global_address.lb_ipv4[0].id, port = "80", target = google_compute_target_http_proxy.redirect[0].id }
    http-ipv6  = { address = google_compute_global_address.lb_ipv6[0].id, port = "80", target = google_compute_target_http_proxy.redirect[0].id }
  } : {}

  project               = var.project_id
  name                  = "blog-${each.key}"
  load_balancing_scheme = "EXTERNAL_MANAGED"
  ip_address            = each.value.address
  port_range            = each.value.port
  target                = each.value.target
  labels                = local.labels
}

# --- Certificate (Certificate Manager, DNS authorization) ---

# The authorization's CNAME goes into the public zone below, so the certificate is issued once
# Hostinger delegates the zone, before any traffic reaches the load balancer.
resource "google_certificate_manager_dns_authorization" "blog" {
  count = local.edge ? 1 : 0

  project     = var.project_id
  name        = "blog"
  location    = "global"
  description = "Proves control of ${var.domain} for its certificate"
  domain      = var.domain
  labels      = local.labels
}

resource "google_certificate_manager_certificate" "blog" {
  count = local.edge ? 1 : 0

  project     = var.project_id
  name        = "blog"
  location    = "global"
  description = "Google-managed certificate for ${var.domain}"
  labels      = local.labels
  managed {
    domains            = [var.domain]
    dns_authorizations = [google_certificate_manager_dns_authorization.blog[0].id]
  }
}

resource "google_certificate_manager_certificate_map" "blog" {
  count = local.edge ? 1 : 0

  project     = var.project_id
  name        = "blog"
  description = "The certificates of the blog's load balancer"
  labels      = local.labels
}

resource "google_certificate_manager_certificate_map_entry" "blog" {
  count = local.edge ? 1 : 0

  project      = var.project_id
  name         = "blog"
  map          = google_certificate_manager_certificate_map.blog[0].name
  hostname     = var.domain
  certificates = [google_certificate_manager_certificate.blog[0].id]
  labels       = local.labels
}

# --- Public DNS (decision C7): Hostinger delegates only this name, with four NS records ---

resource "google_dns_managed_zone" "public" {
  count = local.edge ? 1 : 0

  project     = var.project_id
  name        = "blog-public"
  dns_name    = "${var.domain}."
  description = "The blog's public name, delegated from Hostinger"
  visibility  = "public"
  labels      = local.labels
}

resource "google_dns_record_set" "public" {
  for_each = local.edge ? {
    A    = google_compute_global_address.lb_ipv4[0].address
    AAAA = google_compute_global_address.lb_ipv6[0].address
  } : {}

  project      = var.project_id
  managed_zone = google_dns_managed_zone.public[0].name
  name         = "${var.domain}."
  type         = each.key
  ttl          = 300
  rrdatas      = [each.value]
}

resource "google_dns_record_set" "certificate" {
  count = local.edge ? 1 : 0

  project      = var.project_id
  managed_zone = google_dns_managed_zone.public[0].name
  name         = google_certificate_manager_dns_authorization.blog[0].dns_resource_record[0].name
  type         = google_certificate_manager_dns_authorization.blog[0].dns_resource_record[0].type
  ttl          = 300
  rrdatas      = [google_certificate_manager_dns_authorization.blog[0].dns_resource_record[0].data]
}

# --- Cloud Armor (decision C14), on the backend service: it sees what the CDN does not answer ---

resource "google_compute_security_policy" "edge" {
  count = local.edge ? 1 : 0

  project     = var.project_id
  name        = "blog-edge"
  description = "Blog ${var.environment}: WAF rules, a ban on POST floods, a per-address throttle"
  type        = "CLOUD_ARMOR"

  dynamic "rule" {
    for_each = local.waf_rules
    content {
      priority    = rule.key
      description = rule.value.description
      action      = "deny(403)"
      preview     = var.armor_waf_preview
      match {
        expr {
          expression = rule.value.expression
        }
      }
    }
  }

  # The app has no log-in throttling of its own: an address that sends more POSTs to the controller
  # than the limit in a minute is refused for armor_ban_seconds. Allowed POSTs end the evaluation
  # here, so they do not count against the throttle below.
  rule {
    priority    = 2000
    description = "Ban an address that floods POST /controller (log-in, sign-up, comments)"
    action      = "rate_based_ban"
    match {
      expr {
        expression = "request.method == 'POST' && request.path == '/controller'"
      }
    }
    rate_limit_options {
      conform_action   = "allow"
      exceed_action    = "deny(403)"
      enforce_on_key   = "IP"
      ban_duration_sec = var.armor_ban_seconds
      rate_limit_threshold {
        count        = var.armor_post_limit
        interval_sec = 60
      }
    }
  }

  rule {
    priority    = 3000
    description = "Throttle every address to ${var.armor_throttle_per_minute} requests a minute"
    action      = "throttle"
    match {
      versioned_expr = "SRC_IPS_V1"
      config {
        src_ip_ranges = ["*"]
      }
    }
    rate_limit_options {
      conform_action = "allow"
      exceed_action  = "deny(429)"
      enforce_on_key = "IP"
      rate_limit_threshold {
        count        = var.armor_throttle_per_minute
        interval_sec = 60
      }
    }
  }

  rule {
    priority    = 2147483647
    description = "Everything else"
    action      = "allow"
    match {
      versioned_expr = "SRC_IPS_V1"
      config {
        src_ip_ranges = ["*"]
      }
    }
  }
}
