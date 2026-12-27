# Decision C13: the project runs only images that carry the CI's attestation (attestor in blog-ops).
# There is no exemption pattern: the service and the job are created only once an attested image
# exists (var.image, infra/README.md).
resource "google_binary_authorization_policy" "this" {
  project                       = var.project_id
  description                   = "Blog ${var.environment}: only images attested by the CI"
  global_policy_evaluation_mode = "ENABLE"

  default_admission_rule {
    evaluation_mode         = "REQUIRE_ATTESTATION"
    enforcement_mode        = "ENFORCED_BLOCK_AND_AUDIT_LOG"
    require_attestations_by = [var.attestor]
  }
}
