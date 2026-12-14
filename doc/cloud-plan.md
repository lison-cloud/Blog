# Plan: running the blog on Google Cloud

*Written on 2026-12-14, after phases 0–8 of `doc/plan.md` were merged into `main`. Two reviews come before it:*
- *a review of the code for cloud readiness, which read the code only and did not run it;*
- *research of Google Cloud's documentation and prices, which read the pages on 2026-12-14.*

*The container image and the Terraform below were checked here: the image was built and run, and the Terraform passed `terraform validate`. Facts marked **[unverified]** could not be confirmed from a current source. Everything else is a proposal until the owner decides the points in section 2.*

## 1. Goal and constraints

**The goal:** the finished blog runs on Google Cloud, with staging and production environments, deployed from GitHub. It should be cheap enough for a personal project, yet realistic enough to learn a production setup from:
- infrastructure as code;
- private networking;
- managed secrets;
- deploys without downtime;
- logs, alerts and backups.

The project's rules still apply:
- **Hand-written code stays.** The connection pool, the mapper and the composition root are kept. The cloud adds no framework, and adds a library only where the owner agrees. The plan needs no new runtime dependency.
- **Tests and docs stay current.** Every change keeps `./mvnw clean verify` and `-Pit` passing. CLAUDE.md and the documents are updated in the same change.
- **Commits** use Conventional Commits.
- **No production data exists yet,** so the first deploy starts from an empty database.

## 2. Decisions

The recommendation is in the third column. Rows marked **owner** need an answer before the phase named in brackets.

| # | Question | Recommendation | Why |
|---|---|---|---|
| C1 | Where can billing be set up? (**owner**, phase A) | Open a Google Cloud billing account in the owner's country and check that it is accepted. | Google publishes nothing specific for Belarus that the research could find. If no billing account can be opened legitimately, this plan stops here. |
| C2 | Region (**owner**, phase B) | **Warsaw, `europe-central2`** | Closest to the readers. It costs about 20–40 % more than Belgium (`europe-west1`), which would be about $40 a month instead of $45–50. |
| C3 | Compute | **Cloud Run**, gen2, 1 vCPU / 1 GiB, request-based billing, startup CPU boost | It runs the Tomcat image as it is, needs no servers to patch, and costs nothing when idle. GKE Autopilot and Compute Engine cost more and need more upkeep for one container. |
| C4 | Database | **Cloud SQL for MySQL 8.4, Enterprise edition, `db-f1-micro`, zonal**, 10 GB SSD, automatic backups, 7-day point-in-time recovery | Same version as `compose.yaml` (8.4.13), $9.20 a month in Warsaw. Shared-core tiers have **no SLA**, which is acceptable for a blog. Trap: for 8.4, gcloud and the API default to *Enterprise Plus*, so the edition must be set explicitly. |
| C5 | Database connection | **Private IP only**, through private services access. Direct JDBC from the hand-written pool over Direct VPC egress, **TLS required** (`ENCRYPTED_ONLY`), and `sslMode=VERIFY_CA` against the instance's CA | Free, and needs no library or sidecar; this is what Google advises for private IP. The Cloud SQL Java connector would pull in Guava, gRPC, google-auth and protobuf. The Auth Proxy sidecar would add a second container. |
| C6 | Front door (**owner**, phase D) | **Global external Application Load Balancer** with a serverless NEG, a Google-managed certificate, IPv6 and a redirect from HTTP to HTTPS. Cloud Run accepts traffic only from it (`internal-and-cloud-load-balancing`), and its `run.app` address is turned off. | Cloud Run's own domain mapping is a preview, "not recommended for production", and not offered in Warsaw. The load balancer costs about $18 a month and makes Cloud Armor and Cloud CDN possible. Without it the blog lives at a `run.app` address. |
| C7 | Sessions (**owner**, phase B) | First deploy: **session affinity** (no code). Later, if needed: a **hand-written session store** in MySQL (phase F) | Anonymous readers have no session at all. Only logged-in members do, and a few writers. They log in again after a deploy or an instance replacement. `AccountCheck` already reads the account on every request, so roles stay correct across instances. |
| C8 | Schema changes | **Hand-written, numbered migrations** with a `schema_version` table and a small runner. It runs as a **Cloud Run job** with its own DDL account, before the new revision gets traffic. | `create.sql` drops the database, so it must never run against Cloud SQL. A tool like Flyway would be a new dependency, and a hand-written runner fits the project. |
| C9 | Logs | **JSON lines on stdout** that Cloud Logging understands, written with Log4j's own `PatternLayout` (`%enc{…}{JSON}`), chosen when `K_SERVICE` is set (Cloud Run sets it). Local runs keep the readable file log. | Needs no new library. Cloud Logging reads `severity`, and Error Reporting groups stack traces. A file inside a Cloud Run container lives in memory and is lost. |
| C10 | Infrastructure as code | **Terraform 1.17** with google provider **8.12.0**, state in a GCS bucket with versioning | Everything can be reviewed in pull requests, and `plan` shows each change before it happens. Use 1.17.2 until 1.17.3 is two weeks old (2026-12-16). |
| C11 | Delivery | **GitHub Actions**. The existing `ci.yml` stays, and a new `deploy.yml` signs in through **Workload Identity Federation** (no JSON keys), pushes the image to **Artifact Registry**, and deploys by digest. | One pipeline, where CI already runs. Cloud Build or Cloud Deploy would split it. |
| C12 | Projects | Three: **`blog-ops`** (Terraform state, Artifact Registry, Workload Identity), **`blog-staging`** and **`blog-prod`** | Staging cannot touch production, and each environment's bill is visible. |
| C13 | Optional extras (**owner**, phase F) | Later, each on its own: Cloud Armor (about $10 a month), Cloud CDN for `/css`, `/js` and `/fonts`, Binary Authorization (free), a highly available database (about +$11), Private Service Connect instead of private services access (+$7.30) | None is needed at this traffic. Each is a separate lesson. |

## 3. Architecture

The diagram shows production; staging is the same without the load balancer.

```mermaid
flowchart LR
  reader(["Readers and members"])
  dev(["Owner"])

  subgraph github["GitHub: lison-cloud/Blog"]
    ci["ci.yml: unit and integration tests"]
    deploy["deploy.yml: build, push, migrate, deploy"]
  end

  subgraph ops["Project blog-ops"]
    ar[("Artifact Registry: blog images")]
    wif["Workload Identity Federation"]
    tfstate[("GCS: Terraform state")]
  end

  subgraph prod["Project blog-prod, europe-central2"]
    dns["Cloud DNS"]
    lb["External Application Load Balancer, managed certificate, IPv4 and IPv6"]
    armor["Cloud Armor (optional)"]
    run["Cloud Run service blog: Tomcat 11, ROOT.war"]
    job["Cloud Run job blog-migrate"]
    sql[("Cloud SQL MySQL 8.4, private IP")]
    sm["Secret Manager: DB passwords, server CA"]
    obs["Cloud Logging, Error Reporting, Monitoring"]
  end

  reader -->|HTTPS| dns --> lb
  armor -.- lb
  lb -->|serverless NEG| run
  run -->|"JDBC over TLS, Direct VPC egress"| sql
  job -->|"DDL over TLS"| sql
  run -.->|"secrets at start"| sm
  job -.-> sm
  run -.->|"stdout JSON"| obs
  dev -->|"push, pull request"| ci --> deploy
  deploy -->|OIDC token| wif
  deploy -->|"image by digest"| ar
  ar --> run
  ar --> job
  dev -.->|"terraform plan and apply"| tfstate
```

**What runs where:**
- **The image:** the WAR runs as `ROOT.war`, so the blog is at `https://<domain>/`, which is also where `robots.txt` has to be. The image is `tomcat:11.0.29-jre17-temurin`, pinned by digest, and runs as a non-root user.
- **Configuration and secrets:** Cloud Run passes `BLOG_DB_URL`, `BLOG_DB_USERNAME` and `BLOG_DB_PASSWORD` to the app; the password comes from Secret Manager. The server CA's trust store is mounted as a file.
- **Instances:** production runs at least 1 and at most 2 instances, with concurrency 80. Staging scales from 0.
- **Connections:** at most 2 instances × `maxConnections` 10, plus 1 for the migration job, is 21 connections. That is far below what Cloud SQL allows; check the limit with `SHOW VARIABLES LIKE 'max_connections'` in phase C. Older posts give 250 for `db-f1-micro` **[unverified]**.
- **Probes:** the startup probe is `GET /health/ready`, which borrows a connection, so a revision that cannot reach the database never gets traffic. The liveness probe is `GET /health/live`, which does not use the database, so a database outage does not restart instances; the app already shows its 500 page and recovers by itself.
- **Shutdown:** Cloud Run sends SIGTERM and allows 10 seconds. Tomcat stops and `PersistenceListener` closes the pool. This was checked here with the image: `docker stop` finished in under a second, and the log shows "Connection pool closed".

### A request

```mermaid
sequenceDiagram
  autonumber
  participant B as Browser
  participant LB as Load balancer
  participant CR as Cloud Run (Tomcat)
  participant DB as Cloud SQL
  B->>LB: GET https://blog.example/post/a
  LB->>CR: HTTP, X-Forwarded-Proto https, X-Forwarded-For client
  CR->>CR: RemoteIpValve sets scheme https and the client address
  CR->>CR: Filters, Router, Controller (unchanged)
  CR->>DB: 4 to 10 statements on pooled TLS connections
  DB-->>CR: rows
  CR-->>LB: 200, security headers, no cookie for an anonymous reader
  LB-->>B: HTTPS response
```

## 4. Network

The production project is shown below. Staging is the same with `10.20.0.0/26` and `10.20.16.0/24`, in its own project and VPC.

```mermaid
flowchart TB
  internet(["Internet"])

  subgraph google["Google front end, global"]
    fr4["Forwarding rules: IPv4 :443 and :80 (redirect)"]
    fr6["Forwarding rules: IPv6 :443 and :80 (redirect)"]
    proxy["Target HTTPS proxy, Certificate Manager certificate"]
    urlmap["URL map"]
    neg["Serverless NEG, europe-central2"]
  end

  subgraph runsvc["Cloud Run"]
    svc["Service blog, ingress: internal and load balancer, no run.app URL"]
    mig["Job blog-migrate"]
  end

  subgraph vpc["VPC blog-vpc"]
    egress["Subnet run-egress 10.10.0.0/26: Direct VPC egress interfaces, tag blog-run, private ranges only"]
    fw["Egress firewall: allow tcp 3306 to 10.10.16.0/24, priority 1000. Deny other RFC 1918, priority 65000"]
  end

  subgraph psa["Peered VPC"]
    sql[("Cloud SQL blog: private IP from 10.10.16.0/24, port 3306, TLS only, no public IP")]
  end

  internet -->|"TCP 443 and 80"| fr4
  internet --> fr6
  fr4 --> proxy
  fr6 --> proxy
  proxy --> urlmap --> neg --> svc
  svc --> egress
  mig --> egress
  egress -->|"TCP 3306, TLS"| fw
  fw -->|"VPC peering"| sql
```

| Item | Production | Staging | Notes |
|---|---|---|---|
| VPC | `blog-vpc`, custom mode, regional routing | same, in `blog-staging` | No auto subnets, no VMs, no ingress rules needed |
| Cloud Run egress subnet | `10.10.0.0/26` | `10.20.0.0/26` | Direct VPC egress needs at least /26. Cloud Run reserves /28 blocks, about twice the number of instances, and keeps them for up to 20 minutes after scaling in. |
| Peering range for Cloud SQL | `10.10.16.0/24` | `10.20.16.0/24` | Private services access, purpose `VPC_PEERING`. A /24 is the usual size **[unverified minimum]**. |
| Egress | `private-ranges-only` | same | Only RFC 1918 traffic goes through the VPC. The app makes no other outbound calls, so **Cloud NAT is not needed**; Google also warns that it can add 30 seconds or more to cold starts with Direct VPC. |
| Firewall | allow `tcp:3306` to the peering range, deny other private ranges | same | Rules apply by the tag `blog-run`, and only to egress. Firewall rule logging is not supported for Direct VPC. |
| Public addresses | one global IPv4 and one IPv6 on the load balancer | none (internal, `gcloud run services proxy`) | Static addresses attached to forwarding rules are free. |
| DNS | Cloud DNS zone: A and AAAA records to the load balancer, CNAME for the certificate's DNS authorization | none | Optional: the registrar's DNS works too ($0.20 a month per zone). |

## 5. Delivery

```mermaid
sequenceDiagram
  autonumber
  actor O as Owner
  participant GH as GitHub Actions
  participant AR as Artifact Registry
  participant ST as Staging
  participant PR as Production
  O->>GH: merge a pull request into main
  GH->>GH: ci.yml: verify and -Pit (unchanged)
  GH->>GH: deploy.yml: build the image, tag it with the commit
  GH->>AR: push, record the digest
  GH->>ST: deploy the digest with no traffic
  GH->>ST: run blog-migrate (wait)
  GH->>ST: move traffic to the new revision, smoke tests
  GH-->>O: production environment waits for approval
  O->>GH: approve
  GH->>PR: deploy the same digest with no traffic
  GH->>PR: run blog-migrate (wait)
  GH->>PR: move traffic to the new revision
  Note over PR: Rollback: send traffic back to the previous revision
```

- **Signing in:** Workload Identity Federation trusts only this repository, by its numeric `repository_id` and `repository_owner_id`, not by name. Production also requires `ref == refs/heads/main`. The workflow needs `id-token: write` and no JSON key.
- **Actions:** `google-github-actions/auth` v3.0.0, `setup-gcloud` v3.0.1 and `deploy-cloudrun` v3.0.1, each pinned by SHA like the existing CI.
- **Migrations are expand-then-contract.** The revision before a migration must still work on the new schema, so a rollback never needs a down-migration. A column is added in one release and its old use removed in a later one.
- **Images:**
  - every deploy uses a **digest**, never a tag;
  - Artifact Registry keeps the last 10 tagged images and deletes untagged ones after 7 days;
  - Binary Authorization, when enabled, allows only this registry.

**Service accounts.** Each workload has its own service account; the default compute account is never used.

| Account | Roles |
|---|---|
| `blog-run` | Reads only its two secrets |
| `blog-migrate` | Reads its own secrets; the database account `blog_admin` |
| `blog-deployer` (GitHub) | `run.developer` on the service and the job, `artifactregistry.writer` on the repository, `iam.serviceAccountUser` on the two above |
| `terraform` | Used by the owner only |

## 6. Phases

Each phase ends with a "done when" that is observed, as in `doc/plan.md`.

### Phase A: decisions and accounts (owner)

1. Answer C1, C2, C6, C7 and C13, and register a domain if there is none.
2. Create the billing account. Set a **budget with alerts** at 50 %, 90 % and 100 % of the monthly ceiling, for example $60, before creating anything else.
3. Create the three projects and enable the APIs in each:
   - in all three: Compute, Service Networking, SQL Admin, Run, Secret Manager, Artifact Registry and IAM Credentials;
   - in `blog-ops` also: Cloud Storage.

**Done when:** the budget alert emails reach the owner, and `gcloud projects list` shows the three projects linked to billing.

### Phase B: cloud-ready code (local, no Google Cloud needed)

Make the code ready on a branch, each item a commit with tests. The order is the readiness review's.

1. **Proxy awareness.**
   - Add `src/main/webapp/META-INF/context.xml` with `RemoteIpValve`: `X-Forwarded-Proto` and `X-Forwarded-For`, and `internalProxies` for `169.254.0.0/16`, `35.191.0.0/16` and `130.211.0.0/22`.
   - Use `Rfc6265CookieProcessor` with `sameSiteCookies="lax"`. The session cookie then gets `Secure` behind HTTPS.
   - Today `SiteUrl` writes `http://` behind the proxy, which was observed here: `robots.txt` named an `http://` sitemap even with `X-Forwarded-Proto: https`.
2. **`LocaleFilter`** stores `latest` as a path inside the app instead of `getRequestURL()`, which is absolute and would send users to `http://` (readiness 2.2).
3. **Migrations.**
   - Split `create.sql` into numbered scripts:
     - `src/main/sql/migrations/V001__schema.sql`: the DDL and the `user_role` rows;
     - `V002__grants.sql`: the privileges of `blog` and `blog_admin`.
   - Add a `schema_version` table and a hand-written runner (`by.bsuir.blog.migrate.Migrate`, a `main` method).
   - The runner applies the missing scripts in order, each in a transaction where MySQL allows it, under `GET_LOCK('blog-migrate', …)`, and refuses to run if an applied script has changed (checksum).
   - `create.sql` becomes: drop, accounts, the migrations, then the development seed, so local work and the tests stay as they are.
   - `IntegrationDatabase` and `BlogMetadataTest` read the migrations.
   - **The first admin** in the cloud is a documented step: sign up, then promote the account with one `UPDATE` run through the migration job's account.
4. **Health checks.** `HealthServlet`:
   - `/health/live` returns 200 without touching the database;
   - `/health/ready` borrows and returns one connection: 200, or 503 if the database cannot be reached;
   - both are excluded from the access log and need no session;
   - registered in `web.xml`, with a test.
5. **Security headers.** A `SecurityHeadersFilter` adds:
   - HSTS, only when `request.isSecure()`;
   - `X-Content-Type-Options: nosniff`;
   - `Referrer-Policy: strict-origin-when-cross-origin`;
   - a Content Security Policy: `default-src 'self'`, `img-src 'self' https: data:`, `object-src 'none'`, `base-uri 'self'`, `frame-ancestors 'none'`, `form-action 'self'`. The views have no inline script or style, which `ViewStructureTest` enforces.
   - The browser checks confirm nothing is blocked.
6. **Logs.**
   - `log4j2.xml` picks a JSON console appender under `<EnvironmentArbiter propertyName="K_SERVICE">` and keeps the file appender otherwise. It also drops the unused `%X{…}` and `%l`.
   - Pattern sketch, to verify in this phase: `{"severity":"%level{WARN=WARNING, TRACE=DEBUG, FATAL=CRITICAL}","time":"%d{yyyy-MM-dd'T'HH:mm:ss.SSS'Z'}{UTC}","logger":"%enc{%c}{JSON}","thread":"%enc{%t}{JSON}","message":"%enc{%m%n%ex}{JSON}"}%n`, with `alwaysWriteExceptions="false"`.
   - A test parses a few lines as JSON.
7. **Database URL.** `ConnectionPoolFactory` refuses to start (a clear error) when `BLOG_DB_URL` lacks `connectionTimeZone=UTC`, `forceConnectionTimeZoneToSession=true` or `characterEncoding=UTF-8`. An override must not silently lose them (readiness 3.2).
8. **Category cache.** `CategoryServiceImpl`'s cache gets a TTL, for example 60 seconds, from the injected `Clock`, so a change made on one instance reaches the other one (readiness 1.2).
9. **Container image.**
   - Add a `Dockerfile` and a `.dockerignore` (appendix A), and a `compose.yaml` service `app` that runs the image against `db`.
   - `ci.yml` gets a job that builds the image, without pushing.
10. **Docs.**
    - CLAUDE.md and the README: the image, the environment variables, the migrations rule (a schema change is a new `Vnnn` script, never an edit of an applied one), the health checks and headers, and the pool × instances rule.
    - `doc/arch.md`, `doc/stack.md` and `doc/review.md` are updated accordingly.

**Done when:**
- both test suites pass;
- `docker compose up` runs the image against MySQL, and `curl -H 'X-Forwarded-Proto: https'` shows `https://` in the canonical link, the RSS feed, `robots.txt` and the sitemap, with a `Secure` session cookie and the new headers;
- the browser checks pass against the container;
- the migration runner brings an empty database to the current schema, and a second run changes nothing.

### Phase C: foundation and staging

1. **`blog-ops`:**
   - a GCS bucket for Terraform state, with versioning and uniform access;
   - an Artifact Registry Docker repository in the region, with cleanup rules;
   - a Workload Identity pool and provider for GitHub, with the attribute condition from section 5.
2. **`blog-staging`, with Terraform:**
   - the VPC, the subnet, the peering range and the firewall rules (appendix B);
   - Cloud SQL (`db-f1-micro`, zonal; backups on, maintenance week 1 so staging gets updates first);
   - the database `blog` (`utf8mb4_unicode_ci`) and the users `blog` and `blog_admin`, with passwords generated into Secret Manager;
   - the server CA as a PKCS#12 trust store in Secret Manager;
   - the service accounts and their roles;
   - the Cloud Run service (min 0, max 2, ingress `all` without public access) and the job `blog-migrate`.
3. **`deploy.yml`:** the staging half of section 5, with smoke tests (`/health/ready`, `/`, `/robots.txt`, `/sitemap.xml`, `/feed.xml`) through `gcloud run services proxy`.
4. Run the browser checks against staging through the proxy. Check `max_connections`, and the memory of `db-f1-micro` under the migration and the checks; move to `db-g1-small` ($30.66 a month) if MySQL runs short of 0.6 GB.

**Done when:**
- a merge to `main` deploys staging without a hand on it;
- the migration job runs once, and a second run applies nothing;
- the browser checks pass;
- a restore drill works: restoring the instance to a point in time 10 minutes earlier into a new instance shows the data of then;
- no service account key exists in any project.

### Phase D: production

1. **`blog-prod`, with the same Terraform** (Cloud SQL maintenance week 5, deletion protection on, min 1 instance), plus:
   - the global external load balancer: serverless NEG, URL map, target HTTPS proxy, Certificate Manager certificate with DNS authorization, IPv4 and IPv6 forwarding rules, and an HTTP → HTTPS redirect;
   - Cloud DNS records;
   - Cloud Run ingress `internal-and-cloud-load-balancing` and no default URL.
2. **The production job of `deploy.yml`:** a GitHub Environment `production` with the owner as required reviewer.
3. **First deploy:**
   - empty schema through the migration job;
   - the owner signs up and is promoted to admin (phase B, item 3);
   - the categories are created in the admin area.
4. **Monitoring:**
   - an uptime check on `/health/ready` from three regions, with an alert by email;
   - alerts on 5xx above 1 % for 5 minutes, Cloud SQL CPU or memory above 90 %, and the disk above 80 %;
   - Error Reporting notifications;
   - log-based metric for `ERROR` lines.

**Done when:**
- `https://<domain>/` serves the blog over IPv4 and IPv6 with a valid certificate, and `http://` redirects;
- the `run.app` address no longer answers;
- canonical, RSS, sitemap and share links are `https://<domain>/…`;
- a deploy and a rollback (traffic back to the previous revision) each take under a minute with no failed requests;
- the uptime check is green and a test alert arrives.

### Phase E: operating

- **A runbook in `doc/cloud-runbook.md`:**
  - deploy and roll back;
  - run a migration by hand;
  - restore a backup and to a point in time;
  - rotate the database password: a new secret version, a new revision, then the old version destroyed;
  - promote an admin;
  - read logs;
  - change limits.
- **Cost review after the first full month** against section 7. Staging's Cloud SQL can be stopped when it is not in use (`activation-policy NEVER`).
- **Updates:**
  - the Tomcat image digest, Terraform and the provider, and the actions' SHAs, monthly;
  - releases at least two weeks old, as the CI rule already says.

### Phase F: optional lessons, each on its own

- **Cloud Armor:** WAF rules (SQL injection, XSS) in preview mode first, a rate-based ban on `POST /controller` for log-in and sign-up, and an optional per-IP throttle. About $10 a month. The app has no log-in throttling of its own (readiness).
- **Cloud CDN for `/css`, `/js` and `/fonts`:** Tomcat's built-in `ExpiresFilter` adds `Cache-Control` (a day, or a year with versioned file names). HTML is never cached, because pages vary by `?lang` and the logged-in user.
- **A hand-written session store** in MySQL (decision C7). A table `http_session` and a Tomcat `Manager`, or a filter that keeps the few attributes the app uses (`account`, `csrf`, `lang`, `notice`, `latest`, `target`). Members then stay logged in across deploys and instances, and session affinity can be turned off.
- **Binary Authorization:** allow only images from the registry, then attestations signed in CI.
- **IAM database authentication** for the migration job: a `ConnectionFactory` that fetches a token from the metadata server. A nice exercise for the hand-written pool.
- **A highly available Cloud SQL instance** (+$11 on `db-f1-micro`; the SLA needs a dedicated core, about +$50 more), or Private Service Connect instead of private services access (+$7.30).

## 7. Costs

These are Warsaw prices read on 2026-12-14, in USD per month, at about 3,000 page views a day.

| Setup | Per month |
|---|---|
| Minimal: Cloud Run min 0, `db-f1-micro`, `run.app` address, no load balancer | ≈ 13 |
| **Recommended production**: + load balancer, min 1 instance | **≈ 45–50** (≈ 32 with min 0) |
| + Cloud Armor | + ≈ 10 |
| + highly available database (`db-f1-micro`) | + ≈ 11 |
| Dedicated-core database (has an SLA) | + ≈ 50 |
| Staging: min 0, `db-f1-micro`, no load balancer | ≈ 12, or ≈ 3 while its database is stopped |
| The same production setup in Belgium | ≈ 40 |

**The main items** of the recommended setup:
- the load balancer's forwarding rules, $18.25;
- one always-on Cloud Run instance, ≈ $13–18;
- Cloud SQL, $9.20, plus $2.04 of storage.

**Free tiers that apply:** the Cloud Run free tier, 0.5 GiB of Artifact Registry, Secret Manager's first 6 versions and 10,000 accesses, Logging's first 50 GiB, uptime checks, and Certificate Manager's first 100 certificates. New accounts also get $300 of credit.

**What has no free tier:** Cloud SQL, the load balancer and Cloud DNS.

## 8. Risks and open points

- **Billing from Belarus (C1)** is the first thing to settle; nothing else matters until it is.
- **`db-f1-micro` has 0.6 GB of memory** for MySQL 8.4 and no SLA. Phase C measures it, and `db-g1-small` is the step up.
- **Session affinity is best effort.** Members may have to log in again after a deploy, and a form sent just then fails its CSRF check and is lost. This is acceptable for a few writers. Phase F's session store removes it.
- **Schema changes become a discipline.** `create.sql` is no longer edited in place for anything that has reached production. The expand-and-contract rule must be followed, because a rollback runs old code on the new schema.
- **Facts to recheck when building:**
  - the Cloud Run free tier against an always-on minimum instance;
  - the minimum size of the peering range;
  - `max_connections` per tier;
  - whether tag URLs work with the default URL disabled.

## Appendix A: container image (built and run here)

This was drafted by the local model and corrected:
- `.mvn` was copied wrongly;
- it gave a made-up digest;
- it never switched to the non-root user.

It was built from this repository (484 MB) and run without a database:
- it started in about 2 seconds;
- it ran as user 10001;
- it served `robots.txt`, and `/` showed the 500 page while there was no database;
- `docker stop` closed the pool and stopped at once.

```dockerfile
# syntax=docker/dockerfile:1
# Build: the Maven wrapper needs unzip, or it fetches the .tar.gz and fails its SHA-256 check.
FROM eclipse-temurin:17-jdk AS build
RUN apt-get update && apt-get install -y --no-install-recommends unzip && rm -rf /var/lib/apt/lists/*
WORKDIR /src
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -q -DskipTests package

# Run: pin by digest in the real file (tomcat:11.0.29-jre17-temurin@sha256:...).
FROM tomcat:11.0.29-jre17-temurin
RUN rm -rf webapps/* webapps.dist \
 && sed -i 's/port="8005"/port="-1"/' conf/server.xml \
 && useradd --system --uid 10001 --home-dir /usr/local/tomcat blog \
 && chown -R blog:blog logs temp work webapps
COPY --from=build --chown=blog:blog /src/target/blog.war webapps/ROOT.war
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError -Dfile.encoding=UTF-8"
USER 10001
EXPOSE 8080
CMD ["catalina.sh", "run"]
```

`.dockerignore`: `target/`, `.git/`, `.claude/`, `src/test/browser/node_modules/`.

## Appendix B: network and database in Terraform (validated here)

This was drafted by the local model and corrected:
- **Firewall rules:** both lacked `direction = "EGRESS"` and the allow rule had no destination, so both would have been created as ingress rules.
- **Disk settings:** they were in a block the provider does not have.
- **Database user:** it had the wrong name.
- **Firewall logging:** it was turned on, which Direct VPC egress does not support.

`terraform validate` passes with Terraform 1.17.2 and google provider 8.12.0, and `terraform fmt` changes nothing. It has not been applied.

```hcl
resource "google_compute_network" "blog" {
  name                    = "blog-vpc"
  auto_create_subnetworks = false
  routing_mode            = "REGIONAL"
}

# Cloud Run Direct VPC egress: at least /26; Cloud Run reserves /28 blocks, about twice the instances.
resource "google_compute_subnetwork" "run_egress" {
  name                     = "run-egress"
  ip_cidr_range            = "10.10.0.0/26"
  region                   = var.region
  network                  = google_compute_network.blog.id
  private_ip_google_access = true
}

# Private services access: Cloud SQL's private IP comes from this range, reached over VPC peering.
resource "google_compute_global_address" "sql_psa" {
  name          = "sql-psa-range"
  purpose       = "VPC_PEERING"
  address_type  = "INTERNAL"
  address       = "10.10.16.0"
  prefix_length = 24
  network       = google_compute_network.blog.id
}

resource "google_service_networking_connection" "sql_psa" {
  network                 = google_compute_network.blog.id
  service                 = "servicenetworking.googleapis.com"
  reserved_peering_ranges = [google_compute_global_address.sql_psa.name]
}

# Egress rules apply to Direct VPC egress by network tag (ingress rules cannot); no rule logging there.
resource "google_compute_firewall" "run_to_sql" {
  name               = "allow-run-to-sql"
  network            = google_compute_network.blog.name
  direction          = "EGRESS"
  priority           = 1000
  target_tags        = ["blog-run"]
  destination_ranges = ["10.10.16.0/24"]
  allow {
    protocol = "tcp"
    ports    = ["3306"]
  }
}

resource "google_compute_firewall" "run_deny_private" {
  name               = "deny-run-to-private"
  network            = google_compute_network.blog.name
  direction          = "EGRESS"
  priority           = 65000
  target_tags        = ["blog-run"]
  destination_ranges = ["10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16"]
  deny {
    protocol = "all"
  }
}

resource "google_sql_database_instance" "blog" {
  name                = "blog"
  database_version    = "MYSQL_8_4"
  region              = var.region
  deletion_protection = true
  depends_on          = [google_service_networking_connection.sql_psa]

  settings {
    edition           = "ENTERPRISE" # MySQL 8.4 defaults to Enterprise Plus, which has no db-f1-micro
    tier              = "db-f1-micro"
    availability_type = "ZONAL"
    disk_type         = "PD_SSD"
    disk_size         = 10
    disk_autoresize   = true

    ip_configuration {
      ipv4_enabled    = false # private IP only
      private_network = google_compute_network.blog.id
      ssl_mode        = "ENCRYPTED_ONLY"
      server_ca_mode  = "GOOGLE_MANAGED_INTERNAL_CA"
    }

    backup_configuration {
      enabled                        = true
      binary_log_enabled             = true # needed for point-in-time recovery
      start_time                     = "01:00"
      transaction_log_retention_days = 7
      backup_retention_settings {
        retained_backups = 7
      }
    }

    maintenance_window {
      day          = 7
      hour         = 2
      update_track = "week5"
    }

    insights_config {
      query_insights_enabled = true
    }
  }
}

resource "google_sql_database" "blog" {
  name      = "blog"
  instance  = google_sql_database_instance.blog.name
  charset   = "utf8mb4"
  collation = "utf8mb4_unicode_ci"
}

# Privileges are granted by the migration job (V002__grants.sql), not here.
resource "google_sql_user" "app" {
  name     = "blog"
  host     = "%"
  instance = google_sql_database_instance.blog.name
  password = var.db_app_password
}

resource "google_sql_user" "admin" {
  name     = "blog_admin"
  host     = "%"
  instance = google_sql_database_instance.blog.name
  password = var.db_admin_password
}
```

The full file, with the variables, the provider block and the APIs, is the one that was validated. Phase C turns it into modules for `blog-staging` and `blog-prod`.

## Sources

Read on 2026-12-14. The research also read the Maven Central POMs of the Cloud SQL Java connector, version 1.31.2, and the GitHub releases of `google-github-actions/auth`, `deploy-cloudrun` and `setup-gcloud`, Terraform and `terraform-provider-google`.

- **Cloud Run:** <https://cloud.google.com/run/pricing>, <https://docs.cloud.google.com/run/docs/configuring/billing-settings>, <https://docs.cloud.google.com/run/docs/container-contract>, <https://docs.cloud.google.com/run/docs/configuring/healthchecks>, <https://docs.cloud.google.com/run/docs/tips/java>, <https://docs.cloud.google.com/run/docs/configuring/session-affinity>, <https://docs.cloud.google.com/run/docs/securing/ingress>, <https://docs.cloud.google.com/run/docs/mapping-custom-domains>, <https://docs.cloud.google.com/run/docs/configuring/connecting-vpc>, <https://docs.cloud.google.com/run/docs/configuring/vpc-direct-vpc>
- **Cloud SQL:** <https://docs.cloud.google.com/sql/docs/mysql/db-versions>, <https://cloud.google.com/sql/pricing>, <https://docs.cloud.google.com/sql/docs/mysql/editions-intro>, <https://docs.cloud.google.com/sql/docs/mysql/quotas>, <https://docs.cloud.google.com/sql/docs/mysql/connect-run>, <https://docs.cloud.google.com/sql/docs/mysql/connect-overview>, <https://docs.cloud.google.com/sql/docs/mysql/private-ip>, <https://docs.cloud.google.com/sql/docs/mysql/configure-ssl-instance>, <https://docs.cloud.google.com/sql/docs/mysql/iam-authentication>, <https://docs.cloud.google.com/sql/docs/mysql/backup-recovery/backups>, <https://docs.cloud.google.com/sql/docs/mysql/backup-recovery/configure-pitr>, <https://docs.cloud.google.com/sql/docs/mysql/maintenance>, <https://docs.cloud.google.com/sql/docs/mysql/high-availability>; the connector: <https://github.com/GoogleCloudPlatform/cloud-sql-jdbc-socket-factory/blob/main/docs/jdbc.md>
- **Networking and security:** <https://cloud.google.com/vpc/network-pricing>, <https://docs.cloud.google.com/load-balancing/docs/negs/serverless-neg-concepts>, <https://cloud.google.com/armor/pricing>, <https://cloud.google.com/cdn/pricing>, <https://cloud.google.com/certificate-manager/pricing>, <https://cloud.google.com/dns/pricing>
- **Identity and delivery:** <https://docs.cloud.google.com/iam/docs/workload-identity-federation-with-deployment-pipelines>, <https://cloud.google.com/secret-manager/pricing>, <https://cloud.google.com/artifact-registry/pricing>, <https://cloud.google.com/binary-authorization/pricing>
- **Logging and free tiers:** <https://docs.cloud.google.com/logging/docs/structured-logging>, <https://docs.cloud.google.com/error-reporting/docs/formatting-error-messages>, <https://cloud.google.com/stackdriver/pricing>, <https://docs.cloud.google.com/free/docs/free-cloud-features>
