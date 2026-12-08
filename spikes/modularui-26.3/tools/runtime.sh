#!/usr/bin/env bash
set -euo pipefail
umask 077
here=$(cd -- "$(dirname -- "$0")" && pwd)
usage() {
    echo 'Usage: bash tools/runtime.sh --coordinated integrated NEW_OUT' >&2
    echo '   or: bash tools/runtime.sh --coordinated {dedicated|paired} NEW_OUT --accept-eula STAGE MODULARUI_JAR PROBE_JAR [--allow-disposable-offline]' >&2
    exit 64
}
[[ ${1:-} == --coordinated ]] || usage
mode=${2:-}; out=${3:-}; [[ -n $out ]] || usage
case "$mode" in
    integrated) [[ $# == 3 ]] || usage ;;
    paired|dedicated) [[ $# == 7 || $# == 8 ]] || usage; [[ $4 == --accept-eula ]] || usage ;;
    *) usage ;;
esac
offline=${8:-}; [[ -z $offline || $offline == --allow-disposable-offline ]] || usage
[[ $mode != paired || -n $offline ]] || usage
server_port=${KC13_SERVER_PORT:-25654}; yport=${KC13_YAMC_PORT:-25655}
display=${KC13_DISPLAY:-193}; scale=${KC13_GUI_SCALE:-2}
for p in "$server_port" "$yport"; do [[ $p =~ ^[1-9][0-9]{4}$ && $p -ge 25600 && $p -le 65535 ]] || usage; done
[[ $server_port != "$yport" && $display =~ ^[0-9]{3}$ && $display -ge 150 && $display -le 250 && $scale =~ ^[234]$ ]] || usage
avail() { awk '$1 == "MemAvailable:" {print $2}' /proc/meminfo; }
exec 9</tmp/kc-jvm.lock2
flock -w 300 9 || { echo 'JVM lock busy after 300 seconds' >&2; exit 75; }
(( $(avail) >= 8*1024*1024 )) || { echo 'Less than 8 GiB available' >&2; exit 75; }
unset JDK_JAVA_OPTIONS JAVA_TOOL_OPTIONS _JAVA_OPTIONS CLASSPATH MOD_CLASSES
mkdir -m 700 -- "$out"; out=$(realpath -- "$out")
if [[ $mode == integrated ]]; then exec bash "$here/client-launch.sh" "$out/client" "$yport" "$display" "$scale"; fi
stage=$(realpath -- "$5"); modular=$(realpath -- "$6"); probe=$(realpath -- "$7")
test -f "$stage/prepared"
run=$(mktemp -d /tmp/kc13-server.XXXXXX)
sp='' cp='' fd=''
cleanup() {
    local rc=$? clean=0
    if [[ -n $cp ]]; then kill -TERM "$cp" 2>/dev/null || true; wait "$cp" 2>/dev/null || true; fi
    if [[ -n $sp ]]; then
        if kill -0 "$sp" 2>/dev/null; then
            printf 'stop\n' >&"$fd" || true
            for _ in {1..80}; do kill -0 "$sp" 2>/dev/null || break; sleep .5; done
        fi
        if kill -0 "$sp" 2>/dev/null; then
            kill -TERM -- "-$sp" 2>/dev/null || true
            for _ in {1..16}; do kill -0 "$sp" 2>/dev/null || break; sleep .5; done
            kill -KILL -- "-$sp" 2>/dev/null || true
        fi
        if wait "$sp" && grep -q 'Stopping server' "$out/server.log"; then clean=1; fi
    fi
    rm -rf -- "$run"
    printf '%s removed\n' "$run" > "$out/runtime-removed.txt"
    if [[ -n $sp ]]; then
        if [[ $clean != 1 || -n $(ss -H -ltn "sport = :$server_port") ]]; then echo 'Unclean dedicated shutdown or lingering listener' >&2; rc=1; fi
        if [[ -s $out/class-load.log ]]; then
            grep -E '\[class,load\] (net\.minecraft\.client\.|brachy\.modularui\.client\.|dev\.yamc\.)' "$out/class-load.log" > "$out/forbidden-class-loads.txt" || :
            if [[ -s $out/forbidden-class-loads.txt ]] || ! grep -Fq '[class,load] brachy.modularui.' "$out/class-load.log" || ! grep -Fq '[class,load] net.calmingstorm.kc13probe.' "$out/class-load.log"; then
                echo 'Dedicated class-load audit failed; inspect evidence' >&2; rc=1
            fi
        else rc=1; fi
    fi
    exit "$rc"
}
trap cleanup EXIT
trap 'exit 130' INT HUP TERM
cd -- "$run"
mkdir home tmp mods
install=neoforge-26.3.0.119-installer.jar
args=libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt
printf '59c2e0cc29382afba2935f8314e42d5f4ce8b22b361a7ed27a15cedcd21a7309  %s\n' "$stage/$install" | sha256sum -c -
cp -a --reflink=auto -- "$stage/libraries" .
unzip -p "$stage/$install" data/unix_args.txt | diff -w - "$args"
sha256sum -c --quiet --strict "$stage/libraries.sha256"
[[ $(basename "$modular") != "$(basename "$probe")" ]]
unzip -p "$modular" META-INF/neoforge.mods.toml | grep -Eq '^\s*modId\s*=\s*["\x27]modularui["\x27]'
unzip -p "$probe" META-INF/neoforge.mods.toml | grep -Eq '^\s*modId\s*=\s*["\x27]kc13probe["\x27]'
cp -- "$modular" "$probe" mods/
sha256sum "$stage/$install" mods/* > "$out/sha256.txt"
online=true; [[ -z $offline ]] || online=false
cat > server.properties <<EOF
server-ip=127.0.0.1
server-port=$server_port
online-mode=$online
enable-rcon=false
enable-query=false
management-server-enabled=false
enable-status=true
level-name=kc13-disposable
level-type=minecraft:flat
generator-settings={"layers":[{"height":1,"block":"minecraft:bedrock"},{"height":2,"block":"minecraft:dirt"},{"height":1,"block":"minecraft:grass_block"}],"biome":"minecraft:plains"}
generate-structures=false
difficulty=peaceful
gamemode=creative
force-gamemode=true
view-distance=4
simulation-distance=4
max-players=1
EOF
cp server.properties "$out/server-properties-input.txt"
printf 'eula=true\n' > eula.txt
if [[ $mode == paired ]]; then
    python3 -c 'import hashlib,json,uuid; n="KC13Devon"; u=uuid.UUID(bytes=hashlib.md5(("OfflinePlayer:"+n).encode()).digest(),version=3); print(json.dumps([dict(uuid=str(u),name=n,level=2,bypassesPlayerLimit=False)]))' > ops.json
fi
[[ -z $(ss -H -ltn "sport = :$server_port") ]]
mkfifo console
exec {fd}<>console
setsid env -i PATH=/usr/bin:/bin LANG=C.UTF-8 HOME="$run/home" TMPDIR="$run/tmp" /usr/lib/jvm/java-25-openjdk-amd64/bin/java \
    -XX:ActiveProcessorCount=4 -Xmx1536m -Djava.awt.headless=true "-Duser.home=$run/home" "-Djava.io.tmpdir=$run/tmp" \
    "-Xlog:class+load=info:file=$out/class-load.log:uptime,level,tags:filecount=0" "@$args" --nogui <console >"$out/server.log" 2>&1 &
sp=$!
for ((i=0; i<480; i++)); do
    kill -0 "$sp" || { echo 'Dedicated server exited; inspect server.log' >&2; exit 1; }
    bind=$(ss -H -ltnp "sport = :$server_port")
    if [[ -n $bind ]]; then
        [[ $(wc -l <<< "$bind") -eq 1 && $bind == *"pid=$sp,"* ]]
        awk -v p="$server_port" '$4 == "127.0.0.1:"p || $4 == "[::ffff:127.0.0.1]:"p || $4 == "::ffff:127.0.0.1:"p { ok=1 } END { exit !ok }' <<< "$bind"
        owned=$(ss -H -ltnup | grep -F "pid=$sp,")
        [[ $(wc -l <<< "$owned") -eq 1 ]]
        if grep -Eq 'Done \([^)]+\)!' "$out/server.log"; then
            printf '%s\n' "$bind" > "$out/server-bind.txt"
            for key in "server-ip=127.0.0.1" "server-port=$server_port" "online-mode=$online" 'enable-rcon=false' 'enable-query=false' 'management-server-enabled=false'; do
                grep -Fxq "$key" server.properties
            done
            break
        fi
    fi
    sleep .5
done
[[ -s $out/server-bind.txt ]] || { echo 'Dedicated readiness timed out' >&2; exit 1; }
if [[ $mode == paired ]]; then
    export KC13_SERVER_OWNER=$sp
    bash "$here/client-launch.sh" "$out/client" "$yport" "$display" "$scale" "$server_port" &
    cp=$!; wait "$cp"; cp=
fi
