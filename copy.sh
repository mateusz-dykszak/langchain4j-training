#!/usr/bin/env bash
# Copy one class from a package under pl.dykszak.ai on a git branch into the
# working tree. The class argument is a name or a unique prefix of one.
# The package is relative to pl.dykszak.ai (dots or slashes); "." is the root.
# The source branch defaults to training.
#
#   ./copy.sh agent Service        copy agent/Service.java from training
#   ./copy.sh io C                 Chat.java, if C matches exactly one class
#   ./copy.sh tools Weather main   from branch main
#   ./copy.sh -f agent S           overwrite an existing file
#   ./copy.sh . Main               copy pl.dykszak.ai.Main from training

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

usage() {
    echo "usage: ./copy.sh [-f] <package> <class-name-or-prefix> [branch]" >&2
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

force=false
args=()
while [ $# -gt 0 ]; do
    case "$1" in
        -f)
            force=true
            shift
            ;;
        -h|--help)
            usage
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

if [ "${#args[@]}" -lt 2 ] || [ "${#args[@]}" -gt 3 ]; then
    usage
fi

package="${args[0]}"
prefix="${args[1]}"
BRANCH="${args[2]:-${TRAINING_BRANCH:-training}}"

pkg_rel="$(normalize_pkg "${package}")"
if [ -n "${pkg_rel}" ]; then
    PKG_DIR="src/main/java/pl/dykszak/ai/${pkg_rel}"
    display_pkg="pl.dykszak.ai.${pkg_rel//\//.}"
else
    PKG_DIR="src/main/java/pl/dykszak/ai"
    display_pkg="pl.dykszak.ai"
fi

if ! git -C "${SCRIPT_DIR}" rev-parse --verify --quiet "${BRANCH}^{commit}" >/dev/null; then
    echo "[copy.sh] no such branch: ${BRANCH}" >&2
    exit 1
fi

if ! git -C "${SCRIPT_DIR}" cat-file -e "${BRANCH}:${PKG_DIR}" 2>/dev/null; then
    echo "[copy.sh] no package ${display_pkg} on ${BRANCH}" >&2
    exit 1
fi

matches="$("${SCRIPT_DIR}/list.sh" -p "${package}" -b "${BRANCH}" "${prefix}")"

if [[ -z "${matches}" ]]; then
    echo "[copy.sh] no class in ${display_pkg} on ${BRANCH} starts with '${prefix}'" >&2
    echo "[copy.sh] available:" >&2
    "${SCRIPT_DIR}/list.sh" -p "${package}" -b "${BRANCH}" | sed 's/^/  /' >&2
    exit 1
fi

if [[ "$(wc -l <<<"${matches}")" -gt 1 ]]; then
    echo "[copy.sh] '${prefix}' is ambiguous:" >&2
    sed 's/^/  /' <<<"${matches}" >&2
    exit 1
fi

name="${matches}"
src="${PKG_DIR}/${name}.java"
dst="${SCRIPT_DIR}/${PKG_DIR}/${name}.java"

if [[ -e "${dst}" && "${force}" != true ]]; then
    echo "[copy.sh] ${PKG_DIR}/${name}.java already exists; pass -f to overwrite" >&2
    exit 1
fi

mkdir -p "$(dirname "${dst}")"
git -C "${SCRIPT_DIR}" show "${BRANCH}:${src}" > "${dst}"
echo "[copy.sh] copied ${display_pkg}.${name} from ${BRANCH}"
