# The root configurations (infra/staging, later infra/production) pin the exact versions and
# commit the lock file; a module only names its providers.
terraform {
  required_version = ">= 1.13"
  required_providers {
    google = {
      source  = "hashicorp/google"
      version = ">= 8.12.0"
    }
    random = {
      source  = "hashicorp/random"
      version = ">= 3.9.1"
    }
  }
}
