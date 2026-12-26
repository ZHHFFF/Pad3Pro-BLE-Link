#!/system/bin/sh
# Sourced with the module directory as the working directory.
umask 077

supported_tablet() {
    [ "$(getprop ro.board.platform)" = pineapple ] || return 1
    [ "$(getprop ro.soc.model)" = SM8650 ] || return 1
    case "$(getprop ro.product.model)" in
        OPD2404|OPD2403) return 0 ;;
        *) [ "$(getprop ro.custom.device)" = caihong ] ;;
    esac
}

active() {
    [ ! -e disable ] && [ ! -e remove ] && [ -z "$(getprop sys.shutdown.requested)" ]
}

# Cheap event filter only. The helper independently verifies all identity fields.
session() {
    awk '
        BEGIN { RS=""; FS="\n" }
        /N: Name="pogo_touchpad"/ || /Bus=0019 Vendor=22d9 Product=3869/ { wired=1 }
        /Bus=0005 Vendor=22d9 Product=3869 / &&
        /N: Name="OPPO Pad 3 Pro Keyboard Touchpad"/ {
            count++
            for (i=1; i<=NF; i++) {
                if ($i ~ /^S: Sysfs=.*\/uhid\/0005:22D9:3869\.[0-9A-Fa-f]+\/input\/input[0-9]+$/) {
                    n=split($i, part, "/")
                    device=part[n-2]
                }
            }
        }
        END {
            if (wired) print "wired"
            else if (count>1) print "ambiguous"
            else if (device) print device
            else print "absent"
        }
    ' /proc/bus/input/devices
}

# Read just the last pogo notification on an actual connection attempt.
# The helper gets it via stdin. No addresses in arguments, state files or logs.
pogo_event() {
    /system/bin/dmesg 2>/dev/null | grep -F 'POGO_KB:send uevent:' | tail -n 1 | sed 's/ report_sn=.*$//'
}

apply_session() (
    exec 7>.apply.lock || exit 1
    flock 7 || exit 1
    active || exit 2
    target=$(session) || exit 2
    case "$target" in
        0005:22D9:3869.*) ;;
        *) echo "Touchpad: $target. No update."; exit 2 ;;
    esac
    if [ "$1" = auto ] && [ -r .session ]; then
        read -r previous outcome < .session
        [ "$previous" != "$target" ] || exit 0
    fi
    echo "Touchpad: $target"
    for delay in 0 2 5; do
        [ "$delay" = 0 ] || sleep "$delay"
        active && [ "$(session)" = "$target" ] || exit 2
        {
            date
            echo "HID $target, retry delay ${delay}s"
            pogo_event | CLASSPATH="$PWD/padlink.dex" timeout -k 2 25 app_process /system/bin PadLink apply "$target" 2>/dev/null
            code=$?
            echo "exit=$code"
        } > status.tmp
        mv -f status.tmp status.log
        case "$code" in
            75|124|137|143) ;;
            *) break ;;
        esac
    done
    # A skipped attempt can reflect a dock transition midway through GATT.
    if [ "$code" != 2 ] && active && [ "$(session)" = "$target" ]; then
        echo "$target $code" > .session
    fi
    exit "$code"
)
