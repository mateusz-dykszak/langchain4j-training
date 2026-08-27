#!/usr/bin/env bash
# Build (optional) and run the terminal chat.
# Loads OPENAI_API_KEY from .env, then ../.env.

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
JAR="${SCRIPT_DIR}/target/chat.jar"

build=false
args=()
for arg in "$@"; do
    if [ "$arg" = "-b" ]; then
        build=true
    else
        args+=("$arg")
    fi
done

if [[ -f "${SCRIPT_DIR}/.env" ]]; then
    ENV_FILE="${SCRIPT_DIR}/.env"
elif [[ -f "${SCRIPT_DIR}/../.env" ]]; then
    ENV_FILE="${SCRIPT_DIR}/../.env"
fi

if [[ -n "${ENV_FILE:-}" ]]; then
    export $(grep -v '^#' "${ENV_FILE}" | xargs)
    echo "[run.sh] Loaded env from ${ENV_FILE}"
else
    echo "[run.sh] WARNING: no .env found; expecting OPENAI_API_KEY already in environment"
fi

export JAVA_HOME="${JAVA_HOME:-$HOME/.sdkman/candidates/java/current}"
export PATH="$JAVA_HOME/bin:$HOME/.sdkman/candidates/maven/current/bin:$PATH"

if [ "$build" = true ]; then
    echo "[run.sh] Building..."
    "${SCRIPT_DIR}/mvnw.sh" -f "${SCRIPT_DIR}/pom.xml" package -DskipTests
fi

if [[ ! -f "${JAR}" ]]; then
    echo "[run.sh] ${JAR} is missing. Run with -b to build, e.g. ./run.sh -b"
    exit 1
fi

exec java -jar "${JAR}" "${args[@]}"
