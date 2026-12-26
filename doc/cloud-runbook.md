# Cloud runbook

How the Google Cloud setup of `doc/cloud-plan.md` is created and operated, command by command. Everything here is run by the owner (or by Claude on the owner's request) from a shell signed in with `gcloud auth login` and `gcloud auth application-default login`. Phase E adds the operating sections (deploy and roll back, restores, rotations, logs).

## 0. Names

The plan's project names are display names. Project IDs are unique worldwide and `blog-ops` was taken, so the real IDs carry a suffix:

| Name | Project ID | Number |
|---|---|---|
| blog-ops | `blog-ops-518810` | 491542069589 |
| blog-staging | `blog-staging-518810` | 28693436945 |
| blog-prod | `blog-prod-518810` | 446381828771 |

Names that must be unique worldwide (the state bucket) are derived from the project ID. Region everywhere: `europe-central2` (Warsaw).

```bash
OPS=blog-ops-518810 STG=blog-staging-518810 PRD=blog-prod-518810
R=europe-central2 OPS_NUMBER=491542069589
OWNER=user:<the owner's Google account>
```

## 1. Phase A: accounts (done on 2026-12-26)

- Billing account: `vpn-billing` (`0136AA-642F6B-DA207A`, billed in PLN), the only open one; it also pays for the owner's unrelated `my-vpn-515123`, which nothing here touches.
- `blog-ops-518810` was created by the owner in the console on 2026-12-25 and reused.

```bash
gcloud config set project $OPS
for env in staging prod; do gcloud projects create blog-$env-518810 --name=blog-$env; done
for p in $STG $PRD; do gcloud billing projects link $p --billing-account=0136AA-642F6B-DA207A; done

APIS="compute.googleapis.com dns.googleapis.com servicenetworking.googleapis.com sqladmin.googleapis.com \
  run.googleapis.com secretmanager.googleapis.com artifactregistry.googleapis.com iamcredentials.googleapis.com \
  binaryauthorization.googleapis.com containeranalysis.googleapis.com cloudkms.googleapis.com \
  iam.googleapis.com cloudresourcemanager.googleapis.com"
for p in $OPS $STG $PRD; do gcloud services enable $APIS --project $p; done
# blog-ops also: the budget, billing and Workload Identity (STS) APIs.
gcloud services enable billingbudgets.googleapis.com cloudbilling.googleapis.com sts.googleapis.com --project $OPS

# gcloud's and OpenTofu's (ADC) quota project, needed for the budget and billing APIs.
gcloud config set billing/quota_project $OPS
gcloud auth application-default set-quota-project $OPS

gcloud billing budgets create --billing-account=0136AA-642F6B-DA207A \
  --display-name="blog monthly" --budget-amount=400PLN --calendar-period=month \
  --filter-projects=projects/$OPS,projects/$STG,projects/$PRD \
  --threshold-rule=percent=0.5 --threshold-rule=percent=0.9 --threshold-rule=percent=1.0
```

The budget (400 PLN, about $100, owner's choice) counts only the three blog projects; its alerts go to the billing account's administrators by email. **Still to observe:** an alert email arriving (none until there is spend).

## 2. Phase C step 1: `blog-ops` by hand

`blog-ops` is never managed by OpenTofu: it holds OpenTofu's own state, and what deploys every environment.

### 2.1 State bucket and its key (done on 2026-12-26)

```bash
gcloud kms keyrings create tofu --location=$R --project=$OPS
gcloud kms keys create state --keyring=tofu --location=$R --project=$OPS --purpose=encryption \
  --rotation-period=90d --next-rotation-time=$(date -u -d '+90 days' +%Y-%m-%dT%H:%M:%SZ)

gcloud storage buckets create gs://$OPS-tofu-state --project=$OPS --location=$R \
  --uniform-bucket-level-access --public-access-prevention
gcloud storage buckets update gs://$OPS-tofu-state --versioning
# Old state versions: at most 20 kept, none longer than 90 days after being replaced.
cat > lifecycle.json <<'EOF'
{"rule":[{"action":{"type":"Delete"},"condition":{"isLive":false,"numNewerVersions":20}},
         {"action":{"type":"Delete"},"condition":{"isLive":false,"daysSinceNoncurrentTime":90}}]}
EOF
gcloud storage buckets update gs://$OPS-tofu-state --lifecycle-file=lifecycle.json
```

OpenTofu encrypts the state and plans itself (`encryption` block, `gcp_kms` on `keyRings/tofu/cryptoKeys/state`), so the bucket only ever holds ciphertext. A key ring and a key cannot be deleted in Cloud KMS (only their versions are destroyed), so these names are permanent.

### 2.2 Artifact Registry (done on 2026-12-26)

```bash
cat > ar-cleanup.json <<'EOF'
[
  {"name": "delete-untagged", "action": {"type": "Delete"}, "condition": {"tagState": "untagged", "olderThan": "7d"}},
  {"name": "delete-old-tagged", "action": {"type": "Delete"}, "condition": {"tagState": "tagged", "olderThan": "30d"}},
  {"name": "keep-last-10", "action": {"type": "Keep"}, "mostRecentVersions": {"keepCount": 10}}
]
EOF
gcloud artifacts repositories create blog --project=$OPS --location=$R --repository-format=docker \
  --description="Blog images, pushed by CI"
gcloud artifacts repositories set-cleanup-policies blog --project=$OPS --location=$R \
  --policy=ar-cleanup.json --no-dry-run
```

Images: `europe-central2-docker.pkg.dev/blog-ops-518810/blog/<name>@sha256:…`. A keep rule wins over a delete rule, so the 10 newest versions stay whatever their age; older tagged ones go after 30 days, untagged ones after 7.

### 2.3 Attestor `built-by-ci` (done on 2026-12-26)

```bash
gcloud kms keyrings create binauthz --location=$R --project=$OPS
gcloud kms keys create built-by-ci --keyring=binauthz --location=$R --project=$OPS \
  --purpose=asymmetric-signing --default-algorithm=ec-sign-p256-sha256

# gcloud has no command for a Container Analysis note: the REST API.
curl -fsS -X POST "https://containeranalysis.googleapis.com/v1/projects/$OPS/notes?noteId=built-by-ci" \
  -H "Authorization: Bearer $(gcloud auth print-access-token)" -H "x-goog-user-project: $OPS" \
  -H 'Content-Type: application/json' -d '{"attestation":{"hint":{"humanReadableName":"built-by-ci"}}}'

gcloud container binauthz attestors create built-by-ci --project=$OPS \
  --attestation-authority-note=built-by-ci --attestation-authority-note-project=$OPS \
  --description="Images built and pushed by GitHub Actions (deploy.yml)"
gcloud container binauthz attestors public-keys add --project=$OPS --attestor=built-by-ci \
  --keyversion-project=$OPS --keyversion-location=$R --keyversion-keyring=binauthz \
  --keyversion-key=built-by-ci --keyversion=1
```

One attestor serves staging and production: the same digest is promoted from one to the other, and both policies (OpenTofu, in each project) require `projects/blog-ops-518810/attestors/built-by-ci`.

### 2.4 The `tofu` service account (to do)

The owner runs OpenTofu by impersonating `tofu`, so what OpenTofu may do is one account's roles, not the owner's.

```bash
gcloud iam service-accounts create tofu --project=$OPS --display-name="OpenTofu (owner impersonates)"
T=serviceAccount:tofu@$OPS.iam.gserviceaccount.com
gcloud iam service-accounts add-iam-policy-binding tofu@$OPS.iam.gserviceaccount.com --project=$OPS \
  --member=$OWNER --role=roles/iam.serviceAccountTokenCreator
gcloud storage buckets add-iam-policy-binding gs://$OPS-tofu-state --member=$T --role=roles/storage.objectAdmin
gcloud kms keys add-iam-policy-binding state --keyring=tofu --location=$R --project=$OPS \
  --member=$T --role=roles/cloudkms.cryptoKeyEncrypterDecrypter
# It creates everything in staging and production, IAM bindings included.
for p in $STG $PRD; do gcloud projects add-iam-policy-binding $p --member=$T --role=roles/owner; done
```

`roles/owner` on the two environment projects is broad; it is what lets one configuration create the network, the database, the secrets, the service accounts and their bindings. It has nothing in `blog-ops` but the state.

### 2.5 Workload Identity for GitHub and `blog-deployer` (pool, provider, account and its `workloadIdentityUser` binding done on 2026-12-26; its roles in blog-ops, the last five commands, to do)

Only workflow runs of `lison-cloud/Blog` (by its numeric ids, which survive a rename) on `refs/heads/main` can sign in. Every deploy, staging's included, starts from a merge to `main` (plan, section 5), and the `production` GitHub Environment adds the owner's approval in front of production.

```bash
gcloud iam workload-identity-pools create github --project=$OPS --location=global --display-name="GitHub Actions"
gcloud iam workload-identity-pools providers create-oidc blog-repo --project=$OPS --location=global \
  --workload-identity-pool=github --display-name="lison-cloud/Blog, main" \
  --issuer-uri=https://token.actions.githubusercontent.com \
  --attribute-mapping='google.subject=assertion.sub,attribute.repository_id=assertion.repository_id,attribute.repository_owner_id=assertion.repository_owner_id,attribute.ref=assertion.ref,attribute.environment=assertion.environment' \
  --attribute-condition="assertion.repository_id == '450105531' && assertion.repository_owner_id == '64330350' && assertion.ref == 'refs/heads/main'"

gcloud iam service-accounts create blog-deployer --project=$OPS --display-name="GitHub Actions deploy.yml"
D=blog-deployer@$OPS.iam.gserviceaccount.com
gcloud iam service-accounts add-iam-policy-binding $D --project=$OPS --role=roles/iam.workloadIdentityUser \
  --member="principalSet://iam.googleapis.com/projects/$OPS_NUMBER/locations/global/workloadIdentityPools/github/attribute.repository_id/450105531"

# What it does in blog-ops: push the image, sign the attestation, store it.
gcloud artifacts repositories add-iam-policy-binding blog --project=$OPS --location=$R \
  --member=serviceAccount:$D --role=roles/artifactregistry.writer
gcloud kms keys add-iam-policy-binding built-by-ci --keyring=binauthz --location=$R --project=$OPS \
  --member=serviceAccount:$D --role=roles/cloudkms.signerVerifier
gcloud container binauthz attestors add-iam-policy-binding built-by-ci --project=$OPS \
  --member=serviceAccount:$D --role=roles/binaryauthorization.attestorsViewer
curl -fsS -X POST "https://containeranalysis.googleapis.com/v1/projects/$OPS/notes/built-by-ci:setIamPolicy" \
  -H "Authorization: Bearer $(gcloud auth print-access-token)" -H "x-goog-user-project: $OPS" \
  -H 'Content-Type: application/json' \
  -d "{\"policy\":{\"bindings\":[{\"role\":\"roles/containeranalysis.notes.attacher\",\"members\":[\"serviceAccount:$D\"]}]}}"
gcloud projects add-iam-policy-binding $OPS --member=serviceAccount:$D --role=roles/containeranalysis.occurrences.editor
```

The last binding fills a gap in the plan's table: an attestation is an occurrence stored in `blog-ops`, and attaching it to the note (`notes.attacher`) does not include creating it. Its roles in staging and production (`run.developer` on the service and the job, `iam.serviceAccountUser` on their accounts) are OpenTofu's (`infra/`).

### 2.6 Grants in `blog-ops` for an environment (to do, after the first `tofu apply` of `infra/staging`)

The environment's Google-managed service agents need two things from `blog-ops`: Cloud Run's, to pull images from the repository; Binary Authorization's, to check the attestor and read its attestations. `tofu output ops_grants_needed` prints the same list. Shown for staging; production (`446381828771`) repeats it in phase D.

```bash
ENV_NUMBER=28693436945   # blog-staging-518810
RUN_AGENT=serviceAccount:service-$ENV_NUMBER@serverless-robot-prod.iam.gserviceaccount.com
BINAUTHZ_AGENT=serviceAccount:service-$ENV_NUMBER@gcp-sa-binaryauthorization.iam.gserviceaccount.com

gcloud artifacts repositories add-iam-policy-binding blog --project=$OPS --location=$R \
  --member=$RUN_AGENT --role=roles/artifactregistry.reader
gcloud container binauthz attestors add-iam-policy-binding built-by-ci --project=$OPS \
  --member=$BINAUTHZ_AGENT --role=roles/binaryauthorization.attestorsVerifier
# The note's policy: read it first and add the binding to what is there (setIamPolicy replaces the whole policy).
curl -fsS -X POST "https://containeranalysis.googleapis.com/v1/projects/$OPS/notes/built-by-ci:getIamPolicy" \
  -H "Authorization: Bearer $(gcloud auth print-access-token)" -H "x-goog-user-project: $OPS"
# then :setIamPolicy with the existing bindings plus
#   {"role": "roles/containeranalysis.notes.occurrences.viewer", "members": ["$BINAUTHZ_AGENT"]}
```

A service agent exists once its API is enabled in the project (done in phase A); if a binding is refused because the account does not exist yet, `gcloud beta services identity create --service=run.googleapis.com --project=$STG` (or `binaryauthorization.googleapis.com`) creates it.

## 3. Phase C step 2: staging with OpenTofu

The configuration is `infra/` (`infra/README.md`: layout, impersonation, the first image). In order:

1. `cd infra/staging && tofu init && tofu plan -out=staging.tfplan && tofu apply staging.tfplan`: everything but the Cloud Run service and job (`var.image` is unset).
2. Section 2.6, the trust store version (section 3.1) and the bootstrap grant (section 3.2).
3. The first `deploy.yml` run pushes and attests an image (its deploy step fails: the service does not exist yet).
4. `tofu apply -var 'image=europe-central2-docker.pkg.dev/blog-ops-518810/blog/<name>@sha256:…'` creates the service and the job with it. **Keep `image` set** on every later apply (`TF_VAR_image` or a tfvars file): unsetting it destroys the service and the job. Later images come from `deploy.yml` only; OpenTofu ignores the image from then on.

**To check on the first plan:** whether the IAM database user `blog-migrate` (named by its full service-account email, as Google's MySQL docs say) is read back as the same name or the plan wants to replace it on every run.

### 3.1 Trust store (to do)

Written in phase C with the outputs `server_ca_cert` and `truststore`.

### 3.2 Bootstrap grant (to do)

Written in phase C: `root`, with the password from the secret `blog-db-root-password`, grants `ALL PRIVILEGES ON blog.* TO 'blog-migrate'@'%' WITH GRANT OPTION`; then that secret version is disabled.
