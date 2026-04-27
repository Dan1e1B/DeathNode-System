# A23 DeathNode Project Report

## 1. Introduction

DeathNode is a reporting platform used by members of The Cult of Kika to anonymously share information about suspected criminal activity. Each participant runs a local node that creates, stores, and synchronizes reports through a central server. Because these reports contain sensitive data and the environment is potentially hostile, the system must protect them against unauthorized access and any form of tampering.

To address these risks, the project introduces end-to-end protection at the document level. Even though communication with the server is encrypted, reports may still be exposed to internal threats, replay attempts, or modifications after delivery. By securing each document individually, nodes can always verify what they receive, regardless of how the server behaves.

Our project implements this platform with three main components:
  - Secure Documents: A custom cryptographic library (in Java) that protects the scenario’s JSON report format using authenticated encryption, hash-chaining, and digital signatures.
  - Infrastructure: A small virtual environment consisting of client nodes, an application server exposing synchronization endpoints, and a database server storing only protected data. 
  - Security Challenge: An extension (Stage 5) introducing new dynamic requirements such as improved key management or resilience to adversarial server behavior.
  
The architectural structure is shown below.

<img alt="image" src="docs/diagrams/structural-diagram.png">

## 2. Project Development

### 2.1. Secure Document Format

#### 2.1.1. Design

The goal of the secure document format is to protect DeathNode reports so that only authorized nodes can read them, and every node can detect tampering or inconsistencies during synchronization.
To achieve this, each report is wrapped inside a cryptographic envelope. The envelope contains:

  1. An encrypted version of the original report, using a shared symmetric key.
  2. Metadata that ties each report to a per-node sequence, forming a hash-chain.
  3. A digital signature, created by the node that generated the report.

This design directly addresses the scenario requirements:

  - [SR1 - Confidentiality]: Only nodes with the shared key can decrypt the report.
  - [SR2 - Integrity]: Any change to the envelope (ciphertext or metadata) invalidates the signature.
  - [SR3 - Ordering Integrity]: The hash chain detects missing, duplicated, or reordered entries.
  - [SR4 - Consistency]: Nodes can detect if different peers were shown different histories.

##### Design Overview

Each node has:
  - A shared symmetric key `(K_group)` for encrypting and decrypting reports.
  - A signing key pair `(SK_node, PK_node)` used to authenticate its log entries.
  - A local view of other nodes' public keys.

The server can verify signatures using public keys but cannot decrypt reports, because it does not hold the shared group key used to decrypt report contents.

Note: the server does hold TLS key material for HTTPS/mTLS, but that is separate from report encryption.

##### Cryptographic Choices

The library uses standard primitives available in Java:

  - AES-256-GCM: Used to encrypt the original JSON report.
  GCM provides confidentiality and built-in integrity through an authentication tag.

- SHA-256: Used to compute the hash-chain (`entry_hash` and `prev_entry_hash`).

- ECDSA-SHA256: Each node signs its own entries. The server and other nodes verify the signatures. Signatures apply to the encryption metadata and the hash-chain metadata.

##### Envelope Structure

A protected report is represented as the following JSON object:
```json
{
  "encryption": {
    "alg": "AES-256-GCM",
    "iv": "base64-iv",
    "ciphertext": "base64-ciphertext",
    "tag": "base64-auth-tag"
  },

  "log": {
    "node_id": 7,
    "seq_no": 42,
    "prev_entry_hash": "base64-prev-entry-hash",
    "entry_hash": "base64-this-entry-hash",
    "hash_alg": "SHA-256"
  },

  "signature": {
    "alg": "ECDSA-SHA256",
    "node_id": 7,
    "pubkey_fingerprint": "base64-fingerprint",
    "signature": "base64-signature-over-log-and-encryption"
  },

  "format_version": 1
}
```

`encryption` block (SR1):
  - Contains the AES-GCM parameters and the encrypted form of the original report.
  - Only nodes with `K_group` can decrypt it.

`log` block (SR3 & SR4):
  - Creates a per-node sequence of entries.
  - `seq_no` orders them, and the hash chain links each entry to its predecessor.
  - Any attempt to remove, reorder, or replace entries is detectable.

`signature` block (SR2):
  - The node signs a deterministic JSON encoding of `{ "log": <log>, "encryption": <encryption> }`.
    In the implementation, this is produced by serializing a sorted map (a `TreeMap`) and enabling Jackson key ordering.
  - This prevents the server or other nodes from modifying anything inside those blocks.

Important implementation notes:
  - `entry_hash` is computed as `Base64(SHA-256(UTF8(str(node_id) + str(seq_no) + prev_entry_hash + iv_b64 + ciphertext_b64)))`.
    This is a string concatenation encoding (no delimiter).
  - For the first entry of a node’s chain, `seq_no` starts at `0` and `prev_entry_hash` is the empty string (`""`).
  - The AES-GCM authentication tag (`tag`) is stored separately.
    The tag is not included in `entry_hash`, but it is still integrity-protected because the signature covers the full `encryption` block.

##### Flow Diagram

<img alt="image" src="docs/diagrams/flow-diagram.png">

#### 2.1.2. Implementation
The secure document format is implemented in the `deathnode-crypto` module.

`DeathNodeCrypto` provides three operations:

- `protect(...)`: builds a secure envelope from a JSON report.
- `check(...)`: verifies a single envelope’s `entry_hash` and signature.
- `unprotect(...)`: decrypts the envelope and returns the report.

In `protect` the steps are:

1. Serialize the report with Jackson’s `ObjectMapper`.
2. Generate a random IV and encrypt with AES‑GCM (`AES/GCM/NoPadding`) using the shared group key.
3. Split the JDK output into `ciphertext` and `tag` and fill the `EncryptionBlock`.
4. Fill `LogBlock` and compute `entryHash` as SHA‑256 over `nodeId || seqNo || prevEntryHash || iv || ciphertext`, then encode it in base64.
5. Build a `TreeMap` with `"log"` and `"encryption"`, serialize it with key ordering enabled, and sign it with ECDSA (`SHA256withECDSA`).
6. Store the signature and optional fingerprint in `SignatureBlock` and return a `SecureEnvelope`.

In `check`, the library recomputes `entryHash`, looks up the node’s public key in a caller-provided “truststore” map (`Map<Long, PublicKey>`), optionally checks the fingerprint, rebuilds the same JSON `{ "log": ..., "encryption": ... }`, and verifies the ECDSA signature.

Note: the library’s `check(...)` is intentionally per-envelope; it does not validate cross-entry continuity (SR3/SR4). Chain continuity is enforced at a higher layer by validating:
  - `seq_no` continuity (expected next sequence number), and
  - `prev_entry_hash` linkage against the previously stored entry.

In this project, clients load that map from the PKCS#12 truststore (`security/nodes/nodes.truststore.p12`), while the server builds it from the provisioned public key stored in the database.

In `unprotect`, it base64‑decodes IV, ciphertext, and tag, concatenates ciphertext+tag, decrypts with AES‑GCM using the group key, and parses the bytes back into a `JsonNode`.

### 2.2. Infrastructure

#### 2.2.1. Network and Machine Setup

The system is implemented as multiple Java modules:
  - `deathnode-crypto`: the secure-document library (AES-GCM + hash-chain + ECDSA signatures).
  - `deathnode-server`: Spring Boot server exposing synchronization endpoints and storing only protected documents.
  - `deathnode-proxy`: Spring Boot proxy that verifies envelopes before forwarding and supports administrative banning.
  - `deathnode-client`: a CLI node implementation that creates, stores, uploads, and syncs envelopes.

In local development, all components run on a single machine and communicate over HTTPS.

For the provided lab setup, the repository also includes scripts and configuration to run the database, server, proxy, and clients on separate machines/VMs.

#### 2.2.2. Server Communication Security

All network communication is performed over TLS, and (by default) uses mutual TLS (mTLS) authentication:
  - Client <-> Proxy: HTTPS with client certificate authentication.
  - Proxy <-> Server: HTTPS with client certificate authentication.

The server also exposes a small discovery endpoint (`GET /directory/nodes`) used by clients to find which nodeIds exist, so they can sync “from every node” without requiring prior local knowledge.

Key material is generated under the `security/` directory using the provided script `scripts/truststores/generate-truststore.sh`:
  - TLS:
    - A local CA (`security/tls/ca/`) and per-component PKCS#12 keystores + truststores (`security/tls/{server,proxy,client}/`).
  - Node signing:
    - Each node has an EC P-256 signing key pair (`security/nodes/<id>.key.pem`, `security/nodes/<id>.pub.pem`).
    - A PKCS#12 truststore with node public keys as certificates (`security/nodes/nodes.truststore.p12`), with aliases `node-<id>`.
  - Confidentiality key:
    - A single shared AES-256 group key stored as base64 text in `security/nodes/group.symmetric.key`.

Node key provisioning:
  - The server is provisioned with node public keys (and expected fingerprints) via an admin endpoint (`POST /admin/nodes/import`) authenticated with `X-Admin-Token`.
  - The repository includes a helper script, `scripts/truststores/import-nodes.sh`, that uploads the generated truststore to the server.
  - If the admin token is empty/unset, admin endpoints will refuse requests. This allows disabling provisioning endpoints after setup, reducing brute-force exposure.

The server does not have decryption keys and cannot read report plaintext; it only stores the protected envelopes.

Public key distribution:
  - The proxy verifies node signatures using the local `nodes.truststore.p12` (it does not fetch node keys from the server).
  - The server stores node public keys (and their fingerprints) via the admin provisioning endpoint, and verifies envelopes against those stored keys.

### 2.3. Security Challenge

#### 2.3.1. Challenge Overview
We chose **Security Challenge B** for the DeathNode scenario. The new requirement is to detect nodes that send spam or fake reports and to ban them. When a node is banned, its reports should no longer be accepted by the platform.

To achieve this it was added to the original design:

- a **proxy** that checks envelopes before they reach the server.
- a rate‑limiting and a ban list at the proxy.
- admin endpoints so that leadership can manually ban or unban nodes.

The goal is to reduce spam and denial‑of‑service attempts, while keeping anonymity and document‑level protection.

#### 2.3.2. Attacker Model
**Trusted parties:**

- Cult leadership and administrators who control the proxy and admin tokens.
- The local crypto libraries on honest nodes (deathnode-crypto).

**Partially trusted:**

- The DeathNode server. It stores only encrypted envelopes, but it can be buggy or curious.

**Untrusted:**

- Client nodes, because some may be controlled by attackers.
- External attackers on the network who can open connections to the proxy.

**Attacker capabilities:**
- Open HTTPS connections to the proxy and send well‑formed or malformed envelopes.
- Use one or more node IDs (with valid keys) to start flooding the system with fake or repeated reports.

**Attacker limitations:**
- If a node sends too many requests in a small time window, the proxy’s rate limiter and BanService will ban that node, so it cannot continue flooding with that identity.
- Banned nodes are blocked at the proxy and their envelopes do not reach the server.
- The attacker cannot trivially bypass the proxy to reach the server directly, because the server requires mTLS.
- The attacker cannot decrypt envelopes or forge signatures without the corresponding keys.


#### 2.3.3. Solution Design and Implementation

The challenge was mainly implemented in the `deathnode-proxy` module.

**Main components:**

- `SyncProxyController`: client‑facing `/sync` endpoints. It receives envelopes and decides whether to forward or reject them.
- `EnvelopeAuthService`: verifies the envelope structure and signature using `DeathNodeCrypto` and node public keys from `NodeKeyResolver`.
- `RateLimiterService`: keeps a window of recent requests per node and checks if the node exceeds a configured limit.
- `BanService`, `BanEntry`, and `BanEntryRepository`: store bans in an H2 database. Bans can have an expiration time.
- `ProxyAdminController` and `ProxyAdminProperties`: expose HTTP endpoints `/admin/bans/{nodeId}` that require a static admin token.

**Message flow (simplified sequence):**

1. `Client → Proxy`: `POST /sync` with secure envelope over TLS.
2. `Proxy`: identifies the sender node by `signature.node_id`, applies ban/rate-limit rules, and verifies the envelope signature before forwarding.
3. `Proxy → EnvelopeAuthService`: verify signature and envelope fields.
4. `Proxy → RateLimiterService`: update counters for this node. If limit is exceeded, call `BanService` to store a ban.
5. If node is currently banned, return an error and stop. If node is not banned and envelope is valid, go on.
6. `Proxy → Server`: forward the request to the server over HTTPS with mTLS using `UpstreamHttpClientProvider`.
7. `Server`: verifies the envelope again with `SecureEnvelopeVerificationService` and, if valid, stores it using `SecureDocumentService`.

**Admin operations:**

- `POST /admin/bans/{nodeId}`: manually ban a node, using `X-Admin-Token` for authentication.
- `DELETE /admin/bans/{nodeId}`: remove a ban for a node.
- These operations are handled by `ProxyAdminController` and stored by `BanService` and `BanEntryRepository`.
- These endpoints are disabled by default and must be enabled in the proxy configuration.


## 3. Conclusion

The project implements the DeathNode scenario, an anonymous reporting platform, with document‑level protection, a secure infrastructure, and a working solution for the chosen security challenge.

**Main achievements:**

- Designed a secure envelope format combining AES‑GCM encryption, hash‑chains, and ECDSA signatures.
- Implemented a client, proxy, and server that all use the same cryptographic library.
- Built a virtual infrastructure with TLS and mutual TLS between clients, proxy, and server.
- Added a proxy‑based banning mechanism that limits spam and abuse without breaking anonymity.

**Requirements status:**

- SR1 – Confidentiality: satisfied. Only nodes with the group key can read reports. The server and proxy work on ciphertext only.
- SR2 – Integrity: satisfied. Envelopes are signed, and any change is detected by `DeathNodeCrypto.check()` on client, proxy, and server.
- SR3 – Integrity 2 (ordering): satisfied. The hash‑chain and sequence numbers allow detection of missing, duplicated, or reordered log entries.
- SR4 – Consistency: satisfied. Nodes can compare chain heads and detect if they were shown different histories.
- Security Challenge B (banning): satisfied. The proxy detects misbehaving nodes and enforces bans, both automatic and manual.


**Future Enhancements:**

- **Key Rotation**: Currently, the group symmetric key is static. Implementing a key rotation mechanism would improve long-term security.

This project gave the group practice in using cryptographic libraries correctly, configuring TLS and mTLS, and thinking about attacker models and security extensions in a real system.

## 4. Bibliography

- **Spring Boot**: [Spring Boot Documentation](https://spring.io/projects/spring-boot) (2023).
- **Jackson**: [Jackson JSON Processor](https://github.com/FasterXML/jackson) (2023).

----
END OF REPORT
