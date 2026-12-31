# Plan: running the blog on Google Cloud

*Written on 2026-12-14, after phases 0–8 of `doc/plan.md` were merged into `main`. It is based on two reports: a review of the code for cloud readiness, which read the code without running it, and research of Google Cloud's documentation and price pages, read on 2026-12-14.*

*The owner decided the open questions the same day (section 2): billing through the owner's account in Poland, the Warsaw region, a load balancer at `blog.crutches.cloud`, a hand-written session store, and every optional extra except a highly available database.*

*The container image of appendix A, now the repository's `Dockerfile` (phase B item 11), was built and run here, and the OpenTofu configuration in appendix B passed `tofu validate`. Phase B was finished on 2026-12-14. Facts marked **[unverified]** could not be confirmed from a current source and are to be checked in the phase named.*

## 1. Goal and constraints

**The goal:** the finished blog runs on Google Cloud at `https://blog.crutches.cloud/`, with staging and production environments, deployed from GitHub. It should be cheap enough for a personal project, yet realistic enough to learn a production setup from:
- infrastructure as code;
- private networking;
- managed secrets;
- a web application firewall and a CDN;
- signed images;
- deploys without downtime;
- logs, alerts and backups.

The project's rules still apply:
- **Hand-written code stays.** The connection pool, the mapper and the composition root are kept. The cloud adds no framework and no new runtime library. What it needs in code, the session store, the migration runner and the database token, is written by hand.
- **Tests and docs stay current.** Every change keeps `./mvnw clean verify` and `-Pit` passing, and CLAUDE.md and the documents are updated in the same change.
- **Commits** use Conventional Commits.
- **No production data exists yet,** so the first deploy starts from an empty database.

## 2. Decisions

| # | Question | Decision | Why |
|---|---|---|---|
| C1 | Billing | **The owner's Google Cloud billing account in Poland** (owner, 2026-12-14) | The account exists, so nothing blocks the plan. |
| C2 | Region | **Warsaw, `europe-central2`** (owner) | Closest to the readers. It costs about 20–40 % more than Belgium. |
| C3 | Compute | **Cloud Run**, gen2, 1 vCPU / 1 GiB, request-based billing, startup CPU boost | Runs the Tomcat image as it is, needs no servers to patch, and costs nothing when idle. GKE Autopilot and Compute Engine cost more and need more upkeep for one container. |
| C4 | Database | **Cloud SQL for MySQL 8.4, Enterprise edition, `db-f1-micro`, zonal, no high availability** (owner). 10 GB SSD, automatic backups, 7-day point-in-time recovery | Same version as `compose.yaml` (8.4.13), and $9.20 a month in Warsaw. Shared-core tiers have **no SLA**. **Trap:** for 8.4, gcloud and the API default to *Enterprise Plus*, so set the edition explicitly. |
| C5 | Database connection | **Private Service Connect** (owner: the optional extra): an endpoint at `10.10.1.2` inside the VPC, and the instance's DNS name in a private zone. Direct JDBC from the hand-written pool over Direct VPC egress, **TLS required** (`ENCRYPTED_ONLY`), and `sslMode=VERIFY_IDENTITY` against the instance's CA and DNS name | Google recommends PSC over private services access. It checks the server's name as well as its CA, and needs no peering. It costs $7.30 a month per endpoint. It needs no library and no sidecar: the Cloud SQL Java connector would pull in Guava, gRPC, google-auth and protobuf. |
| C6 | Front door | **Global external Application Load Balancer** (owner) at **`blog.crutches.cloud`**: serverless NEG, Google-managed certificate, IPv4 and IPv6, a redirect from HTTP to HTTPS. Cloud Run accepts traffic only from it (`internal-and-cloud-load-balancing`), and its `run.app` address is off | Cloud Run's own domain mapping is a preview and is not offered in Warsaw. The load balancer carries Cloud Armor and Cloud CDN. |
| C7 | DNS | **Hostinger keeps the zone `crutches.cloud`**. It delegates only `blog` to a Cloud DNS zone `blog.crutches.cloud` with four NS records, and OpenTofu manages that zone | The domain's other records, such as mail, stay untouched at Hostinger. The blog's records, including the certificate's DNS authorization, are in code. Cloud DNS costs $0.20 a month per zone. |
| C8 | Sessions | **A hand-written session store in MySQL** (owner), built in phase B, part 1. Every instance sees every session, so Cloud Run needs no session affinity | Members stay logged in across deploys, scaling and instance replacement, and a form sent during a deploy keeps its CSRF token. Anonymous readers still get no cookie and cause no session query. |
| C9 | Schema changes | **Hand-written, numbered migrations** with a `schema_version` table and a small runner. It runs as a **Cloud Run job** before the new revision gets traffic, and signs in to MySQL with **IAM database authentication**: a token from the metadata server, no password (owner: the optional extra) | `create.sql` drops the database, so it must never run against Cloud SQL, and a tool like Flyway would be a new dependency. The job opens one connection per run, so the token's one-hour life is not a problem. The app's pool keeps its password, which lives in Secret Manager. |
| C10 | Logs | **JSON lines on stdout** in Cloud Logging's format, written with Log4j's own `PatternLayout` (`%enc{…}{JSON}`), chosen when `K_SERVICE` is set. Local runs keep the readable file log | No new library is needed, Error Reporting groups the stack traces, and a file inside a Cloud Run container is lost. |
| C11 | Infrastructure as code | **OpenTofu 1.13.11** (owner, 2026-12-14) with google provider **8.12.0** from the OpenTofu registry. The state is kept in a GCS bucket with versioning and **encrypted by OpenTofu itself** with a Cloud KMS key (`encryption` block, key provider `gcp_kms`) | OpenTofu is the open-source (MPL 2.0) fork of Terraform, and its HCL and providers are the same. Changes are reviewed in pull requests, and `tofu plan` shows each one before it happens. State encryption is OpenTofu's own feature: the state holds the generated database passwords, so it is encrypted on top of the bucket's encryption. 1.13.11 was released on 2026-11-30, two weeks old, as the CI rule asks. |
| C12 | Delivery | **GitHub Actions**. `ci.yml` stays, and a new `deploy.yml` signs in through **Workload Identity Federation** (no JSON keys), pushes to **Artifact Registry**, **signs an attestation** for the image and deploys it by digest | One pipeline, where CI already runs. |
| C13 | Image policy | **Binary Authorization** (owner: the optional extra): staging and production accept only images from the project's registry that carry the CI attestation | Free for Cloud Run. Nothing built by hand or pulled from elsewhere can run. |
| C14 | Web application firewall | **Cloud Armor** (owner: the optional extra): preconfigured WAF rules for SQL injection and XSS, a rate-based ban on log-in, sign-up and comment POSTs, and a per-IP throttle | The app has no log-in throttling of its own. About $10 a month. |
| C15 | Static files | **Cloud CDN** (owner: the optional extra) for `/css`, `/js` and `/fonts`, with cache mode `USE_ORIGIN_HEADERS`. Tomcat's built-in `ExpiresFilter` sends `Cache-Control` for those paths only | HTML is never cached, because pages vary by `?lang` and by the logged-in member. Costs cents at this traffic. |
| C16 | Projects | Three: **`blog-ops`** (OpenTofu state and its key, Artifact Registry, Workload Identity, attestor key), **`blog-staging`** and **`blog-prod`** | Staging cannot touch production, and each environment's bill is visible. The real project IDs carry a generated suffix (`blog-ops-518810`, `blog-staging-518810`, `blog-prod-518810`; `doc/cloud-runbook.md`, section 0); this plan uses the short names. |

**Not chosen:**
- **A highly available database** (owner).
- **A dedicated-core database,** which has an SLA; it remains the step up if `db-f1-micro` is too small.
- **IAM authentication for the app's pool,** which would need a `ConnectionFactory` that renews the token every hour; it remains a later exercise.

## 3. Architecture

The diagram shows production. Staging is the same without the load balancer, Cloud Armor and the CDN.

```mermaid
flowchart LR
  reader(["Readers and members"])
  dev(["Owner"])
  hostinger["Hostinger DNS: crutches.cloud, NS records for blog"]

  subgraph github["GitHub: lison-cloud/Blog"]
    ci["ci.yml: unit and integration tests"]
    deploy["deploy.yml: build, sign, push, migrate, deploy"]
  end

  subgraph ops["Project blog-ops"]
    ar[("Artifact Registry: blog images")]
    wif["Workload Identity Federation"]
    kms["Cloud KMS: attestor key, state key"]
    tfstate[("GCS: OpenTofu state, encrypted")]
  end

  subgraph prod["Project blog-prod, europe-central2"]
    dns["Cloud DNS: blog.crutches.cloud"]
    armor["Cloud Armor policy"]
    lb["External Application Load Balancer: certificate, IPv4 and IPv6"]
    cdn["Cloud CDN: css, js, fonts"]
    binauthz["Binary Authorization"]
    run["Cloud Run service blog: Tomcat 11, ROOT.war"]
    job["Cloud Run job blog-migrate"]
    sql[("Cloud SQL MySQL 8.4: blog data and http_session")]
    sm["Secret Manager: app DB password, server CA"]
    obs["Cloud Logging, Error Reporting, Monitoring"]
  end

  reader -->|DNS lookup| hostinger --> dns
  reader -->|HTTPS| lb
  armor -.- lb
  cdn -.- lb
  lb -->|serverless NEG| run
  run -->|"JDBC over TLS, PSC endpoint"| sql
  job -->|"DDL over TLS, IAM token"| sql
  run -.->|"secrets at start"| sm
  run -.->|"stdout JSON"| obs
  binauthz -.->|"checks the image"| run
  binauthz -.-> job
  dev -->|"push, pull request"| ci --> deploy
  deploy -->|OIDC token| wif
  deploy -->|"sign with"| kms
  deploy -->|"image by digest"| ar
  ar --> run
  ar --> job
  dev -.->|"tofu plan and apply"| tfstate
```

**What runs where:**
- **The image:** the WAR runs as `ROOT.war`, so the blog is at `https://blog.crutches.cloud/`, where crawlers look for `robots.txt`. The image is `tomcat:11.0.29-jre17-temurin`, pinned by digest, and runs as a non-root user.
- **Configuration:** Cloud Run passes `BLOG_DB_URL`, `BLOG_DB_USERNAME` and `BLOG_DB_PASSWORD` to the app; the password comes from Secret Manager, and the server CA's trust store is mounted as a file. The URL names the instance's DNS name (`<id>.europe-central2.sql.goog`), which the private zone resolves to the PSC endpoint.
- **Instances:** production runs at least 1 and at most 2, with concurrency 80 and no session affinity; staging scales from 0.
- **Connections:** at most 2 instances × `maxConnections` 10, plus 1 for the migration job and 2 for an administrator, is 23 connections. Google's documentation publishes no figure per tier ("The amount of available memory determines the connection limits for the instance", <https://docs.cloud.google.com/sql/docs/mysql/quotas>, read 2026-12-14); the 250 often quoted for `db-f1-micro` is not on its current pages **[unverified]**, so read the limit in phase C with `SHOW VARIABLES LIKE 'max_connections'`. The pool size is the service's `BLOG_DB_MAX_CONNECTIONS`; CLAUDE.md and README ("Environment variables") state the rule.
- **Probes:** the startup probe is `GET /health/ready`, which borrows a connection, so a revision that cannot reach the database never gets traffic. The liveness probe is `GET /health/live`, which skips the database, so an outage does not restart instances; the app shows its 500 page and recovers by itself.
  - **Settings (from the measurements of phase B part 5):** `/health/ready` takes milliseconds when the database answers or refuses the connection, but when the server accepts connections and does not answer (or the network drops packets) it lasts as long as the pool does: up to `validationTimeoutSeconds` (2 s) for each idle connection it checks, then the new connection's `connectTimeout` (5 s) or, once connected, the handshake's `socketTimeout` (10 s; with TLS, the driver's close can wait once more, `doc/review.md` C6). Measured with a paused MySQL container: 14 s for the first probe (two idle connections), 10 s for the next ones. A probe that times out counts as a failure, which is the right answer, so the timeout need not cover that case; it only must cover a healthy check with the first TLS connection of a cold instance.
  - **Startup probe:** `httpGet.path: /health/ready`, `periodSeconds: 5`, `timeoutSeconds: 5` (Cloud Run requires timeout ≤ period), `failureThreshold: 24`, so a revision gets 2 minutes for Tomcat's start and the first connection before it is given up. A timed-out probe leaves its request thread waiting in the pool for up to 14–20 s; with one probe every 5 s that is at most four threads, far below Tomcat's 200.
  - **Liveness probe:** `httpGet.path: /health/live`, `periodSeconds: 10`, `timeoutSeconds: 1`, `failureThreshold: 3` (it answers in about a millisecond and never waits for the database).
  - **Uptime check** (phase D, through the load balancer): `/health/ready`, timeout 10 s, period 1 minute. It goes through Cloud Armor and the CDN, which must not cache it (`Cache-Control: no-store`).
- **Shutdown:** Cloud Run sends SIGTERM and allows 10 seconds. Tomcat stops and `PersistenceListener` closes the pool. This was checked with the image here: `docker stop` finished in under a second and the log shows "Connection pool closed". With sessions in MySQL, nothing is lost when an instance stops.

### A request of a logged-in member

```mermaid
sequenceDiagram
  autonumber
  participant B as Browser
  participant LB as Load balancer and Cloud Armor
  participant CR as Cloud Run (Tomcat)
  participant DB as Cloud SQL
  B->>LB: POST https://blog.crutches.cloud/controller (session cookie, CSRF field)
  LB->>LB: Armor: WAF rules, rate limit on POST
  LB->>CR: HTTP, X-Forwarded-Proto https, X-Forwarded-For client
  CR->>CR: RemoteIpValve: scheme https, the client's address
  CR->>DB: session store: read the session by the hash of its cookie
  CR->>DB: AccountCheck, then the action's statements
  CR->>DB: session store: write the changed session before the redirect
  CR-->>LB: 303 to the post, security headers
  LB-->>B: HTTPS response
  Note over B,CR: An anonymous reader sends no cookie, so neither session statement runs
```

## 4. Network

The production project is shown below. Staging uses `10.20.0.0/26` and `10.20.1.0/28`, in its own project and VPC.

```mermaid
flowchart TB
  internet(["Internet"])

  subgraph google["Google front end, global"]
    fr["Forwarding rules: IPv4 and IPv6, 443 and 80 (redirect)"]
    proxy["Target HTTPS proxy: certificate for blog.crutches.cloud"]
    armor["Cloud Armor: WAF, rate limits"]
    urlmap["URL map, backend service with Cloud CDN"]
    neg["Serverless NEG, europe-central2"]
  end

  subgraph runsvc["Cloud Run"]
    svc["Service blog: ingress internal and load balancer, no run.app URL"]
    mig["Job blog-migrate"]
  end

  subgraph vpc["VPC blog-vpc"]
    egress["Subnet run-egress 10.10.0.0/26: Direct VPC egress, tag blog-run, private ranges only"]
    fw["Egress firewall: allow tcp 3306 to 10.10.1.0/28. Deny other RFC 1918"]
    psc["Subnet psc-endpoints 10.10.1.0/28: endpoint 10.10.1.2"]
    pdns["Private DNS zone europe-central2.sql.goog: instance name to 10.10.1.2"]
  end

  subgraph producer["Google-managed"]
    sql[("Cloud SQL blog: TLS only, no public IP")]
  end

  internet -->|"TCP 443 and 80"| fr --> proxy --> armor --> urlmap --> neg --> svc
  svc --> egress
  mig --> egress
  egress -.->|"name lookup"| pdns
  egress -->|"TCP 3306, TLS"| fw --> psc
  psc -->|"Private Service Connect"| sql
```

| Item | Production | Staging | Notes |
|---|---|---|---|
| VPC | `blog-vpc`, custom mode, regional routing | same, in `blog-staging` | No auto subnets, no VMs, no ingress rules |
| Cloud Run egress subnet | `10.10.0.0/26` | `10.20.0.0/26` | Direct VPC egress needs at least /26. Cloud Run reserves /28 blocks, about twice the number of instances, for up to 20 minutes after scaling in. |
| PSC endpoint subnet | `10.10.1.0/28`, endpoint `10.10.1.2` | `10.20.1.0/28`, `10.20.1.2` | A forwarding rule to the instance's service attachment, $0.01 an hour. Cloud SQL then sees the endpoint's address, not the client's. |
| Private DNS | zone `europe-central2.sql.goog.`, an A record for the instance's DNS name | same | Lets `VERIFY_IDENTITY` check the name. Check the zone's name against the PSC page in phase C **[unverified]**. |
| Egress | `private-ranges-only` | same | Only RFC 1918 traffic goes through the VPC. The app makes no other outbound call except the migration job's token request to the metadata server, which does not go through the VPC, so Cloud NAT is not needed. |
| Firewall | allow `tcp:3306` to `10.10.1.0/28`, deny other private ranges | same | By the tag `blog-run`, egress only. Rule logging is not supported for Direct VPC. |
| Public addresses | one global IPv4 and one IPv6 on the load balancer | none (reached with an ID token, e.g. `gcloud run services proxy` as a person) | Static addresses attached to forwarding rules are free. |
| Public DNS | Cloud DNS zone `blog.crutches.cloud.`: A and AAAA for the apex of the zone, the certificate's DNS authorization CNAME | none | At Hostinger: four NS records `blog` → the zone's name servers. Check that Hostinger's editor accepts NS records for a subdomain **[unverified]**; otherwise put the A, AAAA and CNAME records there directly. |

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
  GH->>GH: deploy.yml: build the image
  GH->>AR: push, record the digest
  GH->>GH: sign an attestation for the digest (Cloud KMS key)
  GH->>ST: run blog-migrate with the digest (wait)
  GH->>ST: deploy the digest with no traffic (Binary Authorization checks it)
  GH->>ST: smoke tests on the new revision, then move traffic to it
  GH-->>O: production environment waits for approval
  O->>GH: approve
  GH->>PR: run blog-migrate with the same digest (wait)
  GH->>PR: deploy the same digest with no traffic
  GH->>PR: move traffic to the new revision
  Note over PR: Rollback: traffic back to the previous revision. Sessions survive both
```

- **Signing in:**
  - Workload Identity Federation trusts only this repository, by its numeric `repository_id` and `repository_owner_id`; production also requires `ref == refs/heads/main`.
  - The workflow needs `id-token: write` and no JSON key.
  - The actions are `google-github-actions/auth` v3.0.0, `setup-gcloud` v3.0.1 and `deploy-cloudrun` v3.0.1, each pinned by SHA like the existing CI.
- **Images:**
  - Every deploy uses a digest. Binary Authorization accepts only images from `europe-central2-docker.pkg.dev/blog-ops-518810/blog` that carry the attestor `built-by-ci`, signed with a Cloud KMS key that only `blog-deployer` may use.
  - Artifact Registry keeps the last 10 tagged images and deletes untagged ones after 7 days.
- **Migrations are expand-then-contract.** The revision before a migration must still work on the new schema, so a rollback never needs a down-migration. The migration runs before the new revision is deployed (changed in phase C): the running revision must work on the new schema anyway, and on an empty database a new revision cannot pass its startup probe before `V002__grants.sql` has given `blog` its rights.

**Service accounts.** Each workload has its own account; the default compute account is never used.

| Account | Roles |
|---|---|
| `blog-run` | `secretmanager.secretAccessor` on its two secrets |
| `blog-migrate` | `cloudsql.client` and `cloudsql.instanceUser`, and is a database user of type `CLOUD_IAM_SERVICE_ACCOUNT` with DDL rights |
| `blog-deployer` (GitHub) | `run.developer` on the service and the job, `artifactregistry.writer`, `cloudkms.signerVerifier` on the attestor key, `binaryauthorization.attestorsVerifier` (to validate an attestation before storing it), `containeranalysis.notes.attacher`, `containeranalysis.occurrences.editor` in `blog-ops`, `iam.serviceAccountUser` on the two accounts above |
| `blog-tofu` | Runs `tofu plan` and `tofu apply`; used by the owner only |

## 6. Phases

Each phase ends with a "done when" that is observed, as in `doc/plan.md`.

### Phase A: accounts (owner)

1. Link the Polish billing account. Set a **budget with alerts** at 50 %, 90 % and 100 % of a monthly ceiling, for example $100, before creating anything else.
2. Create `blog-ops`, `blog-staging` and `blog-prod`. Enable in each the Compute, DNS, Service Networking, SQL Admin, Run, Secret Manager, Artifact Registry, IAM Credentials, Binary Authorization, Container Analysis and Cloud KMS APIs.
3. At Hostinger, nothing yet: the NS records come in phase D, once the Cloud DNS zone exists.

**Done when:** the budget alert emails arrive, and `gcloud projects list` shows the three projects linked to billing.

### Phase B: cloud-ready code (local, no Google Cloud needed)

Each item is a commit with tests, in this order.

1. **Session store** (C8; part 1). **Done on 2026-12-14** (7aa0dc3, 5c65af1, 36d1edf; how it works: `doc/arch.md`, "Session state").
   - A table `http_session` holds the SHA-256 of a random 32-byte cookie token (never the token itself), the session's attributes in a hand-written, typed encoding (no Java deserialization of database content), and the creation, last-access and expiry times (30 minutes idle, as now).
   - A filter wraps each request. Its `getSession` returns a session backed by the table and reads it only when the request carries the cookie, so anonymous readers still cost nothing and get no cookie.
   - It writes a changed session before a redirect can reach the browser. It rotates the id on log-in (`changeSessionId`), deletes the row on log-out, and removes expired rows without a background thread.
   - Every Tomcat instance then sees the same sessions.
   - As built: `filter.SessionFilter` (mapped to the controller, the router and every ERROR dispatch) and the `session` package; the cookie `BLOG_SESSION`; one SELECT for a request with the cookie and none without; an UPDATE with a version check when the session changed, so two requests of one session keep each other's change; a touch of the expiry at most once a minute; up to 100 expired rows deleted whenever a session is created. A store failure fails the request like a database failure.
   - Observed on 2026-12-14 with two Tomcat 11.0.29 containers (JRE 17) on one MySQL 8.4.13: logged in on one, the other showed the member, accepted a comment with a CSRF token either one had shown, and kept the language chosen on the first; a log-out on the second made the reader anonymous on both, with the language kept. No response carried `JSESSIONID`, and no anonymous reading page (feed, post, tags, about, RSS, sitemap, robots.txt, search, 404) sent a cookie on either. The browser checks passed against one of them.
2. **Proxy awareness.** **Done on 2026-12-14** (458cc56; how it works: `doc/arch.md`, "Behind a proxy").
   - `src/main/webapp/META-INF/context.xml` has `RemoteIpValve` (`X-Forwarded-For`, `X-Forwarded-Proto`, `https`) and an `Rfc6265CookieProcessor` with `sameSiteCookies="lax"`.
   - **Correction of this plan:** it named `internalProxies` `169.254.0.0/16`, `35.191.0.0/16` and `130.211.0.0/22`. The last two are the ranges of Google's health checks and front ends towards VM and NEG backends; they never reach a Cloud Run container, whose direct peer is Cloud Run's proxy in `169.254.0.0/16`. Tomcat 11.0.29's default `internalProxies` (10/8, 172.16/12, 192.168/16, 169.254/16, 100.64/10, 127/8, `::1`, `fe80::/10`, `fc00::/7`) already has it, so it is not overridden.
   - What does need trusting is the load balancer in phase D: it sends `X-Forwarded-For: <client>, <load balancer address>`, and the valve reads from the right and stops at the first address it does not trust. Its forwarding-rule addresses go into **`BLOG_TRUSTED_PROXIES`** (CIDR list, `trustedProxies="${BLOG_TRUSTED_PROXIES:-}"`, empty by default). Tomcat fills it from the environment only when started with `-Dorg.apache.tomcat.util.digester.PROPERTY_SOURCE=org.apache.tomcat.util.digester.EnvironmentPropertySource` (set in Cargo's `cargo.jvmargs`, and to be set in the image's `JAVA_OPTS`, appendix A).
   - The session store's cookie is `Secure` whenever the request is secure, `HttpOnly` and `SameSite=Lax`, the attribute written once with the cookie processor.
   - **Observed on 2026-12-14** with the WAR in `tomcat:11.0.29-jre17-temurin` on port 8081 (requests from the host arrive from the Docker gateway, a private address, so they count as an internal proxy). Before (WAR without `context.xml`), with `X-Forwarded-Proto: https`: `Sitemap: http://127.0.0.1:8081/blog/sitemap.xml`. After: without headers still `http://127.0.0.1:8081/…` and no `Secure`; with `X-Forwarded-Proto: https`, `X-Forwarded-For: 198.51.100.7` and `Host: blog.example.org`, `https://blog.example.org/blog/…` without a port in `robots.txt`, the canonical link, `og:url`, the RSS links, the sitemap and the share links, `BLOG_SESSION` with `Secure; HttpOnly; SameSite=Lax`, relative redirects after log-in and a language switch, and `198.51.100.7` in the access log (`requestAttributesEnabled="true"` on the image's `AccessLogValve`, for the test only). `X-Forwarded-For: 198.51.100.7, 34.120.0.1` gave `34.120.0.1` without the setting and `198.51.100.7` with `BLOG_TRUSTED_PROXIES=34.120.0.1/32, 2600:1901::1/128`, also with a forged address in front and with the IPv6 one. Headers sent from a peer on a Docker network with the public subnet 203.0.113.0/24 were ignored (`http://` sitemap, `203.0.113.3` logged). The variable also works as a system property (`-DBLOG_TRUSTED_PROXIES=…`), and without the property source the application still deploys (the environment variable is then not read). `cargo:run -Dblog.port=8081` gave the same `https://` sitemap. No anonymous reading page sent `Set-Cookie`. The browser checks passed against the Cargo instance.
3. **`LocaleFilter` without `latest`** **Done on 2026-12-14** (ca488a8). (owner, 2026-12-14). It stored `latest` from `getRequestURL()`, which is absolute and behind the proxy would send users to `http://` and the internal host. Instead of storing it as a path, `latest` is dropped: every language link names its page in `target`, and `latest` cost the session store an UPDATE on almost every page view. A switch goes to the safe `target`, else to the home page, as the context path plus a path inside the application. `SessionAttributes.RETIRED` reads stored sessions that still hold `latest` without it, and without a warning.
4. **Migrations.** **Done on 2026-12-14** (21bc252, c2dc337; how it works: README, "Migrations", and `doc/arch.md`, "Schema migrations").
   - **As built, a correction of this plan:** the scripts are in `src/main/resources/db/migrations`, not `src/main/sql/migrations`, because the job reads them from the WAR (`WEB-INF/classes/db/migrations`). `V001__schema.sql` holds every table (`http_session` included), index and foreign key and the `user_role` rows; `V002__grants.sql` gives `'blog'@'%'` SELECT, INSERT, UPDATE and DELETE on `blog.*`. Accounts are not made by migrations. `create.sql` keeps no DDL: it drops and recreates the empty database and creates the development accounts `blog` and `blog-migrate` (everything on `blog.*` with the grant option, the rights the IAM user gets in phase C); the development data moved to `src/main/sql/seed-dev.sql`. The Compose `db` runs `src/main/sql/docker-init.sh` on first start (create.sql, the migrations through the `mysql` client with `schema_version` rows carrying the runner's checksums, the seed), and `IntegrationDatabase.fresh()` runs the real runner before every integration test.
   - `by.bsuir.blog.migrate.Migrate`, plain JDBC (`DriverManager`), configured only by `BLOG_MIGRATE_*` environment variables: `GET_LOCK('blog-migrate', 60 s by default)` on its one connection; `schema_version` (number, description, script, SHA-256, start in UTC, duration, success) created by the runner; refusal of a changed checksum, a failed or interrupted script and a script numbered below an applied one; a warning only for an applied script the build lacks (a rollback); each script recorded as started, run statement by statement through a hand-written splitter (no `allowMultiQueries`), then marked successful. A failed script stays recorded with `sv_success = 0` and blocks later runs until a person has cleaned up and deleted its row (MySQL commits DDL at once). `MigrationChecksumsTest` keeps the checksums of V001 and V002 and fails if either changes.
   - **The first admin:** sign up, then run the job once with the argument `--promote-admin=<login>`, which sets that member's role to admin and does nothing else (`gcloud run jobs execute blog-migrate --wait --args=…`; an execution's `--args` replaces the job's arguments, so the class path and the main class are repeated before `--promote-admin=<login>`: `doc/cloud-runbook.md`, section 4, step 8). It is a runner option rather than a hand-typed `UPDATE`, so nobody needs a SQL shell on the private instance.
   - **IAM sign-in.** `BLOG_MIGRATE_AUTH=iam` fetches a token from `http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token` with `Metadata-Flavor: Google` (`java.net.http.HttpClient`, 3 s timeouts, no proxy, no redirects, three attempts), reads `access_token` with a hand-written JSON reader, and sends it as the password. **Verified here:** in Connector/J 26.10.0 (its bytecode: `NativeAuthenticationProvider.loadAuthenticationPlugins`, `MysqlClearPasswordPlugin`) the client plugin `mysql_clear_password` is in the built-in list and enabled by default, so **no connection property is needed** for the server's request to switch to it; the plugin `requiresConfidentiality()`, and the driver refuses it without TLS (observed against MySQL 8.4.13: `SSL connection required for plugin "mysql_clear_password"` with `defaultAuthenticationPlugin=mysql_clear_password&sslMode=DISABLED`, and a successful sign-in with the same plugin and `sslMode=REQUIRED`). The runner itself refuses `iam` unless the URL sets `sslMode=REQUIRED`, `VERIFY_CA` or `VERIFY_IDENTITY`. The token fetch is tested against a local `com.sun.net.httpserver` server, and the whole path ran locally against a stand-in metadata server and a MySQL account whose password was the stand-in token, over TLS. **[unverified until phase C]:** that Cloud SQL asks for `mysql_clear_password` in its authentication switch and accepts the token so; the IAM user's MySQL name (`blog-migrate`, the service account's e-mail up to `@`) and host (`%`); that the default service account token's scope (`cloud-platform`) is enough; that Cloud SQL's `root` can grant the IAM user `ALL ON blog.* WITH GRANT OPTION` (the bootstrap).
   - **The job's command** (item 11 builds the image): the image must hold the WAR unpacked, since Tomcat unpacks it only when it starts and the job does not start Tomcat; for example `RUN mkdir webapps/ROOT && cd webapps/ROOT && jar xf ../../ROOT.war` (or `unzip`) in the image, and the job runs `java -cp '/usr/local/tomcat/webapps/ROOT/WEB-INF/classes:/usr/local/tomcat/webapps/ROOT/WEB-INF/lib/*' by.bsuir.blog.migrate.Migrate` with `BLOG_MIGRATE_URL=jdbc:mysql://<instance DNS name>:3306/blog?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=UTF-8&sslMode=VERIFY_IDENTITY&trustCertificateKeyStoreUrl=…`, `BLOG_MIGRATE_USERNAME=blog-migrate`, `BLOG_MIGRATE_AUTH=iam`. Observed here: from the unpacked WAR alone (`WEB-INF/classes` and `WEB-INF/lib`) it loads no `jakarta.*` class and logs plain lines to standard output (`log4j2-migrate.xml`), writing no file.
   - **Observed on 2026-12-14:** `docker compose down -v` and `up -d --wait db` built the database (healthy within seconds; `schema_version` rows 1 and 2 with the runner's checksums), and `exec:exec@migrate` and the unpacked WAR's runner then applied nothing. The application on Cargo (port 8081) worked on it with the seed, and the browser checks passed in Chromium, Firefox and WebKit (192 page views each, 0 failures). `./mvnw clean verify` (920 unit tests) and `-Pit` (180 integration tests) pass.
5. **Health checks.** **Done on 2026-12-14** (972c9cc; how it works: CLAUDE.md, "Health checks", and README, "Health checks, security headers and caching"). `HealthServlet`:
   - `/health/live` answers 200 without the database;
   - `/health/ready` borrows and returns one connection, answering 200 or 503;
   - neither needs a session.
   - As built: `controller.HealthServlet`, mapped in `web.xml` to exactly the two paths (no router pattern covers them, and `robots.txt` disallows `/health/`), takes `health.DatabaseReadiness` from the `Application`; plain text, `Cache-Control: no-store`, no error page and no stack trace; it passes only `EncodingFilter`, `SecurityHeadersFilter` and Log4j's filter. The change to not ready is logged once at WARN (the causes' messages), the recovery at INFO.
   - **Observed on 2026-12-14** on Cargo (port 8081): with the database up, `ready` 200 in about 1 ms (12 ms for a new connection); with the `db` container stopped, `live` 200 in under 1 ms and `ready` 503 in 1–7 ms (connection refused), one WARN in the log; started again, `ready` 200 at once and one INFO. With the container paused (connections accepted, no answer), `ready` 503 after 14 s for the first probe (two idle connections checked, 2 s each, then the new connection's 10 s `socketTimeout`) and 10 s for the next ones. The probe settings in section 3 follow from this.
6. **Security headers.** **Done on 2026-12-14** (a53fd5f). A `SecurityHeadersFilter` sends:
   - HSTS, only when the request is secure;
   - `X-Content-Type-Options: nosniff`;
   - `Referrer-Policy: strict-origin-when-cross-origin`;
   - `Content-Security-Policy: default-src 'self'; img-src 'self' https:; object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'self'`. The views have no inline script or style (`ViewStructureTest`).
   - **Correction of this plan:** `img-src` has no `data:`: nothing uses it, and the Markdown renderer turns a `data:` image address into an empty one. Added: `Cross-Origin-Opener-Policy: same-origin` and `Permissions-Policy: camera=(), geolocation=(), microphone=()` (not the clipboard, which "Copy link" uses). The filter is mapped second, after `EncodingFilter`, on REQUEST and ERROR, and sets the headers before the chain runs.
   - **Observed on 2026-12-14** with curl on Cargo: the headers on a page, a 301, a 404 (an unknown post and a missing CSS file), a 405, the 500 page with the database stopped, static files, a 304, the feed, `robots.txt` and both health checks; `Strict-Transport-Security: max-age=31536000` only with `X-Forwarded-Proto: https` from localhost (an internal proxy). No anonymous response set a cookie. The browser checks, which now fail on any CSP violation, passed in Chromium, Firefox and WebKit (192 page views each, 0 failures, 0 violations, nothing leaving the machine).
7. **Static caching for the CDN** (C15). **Done on 2026-12-14** (da79b20). `Cache-Control: public, max-age=86400` for `/css/*`, `/js/*` and `/fonts/*`, and nothing for pages. A test checks both.
   - **Correction of this plan:** not Tomcat's `ExpiresFilter`, which cannot write `public` (it appends `max-age` to an existing `Cache-Control` and adds `Expires`; a `public` set in front of it would stay on a 404 page). `StaticCacheFilter` (about 40 lines) sends the header on a GET or HEAD answered 200, 206 or 304, decided when the default servlet starts the body or at the end, never on an error. `StaticCacheFilterTest` and `WebXmlTest` check it.
   - A longer `max-age` needs versioned file names: without them a reader may keep the old CSS or script for up to a day after a deploy.
   - **Observed on 2026-12-14:** `public, max-age=86400` on `main.css`, `menu.js`, a font and a 304; none on `/css/missing.css` (404), pages, redirects, the feed and `robots.txt` (which keep `LocaleFilter`'s `private, no-store, …`) or the health checks (`no-store`); no `Set-Cookie` on static files. `./mvnw clean verify` (943 unit tests) and `-Pit` (183 integration tests) pass.
8. **Logs** (C10). **Done on 2026-12-14** (5a9858b).
   - `log4j2.xml` picks a JSON console appender under `<EnvironmentArbiter propertyName="K_SERVICE">` (in `<Select>`, for the appenders and for the `by.bsuir.blog` logger, which then has no appender of its own and goes to the root's console once) and keeps the file appender otherwise.
   - **Pattern as built** (with `alwaysWriteExceptions="false"`): `{"severity":"%level{WARN=WARNING, TRACE=DEBUG, FATAL=CRITICAL}","time":"%d{yyyy-MM-dd'T'HH:mm:ss.SSS'Z'}{UTC}","message":"%enc{%m%notEmpty{%n%ex}}{JSON}","logger":"%enc{%c}{JSON}","thread":"%enc{%t}{JSON}"}%n`.
   - **Correction of the sketch:** `%enc{%m%n%ex}{JSON}` put a `\n` at the end of every message; `%enc{%m%ex}` glued the trace to the text (`failedjava.lang...`). `%notEmpty{%n%ex}` adds the line break only when there is a trace. Everything else of the sketch works with Log4j 2.26.1: the level mapping, `{UTC}`, `%enc{…}{JSON}` escaping `"`, `\` and every control character as `\n`, `\t`, `\u0001` and keeping Cyrillic and emoji as UTF-8. Log4j 2.26.1 already notices a `%ex` nested in `%enc` and appends no trace after the object even without `alwaysWriteExceptions="false"`; the attribute stays as a guard.
   - The migration runner's `log4j2-migrate.xml` writes the same JSON under `CLOUD_RUN_JOB` (a Cloud Run job sets that, not `K_SERVICE`): its lines reach Cloud Logging the same way, and a failed run's stack trace would otherwise be one entry per line.
   - `LogConfigTest` runs a writer with each file in a JVM of its own, with and without the variable (the arbiter reads the process environment, which a test cannot change), and parses every line with a strict hand-written JSON reader: the fields, Cloud Logging's severity names, the RFC 3339 time, a message with quotes, backslashes, line breaks, control characters, Cyrillic and emoji coming back unchanged, a trace with its cause inside the message; without the variable the file log is written and the console is plain.
   - **Observed on 2026-12-14** with `K_SERVICE=blog` on Cargo (port 8081): no `blog.log`; the start (`INFO`), and with the `db` container stopped a page's `ERROR` (the 109-line trace in one entry) and the readiness `WARNING`, then `INFO` again, each one line that `python3 -m json.tool` parses.
   - **Tomcat's own output stays plain text** (JULI): in Cloud Run every line of `catalina` (start, deployment, a listener's SEVERE) is a separate entry without a severity, and a stack trace Tomcat prints is split across entries; the access log (`AccessLogValve`) goes to a file in the container and is lost, which is fine since Cloud Run logs every request itself. For item 11: in the image, give JULI only a `ConsoleHandler` with `org.apache.juli.OneLineFormatter` (one line per message) and remove the `AccessLogValve` and the file handlers from `server.xml` and `logging.properties`.
9. **Database URL.** **Done on 2026-12-14** (6f83184). `ConnectionPoolFactory` refuses to start with a clear error when `BLOG_DB_URL` lacks `connectionTimeZone=UTC`, `forceConnectionTimeZoneToSession=true` or `characterEncoding=UTF-8`.
   - As built: the rule is one class, `jdbc.MysqlUrl` (plain Java), used by `ConnectionPoolFactory.checkUrl` and by the runner's `MigrateSettings`, so both refuse the same URLs: not `jdbc:mysql://`, no database, a parameter given twice, a malformed percent-encoding, a missing or different required value (names and values compared without case). The message names the parameters and `BLOG_DB_URL` (or `url in db.properties`), never a value.
   - A refusal stops the deployment: `PersistenceListener` logs it at FATAL and throws; Tomcat logs "Exception sending context initialized event to listener", "One or more listeners failed to start" and "Context [/blog] startup failed due to previous errors" and leaves the application stopped (every address 404, the health checks too) while Tomcat runs on, so in Cloud Run the startup probe fails and the revision gets no traffic.
   - **Observed on 2026-12-14** with `BLOG_DB_URL='jdbc:mysql://localhost:3306/blog?characterEncoding=UTF-8&password=…'` and `K_SERVICE=blog`: one `CRITICAL` JSON entry "Refusing the database URL: BLOG_DB_URL must set connectionTimeZone=UTC; BLOG_DB_URL must set forceConnectionTimeZoneToSession=true …" with the trace, Tomcat's three SEVERE lines, `/blog/` and `/blog/health/live` 404, and the password in no line.
10. **Category cache.** **Done on 2026-12-14** (472bac9). `CategoryServiceImpl`'s cache gets a TTL of 60 seconds from the injected `Clock`, so a change on one instance reaches the other.
    - As built: `CategoryServiceImpl.CACHE_TTL`; the age counts from before the query (so a list never outlives what it shows by more than a minute), the version number still keeps a list loaded during a local change from being used after it, and a clock set back makes the list stale. `CompositionRoot` passes `Clock.systemUTC()`; the tests a `MovingClock`.
    - `./mvnw clean verify -Pit`: 966 unit and 183 integration tests pass.
    - **Browser checks for items 8–12 were skipped** by the owner's decision, since these items change no page (still to do: phase B's "Done when"). A run started on a fresh database was stopped while WebKit was in progress; by then Chromium and Firefox had finished (192 page views each, 0 failures). This is not a full pass.
11. **Container image.** **Done on 2026-12-14** (0abbf30, 6555d4f, 5ff0663; how it works: CLAUDE.md, "The container image" and "The Compose profile `app`", README, "Container image").
    - `Dockerfile` and `.dockerignore` (appendix A now points to them). **Corrections of the appendix:** both base images pinned by index digest (`eclipse-temurin:17.0.21.1_2-jdk`, `tomcat:11.0.29-jre17-temurin`, both of 2026-12-02); no `# syntax=` line (it would pull an unpinned frontend image; the built-in frontend handles the heredoc); the WAR unpacked into `webapps/ROOT` at build time (the root context, and the runner's class path) with `unpackWARs` and `autoDeploy` off; besides the shutdown port, the `AccessLogValve` removed, an `ErrorReportValve` with `showReport` and `showServerInfo` false, and `logging.properties` replaced by a console-only `OneLineFormatter` one (the image's routed `[localhost]`, where a listener's failure is logged, to a file only); each `server.xml` edit checked in the same `RUN`, so a changed base image fails the build; uid and gid 10001 owning only `logs`, `temp` and `work` (the appendix's `useradd` gave the group another id), and `conf/Catalina/localhost` made in advance, so a read-only root file system works without a warning; `JAVA_OPTS` with `MaxRAMPercentage=70` (not 75: about 300 MiB stay for metaspace, threads and Cloud Run's in-memory `temp` and `work`) and `UseSerialGC`; `.dockerignore` as an allow-list (`mvnw`, `pom.xml`, `.mvn/`, `src/main/`).
    - `compose.yaml`, profile `app`: `migrate` (the runner from the image as `blog-migrate`, `service_completed_successfully` before the instances), `app1` and `app2` (1 CPU, 1 GiB, read-only with tmpfs, `K_SERVICE` set, no published port) and `proxy`, nginx 1.30.9 (pinned by digest; released 2026-12-09) on `127.0.0.1:8081` with `docker/proxy.conf`: round robin, no stickiness, `$upstream_addr` in its log. **Found while testing:** without `zone` in the `upstream` block each nginx worker rotated on its own, and four requests of one client all reached app1; with it they alternate. And `X-Forwarded-Proto: http` made `RemoteIpValve` set the port to its `httpServerPort` (80), so `robots.txt` said `http://127.0.0.1/sitemap.xml` without the 8081; the proxy therefore removes the header (it terminates no TLS) and replaces `X-Forwarded-For` with the client's address (appending would let a client choose it, since the proxy is trusted).
    - `ci.yml`: a job `image` (plain `docker build`, no new action, nothing pushed) that starts the image read-only without a database and expects `/health/live` 200, `/health/ready` 503, uid 10001 and the runner's refusal of missing settings (exit 1). actionlint 1.7.12 (with shellcheck) passes; the job's commands were run locally (on another port).
    - **Measured on 2026-12-14:** image 487 MB; `/health/live` 0.9 s after `docker run` without a database; with the database, `/health/ready` 200 2.4–2.6 s after `docker start` (three runs; Tomcat's "Server startup in [1300] milliseconds"); the first page afterwards 1.9 s (JSP compilation into `work`), the next 0.03 s; at idle 159–172 MiB per instance (`docker stats`, limit 1 GiB), nginx 13 MiB; `docker stop` 0.2 s, closing the pool. Precompiling the JSPs at build time would remove the first-page delay; not done (Cloud Run's startup CPU boost helps, and the startup probe waits for `/health/ready` only).
    - **Observed:** Tomcat's 400 page for `GET /%zz` is the status alone (no version, no message); the Tomcat log is one line per record, and the application's JSON lines under `K_SERVICE`.
12. **Docs.** **Done on 2026-12-14** (8a7eaf7). CLAUDE.md and the README describe the image, the Compose profile and its ports, the environment variables in one table (README; the runner's own table merged into it), and the pool × instances rule with Google's source; the session store, the migrations rule, the health checks and the headers were already described and are not repeated. `doc/arch.md` (§6, "Deployment"), `doc/stack.md` (§2.7, §3.0) and `doc/review.md` ("Changed by cloud phase B": B7 fixed in full, A6 and H3 completed by the image) follow.

**Done when** (checked on 2026-12-14 with the Compose profile `app`, images built from 5ff0663):
- [x] both test suites pass: `./mvnw clean verify -Pit` (JDK 25.0.5.1), 966 unit and 183 integration tests, no failure.
- [ ] **the browser checks: not run.** The owner decided to skip them for items 8–12 (none of them changes a page; item 10's partial run is in its note). **Still to do:** run them once before phase C (against Cargo, since `checks.js` compares a few addresses with `/blog`), or against staging in phase C.
- [x] a session made on one Tomcat is used on another. Through the proxy, with app2 stopped, `writer` logged in and opened a post (cookie and CSRF token from app1, 172.18.0.3 in the proxy's log); app2 started, app1 stopped, the comment sent with the same cookie and token was answered 302 by app2 (172.18.0.4) and stored (`pc_id` 8, approved, by user 2), and the post page, from app2, showed it and the member. With both running, four consecutive requests (log-in form, log-in, post page, comment) alternated app1, app2, app1, app2 and worked.
- [x] `curl -H 'X-Forwarded-Proto: https'` from a trusted peer (app1 to app2, with `Host: blog.example.org`): `Sitemap: https://blog.example.org/sitemap.xml`, canonical link and `og:url` `https://blog.example.org/post/228603`, `Set-Cookie: BLOG_SESSION=…; Path=/; Secure; HttpOnly; SameSite=Lax`, and CSP, `X-Content-Type-Options`, `Referrer-Policy`, `Cross-Origin-Opener-Policy`, `Permissions-Policy` and `Strict-Transport-Security: max-age=31536000`. Through the proxy, a client's own `X-Forwarded-Proto: https` is dropped (`http://127.0.0.1:8081/sitemap.xml`, no HSTS).
- [x] the migration runner, run from the image against a throwaway MySQL 8.4.13 on which only `create.sql` had run (0 tables), applied V001 (15 statements) and V002 and exited 0 (13 tables, `schema_version` 1 and 2 successful); the second run said "The schema is up to date: nothing to apply", exit 0. With `CLOUD_RUN_JOB` set its lines are JSON. On the Compose `db` the `migrate` service applied nothing.

### Phase C: foundation and staging

1. **`blog-ops`**, the only part created by hand (`gcloud`, in the runbook), because the state needs a place to live first:
   - the state bucket and the Cloud KMS key that encrypts the state;
   - Artifact Registry with cleanup rules;
   - Workload Identity for GitHub;
   - a Cloud KMS key ring and an asymmetric signing key for the attestor `built-by-ci`.
2. **`blog-staging`, with OpenTofu:**
   - the VPC, the subnets, the PSC endpoint, the private DNS zone and the firewall (appendix B);
   - Cloud SQL (`db-f1-micro`, zonal, maintenance week 1 so staging gets updates first);
   - the database `blog` (`utf8mb4_unicode_ci`);
   - the users: `blog`, with a generated password in Secret Manager, and the IAM user for `blog-migrate`;
   - the server CA as a PKCS#12 trust store in Secret Manager;
   - the service accounts;
   - the Binary Authorization policy, which requires the attestation;
   - the Cloud Run service (min 0, max 2, ingress `all` without public access) and the job `blog-migrate`.
3. **Bootstrap, once:** `root`, a `google_sql_user` with a password OpenTofu puts in Secret Manager that exists only while `db_root_user = true` (Cloud SQL for MySQL 8.4 makes no `root` from the instance's `root_password`; found in phase C), grants the IAM user `blog-migrate` `ALL PRIVILEGES ON blog.* WITH GRANT OPTION` (as `create.sql` does locally); `blog`'s four rights come from `V002__grants.sql` when the job first runs, so the bootstrap does not grant them. Then `root` is deleted (`db_root_user = false`) and its password secret version disabled (done on staging on 2026-12-27, `doc/cloud-runbook.md`, section 3.2).
4. **`deploy.yml`:** the staging half of section 5, with smoke tests (`/health/ready`, `/`, `/robots.txt`, `/sitemap.xml`, `/feed.xml`) at the new revision's tag address with an ID token (first planned through `gcloud run services proxy`, which sends an access token with federated credentials, and Cloud Run refuses it).
5. **Checks:**
   - the browser checks against staging;
   - `max_connections`;
   - `db-f1-micro`'s memory under the migration and the checks; move to `db-g1-small` ($30.66 a month) if MySQL runs short of 0.6 GB.

**Done when:**
- a merge to `main` deploys staging without a hand on it;
- an image built on a laptop is refused by Binary Authorization;
- the migration job signs in with its token, and a second run applies nothing;
- a member stays logged in across a deploy;
- a restore to a point in time 10 minutes earlier, into a new instance, shows the data of then;
- no service account key exists in any project.

**Done on 2026-12-31**, every item above (`doc/cloud-runbook.md`, section 3.3). Not done: the browser checks against staging (skipped by the owner); the OpenTofu service account (`blog-tofu`, runbook section 2.4) was created on 2026-12-31.

### Phase D: production

**As written on 2026-12-31** (not applied yet): `infra/production` and the module's `edge.tf` and `monitoring.tf` (`infra/README.md`), `deploy.yml`'s job `production`, and the procedure in `doc/cloud-runbook.md`, section 4. Differences from the list below:
- The service has `invoker_iam_disabled` (readers need no IAM; ingress admits only the load balancer) rather than an `allUsers` invoker binding.
- Production gets no smoke tests on a tagged revision before traffic: without a `run.app` address a tag's address does not answer, and staging has tested the same digest. Its job moves the traffic, checks five addresses through the load balancer, and moves the traffic back to the previous revision if a check fails.
- Monitoring is created with the service (once `image` is set), so nothing alerts while the environment is being built; the alert address is given at apply time (`TF_VAR_alert_email`), since the repository is public.
- The memory alert watches `database/memory/components` (Free below 10 %), because `memory/utilization` reads 1.0 on `db-f1-micro` (phase C).

1. **`blog-prod` with the same OpenTofu configuration** (maintenance week 5, deletion protection on, min 1 instance), plus:
   - **the load balancer:** serverless NEG, backend service with Cloud CDN (`USE_ORIGIN_HEADERS`), URL map, target HTTPS proxy, a Certificate Manager certificate for `blog.crutches.cloud` with DNS authorization, IPv4 and IPv6 forwarding rules, and an HTTP → HTTPS redirect;
   - **Cloud Armor**, on the backend service:
     - preconfigured `sqli` and `xss` rules in preview mode for a week, then enforced;
     - `rate_based_ban` for `POST` to `/controller` (log-in, sign-up, comments): for example 20 per minute per IP, banned for 10 minutes;
     - a `throttle` of 300 requests per minute per IP on everything else;
   - **the Cloud DNS zone `blog.crutches.cloud`** with A, AAAA and the certificate's CNAME;
   - Cloud Run ingress `internal-and-cloud-load-balancing`, no default URL;
   - **`BLOG_TRUSTED_PROXIES`** on the Cloud Run service: the load balancer's IPv4 and IPv6 forwarding-rule addresses as `/32` and `/128` (phase B part 2). Then check once what arrives: the `X-Forwarded-For` the container sees **[unverified: `<client>, <load balancer address>`, Cloud Run's proxy adding nothing]**, and that the client's address, not the load balancer's, is what Tomcat takes.
2. **At Hostinger:** the four NS records for `blog`. Then wait until `dig NS blog.crutches.cloud` shows Google's servers and the certificate is `ACTIVE`.
3. **The production job of `deploy.yml`:** a GitHub Environment `production` with the owner as required reviewer.
4. **First deploy:**
   - an empty schema through the migration job;
   - the owner signs up and is promoted to admin by the migration job with `--promote-admin=<login>`;
   - the categories are created in the admin area.
5. **Monitoring:**
   - an uptime check on `https://blog.crutches.cloud/health/ready` from three regions;
   - alerts on 5xx above 1 % for 5 minutes, Cloud SQL CPU or memory above 90 % and disk above 80 %, and Cloud Armor bans above a threshold;
   - Error Reporting notifications;
   - a log-based metric for `ERROR` lines.

**Done when:**
- `https://blog.crutches.cloud/` serves the blog over IPv4 and IPv6 with a valid certificate, and `http://` redirects;
- the `run.app` address no longer answers;
- canonical, RSS, sitemap and share links are `https://blog.crutches.cloud/…`;
- `/css/main.css` comes from the CDN on the second request (a `cache_hit` in the load balancer's log, and an `Age` header) while pages never do;
- 30 quick failed log-ins from one address get a 403 from Cloud Armor;
- a deploy and a rollback each take under a minute with no failed requests, and members stay logged in;
- the uptime check is green and a test alert arrives;
- the other records of `crutches.cloud` at Hostinger are unchanged.

### Phase E: operating

- **A runbook in `doc/cloud-runbook.md`:**
  - deploy and roll back;
  - run a migration by hand;
  - restore a backup and to a point in time;
  - rotate the app's database password: a new secret version, a new revision, then the old version destroyed;
  - rotate the attestor key;
  - promote the first admin (the migration job with `--promote-admin=<login>`; later ones in the admin area);
  - read logs and Cloud Armor decisions;
  - change limits;
  - clear all sessions: `DELETE FROM http_session`.
- **Cost review** after the first full month, against section 7. Staging's Cloud SQL can be stopped when it is not in use (`activation-policy NEVER`).
- **Updates:** the Tomcat image digest, OpenTofu and the provider, and the actions' SHAs, monthly, each a release at least two weeks old.

## 7. Costs

Warsaw prices read on 2026-12-14, in USD per month, at about 3,000 page views a day.

| Item | Production | Staging |
|---|---|---|
| Cloud Run (production min 1; staging min 0, within the free tier) | ≈ 13–18 | ≈ 0–1 |
| Cloud SQL `db-f1-micro` + 10 GB SSD + backups | ≈ 11.3 | ≈ 11.3 (≈ 2.1 while stopped) |
| PSC endpoint | 7.30 | 7.30 |
| Load balancer forwarding rules + data | ≈ 18.4 | — |
| Cloud Armor Standard: policy, about 4 rules, requests | ≈ 9.3 | — |
| Cloud CDN, egress about 10 GiB | ≈ 1.2 | — |
| Cloud DNS zones: public, and private for PSC | ≈ 0.45 | ≈ 0.2 |
| Cloud KMS: signing key and state key (in `blog-ops`) | ≈ 0.2 | |
| Artifact Registry, Secret Manager, Logging, Binary Authorization, Certificate Manager | ≈ 0 (free tiers) | ≈ 0 |
| **Total** | **≈ 61–66** | **≈ 19**, or **≈ 10** with its database stopped |

So the whole setup costs **about $70–85 a month**. New accounts get $300 of credit. The budget in phase A should be about $100.

## 8. Risks and open points

- **`db-f1-micro` has 0.6 GB** for MySQL 8.4 and no SLA. Phase C measures it, and `db-g1-small` is the step up.
- **The session store adds statements:**
  - one SELECT on every request that carries the cookie;
  - a write when the session changes, or when its expiry must move forward.
  
  The integration tests count them, like the other per-page rules (`SessionFilterIT`). Two parallel requests of one member do not overwrite each other's change: the write checks the row's version, and the request that lost reads the newer row, replays its own changes and writes again. Until phase B part 3, `LocaleFilter`'s `latest` changed on most page views of a session holder, so such a view usually cost that UPDATE too; part 3 dropped `latest` (the language links name their page anyway), so a member's page view now costs the session's SELECT and the account's, and an UPDATE only when something changed or once a minute for the expiry.
- **Schema changes become a discipline.** Since phase B part 4 a change is a new `Vnnn` script, never an edit of an applied one (`MigrationChecksumsTest`), and expand-then-contract must be kept, because a rollback runs old code on the new schema. A script that fails half-way leaves part of its DDL behind and blocks the job until a person has cleaned up.
- **Cloud Armor's rate limits** must leave room for a writer saving drafts; start in preview mode and read the logs before enforcing.
- **Facts to recheck when building:**
  - the private DNS zone's name for PSC;
  - Cloud SQL's IAM sign-in with Connector/J's built-in `mysql_clear_password` (the driver's side is verified, phase B part 4), the IAM user's name and host, and the bootstrap's `WITH GRANT OPTION`;
  - Hostinger and NS records for a subdomain;
  - the Cloud Run free tier against an always-on instance;
  - `max_connections` of `db-f1-micro` (Google publishes no figure; read it on the instance) against the pool × instances rule;
  - how Cloud Logging rates Tomcat's plain lines, which JULI's `ConsoleHandler` writes to standard error;
  - the browser checks, skipped for phase B items 8–12.

## Appendix A: container image (built and run here)

The image is the repository's `Dockerfile` since phase B item 11, which explains each choice in its comments; `.dockerignore` lets only `mvnw`, `pom.xml`, `.mvn/` and `src/main/` into the build. The first draft here was written by the local model and corrected (`.mvn` copied wrongly, a made-up digest, no switch to the non-root user); item 11 then corrected it further (its list of corrections). In short:

- build: `eclipse-temurin:17.0.21.1_2-jdk@sha256:1d0ac6d9…`, `unzip` for the wrapper, `dependency:go-offline` in its own layer, then `package` without tests and `jar xf` of the WAR;
- run: `tomcat:11.0.29-jre17-temurin@sha256:06c71d68…`, four checked `server.xml` edits (shutdown port `-1`; `unpackWARs` and `autoDeploy` off; no `AccessLogValve`; an `ErrorReportValve` without report or server info), a console-only `logging.properties`, the default webapps removed, the WAR unpacked into `webapps/ROOT`, user 10001 owning `logs`, `temp` and `work`;
- `JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError -Dfile.encoding=UTF-8 -Dorg.apache.tomcat.util.digester.PROPERTY_SOURCE=org.apache.tomcat.util.digester.EnvironmentPropertySource"`, port 8080, `CMD ["catalina.sh", "run"]`;
- the Cloud Run job's command: `java -cp '/usr/local/tomcat/webapps/ROOT/WEB-INF/classes:/usr/local/tomcat/webapps/ROOT/WEB-INF/lib/*' by.bsuir.blog.migrate.Migrate`.

## Appendix B: network and database in OpenTofu (validated here)

The local model drafted this configuration, and it was corrected:
- both firewall rules lacked `direction = "EGRESS"`, and the allow rule had no destination;
- the disk settings were in a block the provider does not have;
- the user had the wrong name;
- firewall logging was turned on, which Direct VPC does not support.

It was then switched from private services access to Private Service Connect. `tofu validate` passes with OpenTofu 1.13.11 and google provider 8.12.0 from the OpenTofu registry (signed, key `0C0AF313E5FD9F80`), and `tofu fmt` changes nothing. It has not been applied.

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

# Private Service Connect: Cloud SQL is reached through an endpoint address inside this VPC.
resource "google_compute_subnetwork" "psc" {
  name                     = "psc-endpoints"
  ip_cidr_range            = "10.10.1.0/28"
  region                   = var.region
  network                  = google_compute_network.blog.id
  private_ip_google_access = true
}

resource "google_compute_address" "sql_psc" {
  name         = "sql-psc"
  region       = var.region
  address_type = "INTERNAL"
  subnetwork   = google_compute_subnetwork.psc.id
  address      = "10.10.1.2"
}

resource "google_compute_forwarding_rule" "sql_psc" {
  name                  = "sql-psc"
  region                = var.region
  network               = google_compute_network.blog.id
  ip_address            = google_compute_address.sql_psc.id
  load_balancing_scheme = "" # a PSC endpoint, not a load balancer
  target                = google_sql_database_instance.blog.psc_service_attachment_link
}

# The instance's DNS name resolves to the endpoint, so the driver can verify the certificate's name.
resource "google_dns_managed_zone" "sql" {
  name       = "sql-psc"
  dns_name   = "${var.region}.sql.goog."
  visibility = "private"
  private_visibility_config {
    networks {
      network_url = google_compute_network.blog.id
    }
  }
}

resource "google_dns_record_set" "sql" {
  managed_zone = google_dns_managed_zone.sql.name
  name         = google_sql_database_instance.blog.dns_name
  type         = "A"
  ttl          = 300
  rrdatas      = [google_compute_address.sql_psc.address]
}

# Egress rules apply to Direct VPC egress by network tag (ingress rules cannot); no rule logging there.
resource "google_compute_firewall" "run_to_sql" {
  name               = "allow-run-to-sql"
  network            = google_compute_network.blog.name
  direction          = "EGRESS"
  priority           = 1000
  target_tags        = ["blog-run"]
  destination_ranges = ["10.10.1.0/28"]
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

  settings {
    edition           = "ENTERPRISE" # MySQL 8.4 defaults to Enterprise Plus, which has no db-f1-micro
    tier              = "db-f1-micro"
    availability_type = "ZONAL"
    disk_type         = "PD_SSD"
    disk_size         = 10
    disk_autoresize   = true

    ip_configuration {
      ipv4_enabled   = false # no public IP
      ssl_mode       = "ENCRYPTED_ONLY"
      server_ca_mode = "GOOGLE_MANAGED_INTERNAL_CA"
      psc_config {
        psc_enabled               = true
        allowed_consumer_projects = [var.project]
      }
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

# Privileges are granted by the bootstrap step and V002__grants.sql, not here.
resource "google_sql_user" "app" {
  name     = "blog"
  host     = "%"
  instance = google_sql_database_instance.blog.name
  password = var.db_app_password
}
```

The validated file also has the variables, the provider block and the APIs. Phase C adds the IAM user (`type = "CLOUD_IAM_SERVICE_ACCOUNT"`), the load balancer, Cloud Armor and Binary Authorization, and turns it into modules for `blog-staging` and `blog-prod`. The state settings look like this:

```hcl
terraform {
  required_version = ">= 1.13"
  required_providers {
    google = { source = "hashicorp/google", version = "8.12.0" }
  }
  backend "gcs" {
    bucket = "blog-ops-518810-tofu-state"
    prefix = "blog-prod"
  }
  encryption {
    key_provider "gcp_kms" "state" {
      kms_encryption_key = "projects/blog-ops-518810/locations/europe-central2/keyRings/tofu/cryptoKeys/state"
      key_length         = 32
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
```

The block is still called `terraform`: OpenTofu keeps the name for compatibility. These settings pass `tofu validate` too.

## Sources

Read on 2026-12-14. The research also read the Maven Central POMs of the Cloud SQL Java connector 1.31.2 and the GitHub releases of `google-github-actions/auth`, `deploy-cloudrun` and `setup-gcloud`, OpenTofu (<https://github.com/opentofu/opentofu/releases>) and `terraform-provider-google`, and the OpenTofu registry's list of google provider versions.

- **Cloud Run:** <https://cloud.google.com/run/pricing>, <https://docs.cloud.google.com/run/docs/configuring/billing-settings>, <https://docs.cloud.google.com/run/docs/container-contract>, <https://docs.cloud.google.com/run/docs/configuring/healthchecks>, <https://docs.cloud.google.com/run/docs/tips/java>, <https://docs.cloud.google.com/run/docs/configuring/session-affinity>, <https://docs.cloud.google.com/run/docs/securing/ingress>, <https://docs.cloud.google.com/run/docs/mapping-custom-domains>, <https://docs.cloud.google.com/run/docs/configuring/connecting-vpc>, <https://docs.cloud.google.com/run/docs/configuring/vpc-direct-vpc>
- **Cloud SQL:** <https://docs.cloud.google.com/sql/docs/mysql/db-versions>, <https://cloud.google.com/sql/pricing>, <https://docs.cloud.google.com/sql/docs/mysql/editions-intro>, <https://docs.cloud.google.com/sql/docs/mysql/quotas>, <https://docs.cloud.google.com/sql/docs/mysql/connect-run>, <https://docs.cloud.google.com/sql/docs/mysql/connect-overview>, <https://docs.cloud.google.com/sql/docs/mysql/private-ip>, <https://docs.cloud.google.com/sql/docs/mysql/configure-ssl-instance>, <https://docs.cloud.google.com/sql/docs/mysql/iam-authentication>, <https://docs.cloud.google.com/sql/docs/mysql/backup-recovery/backups>, <https://docs.cloud.google.com/sql/docs/mysql/backup-recovery/configure-pitr>, <https://docs.cloud.google.com/sql/docs/mysql/maintenance>, <https://docs.cloud.google.com/sql/docs/mysql/high-availability>; the connector: <https://github.com/GoogleCloudPlatform/cloud-sql-jdbc-socket-factory/blob/main/docs/jdbc.md>
- **Networking and security:** <https://cloud.google.com/vpc/network-pricing>, <https://docs.cloud.google.com/load-balancing/docs/negs/serverless-neg-concepts>, <https://cloud.google.com/armor/pricing>, <https://cloud.google.com/cdn/pricing>, <https://cloud.google.com/certificate-manager/pricing>, <https://cloud.google.com/dns/pricing>
- **Identity and delivery:** <https://docs.cloud.google.com/iam/docs/workload-identity-federation-with-deployment-pipelines>, <https://cloud.google.com/secret-manager/pricing>, <https://cloud.google.com/artifact-registry/pricing>, <https://cloud.google.com/binary-authorization/pricing>
- **Logging and free tiers:** <https://docs.cloud.google.com/logging/docs/structured-logging>, <https://docs.cloud.google.com/error-reporting/docs/formatting-error-messages>, <https://cloud.google.com/stackdriver/pricing>, <https://docs.cloud.google.com/free/docs/free-cloud-features>
