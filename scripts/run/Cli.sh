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

cd "$repoRoot/deathnode"

mvn -pl deathnode-cli -am -DskipTests package

cliTarget="$repoRoot/deathnode/deathnode-cli/target"
jar=""
if compgen -G "$cliTarget/*shaded*.jar" >/dev/null; then
  jar="$(ls -1 "$cliTarget"/*shaded*.jar | head -n 1)"
else
  # Pick the first non-original jar.
  jar="$(ls -1 "$cliTarget"/*.jar | grep -v '/original-' | head -n 1 || true)"
fi

if [[ -z "$jar" || ! -f "$jar" ]]; then
  echo "Could not locate built CLI jar in: $cliTarget" >&2
  exit 1
fi

exec java -jar "$jar" "$@"
