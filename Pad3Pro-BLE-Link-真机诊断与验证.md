# OPPO Pad 3 Pro 键盘蓝牙触控板真机诊断与验证

2026-12-23 · 个人版 1.0

## 修复结果

平板在蓝牙模式下恢复正常光标移动、双指滚动及点击。用户确认重启、磁吸有线使用、拆下切换、蓝牙关闭再打开后的上述功能均正常，并确认重连后手写笔正常。KernelSU 模块已经安装且启用，在真机重启后自动生效。

本次修复恢复键盘自身公布的 BLE 连接偏好参数。实际生效值为 **7.5 ms、peripheral latency 25、supervision timeout 5 s**。请求范围 7.5–11.25 ms 采用 AOSP 的间隔调整方式，保留外设偏好中的 latency 和 timeout。

## 设备和来源复核

- OPD2404 / OP5D77L1 / caihong，SM8650 / pineapple，Android 17 SDK 37，PixelOS seventeen，构建 20261128-1337，内核 6.1.182-g78f0d98a4380，KernelSU root。
- 键盘名称 OPPO Pad 3 Pro Keyboard，BLE HID VID:PID 22D9:3869，版本 0111；驱动 hid-multitouch。另有独立 OPPO Pencil 2 Pro，VID:PID 22D9:386A。
- 真机报告描述符读取 560 字节，SHA-256 `2b1220db138ee652e7a4bd218cf01abc2036051c6ffd02c450e59fe153042197`。
- 有线及蓝牙 MT X/Y 坐标 0–2764 / 0–1630，分辨率均为 23。Android InputReader dump 显示两者的 touchpad gesture converter 轴分辨率也是 23。IDC 仅有 `keyboard.orientationAware = 0`。
- PogoCheck 0.6 源包及 APK SHA-256 与用户提供的 timing 报告一致。已复核 PadProbe、PadData、ReportMap、设备识别和 Activity 采样流程。PogoCheck 根据内核 SYN_REPORT 及 MT 坐标更新计算相邻移动帧间隔，跳过未移动帧，其旧统计包括抬手期间的长间隔，且未设置 EVIOCSCLOCKID 或记录 MSC_TIMESTAMP。

## 诊断证据

### 1. 连接参数由主机改变，随后出现报告密集到达

本机初始 HCI 日志定位到该键盘连接 handle 1。连接先为 15 ms，然后平板发出 30–50 ms、latency 0、timeout 5 s 的请求，最终控制器返回 45 ms、latency 0。

旧版 PogoCheck 7 秒数据（用户提供）：

| 指标 | 磁吸有线 | 蓝牙原状 |
|---|---:|---:|
| 移动帧 | 581 | 759 |
| ≥40 ms 移动帧间隔 | 0 | 143 |
| 最大移动帧间隔 | 未报告 | 281 ms |
| SYN_DROPPED | 0 | 0 |

在本次 ADB 对照中，从单独的蓝牙触控板 event15 采得原始 getevent 时间戳。随后 root GATT 只读获取 GAP 特征 0x2A04，实际内容为四个无符号小端 16 位值 `[6,6,25,500]`，即首选 7.5 ms、latency 25、5 s。

本次单次试验请求 6–9、25、500，Android 回调确认 interval=6、latency=25、timeout=500、status=0，HCI 更新完成事件也确认同样结果。用户现场分别试验移动、滚动、点击，均恢复正常。

### 2. HCI 通知时间与内核移动帧一致变化

| 指标 | 原始蓝牙 | 恢复首选参数后 |
|---|---:|---:|
| HCI 连接间隔 | 45 ms | 7.5 ms |
| HCI ATT 通知计数（独立日志片段） | 1725 | 1607 |
| HCI 通知间隔中位数 | 0.528 ms | 7.514 ms |
| HCI 通知间隔 <2 ms | 1366/1724 (79.2%) | 91/1606 (5.7%) |
| HCI 通知间隔 ≥40 ms | 330/1724 | 54/1606 |
| 内核移动帧 | 1055 | 821 |
| 内核首尾移动帧跨度 | 14.986 s | 20.064 s |
| 全部内核移动间隔中位数 | 0.551 ms | 7.577 ms |
| 同一单指连续接触移动间隔中位数 | 0.543 ms | 7.567 ms |
| 同一单指间隔 <2 ms | 733/944 (77.6%) | 5/593 (0.8%) |
| 同一单指间隔 ≥40 ms | 191/944 (20.2%) | 4/593 (0.7%) |
| 同一单指间隔最大值 | 124.511 ms | 63.264 ms |
| SYN_DROPPED | 0 | 0 |

HCI 统计来自 Android 默认保留的 btsnooz 日志，ATT attribute 0x0032、L2CAP 声明通知值长 27 字节，与本机描述符中的触板报告长度相符。原状态通知 handle 1 与已辨认的键盘连接 handle 1 一致；重启后 handle 2 接受模块的特定参数请求并带有同一 attribute 和 27 字节通知值。日志仅保留 3 字节的通知 payload，无法逐字节核验完整报告。两段采样的时长、划动节奏及动作组合不同，不能把总数量直接作固定时长的吞吐量对照。全部移动间隔也含停手、点击或动作之间的间隔，单指连续接触统计减少了这项影响。

调整前后均出现大量移动数据，原状态以不到 2 ms 的密集通知伴随较大间隔为主，调整后中位数接近协商的 7.5 ms。HCI 已出现密集通知，所以 UHID、hid-multitouch 和 Android 手势计算不是批量到达的最早观测位置。相同的外设和 ROM 仅改动连接参数后，HCI 和 evdev 到达时间均改善，且用户确认光标功能恢复。

### 3. 相关源码与因果边界

- Bluetooth HOGP 缓存命中路径跳过完整服务发现，而 GAP PPCP 通常在发现服务时读取，随后校验、调整并交给 BTM/L2CAP 更新连接。已参考 [PixelOS Bluetooth bta_hh_le.cc](https://github.com/PixelOS-AOSP/android_packages_modules_Bluetooth/blob/seventeen/system/bta/hh/bta_hh_le.cc) 及 [LineageOS 对应参考版本](https://github.com/LineageOS/android_packages_modules_Bluetooth/blob/16e42f5086cb67730c873b0e83fe848664b70473/system/bta/hh/bta_hh_le.cc)。本机重启也出现 45 ms 再由模块恢复 7.5 ms 的现象，与首选参数未恢复的机制一致。目前没有 ROM 精确构建源码提交号或完整服务发现日志，缓存路径为有证据支持的解释，具体运行分支尚未直接追踪。
- HOGP ATT notify 根据报告条目添加 report ID，交给 bta_hh_co_data，再经 [Bluetooth UHID 输入](https://github.com/PixelOS-AOSP/android_packages_modules_Bluetooth/blob/seventeen/system/btif/co/bta_hh_co.cc)、[内核 UHID](https://github.com/LineageOS/android_kernel_oneplus_sm8650/blob/78f0d98a4380fb7f184b53da8c35edbffc909504/drivers/hid/uhid.c)、[匹配真机内核版本的 hid-multitouch](https://github.com/LineageOS/android_kernel_oneplus_sm8650/blob/78f0d98a4380fb7f184b53da8c35edbffc909504/drivers/hid/hid-multitouch.c) 输出内核输入帧。
- [EventHub](https://github.com/PixelOS-AOSP/android_frameworks_native/blob/seventeen/services/inputflinger/reader/EventHub.cpp) 可设置单调事件时钟。[HardwareStateConverter](https://github.com/PixelOS-AOSP/android_frameworks_native/blob/seventeen/services/inputflinger/reader/mapper/gestures/HardwareStateConverter.cpp) 将 SYN_REPORT 主机事件时间及可用的 MSC_TIMESTAMP 交给手势库。[HardwareProperties](https://github.com/PixelOS-AOSP/android_frameworks_native/blob/seventeen/services/inputflinger/reader/mapper/gestures/HardwareProperties.cpp) 使用内核报告的轴分辨率，[TouchpadInputMapper](https://github.com/PixelOS-AOSP/android_frameworks_native/blob/seventeen/services/inputflinger/reader/mapper/TouchpadInputMapper.cpp) 将合成的硬件状态送入手势解释器。极端不均匀的 dt 可以影响手势速度与输出，现有采样没有直接记录手势库各阶段输出和显示实际延迟。
- [ardyln/oneplus-pad2-keyboard-ble 的 ROM-NATIVE.md](https://github.com/ardyln/oneplus-pad2-keyboard-ble/blob/f0c9ed54d9dbd076fef134f390d939049661066a/docs/ROM-NATIVE.md) 记录海外键盘首选参数恢复及 45 ms 批次现象。该键盘描述符不同，故本次不采用其描述符内容或 IDC 灵敏度修正。

最可能的故障链为主机默认改为 45 ms → BLE/HCI 通知成批到达 → UHID/evdev 继承不均匀的帧间隔 → Android 手势及光标体验异常。实验支持连接参数恢复是有效修复。无法仅凭主机日志确定键盘固件的采样排队、控制器调度、无线重传各自占比；需要 BLE 空中捕获、外设扫描时间戳及更多链路追踪来进一步量化。

## 实施

模块 id 为 `pad3pro_ble_link`，安装 ZIP 包含 module.prop、service.sh、customize.sh、padlink.dex。已按当前个人设备的蓝牙地址、型号、名称、VID/PID、HID 版本及独立 UHID 触板节点绑定。

- 每次启动或发现新的目标 HID 会话时，检测磁吸触控板节点不存在才启动有界 root GATT 客户端，已经配对且连接、读取 GAP 并核实实测 PPCP 后才请求。
- 保留 latency=25 与 timeout=500，不使用 HIGH。当前回调参数未取得时，会在新会话中发出一次设备首选参数恢复请求；已经取得匹配回调参数时跳过请求。
- 最多等待 25 秒，确认成功更新参数后关闭 GATT。无配对调用、无 HID 策略变更、无描述符覆盖、无 InputReader 配置修改、无内核或固件刷写。
- 轮询间隔 3 秒，重连、磁吸拆下可能需等待数秒。模块状态日志保存在 `/data/adb/modules/pad3pro_ble_link/status.log`，每次操作刷新。

## 真实功能验收

| 场景 | 设备证据 | 用户确认 |
|---|---|---|
| 初次临时参数更新 | HCI 和 GATT 回调 7.5 ms/25/500 | 光标、滚动、点击均正常 |
| 安装并重启 | 12:06:27 模块自动运行，UHID .0001，exit=0；HCI 先 45 ms 再 7.5 ms | 重启后三项均正常 |
| 磁吸有线 | pogo_touchpad 出现；模块未重新发起更新 | 有线三项均正常 |
| 再拆下 | pogo_touchpad 消失，12:07:41 模块恢复，exit=0 | 蓝牙三项均正常 |
| 关闭蓝牙再打开 | 新 UHID .0003；12:08:51 模块恢复，12:08:54 回调确认，exit=0 | 蓝牙键盘与手写笔均正常 |

磁吸时本机蓝牙 HID 实例仍存在，因此额外进行了真正的蓝牙关闭/开启重连测试。手写笔和键盘在该测试后均重新出现独立 HID 实例。点击、滚动和用户看到的指针表现为现场人工验证，未录屏或量化屏幕端到端延迟。

## 安装与回退

本机已经安装有效模块，无需重复安装。其他同一台设备重装时可在 KernelSU Manager 本地安装 `Pad3Pro-BLE-Link-1.0-personal.zip`，之后重启；也可通过 ADB 推送 ZIP，再以 root 运行 `/data/adb/ksu/bin/ksud module install /data/local/tmp/<ZIP文件名>` 后重启。

回退时在 KernelSU Manager 停用或卸载 OPPO Pad 3 Pro BLE Link (personal)，随后重启平板。命令方式：

```sh
adb shell su -c '/data/adb/ksu/bin/ksud module disable pad3pro_ble_link'
adb reboot
```

移除可将 disable 换成 uninstall。重启后原始蓝牙主机逻辑继续负责协商，已验证的连接参数也随当前连接结束。未实际执行回退，以保留已验证的修复状态。

## 已知限制

- 个人版绑定本次键盘身份及实测 PPCP，其他键盘、地址变化、不同 ROM/API 或固件版本可能不适用，需要重新验证。模块拒绝未验证的 GAP 参数。
- 使用 Android 隐藏 GATT API，未来 ROM 更新可能改变 API 或权限。若更新失败，日志会记录超时或错误，并且每个检测到的会话只尝试一次。
- 未涵盖长时间待机、低电量、音频共存、无线干扰和多指复杂手势的长期稳定性。
- 使用短时间实测确认功能恢复，不能保证所有环境均能始终维持 7.5 ms。
- 源码压缩包经独立构建，与安装包及设备中的 dex SHA-256 均相同（`75b17657ee0261c048504e30959acb7603f215d38b6d1ebbcd8ea07ce26c75c9`）。

