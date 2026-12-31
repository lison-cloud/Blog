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

### 2.4 The `blog-tofu` service account (done by the owner on 2026-12-31)

The owner runs OpenTofu by impersonating `blog-tofu` (the plan called it `tofu`), so what OpenTofu may do is one account's roles, not the owner's.

```bash
gcloud iam service-accounts create blog-tofu --project=$OPS --display-name="OpenTofu (owner impersonates)"
T=serviceAccount:blog-tofu@$OPS.iam.gserviceaccount.com
gcloud iam service-accounts add-iam-policy-binding blog-tofu@$OPS.iam.gserviceaccount.com --project=$OPS \
  --member=$OWNER --role=roles/iam.serviceAccountTokenCreator
gcloud storage buckets add-iam-policy-binding gs://$OPS-tofu-state --member=$T --role=roles/storage.objectAdmin
gcloud kms keys add-iam-policy-binding state --keyring=tofu --location=$R --project=$OPS \
  --member=$T --role=roles/cloudkms.cryptoKeyEncrypterDecrypter
# It creates everything in staging and production, IAM bindings included.
for p in $STG $PRD; do gcloud projects add-iam-policy-binding $p --member=$T --role=roles/owner; done
# An environment's Binary Authorization policy names the attestor in blog-ops, and creating or changing it
# needs binaryauthorization.attestors.list there (production's first apply, 2026-12-31: 403 without it).
gcloud projects add-iam-policy-binding $OPS --member=$T --role=roles/binaryauthorization.attestorsViewer --condition=None
# Cloud Run checks that whoever creates a service or job can read its image (production's job, 2026-12-31:
# 403 artifactregistry.repositories.downloadArtifacts without it).
gcloud artifacts repositories add-iam-policy-binding blog --project=$OPS --location=$R --member=$T --role=roles/artifactregistry.reader
```

`roles/owner` on the two environment projects is broad; it is what lets one configuration create the network, the database, the secrets, the service accounts and their bindings. In `blog-ops` it has only the state, read access to attestors and read access to the image repository.

### 2.5 Workload Identity for GitHub and `blog-deployer` (pool, provider, account and its `workloadIdentityUser` binding done on 2026-12-26; its five roles in blog-ops on 2026-12-27)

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
  --member=serviceAccount:$D --role=roles/binaryauthorization.attestorsVerifier
# The note's policy already holds the environments' binauthz viewers (section 2.6): read it with
# :getIamPolicy and send it back to :setIamPolicy, with its etag, plus
#   {"role": "roles/containeranalysis.notes.attacher", "members": ["serviceAccount:$D"]}
curl -fsS -X POST "https://containeranalysis.googleapis.com/v1/projects/$OPS/notes/built-by-ci:getIamPolicy" \
  -H "Authorization: Bearer $(gcloud auth print-access-token)" -H "x-goog-user-project: $OPS" \
  -H 'Content-Type: application/json' -d '{}'
gcloud projects add-iam-policy-binding $OPS --member=serviceAccount:$D --role=roles/containeranalysis.occurrences.editor
```

`attestorsVerifier`, not the plan's `attestorsViewer`: `deploy.yml` checks the attestation with `attestations create --validate` before storing it, which calls `validateAttestationOccurrence` and needs `binaryauthorization.attestors.verifyImageAttested` (the first run, on 2026-12-27, failed there with `attestorsViewer`; the role was swapped the same day). The last binding fills a gap in the plan's table: an attestation is an occurrence stored in `blog-ops`, and attaching it to the note (`notes.attacher`) does not include creating it. Its roles in staging and production (`run.developer` on the service and the job, `iam.serviceAccountUser` on their accounts) are OpenTofu's (`infra/`).

### 2.6 Grants in `blog-ops` for an environment (staging done on 2026-12-27; production in phase D)

The environment's Google-managed service agents need two things from `blog-ops`: Cloud Run's, to pull images from the repository; Binary Authorization's, to check the attestor and read its attestations. `tofu output ops_grants_needed` prints the same list. Shown for staging; production (`446381828771`) repeats it in phase D.

```bash
ENV_NUMBER=28693436945   # blog-staging-518810
RUN_AGENT=serviceAccount:service-$ENV_NUMBER@serverless-robot-prod.iam.gserviceaccount.com
BINAUTHZ_AGENT=serviceAccount:service-$ENV_NUMBER@gcp-sa-binaryauthorization.iam.gserviceaccount.com

gcloud artifacts repositories add-iam-policy-binding blog --project=$OPS --location=$R \
  --member=$RUN_AGENT --role=roles/artifactregistry.reader
gcloud container binauthz attestors add-iam-policy-binding built-by-ci --project=$OPS \
  --member=$BINAUTHZ_AGENT --role=roles/binaryauthorization.attestorsVerifier
# The note's policy: read it first and add the binding to what is there (setIamPolicy replaces the whole policy;
# send the etag that getIamPolicy returned).
curl -fsS -X POST "https://containeranalysis.googleapis.com/v1/projects/$OPS/notes/built-by-ci:getIamPolicy" \
  -H "Authorization: Bearer $(gcloud auth print-access-token)" -H "x-goog-user-project: $OPS"
# then :setIamPolicy with the existing bindings plus
#   {"role": "roles/containeranalysis.notes.occurrences.viewer", "members": ["$BINAUTHZ_AGENT"]}
```

A service agent exists once its API is enabled in the project (done in phase A); if a binding is refused because the account does not exist yet, `gcloud beta services identity create --service=run.googleapis.com --project=$STG` (or `binaryauthorization.googleapis.com`) creates it.

## 3. Phase C step 2: staging with OpenTofu

The configuration is `infra/` (`infra/README.md`: layout, impersonation, the first image). Until the `blog-tofu` account existed (section 2.4, 2026-12-31), OpenTofu ran as the owner: `export TF_VAR_impersonate_service_account=""` before every command, `init` included; since then it impersonates `blog-tofu`, the variable's default (`unset TF_VAR_impersonate_service_account`, `tofu init -reconfigure`). In order:

1. **Done on 2026-12-27:** `cd infra/staging && tofu init && tofu plan -out=staging.tfplan && tofu apply staging.tfplan`: 30 resources, everything but the Cloud Run service and job (`var.image` is unset). The instance took about 12 minutes. A second plan showed no changes, so the IAM user `blog-migrate` (named by its full service-account email) is read back as it was written.
2. **Done on 2026-12-27:** section 2.6, the trust store (3.1) and the bootstrap grant (3.2).
3. **Done on 2026-12-27** (run 52107503912 of commit `e8143d5`; its first attempt failed at the attestation for want of `attestorsVerifier`, section 2.5, and the re-run passed): image `blog@sha256:30fb8783b58b76f616da2611ff927ac59313e70cccbfab86669f29008bd31fe2`, attested. The first `deploy.yml` run (after CI passes on a push to `main`, or by hand from `main`) builds, pushes and attests an image, and stops there: its job `staging` runs only once the repository variable `DEPLOY_STAGING` is `true`. The run's summary names the digest, `europe-central2-docker.pkg.dev/blog-ops-518810/blog/blog@sha256:…`.
4. **Done on 2026-12-27:** the targeted apply (2 added), the job's execution `blog-migrate-w97lz` (IAM token, `V001` in 423 ms, `V002` in 17 ms, exit 0) and the full apply (2 added; the service's first revision passed its startup probe in 12 s). A plan afterwards showed no changes. As the owner, with `gcloud auth print-identity-token`, `/health/live`, `/health/ready`, `/`, `/robots.txt`, `/sitemap.xml` and `/feed.xml` answered 200 (the first `/` in 5.3 s, JSP compilation; the rest in about 0.2 s), anonymous requests 403; HSTS was sent and the sitemap's address was `https://`, so `RemoteIpValve` trusts Cloud Run's proxy. The service's address is `https://blog-lyrh6prafq-lm.a.run.app` (IAM only). **The service and the job from that image, in two applies.** The database is still empty, so `blog` has no rights until `V002__grants.sql` has run, and a service created first would fail its startup probe (`/health/ready` cannot sign in), which fails the apply. So the job comes first:
   ```bash
   export TF_VAR_image='europe-central2-docker.pkg.dev/blog-ops-518810/blog/blog@sha256:…'
   tofu apply -target='module.env.google_cloud_run_v2_job.migrate' -target='module.env.google_cloud_run_v2_job_iam_member.deployer'
   gcloud run jobs execute blog-migrate --project=$STG --region=$R --wait   # V001, V002
   tofu apply                                                                # the service and its binding
   ```
   **Keep `image` set** on every later apply (`TF_VAR_image` or a tfvars file): unsetting it destroys the service and the job. Later images come from `deploy.yml` only; OpenTofu ignores the image from then on.
5. `DEPLOY_STAGING=true` in the repository's Actions variables (Settings → Secrets and variables → Actions → Variables). From then on every push to `main` that passes CI deploys staging: the job `blog-migrate` with the new image (and `--wait`), the service's new revision without traffic and with the tag `candidate`, smoke tests at the tag's address `https://candidate---blog-lyrh6prafq-lm.a.run.app` with an ID token whose audience is the service's URL (`/health/ready`, `/`, `/robots.txt`, `/sitemap.xml`, `/feed.xml`), then all traffic to it. The first such run (2026-12-29, run 52524697071 of `4fe1c20`) migrated and deployed `blog-00006-xis` but failed the smoke tests: `gcloud run services proxy` sent blog-deployer's access token, which Cloud Run answered with 401 "The access token could not be verified", so traffic stayed on `blog-00003-x4b`. `deploy.yml` then asked the auth action for an ID token for the tag's address; the second run (run 52528062238 of `4b31b0b`) deployed `blog-00007-cax` and got the same 401 with that token, so the token's audience is now the service's URL (`status.url`, `https://blog-lyrh6prafq-lm.a.run.app`) while the requests still go to the tag's address. The third run (2026-12-31, run 52951332396 of `8afdb07`) passed every step: `blog-00008-zir` passed the five smoke tests and took all the traffic (`/health/ready`, `/` and `/feed.xml` 200 afterwards with the owner's token). So Cloud Run takes an ID token for the service's URL at a tag's address, but not one for the tag's own address. The migration runs before the revision, not after it as the plan's diagram had it: the running revision must work on the new schema anyway (expand-then-contract), and on an empty database a new revision cannot start before `V002`.

### 3.1 Trust store (done on 2026-12-27)

The instance's own server CA (`GOOGLE_MANAGED_INTERNAL_CA`, valid ten years: until 2036-12-24 for staging) as a PKCS#12 file, the first version of the secret `blog-db-truststore`. `keytool` comes from the build stage's Temurin image, since this machine has no JDK on `PATH`; the store password `public-ca` is not a secret (the file holds one public certificate).

```bash
JDK=eclipse-temurin@sha256:1d0ac6d98a063ae0e3971141faa815077dbf7a76aff7759fd1123d7256307ca9   # the Dockerfile's build stage
(cd infra/staging && tofu output -raw server_ca_cert) > server-ca.pem
gcloud sql ssl server-ca-certs list --instance=blog --project=$STG    # the same SHA-1 as:
openssl x509 -in server-ca.pem -noout -fingerprint -sha1
docker run --rm --network none -u $(id -u):$(id -g) -v $PWD:/w $JDK keytool -importcert -noprompt \
  -alias cloudsql-server-ca -file /w/server-ca.pem -keystore /w/truststore.p12 -storetype PKCS12 -storepass public-ca
gcloud secrets versions add blog-db-truststore --project=$STG --data-file=truststore.p12
```

**The host name ends with a dot.** The server certificate's only Subject Alternative Name is the instance's DNS name *with* its final dot (`DNS:b14cf079343b.18frelwg43u72.europe-central2.sql.goog.`), and clients compare the name they connect to exactly. With `VERIFY_IDENTITY`, connecting to the name without the dot fails ("hostname mismatch" from the `mysql` client in the VPC; Connector/J 26.10.0: "None of the certificate's DNS or IP Subject Alternative Name entries matched"), and connecting to the absolute name, dot included, passes. Connector/J was checked locally on 2026-12-27 against MySQL 8.4.13 with a certificate naming `db.test.`: `db.test.` connected over TLSv1.3, `db.test` was refused, and `jdbc.MysqlUrl` accepts both. So both JDBC URLs (`tofu output app_jdbc_url`, `migrate_jdbc_url`) connect to `<instance DNS name>.:3306`.

### 3.2 Bootstrap grant (done on 2026-12-27)

`blog-migrate` (the IAM user) needs every right on `blog` with the grant option, as `create.sql` gives it locally, and only a built-in user can grant it, once. The instance has no public address, so the grant runs inside the VPC: a one-off Cloud Run job with the official `mysql` client image, as a one-off service account that may read only the root password. Binary Authorization does not apply to it (only the service and the job `blog-migrate` opt in, with `use_default`).

**Cloud SQL for MySQL 8.4 created no `root`** from the instance's `root_password` (`gcloud sql users list` showed only `blog` and `blog-migrate`, and a log-in as `root` was "Access denied"). So `root` is a user of its own in `infra/` (`google_sql_user.root`, a built-in user, which gets `cloudsqlsuperuser`), behind the module variable `db_root_user`: set to `true` in `infra/staging/main.tf` and applied for the grant, then back to `false` and applied, which deletes the user.

**With `cloudsql_iam_authentication` on, the server asks every user for `mysql_clear_password`**, `root` included, so the `mysql` client needs `--enable-cleartext-plugin` (safe here: the connection is TLS, verified). Connector/J enables that plugin by default and sends it only over TLS.

1. `db_root_user = true` in `infra/staging/main.tf`, `tofu apply`.
2. The account, its access to the root password, and the job (the file below, with `$STG`, `$HOST` and `$CA_B64` filled in):

   ```bash
   gcloud iam service-accounts create blog-bootstrap --project=$STG --display-name="One-off: grant blog-migrate (delete after)"
   gcloud secrets add-iam-policy-binding blog-db-root-password --project=$STG \
     --member=serviceAccount:blog-bootstrap@$STG.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
   HOST=$(cd infra/staging && tofu output -raw instance_dns_name)
   CA_B64=$(base64 -w0 server-ca.pem)
   ```

   `bootstrap-job.yaml`:

   ```yaml
   apiVersion: run.googleapis.com/v1
   kind: Job
   metadata:
     name: blog-bootstrap
     annotations:
       run.googleapis.com/launch-stage: GA
   spec:
     template:
       metadata:
         annotations:
           run.googleapis.com/network-interfaces: '[{"network":"blog-vpc","subnetwork":"run-egress","tags":["blog-run"]}]'
           run.googleapis.com/vpc-access-egress: private-ranges-only
       spec:
         taskCount: 1
         template:
           spec:
             serviceAccountName: blog-bootstrap@<STG>.iam.gserviceaccount.com
             maxRetries: 0
             timeoutSeconds: 300
             containers:
             - image: docker.io/library/mysql@sha256:8c233bad33d520a7aae1c1e619c3a9775f4a1ba2d463d692fada04ec7f40be00   # 8.4.13
               command: ["sh", "-c"]
               args:
               - >-
                 echo "$CA_B64" | base64 -d > /tmp/ca.pem &&
                 mysql --host="$DB_HOST." --user=root --ssl-mode=VERIFY_IDENTITY --ssl-ca=/tmp/ca.pem --enable-cleartext-plugin
                 --execute="GRANT ALL PRIVILEGES ON blog.* TO 'blog-migrate'@'%' WITH GRANT OPTION;
                 SHOW GRANTS FOR 'blog-migrate'@'%';
                 SELECT @@max_connections AS max_connections, @@version AS version;"
               env:
               - {name: DB_HOST, value: <HOST>}
               - {name: CA_B64, value: <CA_B64>}
               - name: MYSQL_PWD
                 valueFrom: {secretKeyRef: {name: blog-db-root-password, key: "1"}}
               resources: {limits: {cpu: "1", memory: 512Mi}}
   ```

   ```bash
   gcloud run jobs replace bootstrap-job.yaml --project=$STG --region=$R
   gcloud run jobs execute blog-bootstrap --project=$STG --region=$R --wait
   gcloud logging read 'resource.type="cloud_run_job" AND resource.labels.job_name="blog-bootstrap"' \
     --project=$STG --freshness=10m --order=asc --format='value(textPayload)'
   ```

3. Clean up: the job, the account, `root` (`db_root_user = false`, `tofu apply`), the password.

   ```bash
   gcloud run jobs delete blog-bootstrap --project=$STG --region=$R --quiet
   gcloud secrets remove-iam-policy-binding blog-db-root-password --project=$STG \
     --member=serviceAccount:blog-bootstrap@$STG.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
   gcloud iam service-accounts delete blog-bootstrap@$STG.iam.gserviceaccount.com --project=$STG --quiet
   gcloud secrets versions disable 1 --secret=blog-db-root-password --project=$STG
   ```

Staging's result: ``GRANT ALL PRIVILEGES ON `blog`.* TO `blog-migrate`@`%` WITH GRANT OPTION``, server `8.4.13-google`, and **`max_connections` 280** on `db-f1-micro`, far above the 23 the pool × instances rule needs (that check of phase C step 5 is done). Afterwards the users are `blog` and `blog-migrate` only, the root password's version is disabled, and `tofu plan` shows no changes.

### 3.3 Phase C checks (2026-12-27 and 2026-12-31)

- **The migration job twice:** the second execution (`blog-migrate-zr8dq`) logged "The schema is up to date: nothing to apply" and exited 0.
- **An image built on a laptop is refused.** An image built locally `FROM` the attested digest with one `LABEL` (new digest, no attestation), pushed by the owner and deployed with `gcloud run deploy blog --no-traffic`: "is not authorized by policy … denied by attestor projects/blog-ops-518810/attestors/built-by-ci: No attestations found that were valid and signed by a key trusted by the attestor". Two lessons:
  - Docker 29 with the containerd image store pushes an OCI index (the platform image plus an attestation manifest), and Cloud Run checks the platform image's digest, not the index's. CI's runner pushes a plain `manifest.v2`, so the attested digest is the one deployed; if the runner's Docker ever pushes an index, deploys would be refused (failing safe), and `deploy.yml` would have to attest the platform digest.
  - A refused `gcloud run deploy` still changes the service's template to the refused image and leaves a failed revision that cannot be deleted while it is the latest. Repair: deploy the attested digest again with `--no-traffic`, then delete the failed revision. The laptop image was deleted from the registry.
- **A login survives a deploy.** A member `staging-check` (email `staging-check@example.org`; password in the owner's notes, not here) signed up through the IAM-protected address (`Authorization: Bearer $(gcloud auth print-identity-token)`; the cookie `BLOG_SESSION` came `Secure`, `HttpOnly`); with traffic moved from `blog-00001-jhz` to `blog-00003-x4b` (same image, new instances), the same cookie still opened the settings page as that member (Cloud Logging shows each request's revision).
- **`db-f1-micro`'s memory:** `database/memory/components` over three hours with both migrations, the smoke tests and the checks: Usage about 33 % (about 215 MB of 614 MiB), Cache about 3 %, Free about 64 %. `database/memory/utilization` reads 1.0 and `memory/usage` equals the quota throughout on this shared-core tier, so they say nothing; read the components. Light load only: check again under the browser checks.
- **No service account key** (user-managed) exists in `blog-ops-518810`, `blog-staging-518810` or `blog-prod-518810`.
- **A merge to `main` deploys staging by itself** (2026-12-31, run 52951332396, section 3 step 5).
- **A point-in-time restore into a new instance** (2026-12-31). `staging-check`'s bio was set through the app to `pitr-marker-1` at about 11:15:08 UTC and to `pitr-marker-2` at about 11:20:15; a clone to the moment between them showed the first, the live instance the second:
  ```bash
  gcloud sql instances clone blog blog-pitr-check --project=$STG --point-in-time=2026-12-31T11:17:45Z
  # gcloud stops waiting after about 10 minutes; the clone took 29 (gcloud sql operations wait <id> --timeout=1500).
  # The clone is private like its source (PSC only), so read it without a network path: a CSV export of one query
  # into a temporary bucket, writable by the clone's own Cloud SQL service account (each instance gets its own:
  # gcloud sql instances describe blog-pitr-check --format='value(serviceAccountEmailAddress)').
  gcloud sql export csv blog-pitr-check gs://$STG-pitr-check/clone.csv --project=$STG --database=blog \
    --query="SELECT u.u_login, ui.ui_bio FROM user u JOIN user_info ui ON ui.ui_id = u.u_ui_id WHERE u.u_login = 'staging-check'"
  gcloud sql instances delete blog-pitr-check --project=$STG   # and the bucket
  ```
  A real restore would point the service at the clone (a new PSC endpoint and DNS name, the `blog` user's password and the trust store from the clone) or copy the lost rows back from such an export; phase E writes that procedure.
- **Not done:** the browser checks against staging (the owner skipped them; they assume `/blog`, `src/test/browser/checks.js`). The `blog-tofu` account (section 2.4) was created by the owner on 2026-12-31.

## 4. Phase D: production

The configuration is `infra/production` (the same module as staging, with `domain = "blog.crutches.cloud"`, which adds the load balancer, the certificate, Cloud CDN, Cloud Armor and monitoring: `modules/blog-env/edge.tf`, `monitoring.tf`). OpenTofu runs as `blog-tofu`. `PRD=blog-prod-518810`, number `446381828771`. Every apply costs money and is the owner's decision; the plan's section 7 has the costs. In order:

1. **Done on 2026-12-31.** **The Certificate Manager API**, the one API production needs beyond phase A's: `gcloud services enable certificatemanager.googleapis.com --project=$PRD`.
2. **Done on 2026-12-31.** **Section 2.6 for production**, with `ENV_NUMBER=446381828771`.
3. **Done on 2026-12-31** (in two runs: the first stopped at the Binary Authorization policy, for want of `blog-tofu`'s attestor read access, section 2.4, and at the HTTPS proxy, which takes a certificate only through a certificate map; 46 resources, then the remaining 8). **Everything but the service and the job**, with `root` for the bootstrap and the alerts' address (never written to a file; the repository is public):

   ```bash
   cd infra/production
   tofu init
   export TF_VAR_alert_email='<the owner's address>'
   TF_VAR_db_root_user=true tofu plan -out=production.tfplan    # 51 to add (64 once the image is set)
   tofu apply production.tfplan
   tofu output edge                                             # the load balancer's addresses
   tofu output dns_records                                      # what Hostinger's zone must hold
   ```

4. **Done on 2026-12-31. At Hostinger** (the owner). Hostinger's DNS editor accepts no `NS` record for a subdomain, so the plan's delegation to a Cloud DNS zone is impossible; the records are in Hostinger's zone `crutches.cloud` itself, from `tofu output dns_records`:

   | Type | Name | Points to |
   |---|---|---|
   | A | `blog` | `136.82.93.19` |
   | AAAA | `blog` | `2600:1901:0:7592::` |
   | CNAME | `_acme-challenge.blog` | `1bd8a60a-91fc-4402-b6b7-3ce1ccac7562.1.authorize.certificatemanager.goog` |

   The CNAME stays for good: the certificate's renewals go through it. Then:

   ```bash
   dig +short blog.crutches.cloud A blog.crutches.cloud AAAA    # the load balancer's addresses
   gcloud certificate-manager certificates describe blog --location=global --project=$PRD --format='value(managed.state)'   # ACTIVE
   ```

   The certificate was `ACTIVE` within about 40 minutes of the records. The Cloud DNS zone the first apply made (`blog-public`) is unused and is removed by the next apply.
5. **Done on 2026-12-31** (CA valid until 2036-12-28; `max_connections` 280, server `8.4.13-google`). **Sections 3.1 and 3.2 with `$PRD` and `infra/production`**: the trust store, then the bootstrap grant (the root user already exists from step 3), then its clean-up, whose `tofu apply` is a plan without `TF_VAR_db_root_user`.
6. **Done on 2026-12-31** with `blog@sha256:8f1ef8df…639b0f4` (the job's creation needed `blog-tofu`'s read access to the repository, section 2.4; execution `blog-migrate-xtqvp`: `V001` in 610 ms, `V002` in 26 ms; the full apply added 12: the service, its binding, the error metric, the uptime check, 7 alert policies and the e-mail channel; a plan afterwards showed no changes). **The first image:** the digest staging serves (`gcloud run services describe blog --project=$STG --region=$R --format='value(spec.template.spec.containers[0].image)'`), attested already. As staging's step 4: a targeted apply of the job, its execution, then the full apply, every command with `TF_VAR_image` set to it (and kept on every later apply).
7. **GitHub** (the owner): Settings → Environments → `production`, with the owner as required reviewer and deployments from `main` only; then the repository variable `DEPLOY_PRODUCTION=true`. From then on a deploy that passed staging waits for the approval and runs `deploy.yml`'s production job (migration, a revision without traffic, all traffic to it, checks through the load balancer, back to the previous revision if they fail).
8. **The first admin:** the owner signs up at `https://blog.crutches.cloud/`, then the job runs once with `--promote-admin`. An execution's `--args` replaces the job's arguments, so the class path and the main class are given again:

   ```bash
   gcloud run jobs execute blog-migrate --project=$PRD --region=$R --wait \
     --args='-cp,/usr/local/tomcat/webapps/ROOT/WEB-INF/classes:/usr/local/tomcat/webapps/ROOT/WEB-INF/lib/*,by.bsuir.blog.migrate.Migrate,--promote-admin=<login>'
   ```

   Then the categories in the admin area.
9. **Error Reporting** (the console, no OpenTofu resource): notifications for new errors to the same address.
10. **After a week of Cloud Armor's logs:** if the SQL-injection and XSS rules flagged no real reader or writer (`jsonPayload.previewSecurityPolicy` in the load balancer's request logs), `armor_waf_preview = false` in `infra/production/main.tf` and apply. Posts are Markdown that may hold SQL or HTML in code blocks, so the editor's POSTs are the likely false positives.

### 4.1 Checks after the first image (2026-12-31)

- `https://blog.crutches.cloud/`: `/health/ready`, `/`, `/robots.txt` (`Sitemap: https://blog.crutches.cloud/sitemap.xml`), `/sitemap.xml`, `/feed.xml` and `/css/main.css` 200 over IPv4 (`136.82.93.19`) and IPv6 (`2600:1901:0:7592::`); `/controller` 301; the first page about 5 s (JSP compilation), then about 0.2–0.3 s.
- `http://` answers 301 to `https://blog.crutches.cloud:443/…` (the load balancer's redirect names the port; browsers treat it as the same address).
- The service has no `run.app` address (`status.url` empty).
- Pages send `Cache-Control: private, no-store, …` and HSTS; `/css/main.css` comes from Cloud CDN on later requests (`Age` growing, `public, max-age=86400`); `/health/ready` sends `no-store`.
- **Still to check:** the client address Tomcat takes behind the load balancer (`BLOG_TRUSTED_PROXIES`), 30 quick failed log-ins refused by Cloud Armor, the uptime check green and a test alert, a deploy and a rollback through `deploy.yml`.
