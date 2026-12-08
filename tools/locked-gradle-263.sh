#!/usr/bin/env bash
# Local campaign coordination. CI has its own runner and uses the wrapper directly.
set -euo pipefail
cd -- "$(dirname -- "$0")/.."
export JAVA_HOME=${JAVA25_HOME:-/usr/lib/jvm/java-25-openjdk-amd64}
export PATH="$JAVA_HOME/bin:$PATH"
exec 9<"${KC_JVM_LOCK:-/tmp/kc-jvm.lock2}"
flock -w 14400 9
free -g
available_kib() { awk '$1 == "MemAvailable:" {print $2; exit}' /proc/meminfo; }
minimum=$((8 * 1024 * 1024))
if (( $(available_kib) < minimum )); then
    echo 'Refusing to start below 8 GiB available' >&2
    exit 75
fi
setsid -w ./gradlew --no-daemon --max-workers=4 --console=plain "$@" &
job=$!
abort_job() {
    kill -TERM -- "-$job" 2>/dev/null || true
    sleep 3
    kill -KILL -- "-$job" 2>/dev/null || true
}
trap 'abort_job; exit 130' INT
trap 'abort_job; exit 143' TERM
while kill -0 "$job" 2>/dev/null; do
    if (( $(available_kib) < minimum )); then
        echo 'Stopping the Gradle process group: below 8 GiB available' >&2
        abort_job
        wait "$job" || true
        exit 75
    fi
    sleep 2
done
wait "$job"
