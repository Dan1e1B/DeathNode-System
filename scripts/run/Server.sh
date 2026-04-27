#!/usr/bin/env bash
set -euo pipefail

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"

repoRoot=""
probe="$script_dir"
for _ in 1 2 3 4 5 6 7 8 9 10; do
  if [[ -f "$probe/deathnode/pom.xml" ]]; then
    repoRoot="$probe"
    break
  fi
  probe="$(cd "$probe/.." && pwd -P)"
done

if [[ -z "$repoRoot" ]]; then
  echo "Could not locate repo root (expected deathnode/pom.xml) from: $script_dir" >&2
  exit 1
fi

if ! command -v mvn >/dev/null 2>&1; then
  echo "Missing required command 'mvn' (Maven). Install Maven and ensure it's on PATH." >&2
  exit 1
fi

# Build + install reactor modules so internal deps (e.g. deathnode-crypto) exist in ~/.m2.
cd "$repoRoot/deathnode"
mvn -pl deathnode-server -am -DskipTests install

# Run from the module directory, but set the app working directory to the repo root
# so relative paths in application.properties (e.g. security/..., ./data/...) work.
cd "$repoRoot/deathnode/deathnode-server"

jvmArgs=""
if [[ -n "${DEATHNODE_ADMIN_TOKEN:-}" ]]; then
  jvmArgs="-Ddeathnode.admin.token=${DEATHNODE_ADMIN_TOKEN}"
fi

cmd=(mvn org.springframework.boot:spring-boot-maven-plugin:3.3.2:run \
  -Dspring-boot.run.workingDirectory="$repoRoot")

if [[ -n "$jvmArgs" ]]; then
  cmd+=( -Dspring-boot.run.jvmArguments="$jvmArgs" )
fi

cmd+=("$@")
exec "${cmd[@]}"
