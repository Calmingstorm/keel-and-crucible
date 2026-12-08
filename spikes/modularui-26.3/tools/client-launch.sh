#!/usr/bin/env bash
# Internal entrypoint; runtime.sh owns the shared JVM lock throughout.
set -euo pipefail
umask 077
run=$1; port=$2; display=$3; scale=$4; server_port=${5:-}
root=$(cd -- "$(dirname -- "$0")/.." && pwd)
java=/usr/lib/jvm/java-25-openjdk-amd64/bin/java
md=$root/build/moddev
grep -xq '26.3.0.119' "$md/clientRunProgramArgs.txt"
grep -xq 'net.neoforged.fml.startup.Client' "$md/clientRunProgramArgs.txt"
if grep -Eiq '^--(quickPlay|server|port|gameDir|accessToken|uuid|username)' "$md/clientRunProgramArgs.txt"; then exit 65; fi
mkdir -- "$run"; cd -- "$run"
mkdir config mods home tmp xdg
jar='mods/yamcmcp-neoforge-0.10.1+26.3.jar'
if [[ -n ${KC13_YAMC_JAR:-} ]]; then cp -- "$KC13_YAMC_JAR" "$jar"; else
    curl --proto '=https' --proto-redir '=https' -fsSL --max-time 120 -o "$jar" 'https://github.com/TargetedEntropy/ya-minecraft-mcp/releases/download/v0.10.1/yamcmcp-neoforge-0.10.1%2B26.3.jar'
fi
printf '6ae8ab8ddff63e2248548849d641e43e25d1771e7bda8e071e947662b9bf361a  %s\n' "$jar" > yamc-sha256.txt
sha256sum -c yamc-sha256.txt
printf 'earlyWindowControl = false\n' > config/fml.toml
cat > config/yamcmcp-client.toml <<EOF
[server]
port = $port
bindAddress = "127.0.0.1"
requireToken = true
[tools]
enableActions = true
tasksOnMultiplayer = false
freecamOnMultiplayer = false
[push]
enabled = false
EOF
cat > options.txt <<EOF
pauseOnLostFocus:false
onboardAccessibility:false
tutorialStep:none
narrator:0
skipMultiplayerWarning:true
joinedFirstServer:true
soundCategory_master:0.0
fullscreen:false
guiScale:$scale
renderDistance:4
simulationDistance:5
maxFps:24
enableVsync:false
cloudStatus:"off"
EOF
export DISPLAY=:$display XAUTHORITY=$run/Xauthority XDG_RUNTIME_DIR=$run/xdg HOME=$run/home TMPDIR=$run/tmp
export PULSE_SERVER=none ALSOFT_DRIVERS=null LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe LP_NUM_THREADS=4
export VK_ICD_FILENAMES=/usr/share/vulkan/icd.d/lvp_icd.json VK_DRIVER_FILES=/usr/share/vulkan/icd.d/lvp_icd.json
test -r "$VK_DRIVER_FILES"
[[ ! -e /tmp/.X11-unix/X$display && ! -e /tmp/.X$display-lock ]]
[[ -z $(ss -H -ltn "sport = :$port") ]]
x='' game=''
# shellcheck disable=SC2317 # EXIT trap
cleanup() {
    local rc=$? pid
    for pid in "$game" "$x"; do
        [[ -n $pid ]] || continue
        if kill -TERM -- "-$pid" 2>/dev/null; then
            for _ in {1..32}; do kill -0 -- "-$pid" 2>/dev/null || break; sleep .25; done
            kill -KILL -- "-$pid" 2>/dev/null || true
        fi
        wait "$pid" 2>/dev/null || true
    done
    rm -f ready Xauthority config/yamcmcp-token.txt config/yamcmcp-connect.txt
    [[ ! -e /tmp/.X11-unix/X$display && ! -e /tmp/.X$display-lock ]]
    [[ -z $(ss -H -ltn "sport = :$port") ]]
    printf 'Client, Xvfb, listener and token removed.\n' > stopped
    exit "$rc"
}
trap cleanup EXIT
trap 'exit 130' INT HUP TERM
: > "$XAUTHORITY"
printf 'add %s MIT-MAGIC-COOKIE-1 %s\n' "$DISPLAY" "$(openssl rand -hex 16)" | xauth -q -f "$XAUTHORITY" source -
setsid Xvfb "$DISPLAY" -screen 0 1920x1080x24 -nolisten tcp -auth "$XAUTHORITY" >xvfb.log 2>&1 9<&- &
x=$!
for _ in {1..40}; do xdpyinfo >/dev/null 2>&1 && break; sleep .25; done
xdpyinfo >/dev/null
cat "$md/clientRunProgramArgs.txt" > client-program.args
printf '\n--gameDir\n.\n--width\n1920\n--height\n1080\n' >> client-program.args
props=()
if [[ -n $server_port ]]; then
    [[ -s $run/../server-bind.txt && -n ${KC13_SERVER_OWNER:-} ]]
    s_bind=$(ss -H -ltnp "sport = :$server_port")
    [[ $s_bind == *"pid=$KC13_SERVER_OWNER,"* ]]
    awk -v p="$server_port" '($4 == "127.0.0.1:"p || $4 == "[::ffff:127.0.0.1]:"p || $4 == "::ffff:127.0.0.1:"p) { ok++ } END { exit !(ok == 1 && NR == 1) }' <<< "$s_bind"
    printf '%s\n' --username KC13Devon --offlineDeveloperMode --quickPlayMultiplayer "127.0.0.1:$server_port" >> client-program.args
else
    printf '%s\n' --disableMultiplayer >> client-program.args
    props=(-Dyamcmcp.devAutoWorld=KC13 -Dyamcmcp.devFlatWorld=true -Dyamcmcp.devSeed=20261207)
fi
folders="kc13probe%%$root/build/classes/java/probe:kc13probe%%$root/build/resources/probe:modularui%%$root/build/classes/java/main:modularui%%$root/build/resources/main"
setsid "$java" -XX:ActiveProcessorCount=4 "-Duser.home=$HOME" "-Djava.io.tmpdir=$TMPDIR" "${props[@]}" \
    "@$md/clientRunClasspath.txt" "@$md/clientRunVmArgs.txt" "-Dfml.modFolders=$folders" \
    net.neoforged.devlaunch.Main "@$run/client-program.args" >client.log 2>&1 &
game=$!
printf '%s\n' "$port" > yamc-port
printf '%s\n' "$game" > client-pid
printf '%s\n' "$DISPLAY" > client-display
for ((i=0; i<480; i++)); do
    kill -0 "$game" || { wait "$game"; exit 1; }
    bind=$(ss -H -ltnp "sport = :$port")
    if [[ -n $bind ]]; then
        [[ $(wc -l <<< "$bind") -eq 1 && $bind == *"pid=$game,"* ]]
        awk -v p="$port" '$4 == "127.0.0.1:"p || $4 == "[::ffff:127.0.0.1]:"p || $4 == "::ffff:127.0.0.1:"p { ok=1 } END { exit !ok }' <<< "$bind"
        owned=$(ss -H -ltnup | grep -F "pid=$game,")
        [[ $(wc -l <<< "$owned") -eq 1 ]]
        if [[ -n $server_port ]]; then
            grep -q "Connecting to 127.0.0.1, $server_port" client.log && grep -q 'KC13Devon joined the game' "$run/../server.log" && target=1 || target=0
        else
            grep -qi 'Starting integrated minecraft server' client.log && target=1 || target=0
        fi
        if [[ $target == 1 && -s config/yamcmcp-token.txt ]] && grep -q 'Using graphics backend Vulkan.*llvmpipe' client.log; then
            printf '%s\n' "$bind" > yamc-bind.txt
            touch ready
            echo "Client ready: $run"
            break
        fi
    fi
    sleep .5
done
[[ -f ready ]] || { echo 'Client readiness timed out; inspect client.log' >&2; exit 1; }
for _ in {1..900}; do
    if ! kill -0 "$game" 2>/dev/null; then wait "$game"; exit; fi
    available=$(awk '$1 == "MemAvailable:" {print $2}' /proc/meminfo)
    (( available >= 8*1024*1024 )) || { echo 'Less than 8 GiB available' >&2; exit 75; }
    sleep 1
done
echo 'UI session deadline exceeded' >&2
exit 1
