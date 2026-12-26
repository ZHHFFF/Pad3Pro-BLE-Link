#!/system/bin/sh
# Android mksh closes high-numbered descriptors when it runs external flock.
if [ -n "${KSH_VERSION:-}" ]; then
    exec /data/adb/ksu/bin/busybox sh "$0" "$@"
fi
cd "${0%/*}" || exit 1
. ./common.sh
supported_tablet || exit 0
exec 9>.watch.lock || exit 1
flock -n 9 || exit 0

while active; do
    boot=$(getprop sys.boot_completed)
    [ "$boot" = 1 ] && break
    /data/adb/ksu/bin/resetprop -w --timeout 20 sys.boot_completed "$boot" >/dev/null 2>&1 || sleep 2
done
active || exit 0

# Start watching before the initial snapshot. Events during GATT queue in the pipe.
rm -f .session .input-events
mkfifo .input-events || exit 1
/system/bin/inotifyd - /dev/input:ndmy "$PWD:nm" > .input-events &
watcher=$!
trap 'kill "$watcher" 2>/dev/null; rm -f .input-events' EXIT
trap 'exit 0' INT TERM
exec 8<.input-events
rm -f .input-events

check_session() {
    active || exit 0
    case "$(session)" in
        0005:22D9:3869.*) apply_session auto ;;
        wired)
            # A wired session can coexist with the same BLE connection.
            # Forget a failed attempt on dock, retain confirmed sessions.
            if [ -r .session ]; then
                read -r previous outcome < .session
                [ "$outcome" = 0 ] || rm -f .session
            fi ;;
        *) rm -f .session ;;
    esac
}

sleep 2
check_session
while read -r event directory name <&8; do
    case "$directory/$name" in
        "$PWD/disable"|"$PWD/remove") exit 0 ;;
        /dev/input/event*|/dev/input/) ;;
        *) continue ;;
    esac
    # Group bursts of keyboard, media and touchpad nodes. No idle timer.
    while read -r -t 1 event directory name <&8; do
        case "$directory/$name" in
            "$PWD/disable"|"$PWD/remove") exit 0 ;;
        esac
    done
    check_session
done
