terraform {
  required_version = ">= 1.13"

  required_providers {
    google = {
      source  = "hashicorp/google"
      version = "8.12.0"
    }
    random = {
      source  = "hashicorp/random"
      version = "3.9.1"
    }
  }

  # The bucket and the key are in blog-ops, made by hand (infra/README.md). The backend and the
  # encryption block are evaluated early, so they may read variables and locals but nothing else.
  backend "gcs" {
    bucket                      = "blog-ops-518810-tofu-state"
    prefix                      = "blog-production"
    impersonate_service_account = local.impersonate
  }

  # Decision C11: the state holds the generated database passwords, so OpenTofu encrypts it (and saved
  # plans) with the state key, on top of the bucket's own encryption. Nothing unencrypted is accepted.
  encryption {
    key_provider "gcp_kms" "state" {
      kms_encryption_key = "projects/blog-ops-518810/locations/europe-central2/keyRings/tofu/cryptoKeys/state"
      key_length         = 32
      # The same authentication options as the gcs backend. "" (not null, which crashes OpenTofu
      # 1.13.11 in a key provider) means no impersonation, as GOOGLE_IMPERSONATE_SERVICE_ACCOUNT allows.
      impersonate_service_account = var.impersonate_service_account
    }
    method "aes_gcm" "state" {
      keys = key_provider.gcp_kms.state
    }
    state {
      method   = method.aes_gcm.state
      enforced = true
    }
    plan {
      method   = method.aes_gcm.state
      enforced = true
    }
  }
}
