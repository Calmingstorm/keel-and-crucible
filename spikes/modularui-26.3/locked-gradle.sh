#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64
export PATH="$JAVA_HOME/bin:$PATH"
exec flock -w 14400 /tmp/kc-jvm.lock2 bash -euc '
  free -g
  available=$(awk "/MemAvailable:/{print \$2}" /proc/meminfo)
  if (( available < 8 * 1024 * 1024 )); then echo "Less than 8 GiB available" >&2; exit 75; fi
  exec ./gradlew --no-daemon --max-workers=4 "$@"
' gradle "$@"
