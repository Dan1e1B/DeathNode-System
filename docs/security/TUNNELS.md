# Security tunnels (TLS) overview

This project has two *independent* security layers:

1. **Transport security (TLS)**: protects connections between components (confidentiality + integrity in transit).
2. **Report/envelope security (DeathNode crypto)**: protects the report payload end-to-end (AES-GCM + hash chain + node signature).

This file explains the **TLS tunnels** only.

## Trust model

The helper script `scripts/generate-truststore.ps1` generates a local CA:
- `security/tls/ca/ca.crt.pem` (CA certificate)

Every TLS endpoint certificate (server/proxy/client) is signed by that CA, and each component gets a PKCS#12 truststore containing that CA:
- `security/tls/server/server.truststore.p12`
- `security/tls/proxy/proxy.truststore.p12`
- `security/tls/client/client.truststore.p12`

This means each component can validate the other component’s TLS certificate **without trusting the public Internet**.

## Tunnel A: Client → Proxy (HTTPS)

**Goal**: clients talk to the proxy over HTTPS.

- TLS *server* is the **proxy**.
- TLS *client* is the **DeathNode client**.

### Proxy configuration (inbound HTTPS)

Configure the proxy’s Spring Boot HTTPS settings in:
- `deathnode/deathnode-proxy/src/main/resources/application.properties`

You’ll use:
- `server.ssl.key-store=.../security/tls/proxy/proxy.p12`
- `server.ssl.key-store-password=...`
- `server.ssl.key-store-type=PKCS12`

### Client configuration

The client must trust the CA that signed the proxy certificate.
- Use `security/tls/client/client.truststore.p12` as the client truststore.

If you’re using Java `HttpClient`, you typically do this by building an `SSLContext` from that truststore.

## Tunnel B: Proxy → Server (HTTPS)

**Goal**: the proxy forwards requests to the server over HTTPS, so traffic across that link is protected.

- TLS *server* is the **DeathNode server**.
- TLS *client* is the **proxy**.

### Server configuration (inbound HTTPS)

Configure the server’s Spring Boot HTTPS settings in:
- `deathnode/deathnode-server/src/main/resources/application.properties`

You’ll use:
- `server.ssl.key-store=.../security/tls/server/server.p12`
- `server.ssl.key-store-password=...`
- `server.ssl.key-store-type=PKCS12`

### Proxy configuration (outbound HTTPS)

Configure the proxy’s upstream base URL and TLS trust in:
- `deathnode/deathnode-proxy/src/main/resources/application.properties`

Properties used by the proxy’s upstream `HttpClient`:
- `proxy.upstream.base-url=https://...`
- `proxy.upstream.tls.truststore.path=.../security/tls/proxy/proxy.truststore.p12`
- `proxy.upstream.tls.truststore.password=...`

### Optional: mTLS for Proxy → Server

**mTLS** means the server also validates a client certificate presented by the proxy.

- Server side (require client cert):
  - `server.ssl.client-auth=need`
  - plus a server truststore that trusts the proxy’s client certificate chain (the CA)

- Proxy side (present a client cert):
  - configure the proxy outbound TLS keystore:
    - `proxy.upstream.tls.keystore.path=.../security/tls/proxy/proxy.p12`
    - `proxy.upstream.tls.keystore.password=...`

When enabled, the server accepts only proxies that possess the proxy’s private key (or another client cert signed by your CA).

## Tunnel C: Server → Database (TLS)

**Goal**: protect the server↔database traffic.

This depends on the DB you run:

- **PostgreSQL** supports TLS, but you must enable it on the PostgreSQL server and deploy DB-side certificates.
- The Java side is typically enabled via the JDBC URL parameters.

The server’s `application.properties` includes commented guidance for Postgres JDBC TLS flags.

Important note:
- Database TLS is not “just a client setting”: the DB server must be configured to serve TLS and present a certificate that the client trusts.

## Tunnel D: Node signing keys are NOT a TLS tunnel

The files under `security/nodes/` are **signing keys** used for the DeathNode envelope signatures (ECDSA P-256). They are not used for TLS.

- Private key: `security/nodes/<id>.key.pem` (must remain secret)
- Public key: `security/nodes/<id>.pub.pem` (safe to distribute)

Server provisioning uses a PKCS#12 truststore that contains node certificates as a container for each node’s signing public key:
- `security/nodes/nodes.truststore.p12`

The server admin endpoint imports the public keys from that truststore into the server database.

## Common pitfalls (Windows)

- `generate-truststore.ps1` requires `openssl` on PATH.
  - If you don’t have it installed, install OpenSSL (e.g., via Chocolatey) or use Git for Windows’ OpenSSL.
- `keytool` comes with the JDK; ensure `JAVA_HOME/bin` is on PATH.
