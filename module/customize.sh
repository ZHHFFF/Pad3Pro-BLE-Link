#!/system/bin/sh
. "$MODPATH/common.sh"
supported_tablet || abort "Requires a caihong / SM8650 tablet"
[ "$API" -ge 34 ] || abort "Requires Android 14 or later"
[ -x /data/adb/ksu/bin/busybox ] || abort "KernelSU BusyBox is required"
[ -x /system/bin/inotifyd ] || abort "Missing Android inotifyd"
set_perm "$MODPATH/service.sh" 0 0 0755
set_perm "$MODPATH/action.sh" 0 0 0755
set_perm "$MODPATH/common.sh" 0 0 0644
set_perm "$MODPATH/padlink.dex" 0 0 0444
