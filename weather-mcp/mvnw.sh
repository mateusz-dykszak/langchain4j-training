#!/bin/bash

export JAVA_HOME=~/.sdkman/candidates/java/current
export PATH="$JAVA_HOME/bin:$HOME/.sdkman/candidates/maven/current/bin:$PATH"

exec "$(dirname "$0")/mvnw" "$@"
