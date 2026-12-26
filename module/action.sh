#!/system/bin/sh
# Android mksh closes high-numbered descriptors when it runs external flock.
if [ -n "${KSH_VERSION:-}" ]; then
    exec /data/adb/ksu/bin/busybox sh "$0" "$@"
fi
cd "${0%/*}" || exit 1
. ./common.sh
echo "OPPO Pad 3 Pro BLE Link 1.2"
if [ -r status.log ]; then
    echo "Previous attempt / 上次结果"
    cat status.log
fi
supported_tablet && active || { echo "Inactive / 未启用"; exit 0; }
echo "Current state / 当前状态"
apply_session manual
result=$?
case "$result" in
    0) echo "Confirmed / 参数已确认" ;;
    2) echo "Skipped / 请拆下磁吸键盘并确认蓝牙触控板已连接"; exit 0 ;;
    *) echo "Failed / 恢复失败" ;;
esac
[ ! -r status.log ] || cat status.log
exit "$result"
