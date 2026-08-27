#!/usr/bin/env bash
# Quietly package, then run the weather MCP server.
# It listens on http://localhost:8081/mcp until stopped; logs go to stderr and log/.

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
JAR="${SCRIPT_DIR}/target/weather-mcp.jar"
BUILD_LOG="${SCRIPT_DIR}/log/build.log"

export JAVA_HOME="${JAVA_HOME:-$HOME/.sdkman/candidates/java/current}"
export PATH="$JAVA_HOME/bin:$HOME/.sdkman/candidates/maven/current/bin:$PATH"

mkdir -p "$(dirname "${BUILD_LOG}")"
if ! "${SCRIPT_DIR}/mvnw.sh" -q -f "${SCRIPT_DIR}/pom.xml" package -DskipTests >"${BUILD_LOG}" 2>&1; then
    echo "[run.sh] Build failed:" >&2
    cat "${BUILD_LOG}" >&2
    exit 1
fi

exec java -Dweather.mcp.home="${SCRIPT_DIR}" -jar "${JAR}" "$@"
