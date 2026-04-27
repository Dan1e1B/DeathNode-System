#!/usr/bin/env bash
set -euo pipefail

usage() {
  cat <<'EOF'
Import node public keys into the DeathNode server (and validate proxy/server truststore paths).

This uploads the generated PKCS#12 truststore (security/nodes/nodes.truststore.p12)
into the server DB using the admin provisioning endpoint.

Prereqs:
- Run ./scripts/truststores/generate-truststore.sh first (so security/ exists)
- Start the server with an admin token configured (see notes below)

Usage:
  ./scripts/truststores/import-nodes.sh [options]

Options:
  --server-url URL        Server base URL (default: https://localhost:8080)
  --admin-token TOKEN     Admin token (or env DEATHNODE_ADMIN_TOKEN)
  --nodes-truststore P12  Nodes truststore to upload (default: security/nodes/nodes.truststore.p12)
  --store-pass PASS       Nodes truststore password (default: deathnode)

  --mtls-p12 PATH         Client PKCS#12 for mTLS to server (default: security/tls/proxy/proxy.p12)
  --mtls-pass PASS        PKCS#12 password (default: deathnode)
  --ca-cert PEM           CA cert to trust (default: security/tls/ca/ca.crt.pem)

  --skip-tls-verify       Skip TLS verification (dev only; not recommended)
  --timeout-seconds N     Request timeout (default: 10)
  -h, --help              Show help

Notes:
- The server requires BOTH:
  1) mTLS client cert signed by the local CA
  2) an admin token configured (property deathnode.admin.token)

  Easiest way for local dev:
    DEATHNODE_ADMIN_TOKEN=devtoken ./scripts/run/Server.sh
  Then:
    ./scripts/truststores/import-nodes.sh --admin-token devtoken
EOF
}

server_url="${SERVER_URL:-https://localhost:8080}"
admin_token="${DEATHNODE_ADMIN_TOKEN:-}"
nodes_truststore="${NODES_TRUSTSTORE:-}"
store_pass="${STORE_PASS:-deathnode}"
mtls_p12="${MTLS_P12:-}"
mtls_pass="${MTLS_PASS:-deathnode}"
ca_cert="${CA_CERT:-}"
skip_tls_verify="${SKIP_TLS_VERIFY:-0}"
timeout_seconds="${TIMEOUT_SECONDS:-10}"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --server-url) server_url="$2"; shift 2;;
    --admin-token) admin_token="$2"; shift 2;;
    --nodes-truststore) nodes_truststore="$2"; shift 2;;
    --store-pass) store_pass="$2"; shift 2;;
    --mtls-p12) mtls_p12="$2"; shift 2;;
    --mtls-pass) mtls_pass="$2"; shift 2;;
    --ca-cert) ca_cert="$2"; shift 2;;
    --skip-tls-verify) skip_tls_verify=1; shift;;
    --timeout-seconds) timeout_seconds="$2"; shift 2;;
    -h|--help) usage; exit 0;;
    *) echo "Unknown argument: $1"; echo; usage; exit 1;;
  esac
done

require_cmd() {
  if ! command -v "$1" >/dev/null 2>&1; then
    echo "Missing required command '$1'" >&2
    exit 1
  fi
}

require_cmd curl

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"

repo_root=""
probe="$script_dir"
for _ in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do
  if [[ -d "$probe/.git" || -f "$probe/deathnode/pom.xml" ]]; then
    repo_root="$probe"
    break
  fi
  probe="$(cd "$probe/.." && pwd -P)"
done

if [[ -z "$repo_root" ]]; then
  echo "FAIL: could not locate repo root from: $script_dir" >&2
  exit 1
fi

# Defaults relative to repo root
if [[ -z "$nodes_truststore" ]]; then
  nodes_truststore="$repo_root/security/nodes/nodes.truststore.p12"
fi
if [[ -z "$mtls_p12" ]]; then
  mtls_p12="$repo_root/security/tls/proxy/proxy.p12"
fi
if [[ -z "$ca_cert" ]]; then
  ca_cert="$repo_root/security/tls/ca/ca.crt.pem"
fi

if [[ -z "$admin_token" ]]; then
  echo "FAIL: missing admin token. Pass --admin-token or set DEATHNODE_ADMIN_TOKEN." >&2
  exit 1
fi

for f in "$nodes_truststore" "$mtls_p12" "$ca_cert"; do
  if [[ ! -f "$f" ]]; then
    echo "FAIL: missing required file: $f" >&2
    exit 1
  fi
done

endpoint="${server_url%/}/admin/nodes/import"

# Extract host from URL for better hints.
url_no_scheme="${server_url#*://}"
url_hostport="${url_no_scheme%%/*}"
url_host="${url_hostport%%:*}"

if [[ "$skip_tls_verify" != "1" ]] && [[ "$url_host" == "localhost" || "$url_host" == "127.0.0.1" ]]; then
  echo "NOTE: --server-url points to '$url_host'. If the server TLS certificate does not include '$url_host' in its SANs," >&2
  echo "      curl will fail with: 'SSL: no alternative certificate subject name matches target host name'." >&2
  echo "      Fix by using the server IP/hostname that IS in the cert SANs (e.g. --server-url https://192.168.3.2:8080)," >&2
  echo "      or regenerate TLS material with --server-san localhost for local dev." >&2
  echo >&2
fi

curl_args=(
  -sS
  --max-time "$timeout_seconds"
  -X POST
  -H "X-Admin-Token: $admin_token"
  -F "truststore=@$nodes_truststore;type=application/x-pkcs12"
  -F "storePassword=$store_pass"
  -w $'\nHTTPSTATUS:%{http_code}'
)

if [[ "$skip_tls_verify" == "1" ]]; then
  curl_args+=( -k )
else
  curl_args+=( --cacert "$ca_cert" )
fi

# Server requires mTLS
curl_args+=( --cert-type P12 --cert "$mtls_p12:$mtls_pass" )

echo "Importing node keys into server at: $endpoint"

set +e
resp="$(curl "${curl_args[@]}" "$endpoint" 2>&1)"
rc=$?
set -e

if [[ $rc -ne 0 ]]; then
  echo "FAIL: request failed"
  echo "$resp"
  echo
  if printf '%s' "$resp" | grep -qi "no alternative certificate subject name matches target host name"; then
    echo "Hint: TLS hostname verification failed. Use --server-url with the server IP/hostname present in the server certificate SANs" >&2
    echo "      (e.g. https://192.168.3.2:8080), or regenerate certs including the correct SANs." >&2
    echo "      If you connect by IP, the certificate must contain an IP SAN for that address (not just a DNS SAN)." >&2
    echo "      You can regenerate via: ./scripts/truststores/generate-truststore.sh --force --server-san 192.168.3.2 ..." >&2
    echo "      Or use --skip-tls-verify (dev only)." >&2
  else
    echo "Hint: ensure the server is running and started with deathnode.admin.token configured." >&2
  fi
  exit 1
fi

http_status="$(printf '%s' "$resp" | tail -n 1 | sed 's/^HTTPSTATUS://')"
http_body="$(printf '%s' "$resp" | sed '$d')"

if [[ "$http_status" != "200" ]]; then
  echo "FAIL: server returned HTTP $http_status"
  if [[ -n "$http_body" ]]; then
    echo "$http_body"
  fi
  echo
  echo "Common causes:" >&2
  echo "- Server not started with admin token (deathnode.admin.token)" >&2
  echo "- Wrong --admin-token" >&2
  echo "- mTLS cert not accepted (use proxy.p12 or client.p12 from the generated security/)" >&2
  exit 1
fi

echo "OK: imported nodes"
echo "$http_body"
