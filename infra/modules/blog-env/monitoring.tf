# Phase D step 5: an uptime check through the load balancer, alerts, and a log-based metric of the
# app's errors. Only with var.domain (production), and only once the service exists (var.image), so
# nothing alerts while the environment is still being built. Error Reporting's notifications are
# switched on in the console (doc/cloud-runbook.md); OpenTofu has no resource for them.

locals {
  monitoring = local.edge && local.create_run

  notification_channels = google_monitoring_notification_channel.email[*].id

  # Each alert: one condition_threshold. ratio_of gives a denominator (the 5xx share).
  alerts = local.monitoring ? {
    errors-5xx = {
      name        = "Blog: more than 1 % of requests fail with 5xx"
      filter      = "resource.type = \"cloud_run_revision\" AND resource.label.service_name = \"blog\" AND metric.type = \"run.googleapis.com/request_count\" AND metric.label.response_code_class = \"5xx\""
      denominator = "resource.type = \"cloud_run_revision\" AND resource.label.service_name = \"blog\" AND metric.type = \"run.googleapis.com/request_count\""
      aligner     = "ALIGN_RATE"
      comparison  = "COMPARISON_GT"
      threshold   = 0.01
      duration    = "300s"
      doc         = "Cloud Run answers more than 1 % of the blog's requests with 5xx over 5 minutes. Look at the service's logs (severity ERROR) and at the database; roll back by moving traffic to the previous revision (doc/cloud-runbook.md)."
    }
    sql-cpu = {
      name        = "Blog: Cloud SQL CPU above 90 %"
      filter      = "resource.type = \"cloudsql_database\" AND metric.type = \"cloudsql.googleapis.com/database/cpu/utilization\""
      denominator = null
      aligner     = "ALIGN_MEAN"
      comparison  = "COMPARISON_GT"
      threshold   = 0.9
      duration    = "600s"
      doc         = "The database's CPU has been above 90 % for 10 minutes. db-g1-small is the step up (doc/cloud-plan.md, section 8)."
    }
    # database/memory/utilization reads 1.0 all the time on the shared-core tiers (phase C), so
    # memory is watched through the Free component, in percent.
    sql-memory = {
      name        = "Blog: Cloud SQL free memory below 10 %"
      filter      = "resource.type = \"cloudsql_database\" AND metric.type = \"cloudsql.googleapis.com/database/memory/components\" AND metric.label.component = \"Free\""
      denominator = null
      aligner     = "ALIGN_MEAN"
      comparison  = "COMPARISON_LT"
      threshold   = 10
      duration    = "600s"
      doc         = "Less than 10 % of the database's memory has been free for 10 minutes. db-g1-small is the step up (doc/cloud-plan.md, section 8)."
    }
    sql-disk = {
      name        = "Blog: Cloud SQL disk above 80 %"
      filter      = "resource.type = \"cloudsql_database\" AND metric.type = \"cloudsql.googleapis.com/database/disk/utilization\""
      denominator = null
      aligner     = "ALIGN_MEAN"
      comparison  = "COMPARISON_GT"
      threshold   = 0.8
      duration    = "600s"
      doc         = "The database's disk is more than 80 % full. It grows by itself; check what fills it (http_session rows, binary logs)."
    }
    armor-blocks = {
      name        = "Blog: Cloud Armor refuses more than 100 requests in 5 minutes"
      filter      = "resource.type = \"network_security_policy\" AND metric.type = \"networksecurity.googleapis.com/https/request_count\" AND metric.label.blocked = true"
      denominator = null
      aligner     = "ALIGN_SUM"
      comparison  = "COMPARISON_GT"
      threshold   = 100
      duration    = "0s"
      doc         = "Cloud Armor refused more than 100 requests in 5 minutes: a flood or a false positive. Its decisions are in the load balancer's request logs (jsonPayload.enforcedSecurityPolicy)."
    }
    app-errors = {
      name        = "Blog: the app logged errors"
      filter      = "resource.type = \"cloud_run_revision\" AND metric.type = \"logging.googleapis.com/user/${try(google_logging_metric.errors[0].name, "")}\""
      denominator = null
      aligner     = "ALIGN_SUM"
      comparison  = "COMPARISON_GT"
      threshold   = 0
      duration    = "0s"
      doc         = "The service logged at least one line at ERROR or above in 5 minutes. Read them in Cloud Logging or Error Reporting."
    }
  } : {}
}

resource "google_monitoring_notification_channel" "email" {
  count = local.monitoring && var.alert_email != null ? 1 : 0

  project      = var.project_id
  display_name = "Blog: owner's e-mail"
  type         = "email"
  labels = {
    email_address = var.alert_email
  }
}

# /health/ready borrows a database connection and sends no-store, so it is never served by the CDN.
resource "google_monitoring_uptime_check_config" "ready" {
  count = local.monitoring ? 1 : 0

  project          = var.project_id
  display_name     = "Blog: https://${var.domain}/health/ready"
  timeout          = "10s"
  period           = "60s"
  selected_regions = ["EUROPE", "USA", "ASIA_PACIFIC"]

  http_check {
    path         = "/health/ready"
    port         = 443
    use_ssl      = true
    validate_ssl = true
  }

  monitored_resource {
    type = "uptime_url"
    labels = {
      project_id = var.project_id
      host       = var.domain
    }
  }

  content_matchers {
    content = "ready"
    matcher = "CONTAINS_STRING"
  }
}

resource "google_monitoring_alert_policy" "uptime" {
  count = local.monitoring ? 1 : 0

  project               = var.project_id
  display_name          = "Blog: ${var.domain} is down"
  combiner              = "OR"
  notification_channels = local.notification_channels

  conditions {
    display_name = "The uptime check fails"
    condition_threshold {
      filter          = "resource.type = \"uptime_url\" AND metric.type = \"monitoring.googleapis.com/uptime_check/check_passed\" AND metric.label.check_id = \"${google_monitoring_uptime_check_config.ready[0].uptime_check_id}\""
      comparison      = "COMPARISON_GT"
      threshold_value = 1
      duration        = "120s"
      aggregations {
        alignment_period     = "60s"
        per_series_aligner   = "ALIGN_NEXT_OLDER"
        cross_series_reducer = "REDUCE_COUNT_FALSE"
        group_by_fields      = ["resource.label.host"]
      }
      trigger {
        count = 1
      }
    }
  }

  alert_strategy {
    auto_close = "1800s"
  }

  documentation {
    mime_type = "text/markdown"
    content   = "https://${var.domain}/health/ready fails from more than one region for 2 minutes: the load balancer, the service or the database (readiness borrows a connection). doc/cloud-runbook.md has the checks and the rollback."
  }
}

resource "google_monitoring_alert_policy" "this" {
  for_each = local.alerts

  project               = var.project_id
  display_name          = each.value.name
  combiner              = "OR"
  notification_channels = local.notification_channels

  conditions {
    display_name = each.value.name
    condition_threshold {
      filter             = each.value.filter
      denominator_filter = each.value.denominator
      comparison         = each.value.comparison
      threshold_value    = each.value.threshold
      duration           = each.value.duration
      aggregations {
        alignment_period     = "300s"
        per_series_aligner   = each.value.aligner
        cross_series_reducer = "REDUCE_SUM"
      }
      dynamic "denominator_aggregations" {
        for_each = each.value.denominator != null ? [1] : []
        content {
          alignment_period     = "300s"
          per_series_aligner   = each.value.aligner
          cross_series_reducer = "REDUCE_SUM"
        }
      }
      trigger {
        count = 1
      }
    }
  }

  alert_strategy {
    auto_close = "1800s"
  }

  documentation {
    mime_type = "text/markdown"
    content   = each.value.doc
  }

  # An alert on a log-based metric is refused until the metric exists.
  depends_on = [google_logging_metric.errors]
}

# The JSON log lines carry Cloud Logging's severity (phase B part 8), so ERROR and CRITICAL are counted.
resource "google_logging_metric" "errors" {
  count = local.monitoring ? 1 : 0

  project     = var.project_id
  name        = "blog-errors"
  description = "Lines at ERROR or above logged by the service blog"
  filter      = "resource.type = \"cloud_run_revision\" AND resource.labels.service_name = \"blog\" AND severity >= ERROR"
  metric_descriptor {
    metric_kind = "DELTA"
    value_type  = "INT64"
    unit        = "1"
  }
}
