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

# Build client and dependencies first
cd "$repoRoot/deathnode"
mvn -pl deathnode-client -am -DskipTests package

# Run from repo root so relative paths (data/deathnode-client, security/...) match the repo layout.
cd "$repoRoot"
execArgs=""
if [[ $# -gt 0 ]]; then
  execArgs="$*"
fi
exec mvn -f deathnode/deathnode-client/pom.xml org.codehaus.mojo:exec-maven-plugin:3.1.0:java \
  -Dexec.workingdir="$repoRoot" \
  -Dexec.mainClass=pt.ist.deathnode.client.Main \
  ${execArgs:+-Dexec.args="$execArgs"}
