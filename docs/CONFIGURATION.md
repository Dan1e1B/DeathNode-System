# DeathNode configuration reference

This document lists the configuration knobs for **server**, **proxy**, **client**, and supporting scripts, so you can quickly reproduce a working setup (and know what to change for production).

## Where configuration comes from

- **Server**: Spring Boot properties in `deathnode/deathnode-server/src/main/resources/application.properties`.
- **Proxy**: Spring Boot properties in `deathnode/deathnode-proxy/src/main/resources/application.properties`.
- **Client**:
  - Interactive UI reads `data/deathnode-client/profile.json` (created on first run).
  - CLI flags exist for `node-report` / `node-sync`.
- **Scripts**: shell env vars and flags; see `scripts/`.

Spring Boot standard precedence applies (env vars > command line args > `application.properties`). Any property `foo.bar-baz` can be provided as an env var `FOO_BAR_BAZ`.

---

## Generated security material (paths you must keep consistent)

The helper script generates a self-contained `security/` folder:

- Generate (Linux/macOS): `./scripts/truststores/generate-truststore.sh`
  - Key options:
    - `--node-count N`
    - `--out-dir DIR` (default `security`)
    - `--password PASS` (default `deathnode`)
    - `--server-cn`, `--proxy-cn`, `--client-cn`
    - `--server-san HOST` (repeatable), `--proxy-san HOST` (repeatable)

Important generated files (default locations):

- TLS CA:
  - `security/tls/ca/ca.crt.pem`
- TLS identities (PKCS#12 keystores) and CA truststores:
  - Server: `security/tls/server/server.p12`, `security/tls/server/server.truststore.p12`
  - Proxy: `security/tls/proxy/proxy.p12`, `security/tls/proxy/proxy.truststore.p12`
  - Client: `security/tls/client/client.p12`, `security/tls/client/client.truststore.p12`
- DeathNode node signing keys (ECDSA):
  - Per-node: `security/nodes/<id>.key.pem` (private), `security/nodes/<id>.pub.pem` (public)
  - Shared symmetric key: `security/nodes/group.symmetric.key`
  - Public-key container truststore: `security/nodes/nodes.truststore.p12`

If you deploy to a different host name, add that host to SANs (e.g., `--proxy-san proxy.example.com`, `--server-san server.example.com`) and regenerate.

---

## Service endpoints and ports (defaults)

- Proxy listens on: `https://<proxy-host>:8081`
- Server listens on: `https://<server-host>:8080`

Core API routes (served by server, usually accessed via proxy):

- Submit report: `POST /sync`
- Pull node chain: `GET /sync/{nodeId}?afterSeq=<n>&limit=<n>`
- Server head state (used by uploads and sync push): `GET /sync/{nodeId}/head`
- Node directory (sync “from every node”): `GET /directory/nodes`

Provisioning/admin:

- Import node keys into server DB: `POST /admin/nodes/import` (requires mTLS + `X-Admin-Token`)
- Proxy admin (optional): `POST /admin/bans/{nodeId}`, `DELETE /admin/bans/{nodeId}` (requires `X-Admin-Token`)

---

## DeathNode Server (Spring Boot) configuration

File: `deathnode/deathnode-server/src/main/resources/application.properties`

### Network

- `server.port` (default `8080`)

### HTTPS / mTLS (server side)

- `server.ssl.enabled` (`true`)
- `server.ssl.key-store` (default `security/tls/server/server.p12`)
- `server.ssl.key-store-password` (default `deathnode`)
- `server.ssl.key-store-type` (default `PKCS12`)

mTLS trust (server validates proxy/client certs):

- `server.ssl.trust-store` (default `security/tls/server/server.truststore.p12`)
- `server.ssl.trust-store-password` (default `deathnode`)
- `server.ssl.trust-store-type` (default `PKCS12`)
- `server.ssl.client-auth`
  - `need` = require client certificates (current default)
  - `want` = optional client certificates
  - `none` = no client certificates

### Database (PostgreSQL)

- `spring.datasource.url`
  - current default: `jdbc:postgresql://localhost:5432/projeto?ssl=true&sslmode=require`
  - `sslmode=require` encrypts but does not verify DB cert identity.
  - For stricter verification you typically use `sslmode=verify-full` plus `sslrootcert=...` (requires DB to be configured with TLS and a cert that matches the hostname).
- `spring.datasource.username` (default `server`)
- `spring.datasource.password` (default `A23_projeto!`)
- `spring.datasource.driver-class-name` (default `org.postgresql.Driver`)

Hibernate:

- `spring.jpa.hibernate.ddl-auto` (default `update`)
  - production commonly uses `validate` + explicit migrations, but this repo currently uses `update`.
- `spring.jpa.show-sql` (default `false`)
- `spring.jpa.database-platform` (currently set to `org.hibernate.dialect.PostgreSQLDialect`)

### Admin / provisioning

- `deathnode.admin.token` (default `deathadmin`)
  - required for `/admin/nodes/import` (server returns 500 if unset).
  - must match incoming `X-Admin-Token` header.

Runtime override used by `scripts/run/Server.sh`:

- env `DEATHNODE_ADMIN_TOKEN` → passed as JVM property `-Ddeathnode.admin.token=...`

### Optional / debug-only server features

- `deathnode.test.enabled` (default `true` in repo; set to `false` in production)
  - enables `/__test/*` endpoints.
- `deathnode.node-material-api.enabled` (commented out by default)
  - enables `/nodes` endpoint (register/get node verification material).

---

## DeathNode Proxy (Spring Boot) configuration

File: `deathnode/deathnode-proxy/src/main/resources/application.properties`

### Network

- `server.port` (default `8081`)

### Upstream routing

- `proxy.upstream.base-url` (default `https://localhost:8080`)
  - base URL of the upstream server.

### HTTPS / mTLS (proxy side)

Inbound HTTPS (clients → proxy):

- `server.ssl.enabled` (`true`)
- `server.ssl.key-store` (default `security/tls/proxy/proxy.p12`)
- `server.ssl.key-store-password` (default `deathnode`)
- `server.ssl.key-store-type` (default `PKCS12`)

Inbound mTLS (proxy validates client certs):

- `server.ssl.trust-store` (default `security/tls/proxy/proxy.truststore.p12`)
- `server.ssl.trust-store-password` (default `deathnode`)
- `server.ssl.trust-store-type` (default `PKCS12`)
- `server.ssl.client-auth` (default `need`)

Outbound TLS (proxy → server):

- `proxy.upstream.tls.enabled` (default `true`)
- `proxy.upstream.tls.truststore.path` (default `security/tls/proxy/proxy.truststore.p12`)
- `proxy.upstream.tls.truststore.password` (default `deathnode`)

Outbound mTLS (proxy presents client cert to server; required if server uses `server.ssl.client-auth=need`):

- `proxy.upstream.tls.keystore.path` (default `security/tls/proxy/proxy.p12`)
- `proxy.upstream.tls.keystore.password` (default `deathnode`)

### Node signing keys (proxy verifies envelopes before forwarding)

- `proxy.node-keys.truststore.path` (default `security/nodes/nodes.truststore.p12`)
- `proxy.node-keys.truststore.password` (default `deathnode`)
- `proxy.node-keys.truststore.type` (default `PKCS12`)
- `proxy.node-keys.alias-prefix` (default `node-`)

### Proxy ban storage

- `spring.datasource.url` (default `jdbc:h2:file:./data/deathnode-proxy-bans`)
- `spring.datasource.username` (default `sa`)
- `spring.datasource.password` (default empty)
- `spring.jpa.hibernate.ddl-auto` (default `update`)

### Abuse controls (rate limit + auto-ban)

- `proxy.abuse.rate-limit.enabled` (default `true`)
- `proxy.abuse.rate-limit.max-requests` (default `60`)
- `proxy.abuse.rate-limit.window-seconds` (default `60`)
- `proxy.abuse.ban.seconds` (default `300`)

### Proxy admin endpoints (manual ban/unban)

- `proxy.admin.enabled` (default `false`)
- `proxy.admin.token` (default `deathadmin`)
  - used for `/admin/bans/*` when enabled.

### Optional / debug-only proxy features

- `deathnode.test.enabled` (default `true` in repo; set to `false` in production)
  - enables `/__test/*` endpoints.

---

## DeathNode Client configuration

### Interactive UI profile

The interactive client UI creates/reads:

- `data/deathnode-client/profile.json`

Fields:

- `nodeId` (required): numeric node id (must match keys in `security/nodes/`)
- `apiUrl` (required): proxy base URL, e.g. `https://proxy.example.com:8081`
- `keyDir` (required by CLI; default in UI profile is `security/nodes`): where to find signing keys + group key
- `keystorePass` (optional; default `deathnode`): password for PKCS#12 files

The UI also assumes these fixed paths relative to repo root:

- Client mTLS key: `security/tls/client/client.p12`
- Client TLS truststore: `security/tls/client/client.truststore.p12`
- Node signing truststore: `security/nodes/nodes.truststore.p12`

### Client local storage

Local logs are stored under:

- `data/deathnode-client/node-<nodeId>/logs/<someNodeId>/...`

(UI option “Clear local log” deletes the `logs/` subtree for that node.)

### CLI flags (picocli)

Command `deathnode-client` supports subcommands:

- `node-report <input-file> <node-id> <api-url> <key-dir> [--keystore-pass PASS] [--data-dir DIR] [--nodes-truststore P12]`
  - default `--keystore-pass`: `deathnode`
  - default `--nodes-truststore`: `security/nodes/nodes.truststore.p12`
  - default `--data-dir`: `data/deathnode-client/node-<nodeId>`
- `node-sync <node-id> <api-url> <key-dir> [--keystore-pass PASS] [--data-dir DIR] [--nodes-truststore P12]`
  - default `--keystore-pass`: `deathnode`
  - default `--nodes-truststore`: `security/nodes/nodes.truststore.p12`
  - default `--data-dir`: `data/deathnode-client/node-<nodeId>`

---

## Provisioning: importing node keys into the server DB

Why this matters: uploads are rejected with `verification failed` if the server DB does not contain the node public key / fingerprint.

Script:

- `scripts/truststores/import-nodes.sh`

Key flags / env vars:

- `--server-url URL` (or env `SERVER_URL`) default `https://localhost:8080`
- `--admin-token TOKEN` (or env `DEATHNODE_ADMIN_TOKEN`) **required**
- `--nodes-truststore P12` (or env `NODES_TRUSTSTORE`) default `security/nodes/nodes.truststore.p12`
- `--store-pass PASS` (or env `STORE_PASS`) default `deathnode`

mTLS and CA verification for the provisioning request:

- `--mtls-p12 PATH` (or env `MTLS_P12`) default `security/tls/proxy/proxy.p12`
- `--mtls-pass PASS` (or env `MTLS_PASS`) default `deathnode`
- `--ca-cert PEM` (or env `CA_CERT`) default `security/tls/ca/ca.crt.pem`
- `--skip-tls-verify` (or env `SKIP_TLS_VERIFY=1`) dev-only
