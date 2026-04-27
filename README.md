# A23 DeathNode Project Read Me

## Contributions

This project was done in collaboration with:

[Pedro Silva](https://github.com/zF4ke)

[Maria Sargaço](https://github.com/sargaco)



## Contents
- **Installation**
- **Security Material (TLS + node keys)**
- **Prerequisites**
- **Machine configurations**
- **Database**
- **Server**
- **Proxy**
- **Clients**

## Installation

### Security material (TLS + node keys)

This repo includes a helper script to generate a local CA, TLS certificates/keystores (server/proxy/client), and DeathNode node signing keys.

Generate (from repo root):
```sh
./scripts/truststores/generate-truststore.sh --node-count 3 --force \
	--server-san 192.168.3.2 \
	--proxy-san 192.168.4.1
```

Output folder:
```sh
security/
```

TLS wiring is documented as commented properties in the Spring Boot configs:
```sh
deathnode/deathnode-server/src/main/resources/application.properties
deathnode/deathnode-proxy/src/main/resources/application.properties
```

Node key provisioning is covered in the Server setup section.

To see the project in action, it is necessary to setup a virtual environment, with N networks and M machines.  

The following diagram shows the networks and machines:

<img alt="image" src="docs/diagrams/Network setup.png.png">

IP plan (defaults used by the setup scripts):

| Component | Interface / network | Default IP | Notes |
|---|---|---:|---|
| Database | enp0s8 (DB network) | 192.168.2.3 | Gateway: 192.168.2.2 |
| Server | enp0s9 (DB network) | 192.168.2.2 | Talks to DB at 192.168.2.3:5432 |
| Server | enp0s8 (Server↔Proxy) | 192.168.3.2 | Proxy connects here (:8080) |
| Proxy | enp0s9 (Server↔Proxy) | 192.168.3.1 | Gateway: 192.168.3.2 |
| Proxy | enp0s8 (Client network) | 192.168.4.1 | Clients connect here (:8081) |
| Client X | enp0s8 (Client network) | 192.168.4.(4+X) | X=1 → 192.168.4.5, X=2 → 192.168.4.6, ... |

Where to update these values if you change the addressing:

- Setup scripts (interfaces + firewall rules):
	```sh
	scripts/setup/Database.sh
	scripts/setup/Server.sh
	scripts/setup/Proxy.sh
	scripts/setup/Clients.sh
	```
- Proxy → Server URL:
	```sh
	deathnode/deathnode-proxy/src/main/resources/application.properties
	# proxy.upstream.base-url=https://192.168.3.2:8080
	```
- Server → Database URL:
	```sh
	deathnode/deathnode-server/src/main/resources/application.properties
	# spring.datasource.url=jdbc:postgresql://192.168.2.3:5432/projeto?...
	```
- Client → Proxy URL:
	```sh
	data/deathnode-client/profile.json
	# apiUrl=https://192.168.4.1:8081
	```

If you change hostnames/IPs in URLs, make sure the generated TLS cert SANs include them when running:
```sh
./scripts/truststores/generate-truststore.sh \
	--server-san 192.168.3.2 \
	--proxy-san 192.168.4.1 \
	...
```

### Prerequisites

All the virtual machines are based on: Ubuntu 24.04.3 LTS (64-bit)

Download the ISO from:
https://ubuntu.com/download/desktop/thank-you?version=24.04.3&architecture=amd64&lts=true

Install a virtual machine and clone the base machine to create 4 other machines.

### Machine configurations

For each machine, there is a setup script inside `./scripts/setup/`.
Each section below is intended to be runnable on its own (run commands from the repo root).

All machines should start by running:
```sh
./scripts/setup/Setup.sh
```

This script installs:
- **Maven**  
- **Java 17**  

Next we have custom instructions for each machine.

#### Database

This machine should execute:
```sh
./scripts/setup/Setup.sh
./scripts/setup/Database.sh
```

This creates and initializes a Postgres database and sets up the network interface for `database<->server` communications.

If the server machine is already setup as well we can test if the network infrastructure is correct with:
```sh
ip a                # enp0s8 - 192.168.2.3
ping 192.168.2.2    # Ping server
```

To verify:
```sh
sudo -iu postgres
psql
\d                  # Should show the database
```

If the setup was sucessfully, everything should be good for the database. Later we can confirm whether the server really created the tables inside the database with:

```sh
sudo -iu postgres
psql -U server -h localhost -d projeto
\dt                                         # Should show the tables
```

#### Server

This machine should execute:
```sh
./scripts/setup/Setup.sh
./scripts/setup/Server.sh
```

Security material (required): ensure this machine has the deployment's `security/` folder.
If you don't have it yet, generate it once (then copy the same `security/` to Proxy and Clients):
```sh
./scripts/truststores/generate-truststore.sh --node-count 3 --force \
	--server-san 192.168.3.2 \
	--proxy-san 192.168.4.1
```

To test whether the setup was sucessful we can execute:
```sh
ip a                # enp0s8 192.168.3.2 enp0s9 192.168.2.2
ping 192.168.2.3    # Ping database
ping 192.168.3.1    # Ping proxy
```

Start the server with an admin token (default is `deathadmin`):
```sh
DEATHNODE_ADMIN_TOKEN=<yourToken> ./scripts/run/Server.sh
```

Import node public keys into the server database (required for report verification):
```sh
./scripts/truststores/import-nodes.sh --server-url https://192.168.3.2:8080 --admin-token <yourToken>
```
(the token must match the server’s `deathnode.admin.token`)

This initializes one network interface for the database network and another for communication with the proxy.

Confirm the server is running:
```sh
ss -tuln
```
If we see port 8080 is open everything should be working.

#### Proxy
This machine should execute the script `./scripts/setup/Proxy.sh`, that initializes one network interface for the clients network and another for communication with the server.

This machine should execute:
```sh
./scripts/setup/Setup.sh
./scripts/setup/Proxy.sh
```

Security material (required): ensure this machine has the same `security/` folder generated for the deployment (copy it from the machine where you ran `generate-truststore.sh`).

To test whether the script was sucessful we can execute:
```sh
ip a                # enp0s8 192.168.4.1 enp0s9 192.168.3.1
ping 192.168.3.2    # ping server
ping 192.168.4.5    # ping client 1
```

If the setup was sucessfull, we can run:
```sh
./scripts/run/Proxy.sh
```

Confirm the proxy is running:
```sh
ss -tuln
```
If we see port 8081 is open everything should be working.

#### Clients
This machine should execute the script `./scripts/setup/Clients.sh`, that initializes a single network interface for the clients network. To run this script we should also pass a number that will be the client's id, which we can call `X`.

This machine should execute:
```sh
./scripts/setup/Setup.sh
./scripts/setup/Clients.sh <X>
```

Security material (required): ensure this client has the deployment `security/` material.
- Minimum needed is `security/tls/client/` plus the node keys for this client id under `security/nodes/`.
- Simplest is to copy the whole `security/` folder from the machine where it was generated.

Configure the client profile at `data/deathnode-client/profile.json` (create it by running the client once if needed):
```json
{
	"nodeId": 1,
	"apiUrl": "https://proxy.example.com:8081"
}
```
(See `docs/CONFIGURATION.md` for the full set of fields/defaults.)

To test whether the setup was sucessful we can execute:
```sh
ip a                # enp0s8 192.168.4.X
ping 192.168.4.1    # ping proxy
```

Then run the client or CLI:
```sh
./scripts/run/Client.sh
# or
./scripts/run/Cli.sh
```

If everything is wired correctly, the client should be able to reach the proxy.

## Demonstration

This demonstration is split into two parts:

1) a **local crypto demo** (shows SR1/SR2 clearly and is fully reproducible on one machine)
2) a **distributed demo** (shows the system running end-to-end with mTLS + proxy + server + database)

### Part A - Secure Document crypto (SR1/SR2)

Run these commands on any machine with the repo (from the repo root).

```sh
rm -rf demo-crypto
mkdir -p demo-crypto

# Generate a demo AES key + ECDSA keypair
./scripts/run/Cli.sh keygen demo-crypto

# The CLI expects public keys as <nodeId>.pub
cp demo-crypto/node.pub demo-crypto/1.pub

# Protect a report into an envelope
./scripts/run/Cli.sh protect \
	deathnode/deathnode-client/test-data/report1.json \
	demo-crypto/group.key \
	demo-crypto/envelope.json \
	demo-crypto/node.priv \
	1 0 ''

# Verify the envelope (signature + entry hash)
./scripts/run/Cli.sh check demo-crypto/envelope.json demo-crypto

# Decrypt it back to JSON
./scripts/run/Cli.sh unprotect demo-crypto/envelope.json demo-crypto/group.key demo-crypto/report.decrypted.json
```

Expected output includes `VALID`.

Optional integrity demo (SR2): open `demo-crypto/envelope.json`, change any character in `encryption.ciphertext`, save, and rerun:
```sh
./scripts/run/Cli.sh check demo-crypto/envelope.json demo-crypto
```
Expected output becomes `INVALID`.

### Part B - Distributed run (mTLS + proxy + server + DB)

Assumptions (matches the default scripts + IP plan above):
- DB: `192.168.2.3`
- Server: `192.168.3.2` (and `192.168.2.2` to reach DB)
- Proxy: `192.168.4.1` (and `192.168.3.1` to reach server)

#### 1) Start services

On the **Database VM**:
```sh
./scripts/setup/Setup.sh
./scripts/setup/Database.sh
```

On the **Server VM** (choose an admin token for provisioning):
```sh
./scripts/setup/Setup.sh
./scripts/setup/Server.sh

DEATHNODE_ADMIN_TOKEN=deathadmin ./scripts/run/Server.sh
```

On the **Server VM** (in another shell): import node keys (required for uploads):
```sh
./scripts/truststores/import-nodes.sh \
	--server-url https://192.168.3.2:8080 \
	--admin-token deathadmin
```

On the **Proxy VM**:
```sh
./scripts/setup/Setup.sh
./scripts/setup/Proxy.sh

./scripts/run/Proxy.sh
```

#### 2) Show mTLS in action (attack attempt)

From a **client VM** (or any host on the client network), try to call the proxy without a client certificate:
```sh
curl -vk https://192.168.4.1:8081/directory/nodes
```
Expected result: TLS handshake failure (client certificate required).

#### 3) Upload a report through the proxy

On **Client 1 VM** (nodeId=1):
```sh
./scripts/setup/Setup.sh
./scripts/setup/Clients.sh 1

./scripts/run/Client.sh node-report \
	deathnode/deathnode-client/test-data/report1.json \
	1 \
	https://192.168.4.1:8081 \
	security/nodes
```

You should see logs similar to:
- `Uploading report (node 1 seq 0) to https://192.168.4.1:8081/sync...`
- `Upload OK`

Evidence of SR1 (report is not stored as plaintext locally):
```sh
head -n 1 data/deathnode-client/node-1/logs/1/log.ndjson
```
You should see an envelope with an `encryption` block (`ciphertext`, `iv`, `tag`) rather than the original report JSON.

#### 4) Sync from another node (SR3/SR4: per-node ordering + continuity)

On **Client 2 VM** (nodeId=2):
```sh
./scripts/setup/Setup.sh
./scripts/setup/Clients.sh 2

./scripts/run/Client.sh node-sync \
	2 \
	https://192.168.4.1:8081 \
	security/nodes
```

This pulls logs via the proxy, verifies each envelope, and enforces:
- monotonic `seq_no`
- correct `prev_entry_hash` chaining

#### 5) Show encrypted storage in PostgreSQL

On the **Database VM**, inspect what was stored:
```sh
sudo -i -u postgres psql -d projeto -c \
	"SELECT id, node_id, seq_no, octet_length(ciphertext) AS ciphertext_bytes FROM secure_documents ORDER BY id DESC LIMIT 5;"
```

The server stores only protected envelopes (ciphertext + metadata), not plaintext reports.

#### Screenshots

**Server terminal** (server running + node import):

![Server terminal](docs/img/screenshots/server.png)

**Proxy terminal** (proxy running + forwarding logs):

![Proxy terminal](docs/img/screenshots/proxy.png)
**Client terminal** (node-report / node-sync output):

![Client terminal](docs/img/screenshots/client.png)

This concludes the demonstration.




## Additional Information

### Links to Used Tools and Libraries

- [Java 17](https://openjdk.java.net/)
- [Maven 3.9.5](https://maven.apache.org/)
- [Spring Boot](https://spring.io/projects/spring-boot)
- [Jackson](https://github.com/FasterXML/jackson)

### Versioning

We use [SemVer](http://semver.org/) for versioning.  

### License

This project is licensed under the MIT License - see the [LICENSE.txt](LICENSE.txt) for details.

----
END OF README
