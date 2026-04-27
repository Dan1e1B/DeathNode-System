#!/usr/bin/env bash
set -euo pipefail

usage() {
    cat <<'EOF'
Test the proxy passthrough endpoint.

Usage:
    ./scripts/test-proxy.sh [options]

Options:
    --proxy-url URL        Proxy base URL (default: https://localhost:8081)
    --ca-cert PATH         CA certificate PEM to trust (default: repo security/tls/ca/ca.crt.pem if present)
    --client-p12 PATH      PKCS#12 client certificate for mTLS (optional)
    --client-pass PASS     PKCS#12 password (default: deathnode)
    --skip-tls-verify      Skip TLS verification (for local dev only)
    --timeout-seconds N    Request timeout in seconds (default: 8)
    -h, --help             Show this help

Environment variables (alternatives to flags):
    PROXY_URL, CA_CERT, CLIENT_P12, CLIENT_PASS, SKIP_TLS_VERIFY, TIMEOUT_SECONDS
EOF
}

proxy_url="${PROXY_URL:-https://localhost:8081}"
ca_cert="${CA_CERT:-}"
client_p12="${CLIENT_P12:-}"
client_pass="${CLIENT_PASS:-deathnode}"
skip_tls_verify="${SKIP_TLS_VERIFY:-0}"
timeout_seconds="${TIMEOUT_SECONDS:-8}"

while [[ $# -gt 0 ]]; do
    case "$1" in
        --proxy-url) proxy_url="$2"; shift 2;;
        --ca-cert) ca_cert="$2"; shift 2;;
        --client-p12) client_p12="$2"; shift 2;;
        --client-pass) client_pass="$2"; shift 2;;
        --skip-tls-verify) skip_tls_verify=1; shift;;
        --timeout-seconds) timeout_seconds="$2"; shift 2;;
        -h|--help) usage; exit 0;;
        *) echo "Unknown argument: $1"; echo; usage; exit 1;;
    esac
done

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"

repo_root=""
probe="$script_dir"
for _ in 1 2 3 4 5 6 7 8 9 10; do
    if [[ -d "$probe/.git" || -f "$probe/deathnode/pom.xml" ]]; then
        repo_root="$probe"
        break
    fi
    probe="$(cd "$probe/.." && pwd -P)"
done
if [[ -z "$repo_root" ]]; then
    echo "FAIL: could not locate repo root from script dir: $script_dir"
    exit 1
fi

if [[ -z "$client_p12" ]]; then
    # Default to repo-generated client cert if it exists.
    default_p12="$repo_root/security/tls/client/client.p12"
    if [[ -f "$default_p12" ]]; then
        client_p12="$default_p12"
    fi
fi

if [[ -z "$ca_cert" ]]; then
    # Default to repo-generated CA cert if it exists.
    default_ca="$repo_root/security/tls/ca/ca.crt.pem"
    if [[ -f "$default_ca" ]]; then
        ca_cert="$default_ca"
    fi
fi

proxy_url="${proxy_url%/}"
endpoint="$proxy_url/__test/passthrough"

echo "Testing proxy passthrough at $endpoint ..."

curl_args=(
    -sS
    -X GET
    -H "Accept: application/json"
    --max-time "$timeout_seconds"
    -w $'\nHTTPSTATUS:%{http_code}'
)

if [[ "$skip_tls_verify" == "1" ]]; then
    curl_args+=( -k )
else
    if [[ -n "$ca_cert" ]]; then
        if [[ ! -f "$ca_cert" ]]; then
            echo "FAIL: CA certificate not found: $ca_cert"
            exit 1
        fi
        curl_args+=( --cacert "$ca_cert" )
    fi
fi

if [[ -n "$client_p12" ]]; then
    if [[ ! -f "$client_p12" ]]; then
        echo "FAIL: Client PKCS#12 not found: $client_p12"
        exit 1
    fi
    curl_args+=( --cert-type P12 --cert "$client_p12:$client_pass" )
fi

set +e
resp="$(curl "${curl_args[@]}" "$endpoint" 2>&1)"
rc=$?
set -e

if [[ $rc -ne 0 ]]; then
    echo "FAIL: GET $endpoint failed"
    echo "$resp"
    exit 1
fi

http_status="$(printf '%s' "$resp" | tail -n 1 | sed 's/^HTTPSTATUS://')"
http_body="$(printf '%s' "$resp" | sed '$d')"

if [[ "$http_status" != "200" ]]; then
    echo "FAIL: GET $endpoint returned HTTP $http_status"
    if [[ -n "$http_body" ]]; then
        echo "Body: $http_body"
    fi
    exit 1
fi

echo "OK: proxy passthrough works"
echo "$http_body"
