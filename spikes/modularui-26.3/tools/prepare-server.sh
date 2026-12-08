#!/usr/bin/env bash
# Install the pinned official server into a fresh private staging directory. Does not boot it.
set -euo pipefail
umask 077
if [[ ${1:-} != --coordinated || $# -lt 2 || $# -gt 3 ]]; then
    echo 'Usage after JVM coordination: bash tools/prepare-server.sh --coordinated NEW_DIR [LOCAL_INSTALLER]' >&2
    exit 64
fi
java=/usr/lib/jvm/java-25-openjdk-amd64/bin/java
name=neoforge-26.3.0.119-installer.jar
sha=59c2e0cc29382afba2935f8314e42d5f4ce8b22b361a7ed27a15cedcd21a7309
local_jar=${3:-}
mkdir -m 700 -- "$2"
stage=$(realpath -- "$2")
if [[ -n $local_jar ]]; then
    cp -- "$local_jar" "$stage/$name"
else
    curl --proto '=https' --proto-redir '=https' -fsSL --max-time 120 --retry 2 \
        -o "$stage/$name" "https://maven.neoforged.net/releases/net/neoforged/neoforge/26.3.0.119/$name"
fi
cd -- "$stage"
printf '%s  %s\n' "$sha" "$name" | sha256sum -c -
mkdir home tmp
# Keep a descriptor open until Java exits. Wait only for the coordinated slot.
exec 9</tmp/kc-jvm.lock2
flock -w 300 9 || { echo 'JVM lock busy for 300 seconds.' >&2; exit 75; }
available=$(awk '$1 == "MemAvailable:" {print $2}' /proc/meminfo)
(( available >= 8 * 1024 * 1024 )) || { echo 'Below 8 GiB available' >&2; exit 75; }
timeout --signal=TERM --kill-after=10s 900s env -i PATH=/usr/bin:/bin LANG=C.UTF-8 HOME="$stage/home" TMPDIR="$stage/tmp" \
    "$java" -Xmx1536m -XX:ActiveProcessorCount=4 -Djava.awt.headless=true \
    "-Duser.home=$stage/home" "-Djava.io.tmpdir=$stage/tmp" -jar "$name" --install-server "$stage" 2>&1 | tee install.log
unzip -p "$name" data/unix_args.txt | diff -w - libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt
# Inventory exact installed bytes before making them available to the runtime supervisor.
find libraries -type f -print0 | sort -z | xargs -0 sha256sum > libraries.sha256
test -s libraries.sha256
printf '%s  %s\n' "$sha" "$name" > installer.sha256
touch prepared
