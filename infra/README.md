# Infrastructure (OpenTofu)

The Google Cloud resources of the blog's environments, as planned in `doc/cloud-plan.md` (phase C
step 2 for staging, phase D for production). OpenTofu 1.13.11 or later, google provider 8.12.0 and
random 3.9.1, both from the OpenTofu registry and pinned in the root's lock file.

## Layout

| Path | What |
|---|---|
| `modules/blog-env/` | One environment in its own project: VPC, subnets, PSC endpoint, private DNS zone and egress firewall; Cloud SQL (MySQL 8.4 Enterprise, PSC, TLS only, IAM sign-in, backups and point-in-time recovery), the database `blog`, the users `blog` and `blog-migrate`; the secrets; the service accounts `blog-run` and `blog-migrate` and their roles; the Binary Authorization policy; the Cloud Run service `blog` and job `blog-migrate`. With `domain` set (production) also `edge.tf`: the global external Application Load Balancer (IPv4 and IPv6, HTTPS with a Certificate Manager certificate by DNS authorization, HTTP redirected), Cloud CDN on the static files, Cloud Armor (WAF rules in preview, a ban on POST floods, a throttle), and the output `dns_records`, the A, AAAA and certificate CNAME records kept in Hostinger's zone (Hostinger accepts no NS record for a subdomain, so there is no Cloud DNS zone); and, once the service exists, `monitoring.tf`: an uptime check, alerts and a log-based error metric. Variables carry what differs between environments (maintenance track, deletion protection, instances, tier, ingress, invoker IAM, domain, alert address). |
| `staging/` | The root for `blog-staging-518810`: versions, the state backend and its encryption, the provider, the module call and its outputs. |
| `production/` | The root for `blog-prod-518810` (state prefix `blog-production`): the same module with deletion protection, one to two instances, ingress only from the load balancer without IAM, no `run.app` address, and `domain = "blog.crutches.cloud"`. `TF_VAR_db_root_user=true` only for the bootstrap grant; `TF_VAR_alert_email` on every plan and apply (never committed). Its procedure is the runbook's section 4. |

Nothing here creates or grants anything in `blog-ops-518810`. That project is made by hand (the
runbook, `doc/cloud-runbook.md`): the state bucket `blog-ops-518810-tofu-state` and its KMS key
`tofu/state`, the Artifact Registry repository `blog`, Workload Identity for GitHub, the attestor
`built-by-ci` and its key, and the service accounts `blog-tofu` and `blog-deployer`. The APIs of the
environment projects are enabled by hand too (production also needs `certificatemanager.googleapis.com`).

## Running it

OpenTofu acts as `blog-tofu@blog-ops-518810.iam.gserviceaccount.com` for the provider, the state bucket
and the state key (the variable `impersonate_service_account`; the backend and the `encryption`
block read it too, which OpenTofu allows for variables and locals). Your own account needs
`roles/iam.serviceAccountTokenCreator` on `blog-tofu`.

```bash
gcloud auth application-default login          # your own credentials, from which tofu is impersonated
cd infra/staging
tofu init
tofu plan -out=staging.tfplan                  # saved plans are encrypted too, and ignored by git
tofu apply staging.tfplan
tofu output                                    # what deploy.yml and the runbook need
```

To run as yourself, without impersonation (your account then needs the roles `blog-tofu` has, and
access to the bucket and the key), set the variable to empty for every command, including `init`:

```bash
export TF_VAR_impersonate_service_account=""
tofu init -reconfigure
```

With the variable empty, `GOOGLE_IMPERSONATE_SERVICE_ACCOUNT` (or
`GOOGLE_BACKEND_IMPERSONATE_SERVICE_ACCOUNT`) still applies to the bucket and the key if your shell
sets it, so unset it too.

`tofu init -backend=false && tofu validate` and `tofu fmt -check -recursive infra` need no
credentials.

## The first image (Binary Authorization)

The project's policy admits only images attested by the CI, with no exemption, so the service and
the job cannot be created before an attested image exists. They are therefore created in a second
apply:

1. `tofu apply` with `image` unset (the default `null`): everything except the service, the job and
   the deployer's roles on them.
2. The runbook: grants in `blog-ops` (`tofu output ops_grants_needed`); the trust store, built with
   `keytool` from `tofu output -raw server_ca_cert` with the password from `tofu output truststore`,
   added as the first version of the secret `blog-db-truststore` (the service and the job mount its
   `latest` version, and a revision cannot start without it); the bootstrap grant as `root`, which
   exists only while `db_root_user = true` in `staging/main.tf` (Cloud SQL for MySQL 8.4 makes no
   `root` from the instance's `root_password`; `doc/cloud-runbook.md`, section 3.2).
3. The first run of `deploy.yml` builds, pushes and attests an image and stops there, because the
   repository variable `DEPLOY_STAGING` is not `true` yet. Take the digest from the run's summary (or
   `gcloud artifacts docker images list europe-central2-docker.pkg.dev/blog-ops-518810/blog --include-tags`).
4. With `TF_VAR_image='europe-central2-docker.pkg.dev/blog-ops-518810/blog/blog@sha256:…'`, first
   `tofu apply -target='module.env.google_cloud_run_v2_job.migrate' -target='module.env.google_cloud_run_v2_job_iam_member.deployer'`,
   then one execution of the job (`V001`, `V002`), then a plain `tofu apply` for the service: on the
   empty database `blog` has no rights before `V002`, so a service created first would fail its
   startup probe and the apply (`doc/cloud-runbook.md`, section 3). Binary Authorization checks the
   image like any other. Keep the value in a `terraform.tfvars` (or `TF_VAR_image`) for later runs:
   removing it would destroy the service and the job.
5. `DEPLOY_STAGING=true`, after which every push to `main` that passes CI deploys staging.

From then on `deploy.yml` owns the image, the revisions, their labels and the traffic; OpenTofu
ignores them (`lifecycle.ignore_changes`), so an apply that changes something else makes a new
revision with the image that is running. Neither a break-glass deployment nor an exemption pattern
is used, so the policy is never weakened, not even for the first deploy.

## Secrets and the state

The generated passwords of `root` and `blog` are in the state and in Secret Manager
(`blog-db-root-password`, `blog-db-password`); the user `root` is deleted after the bootstrap and
its password's version disabled. The state and saved plans are encrypted by OpenTofu
with the KMS key (`aes_gcm`, enforced: an unencrypted state or plan is refused). The service reads
the password by its version number, so replacing it
(`tofu apply -replace=module.env.random_password.app`) changes the user, adds a version and rolls
out a revision in one apply. The trust store holds only the public server CA; its password,
`public-ca`, is not a secret.
