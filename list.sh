#!/usr/bin/env bash
# List classes in pl.dykszak.ai.agent on the training branch, skipping Abstract*.
# Reads the branch directly; never checks it out.
#
#   ./list.sh          all classes
#   ./list.sh S        only those starting with S (case-insensitive fallback)

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BRANCH="${TRAINING_BRANCH:-training}"
PKG_DIR="src/main/java/pl/dykszak/ai/agent"

if ! git -C "${SCRIPT_DIR}" rev-parse --verify --quiet "${BRANCH}^{commit}" >/dev/null; then
    echo "[list.sh] no such branch: ${BRANCH}" >&2
    exit 1
fi

# Direct children only (no -r): nested packages are not agent classes.
names="$(git -C "${SCRIPT_DIR}" ls-tree --name-only "${BRANCH}" -- "${PKG_DIR}/" \
    | sed -n 's#.*/\([A-Za-z0-9_$]*\)\.java$#\1#p' \
    | grep -v '^Abstract' \
    | sort || true)"

prefix="${1:-}"
if [[ -n "${prefix}" ]]; then
    matches="$(grep "^${prefix}" <<<"${names}" || true)"
    if [[ -z "${matches}" ]]; then
        matches="$(grep -i "^${prefix}" <<<"${names}" || true)"
    fi
    names="${matches}"
fi

[[ -n "${names}" ]] && printf '%s\n' "${names}"
exit 0
