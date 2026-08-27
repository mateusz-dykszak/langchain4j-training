#!/usr/bin/env bash
# Copy one class from pl.dykszak.ai.agent on the training branch into the
# working tree. The argument is a name or a unique prefix of one.
#
#   ./a.sh Service     copy Service.java
#   ./a.sh S           same, if S matches exactly one class
#   ./a.sh -f S        overwrite an existing file

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BRANCH="${TRAINING_BRANCH:-training}"
PKG_DIR="src/main/java/pl/dykszak/ai/agent"

force=false
args=()
for arg in "$@"; do
    if [ "$arg" = "-f" ]; then
        force=true
    else
        args+=("$arg")
    fi
done

if [ "${#args[@]}" -ne 1 ]; then
    echo "usage: ./a.sh [-f] <class-name-or-prefix>" >&2
    exit 2
fi

prefix="${args[0]}"
matches="$("${SCRIPT_DIR}/list.sh" "${prefix}")"

if [[ -z "${matches}" ]]; then
    echo "[a.sh] no class in pl.dykszak.ai.agent on ${BRANCH} starts with '${prefix}'" >&2
    echo "[a.sh] available:" >&2
    "${SCRIPT_DIR}/list.sh" | sed 's/^/  /' >&2
    exit 1
fi

if [[ "$(wc -l <<<"${matches}")" -gt 1 ]]; then
    echo "[a.sh] '${prefix}' is ambiguous:" >&2
    sed 's/^/  /' <<<"${matches}" >&2
    exit 1
fi

name="${matches}"
src="${PKG_DIR}/${name}.java"
dst="${SCRIPT_DIR}/${PKG_DIR}/${name}.java"

if [[ -e "${dst}" && "${force}" != true ]]; then
    echo "[a.sh] ${PKG_DIR}/${name}.java already exists; pass -f to overwrite" >&2
    exit 1
fi

mkdir -p "$(dirname "${dst}")"
git -C "${SCRIPT_DIR}" show "${BRANCH}:${src}" > "${dst}"
echo "[a.sh] copied ${name}.java from ${BRANCH}"
