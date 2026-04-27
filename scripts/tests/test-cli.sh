#!/usr/bin/env bash
set -euo pipefail

# Root of repo (works regardless of where this script lives)
script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"

REPO_ROOT=""
probe="$script_dir"
for _ in 1 2 3 4 5 6 7 8 9 10; do
    if [[ -d "$probe/.git" || -f "$probe/deathnode/pom.xml" ]]; then
        REPO_ROOT="$probe"
        break
    fi
    probe="$(cd "$probe/.." && pwd -P)"
done
if [[ -z "$REPO_ROOT" ]]; then
    echo "could not locate repo root from script dir: $script_dir" >&2
    exit 1
fi
JAR_PATH="$REPO_ROOT/deathnode/deathnode-cli/target/deathnode-cli-1.0-SNAPSHOT.jar"

# Test directory (do NOT write into committed ./test-data)
TEST_DIR="$REPO_ROOT/data/cli-test"

# Cleanup previous run
rm -rf "$TEST_DIR"
mkdir -p "$TEST_DIR"

echo "generating keys..."
java -jar "$JAR_PATH" keygen "$TEST_DIR"

# rename node.pub to node-1.pub (optional)
mv -f "$TEST_DIR/node.pub" "$TEST_DIR/1.pub"

# creating dummy reports
echo '{"report_id":"r-001","suspect":"kira","location":"tokyo"}' > "$TEST_DIR/report1.json"
echo '{"report_id":"r-002","suspect":"misa","location":"aoyama"}' > "$TEST_DIR/report2.json"

# protecting first report (seq 1)
echo "protecting report 1..."
java -jar "$JAR_PATH" protect \
    "$TEST_DIR/report1.json" \
    "$TEST_DIR/group.key" \
    "$TEST_DIR/report1.protected" \
    "$TEST_DIR/node.priv" \
    1 \
    1 \
    "0000000000000000"

# getting hash from report 1 to chain report 2
PREV_HASH=$(jq -r '.log.entry_hash' "$TEST_DIR/report1.protected")
echo "chaining with hash: $PREV_HASH"

# protecting second report (seq 2)
echo "protecting report 2..."
java -jar "$JAR_PATH" protect \
    "$TEST_DIR/report2.json" \
    "$TEST_DIR/group.key" \
    "$TEST_DIR/report2.protected" \
    "$TEST_DIR/node.priv" \
    1 \
    2 \
    "$PREV_HASH"

# checking validity
echo "checking report 1..."
java -jar "$JAR_PATH" check "$TEST_DIR/report1.protected" "$TEST_DIR"

echo "checking report 2..."
java -jar "$JAR_PATH" check "$TEST_DIR/report2.protected" "$TEST_DIR"

# unprotecting
echo "decrypting..."
java -jar "$JAR_PATH" unprotect "$TEST_DIR/report1.protected" "$TEST_DIR/group.key" "$TEST_DIR/report1.decrypted.json"
java -jar "$JAR_PATH" unprotect "$TEST_DIR/report2.protected" "$TEST_DIR/group.key" "$TEST_DIR/report2.decrypted.json"

# verifying content
ORIG2=$(jq -r '.suspect' "$TEST_DIR/report2.json")
DEC2=$(jq -r '.suspect' "$TEST_DIR/report2.decrypted.json")

if [[ "$ORIG2" == "$DEC2" ]]; then
    echo -e "\e[32msuccess: chain works and data is intact!\e[0m"
else
    echo -e "\e[31mfailure: data mismatch\e[0m"
fi
