#!/usr/bin/env bash
# Parent/operator only. --check never starts a JVM or an X server.
set -euo pipefail
umask 077
here=$(dirname -- "$(realpath -- "$0")")
game=/home/odin/projects/kc-f07-client/game
prep=$here/f07_client_prep.py
java=/usr/lib/jvm/java-21-openjdk-amd64/bin/java

if [[ $# == 1 && $1 == --check ]]; then
    exec "$prep" verify
fi
if (( $# != 0 )); then
    echo "Usage: $0 [--check]" >&2
    exit 2
fi

limit=${F07_CLIENT_LIMIT_SECONDS:-900}
if [[ ! $limit =~ ^[1-9][0-9]{1,3}$ ]] || (( limit < 30 || limit > 3600 )); then
    echo 'F07_CLIENT_LIMIT_SECONDS must be 30..3600 (default 900)' >&2
    exit 2
fi

cd "$game"
unset DISPLAY WAYLAND_DISPLAY XAUTHORITY JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS CLASSPATH
unset DBUS_SESSION_BUS_ADDRESS XDG_RUNTIME_DIR XDG_SESSION_TYPE
export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe
export HOME=$game/home TMPDIR=$game/tmp
export XDG_CONFIG_HOME=$HOME/.config XDG_CACHE_HOME=$HOME/.cache XDG_DATA_HOME=$HOME/.local/share
export XDG_STATE_HOME=$HOME/.local/state

mem_ok() {
    free -g >&2
    # free -g reports integral GiB; use the exact kernel value for the cutoff.
    mem_floor
}

mem_floor() {
    local available
    available=$(awk '/^MemAvailable:/ {print $2}' /proc/meminfo)
    [[ $available =~ ^[0-9]+$ ]] && (( available >= 8 * 1024 * 1024 ))
}

mem_ok || { echo 'Below 8 GiB available; not launching' >&2; exit 1; }
exec 9</tmp/kc-jvm.lock
flock -w 14400 9
exec 8<.f07.lock
flock -n 8 || { echo 'F07 is already running or staging' >&2; exit 1; }
mem_ok || { echo 'Below 8 GiB available after lock acquisition; not launching' >&2; exit 1; }
"$prep" verify
[[ -x $java ]]

session=$(mktemp -d "$game/tmp/f07-x11.XXXXXXXX")
client_pid=
xpid=
stop_child() {
    local pid=$1 grace=$2 i
    [[ -n $pid ]] || return 0
    if kill -0 "$pid" 2>/dev/null; then
        kill -TERM "$pid" 2>/dev/null || true
        for ((i=0; i<grace; i++)); do
            kill -0 "$pid" 2>/dev/null || break
            sleep 1
        done
        if kill -0 "$pid" 2>/dev/null; then
            echo "F07 child $pid did not stop after ${grace}s; killing it" >&2
            kill -KILL "$pid" 2>/dev/null || true
        fi
    fi
    wait "$pid" 2>/dev/null || true
}
# This function is invoked by the EXIT trap, including on signal/deadline exits.
# shellcheck disable=SC2317
cleanup() {
    local rc=$?
    trap '' INT TERM HUP
    stop_child "$client_pid" 20
    stop_child "$xpid" 5
    rm -f -- "$session/display" "$session/launcher.pid" "$session/Xauthority"
    rmdir -- "$session" || true
    exit "$rc"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
trap 'exit 129' HUP

export XAUTHORITY=$session/Xauthority
touch "$XAUTHORITY"
ready=0
for ((display=144; display<=163; display++)); do
    [[ ! -e /tmp/.X${display}-lock && ! -e /tmp/.X11-unix/X${display} ]] || continue
    export DISPLAY=:$display
    printf 'add %s . %s\n' "$DISPLAY" "$(mcookie)" | xauth -q -f "$XAUTHORITY" source -
    Xvfb "$DISPLAY" -screen 0 1280x720x24 -nolisten tcp -noreset -auth "$XAUTHORITY" \
        8<&- 9<&- >>logs/f07-xvfb.log 2>&1 &
    xpid=$!
    for ((i=0; i<50; i++)); do
        kill -0 "$xpid" 2>/dev/null || break
        if timeout 1 xdpyinfo >/dev/null 2>&1 && kill -0 "$xpid" 2>/dev/null; then
            ready=1
            break
        fi
        sleep 0.1
    done
    (( ready )) && break
    stop_child "$xpid" 5
    xpid=
done
(( ready )) || { echo 'No private Xvfb :144..:163 started; see logs/f07-xvfb.log' >&2; exit 1; }

printf '%s\n' "$DISPLAY" > "$session/display"
printf '%s\n' "$$" > "$session/launcher.pid"
echo "F07 Xvfb: $DISPLAY ($session), operator stop: kill -TERM $$" >&2
mem_floor || { echo 'Below 8 GiB available before Java launch' >&2; exit 1; }
deadline=$(( SECONDS + limit ))
"$java" @client.args 8<&- 9<&- >logs/f07-client-console.log 2>&1 &
client_pid=$!
while kill -0 "$client_pid" 2>/dev/null; do
    mem_floor || { echo 'Available memory below 8 GiB; stopping F07' >&2; exit 1; }
    kill -0 "$xpid" 2>/dev/null || { echo 'F07 Xvfb exited; stopping client' >&2; exit 1; }
    (( SECONDS < deadline )) || { echo "F07 deadline (${limit}s); stopping client" >&2; exit 124; }
    sleep 1
done
rc=0
wait "$client_pid" || rc=$?
client_pid=
exit "$rc"
