#!/usr/bin/env bash
# Quietly package, then run the terminal chat.
# Loads OPENAI_API_KEY from .env, then ../.env.

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
JAR="${SCRIPT_DIR}/target/chat.jar"
BUILD_LOG="${SCRIPT_DIR}/log/build.log"

if [[ -f "${SCRIPT_DIR}/.env" ]]; then
    ENV_FILE="${SCRIPT_DIR}/.env"
elif [[ -f "${SCRIPT_DIR}/../.env" ]]; then
    ENV_FILE="${SCRIPT_DIR}/../.env"
fi

if [[ -n "${ENV_FILE:-}" ]]; then
    export $(grep -v '^#' "${ENV_FILE}" | xargs)
else
    echo "[run.sh] WARNING: no .env found; expecting OPENAI_API_KEY already in environment"
fi

export JAVA_HOME="${JAVA_HOME:-$HOME/.sdkman/candidates/java/current}"
export PATH="$JAVA_HOME/bin:$HOME/.sdkman/candidates/maven/current/bin:$PATH"

mkdir -p "$(dirname "${BUILD_LOG}")"
if ! "${SCRIPT_DIR}/mvnw.sh" -q -f "${SCRIPT_DIR}/pom.xml" package -DskipTests >"${BUILD_LOG}" 2>&1; then
    echo "[run.sh] Build failed:"
    cat "${BUILD_LOG}"
    exit 1
fi

exec java -jar "${JAR}" "$@"
