#!/usr/bin/env bash
# Cold Linux dedicated smoke. The template must be a verified vanilla NeoForge
# server installation with no mods. Every test gets its own private copy.
set -euo pipefail
if [[ $# -lt 3 ]]; then
    echo 'Usage: bash tools/smoke-263-packaged.sh SERVER_TEMPLATE MOD_JAR NEW_EVIDENCE_DIR [EXTRA_LOG_MARKER [EXTRA_MOD_JAR...]]' >&2
    exit 64
fi
template=$(realpath -e -- "$1")
jar=$(realpath -e -- "$2")
evidence=$(realpath -m -- "$3")
extra_marker=${4:-}
extra_jars=()
if (( $# > 4 )); then
    for path in "${@:5}"; do extra_jars+=("$(realpath -e -- "$path")"); done
fi
export JAVA_HOME=${JAVA25_HOME:-/usr/lib/jvm/java-25-openjdk-amd64}
args='libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt'
[[ -f "$template/$args" && -f "$jar" ]]
[[ ! -d "$template/mods" || -z $(find "$template/mods" -mindepth 1 -print -quit) ]]
umask 077
mkdir -- "$evidence"
exec 9<"${KC_JVM_LOCK:-/tmp/kc-jvm.lock2}"
flock -w 14400 9
free -g
available_kib() { awk '$1 == "MemAvailable:" {print $2; exit}' /proc/meminfo; }
minimum=$((8 * 1024 * 1024))
(( $(available_kib) >= minimum )) || { echo 'Below 8 GiB available' >&2; exit 75; }
scratch=$(mktemp -d)
job=''
cleanup() {
    if [[ -n "$job" ]] && kill -0 "$job" 2>/dev/null; then
        kill -TERM -- "-$job" 2>/dev/null || true
        sleep 2
        kill -KILL -- "-$job" 2>/dev/null || true
        wait "$job" 2>/dev/null || true
    fi
    rm -rf -- "$scratch"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
cd -- "$scratch"
cp -a --reflink=auto -- "$template/libraries" libraries
mkdir mods home tmp
cp -- "$jar" mods/
for path in "${extra_jars[@]}"; do
    [[ ! -e "mods/${path##*/}" ]]
    cp -- "$path" mods/
done
sha256sum mods/*.jar > "$evidence/artifact.sha256"
printf 'eula=true\n' > eula.txt
cat > server.properties <<'EOF'
server-ip=127.0.0.1
server-port=25656
online-mode=true
enforce-secure-profile=true
enable-rcon=false
enable-query=false
level-name=k14-smoke
level-type=minecraft:flat
view-distance=2
simulation-distance=2
EOF
cp server.properties "$evidence/server.properties"
mkfifo console
exec 8<>console

# Bring up only lo in a new unprivileged network namespace. The process has
# neither access to the campaign LAN nor a route to Mojang or the internet.
# shellcheck disable=SC2016
setsid -w unshare --user --map-root-user --net bash -ec '
    ip link set lo up
    ip -brief address > "$1/network-namespace.txt"
    ip route > "$1/routes.txt"
    readlink /proc/self/ns/net > "$1/server-netns.txt"
    env -i PATH=/usr/bin:/bin LANG=C.UTF-8 HOME="$PWD/home" TMPDIR="$PWD/tmp" \
        "$2/bin/java" -Xmx1536m -XX:ActiveProcessorCount=4 -Djava.awt.headless=true \
        "-Duser.home=$PWD/home" "-Djava.io.tmpdir=$PWD/tmp" "@$3" nogui < console &
    java_pid=$!
    until grep -Fq "For help, type" "$1/server.log"; do
        if ! kill -0 "$java_pid" 2>/dev/null; then wait "$java_pid"; exit 1; fi
        sleep 1
    done
    ss -H -ltn > "$1/listeners.txt"
    touch "$1/ready"
    wait "$java_pid"
' bash "$evidence" "$JAVA_HOME" "$args" < console > "$evidence/server.log" 2>&1 &
job=$!

deadline=$((SECONDS+120))
while [[ ! -f "$evidence/ready" ]]; do
    (( SECONDS < deadline )) || { echo 'Server did not become ready' >&2; exit 1; }
    kill -0 "$job" 2>/dev/null || { tail -80 "$evidence/server.log" >&2; exit 1; }
    (( $(available_kib) >= minimum )) || { echo 'Below 8 GiB available' >&2; exit 75; }
    sleep 1
done
# Java may expose the IPv4 loopback bind as an IPv4-mapped IPv6 socket.
awk '$4 == "127.0.0.1:25656" || $4 == "[::ffff:127.0.0.1]:25656" {found++} END {exit ! (NR == 1 && found == 1)}' \
    "$evidence/listeners.txt"
grep -Fq 'K&C 26.3 port bootstrap: gtceu:bootstrap' "$evidence/server.log"
if [[ -n "$extra_marker" ]]; then
    grep -Fq -- "$extra_marker" "$evidence/server.log"
    # NeoForge also supplies its own nested libraries. Check the precise
    # dependency and parent rather than assuming an aggregate loader count.
    grep -Eq '^ - com\.tterrag\.registrate \(jar\(mods/[^ ]+\.jar > (com\.keel\.crucible\.)?registrate-26\.3-[^ ]+\.jar\)\)$' "$evidence/server.log"
    [[ $(grep -c '^ - com\.tterrag\.registrate ' "$evidence/server.log") -eq 1 ]]
fi
printf 'stop\n' >&8
deadline=$((SECONDS+45))
while kill -0 "$job" 2>/dev/null; do
    (( SECONDS < deadline )) || { echo 'Server did not stop cleanly' >&2; exit 1; }
    (( $(available_kib) >= minimum )) || { echo 'Below 8 GiB available' >&2; exit 75; }
    sleep 1
done
wait "$job"
job=''
grep -Fq 'Stopping server' "$evidence/server.log"
grep -Fq 'Saving worlds' "$evidence/server.log"
grep -Fq 'Closing FML Loader' "$evidence/server.log"
cleanup
trap - EXIT
printf '%s\n' 'Disposable world and runtime removed.' > "$evidence/cleanup.txt"
printf 'Packaged dedicated smoke passed: %s\n' "$evidence"
