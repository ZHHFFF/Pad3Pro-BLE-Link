# Pad3Pro BLE Link v1.2

[下载 KernelSU 模块 · Download module](https://github.com/ZHHFFF/Pad3Pro-BLE-Link/releases/download/v1.2/Pad3Pro-BLE-Link-1.2.zip) · [Releases](https://github.com/ZHHFFF/Pad3Pro-BLE-Link/releases) · [简体中文](#简体中文) · [English](#english)

## 简体中文

修复一加平板 Pro 刷入类原生系统后，OPPO Pad 3 Pro 键盘通过蓝牙连接时触控板严重卡顿的问题。适用于磁吸有线正常、拆下后蓝牙能自动连接、指针移动却断断续续的情况。

**v1.2 自动识别键盘，无需填写 MAC 地址。** “通用”指同型号的不同键盘可以使用同一个安装包。每次识别时，模块都要求系统已经完成配对、蓝牙连接并创建触控板设备。

### 兼容范围

- 已在 OnePlus Pad Pro（OPD2404，caihong，SM8650）和 PixelOS 17 上运行辅助程序。安装脚本也接受同平台 OPD2403，尚未在该机型上验证。
- 需要 Android 14 及以上、KernelSU 或兼容的 SukiSU 环境、KernelSU BusyBox 和系统 `inotifyd`。ROM 必须提供所需的隐藏蓝牙接口。
- 键盘名称须为 `OPPO Pad 3 Pro Keyboard`，蓝牙 HID 标识须为 `22D9:3869`，并提供独立的多点触控板节点。其他固件或不同名称的海外键盘可能不匹配。

### 安装、检查与回退

1. 先确认键盘已配对且能通过蓝牙自动连接。从 [v1.2 发布页](https://github.com/ZHHFFF/Pad3Pro-BLE-Link/releases/tag/v1.2) 下载 **Pad3Pro-BLE-Link-1.2.zip**。GitHub 自动生成的 Source code 压缩包用于构建。
2. 在 KernelSU 管理器中选择本地安装，完成后重启。旧版使用相同模块 ID，可直接覆盖升级。
3. 拆下磁吸键盘，等待数秒，检查单指移动、双指滚动和点击。在管理器中点 **操作** 可查看上次结果，并在蓝牙触板符合条件时手动重试。
4. 如需回退，停用或卸载 **OPPO Pad 3 Pro BLE Link** 并重启。模块只调整当前连接参数，配对、HID 描述符和有线输入配置由系统管理。

最近一次尝试记录在 `/data/adb/modules/pad3pro_ble_link/status.log`。日志时间可能早于当前连接，点操作可重新检查。退出码 `0` 表示参数已确认，`2` 表示跳过，`3` 表示参数或平台不兼容，`75` 表示暂时失败。

### 如何识别键盘

模块启动时检查一次，之后阻塞等待输入设备节点变化。按键、移动指针和手写不会触发目录监听。磁吸期间跳过调整。

- 有可读取的近期拆离记录时，模块从内核日志中提取 Pogo 驱动上报的 `mac_addr`，与当前蓝牙触控板及其 UHID 父设备核对。记录有效期为 120 秒的系统运行时间，深度睡眠时间除外。
- 开机时已拆离或驱动日志不可用时，模块使用当前唯一匹配的蓝牙触控板。候选有多个、地址冲突或出现有线节点时跳过。模块不扫描附近设备，地址只在运行时使用。
- 读取 GAP 特征 `0x2A04`。仅当首选参数与实测值 `[6, 6, 25, 500]` 一致时，才请求 7.5–11.25 ms 间隔、外设延迟 25、监督超时 5 秒，并等待回调确认。
- 暂时性 GATT 故障最多再试两次，分别等待 2 秒和 5 秒。已确认的同一 UHID 实例会跳过重复自动请求。若系统后来又改变参数，可点 **操作** 手动恢复。

### 实测与限制

在最初的实机对照中，恢复首选参数后，单指连续接触时 ≥40 ms 的移动间隔从 191/944 降至 4/593。v1.2 的平板临时运行确认了蓝牙触控板自动识别、GAP 读取和 7.5 ms / latency 25 回调。独立核对过该机的 Pogo 拆离地址与蓝牙触板地址。v1.2 完整安装后的冷启动、近期拆离路径端到端表现、其他键盘和长期功耗仍待实测。

[早期真机报告](Pad3Pro-BLE-Link-真机诊断与验证.md) · [原始测试证据](Pad3Pro-BLE-Link-真机测试证据.zip)

## English

This KernelSU module addresses severe Bluetooth touchpad stutter with the OPPO Pad 3 Pro Keyboard on a OnePlus Pad Pro running an AOSP-based ROM. It targets keyboards that work over the pogo connector and reconnect over Bluetooth but barely move the pointer.

**v1.2 detects the keyboard automatically.** The same ZIP works across matching keyboard units without a hardcoded MAC address. The ROM must already pair the keyboard, connect it and create a Bluetooth touchpad.

### Compatibility

- The helper ran on a OnePlus Pad Pro (OPD2404, caihong, SM8650) with PixelOS 17. The installer also accepts the OPD2403 on this platform. That model remains untested.
- Requires Android 14 or later, KernelSU or a compatible SukiSU installation, KernelSU BusyBox, Android `inotifyd` and the hidden Bluetooth APIs used by the helper.
- The keyboard must identify itself as `OPPO Pad 3 Pro Keyboard` with Bluetooth HID ID `22D9:3869` and a separate multitouch touchpad. Different firmware or international models with other names may be skipped.

### Install, check and roll back

1. Confirm that the keyboard is paired and reconnects over Bluetooth. Download **Pad3Pro-BLE-Link-1.2.zip** from the [v1.2 release](https://github.com/ZHHFFF/Pad3Pro-BLE-Link/releases/tag/v1.2). GitHub's Source code archives are for building.
2. Install the ZIP in KernelSU Manager and reboot. The module ID is the same as in previous versions, so you can upgrade in place.
3. Detach the keyboard, wait a few seconds and try moving, scrolling and clicking. **Action** displays the last result and retries on an eligible detached keyboard.
4. To roll back, disable or uninstall **OPPO Pad 3 Pro BLE Link** and reboot. The module adjusts the current link. Android manages bonding, HID descriptors and wired input.

The latest attempt is recorded in `/data/adb/modules/pad3pro_ble_link/status.log`. Check the timestamp or press **Action** to refresh. Exit codes are `0` for confirmed parameters, `2` for skipped, `3` for unsupported parameters or platform, and `75` for temporary failure.

### Keyboard identification

The service checks once at startup and then waits for input device nodes to change. Typing, moving the pointer and writing with the stylus do not trigger directory events. The service skips tuning while docked.

- If a recent detach record is available, the helper checks the pogo driver's `mac_addr` from the kernel log against the live Bluetooth touchpad and its UHID parent. The record expires after 120 seconds of uptime excluding deep sleep.
- When booting detached or when the log is unavailable, the helper uses the single matching live touchpad. Multiple candidates, conflicting addresses or a wired node cause it to skip. It uses addresses in memory and performs no nearby BLE scan.
- It reads GAP characteristic `0x2A04`. Only the verified preferences `[6, 6, 25, 500]` allow a request for a 7.5–11.25 ms interval, peripheral latency 25 and a 5 s supervision timeout. The helper waits for confirmation.
- Transient GATT failures get up to two retries after 2 and 5 seconds. The service suppresses duplicate automatic updates for a confirmed UHID instance. Use **Action** if Android changes that link again.

### Measurements and limits

In the original hardware comparison, single-contact movement gaps of at least 40 ms fell from 191/944 to 4/593. A temporary v1.2 run on the tablet confirmed automatic live HID detection, a GAP read and a 7.5 ms / latency 25 callback. The pogo detach address was independently matched to the Bluetooth touchpad. A full v1.2 cold boot after installation, the complete recent-detach path, other keyboard units and long-term power use still need hardware validation.

[Original hardware report in Chinese](Pad3Pro-BLE-Link-真机诊断与验证.md) · [Test evidence](Pad3Pro-BLE-Link-真机测试证据.zip)

## 构建 · Build

使用 JDK 17、Android SDK Platform 35、Build Tools 35.0.0 和 zip，设置 `JAVA_HOME`、`ANDROID_HOME` 后运行下方命令。

Use JDK 17, Android SDK Platform 35, Build Tools 35.0.0 and zip. Set `JAVA_HOME` and `ANDROID_HOME`, then run the following command.

```sh
./build.sh
```

## 参考 · References

- [ardyln/oneplus-pad2-keyboard-ble](https://github.com/ardyln/oneplus-pad2-keyboard-ble) — Pogo 键盘识别和连接参数恢复思路 · Pogo keyboard identification and BLE interval recovery
- [PixelOS Bluetooth HOGP](https://github.com/PixelOS-AOSP/android_packages_modules_Bluetooth/blob/seventeen/system/bta/hh/bta_hh_le.cc) — 服务缓存和首选参数处理 · Service caching and preferred parameters
