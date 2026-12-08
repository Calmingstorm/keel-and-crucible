#!/usr/bin/env bash
# Build into a new scratch subdirectory. Run only after the JVM owner hands over the lane.
set -euo pipefail
umask 077
here=$(dirname -- "$(realpath -- "$0")")
scratch=/home/odin/projects/kc-f07-client
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export PATH="$JAVA_HOME/bin:$PATH"
if (( $# != 2 )); then
    echo "Usage: $0 <remapped production Fabric jar> <new scratch build name>" >&2
    exit 2
fi
name=$2
[[ $name =~ ^build-[A-Za-z0-9_-]+$ && -d $scratch && $(realpath "$scratch") == "$scratch" ]]
production=$(realpath -e -- "$1")
[[ -f $production && $production == *.jar ]]
[[ $(stat -c '%a:%u' "$scratch") == "700:$(id -u)" ]]
work=$scratch/$name
mkdir -- "$work"
mkdir -- "$work/companion"
cp -- "$here/f07-client-companion/"{build.gradle,settings.gradle} "$work/companion/"
cp -a -- "$here/f07-client-companion/src" "$work/companion/"
cp -- "$production" "$work/f07-production.jar"
python3 "$here/f07_client_assets.py" --out "$work/assets"
free -g
# Child shell reads fresh memory after acquiring the lane and expands its own arguments.
# shellcheck disable=SC2016
flock -w 14400 /tmp/kc-jvm.lock bash -c '
    set -euo pipefail
    available=$(awk "/^MemAvailable:/ {print \$2}" /proc/meminfo)
    (( available >= 8 * 1024 * 1024 )) || { echo "Under 8 GiB available; not building" >&2; exit 1; }
    exec /usr/local/bin/gradle8 -p "$1/companion" --no-daemon --max-workers=4 --console=plain --offline \
        -PkcProductionJar="$1/f07-production.jar" -PkcAssets="$1/assets" clean remapJar
' bash "$work" 2>&1 | tee "$work/companion-build.log"
sha256sum "$work/f07-production.jar" "$work"/companion/build/libs/*.jar > "$work/input-sha256.txt"
cat -- "$work/input-sha256.txt"
