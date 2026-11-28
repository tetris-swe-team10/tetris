#!/usr/bin/env sh
cd -- "$(dirname -- "$0")" || exit 1
server_java=java
if [ -n "${JAVA_HOME:-}" ]; then server_java="$JAVA_HOME/bin/java"; fi
exec "$server_java" -cp 'lib/*' com.team10.tetris.server.ServerMain "$@"
