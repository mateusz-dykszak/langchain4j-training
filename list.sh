#!/usr/bin/env bash
# List classes in a package under pl.dykszak.ai on a git branch, skipping Abstract*.
# Reads the branch directly; never checks it out.
#
#   ./list.sh                      all classes in agent on training
#   ./list.sh S                    only those starting with S (case-insensitive fallback)
#   ./list.sh -p io                classes in pl.dykszak.ai.io
#   ./list.sh -p tools -b main W   prefix match on another branch
#   ./list.sh -p .                 classes in pl.dykszak.ai itself

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BRANCH="${TRAINING_BRANCH:-training}"
PKG="agent"

usage() {
    echo "usage: ./list.sh [-p package] [-b branch] [class-prefix]" >&2
    exit 2
}

# Package is relative to pl.dykszak.ai. Dots or slashes are accepted; "." is the
# root package. A leading pl.dykszak.ai is stripped if present.
normalize_pkg() {
    local p="$1"
    p="${p%/}"
    p="${p#/}"
    p="${p#pl.dykszak.ai.}"
    p="${p#pl.dykszak.ai/}"
    p="${p#pl/dykszak/ai/}"
    p="${p//./\/}"
    if [ "$p" = "." ] || [ -z "$p" ]; then
        printf ''
        return
    fi
    printf '%s' "$p"
}

args=()
while [ $# -gt 0 ]; do
    case "$1" in
        -p|--package)
            [ $# -ge 2 ] || usage
            PKG="$2"
            shift 2
            ;;
        -b|--branch)
            [ $# -ge 2 ] || usage
            BRANCH="$2"
            shift 2
            ;;
        -h|--help)
            usage
            ;;
        --)
            shift
            args+=("$@")
            break
            ;;
        -*)
            usage
            ;;
        *)
            args+=("$1")
            shift
            ;;
    esac
done

if [ "${#args[@]}" -gt 1 ]; then
    usage
fi

pkg_rel="$(normalize_pkg "${PKG}")"
if [ -n "${pkg_rel}" ]; then
    PKG_DIR="src/main/java/pl/dykszak/ai/${pkg_rel}"
else
    PKG_DIR="src/main/java/pl/dykszak/ai"
fi

if ! git -C "${SCRIPT_DIR}" rev-parse --verify --quiet "${BRANCH}^{commit}" >/dev/null; then
    echo "[list.sh] no such branch: ${BRANCH}" >&2
    exit 1
fi

# Direct children only (no -r): nested packages are listed separately via -p.
names="$(git -C "${SCRIPT_DIR}" ls-tree --name-only "${BRANCH}" -- "${PKG_DIR}/" \
    | sed -n 's#.*/\([A-Za-z0-9_$]*\)\.java$#\1#p' \
    | grep -v '^Abstract' \
    | sort || true)"

prefix="${args[0]:-}"
if [[ -n "${prefix}" ]]; then
    matches="$(grep "^${prefix}" <<<"${names}" || true)"
    if [[ -z "${matches}" ]]; then
        matches="$(grep -i "^${prefix}" <<<"${names}" || true)"
    fi
    names="${matches}"
fi

[[ -n "${names}" ]] && printf '%s\n' "${names}"
exit 0
