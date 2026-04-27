#!/usr/bin/env bash
set -euo pipefail

usage() {
  cat <<'EOF'
Generate local TLS + node signing materials for DeathNode.

Usage:
  ./scripts/generate-truststore.sh [options]

Options:
  --node-count N         Number of node identities (default: 3)
  --out-dir DIR          Output directory relative to repo root (default: security)
  --password PASS        PKCS#12 password (default: deathnode)
  --server-cn CN         Server certificate CN (default: deathnode-server)
  --proxy-cn CN          Proxy certificate CN (default: deathnode-proxy)
  --client-cn CN         Client certificate CN (default: deathnode-client)
  --server-san HOST      Add a server SAN (repeatable; default: localhost + CN). Use a DNS name or an IP address (no port).
  --proxy-san HOST       Add a proxy SAN (repeatable; default: localhost + CN). Use a DNS name or an IP address (no port).
  --force                Overwrite output directory if it exists
  -h, --help             Show this help
EOF
}

# ====== PARAMETERS (defaults) ======
NodeCount=3
OutDir="security"
Password="deathnode"
ServerCn="deathnode-server"
ProxyCn="deathnode-proxy"
ClientCn="deathnode-client"
ServerSans=()
ProxySans=()
ClientSans=()
Force=false

while [[ $# -gt 0 ]]; do
  case "$1" in
    --node-count) NodeCount="$2"; shift 2;;
    --out-dir) OutDir="$2"; shift 2;;
    --password) Password="$2"; shift 2;;
    --server-cn) ServerCn="$2"; shift 2;;
    --proxy-cn) ProxyCn="$2"; shift 2;;
    --client-cn) ClientCn="$2"; shift 2;;
    --server-san) ServerSans+=("$2"); shift 2;;
    --proxy-san) ProxySans+=("$2"); shift 2;;
    --force) Force=true; shift;;
    -h|--help) usage; exit 0;;
    *) echo "Unknown argument: $1"; echo; usage; exit 1;;
  esac
done

if [[ ${#ServerSans[@]} -eq 0 ]]; then
  ServerSans=("localhost" "$ServerCn")
fi
if [[ ${#ProxySans[@]} -eq 0 ]]; then
  ProxySans=("localhost" "$ProxyCn")
fi
ClientSans=("localhost" "$ClientCn")

# ====== FUNCTIONS ======
require_command() {
  local cmd=$1
  local hint=$2
  if ! command -v "$cmd" &>/dev/null; then
    echo "Missing required command '$cmd'. $hint"
    exit 1
  fi
}

new_san_ext_file() {
  local sans=("${!1}")
  local path=$2
  {
    echo "basicConstraints=CA:FALSE"
    echo "keyUsage=digitalSignature,keyEncipherment"
    echo "extendedKeyUsage=serverAuth,clientAuth"
    echo -n "subjectAltName="
    local first=true
    for s in "${sans[@]}"; do
      # OpenSSL requires IP SANs to be tagged as IP:<addr>. If we tag an IP as DNS:<addr>,
      # clients like curl will still fail hostname verification when connecting to https://<ip>:port.
      local san_entry
      if [[ "$s" =~ ^([0-9]{1,3}\.){3}[0-9]{1,3}$ ]] || [[ "$s" == *:* ]]; then
        san_entry="IP:$s"
      else
        san_entry="DNS:$s"
      fi

      if [ "$first" = true ]; then
        echo -n "$san_entry"
        first=false
      else
        echo -n ",$san_entry"
      fi
    done
    echo
  } >"$path"
}

new_tls_identity() {
  local name=$1
  local cn=$2
  local sans=("${!3}")
  local dir=$4

  local key="$dir/$name.key.pem"
  local csr="$dir/$name.csr.pem"
  local crt="$dir/$name.crt.pem"
  local p12="$dir/$name.p12"
  local trust="$dir/$name.truststore.p12"
  local ext="$dir/$name.ext"

  new_san_ext_file sans[@] "$ext"

  openssl req -new -newkey rsa:2048 -nodes -sha256 \
    -keyout "$key" -out "$csr" \
    -subj "/CN=$cn/O=DeathNode/C=PT"

  openssl x509 -req -in "$csr" -CA "$caCrt" -CAkey "$caKey" -CAcreateserial \
    -out "$crt" -days 825 -sha256 -extfile "$ext"

  openssl pkcs12 -export -out "$p12" -inkey "$key" -in "$crt" -certfile "$caCrt" \
    -name "$name" -passout pass:"$Password"

  keytool -importcert -noprompt -alias deathnode-ca -file "$caCrt" \
    -keystore "$trust" -storetype PKCS12 -storepass "$Password"

  echo "$key|$csr|$crt|$p12|$trust"
}

# ====== REQUIRE COMMANDS ======
require_command openssl "Install OpenSSL (apt install openssl)"
require_command keytool "Install a JDK (apt install openjdk-17-jdk) and ensure keytool is on PATH"

# ====== PATHS ======
script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"

repoRoot=""
probe="$script_dir"
for _ in 1 2 3 4 5 6 7 8 9 10; do
  if [[ -d "$probe/.git" || -f "$probe/deathnode/pom.xml" ]]; then
    repoRoot="$probe"
    break
  fi
  probe="$(cd "$probe/.." && pwd -P)"
done
if [[ -z "$repoRoot" ]]; then
  echo "Could not locate repo root from script dir: $script_dir"
  exit 1
fi

out="$repoRoot/$OutDir"

if [ -d "$out" ]; then
  if [ "$Force" = true ]; then
    rm -rf "$out"
  else
    echo "Output directory already exists: $out (use --force to overwrite)"
    exit 1
  fi
fi

mkdir -p "$out"
tlsDir="$out/tls"
caDir="$tlsDir/ca"
serverDir="$tlsDir/server"
proxyDir="$tlsDir/proxy"
clientDir="$tlsDir/client"
nodesDir="$out/nodes"
mkdir -p "$caDir" "$serverDir" "$proxyDir" "$clientDir" "$nodesDir"

caKey="$caDir/ca.key.pem"
caCrt="$caDir/ca.crt.pem"

echo "[1/5] Generating local CA..."
openssl req -x509 -newkey rsa:4096 -sha256 -days 3650 -nodes \
  -keyout "$caKey" -out "$caCrt" \
  -subj "/CN=DeathNode Local CA/O=DeathNode/C=PT"

echo "[2/5] Generating TLS identities..."
IFS='|' read -r serverKey serverCsr serverCrt serverP12 serverTrust <<<"$(new_tls_identity server "$ServerCn" ServerSans[@] "$serverDir")"
IFS='|' read -r proxyKey proxyCsr proxyCrt proxyP12 proxyTrust <<<"$(new_tls_identity proxy "$ProxyCn" ProxySans[@] "$proxyDir")"
IFS='|' read -r clientKey clientCsr clientCrt clientP12 clientTrust <<<"$(new_tls_identity client "$ClientCn" ClientSans[@] "$clientDir")"

echo "[3/5] Generating DeathNode signing keys for $NodeCount nodes..."
if [ "$NodeCount" -lt 1 ]; then
  echo "NodeCount must be >= 1"
  exit 1
fi

nodesTruststore="$nodesDir/nodes.truststore.p12"
keytool -importcert -noprompt -alias deathnode-ca -file "$caCrt" \
  -keystore "$nodesTruststore" -storetype PKCS12 -storepass "$Password"

for i in $(seq 1 "$NodeCount"); do
  priv="$nodesDir/$i.key.pem"
  pub="$nodesDir/$i.pub.pem"
  csr="$nodesDir/$i.csr.pem"
  crt="$nodesDir/$i.crt.pem"
  ext="$nodesDir/$i.ext"

  openssl ecparam -name prime256v1 -genkey -noout -out "$priv"
  openssl ec -in "$priv" -pubout -out "$pub"

  cat >"$ext" <<EOF
basicConstraints=CA:FALSE
keyUsage=digitalSignature
extendedKeyUsage=codeSigning
subjectKeyIdentifier=hash
EOF

  openssl req -new -sha256 -key "$priv" -out "$csr" -subj "/CN=deathnode-node-$i/O=DeathNode/C=PT"
  openssl x509 -req -in "$csr" -CA "$caCrt" -CAkey "$caKey" -CAcreateserial \
    -out "$crt" -days 825 -sha256 -extfile "$ext"

  keytool -importcert -noprompt -alias "node-$i" -file "$crt" \
    -keystore "$nodesTruststore" -storetype PKCS12 -storepass "$Password"
done

echo "[4/5] Generating shared group symmetric key..."
groupKey="$nodesDir/group.symmetric.key"
if [ ! -f "$groupKey" ]; then
  # 256-bit AES key (32 bytes) written as base64 text
  openssl rand -base64 32 > "$groupKey"
fi

echo "[5/5] Done."

echo "Done. Generated artifacts under: $out"
echo "- CA: $caDir"
echo "- TLS server keystore: $serverP12"
echo "- TLS proxy keystore:  $proxyP12"
echo "- TLS client keystore: $clientP12"
echo "- Node public keys: $nodesDir"
echo "- Node truststore: $nodesTruststore"
echo "- Group symmetric key: $groupKey"