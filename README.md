# 调性钢琴键盘（Tonality）· 浩科社区优化版 / Haoke Community Edition

[![License: GPL v3+](https://img.shields.io/badge/License-GPLv3%2B-blue.svg)](LICENSE)
[![Release](https://img.shields.io/badge/Version-1.3--haoke.3-c9a24e.svg)](https://www.haoke.org/software/de21e4296bc352b1)
[![Platform](https://img.shields.io/badge/Platform-Android%205.0%2B%20(API%2021%2B)-brightgreen.svg)](https://www.haoke.org/software/de21e4296bc352b1)

> **正式版下载与介绍页 / Official Download & Release Page**：  
> [https://www.haoke.org/software/de21e4296bc352b1](https://www.haoke.org/software/de21e4296bc352b1)

本仓库为免费开源安卓应用 **调性钢琴键盘（Tonality）浩科社区优化版** 的 GPL-3.0-or-later 对应源码仓库，基于上游开源项目 [sluedecke/tonality](https://github.com/sluedecke/tonality)（上游作者 Sascha Lüdecke，许可证 GPL-3.0-or-later；琴键视图架构源自 Andy Tockman 的 [Semitone](https://tck.mn/semitone/)）进行深度体验优化与本地化改造。

This repository publishes the complete GPL-3.0-or-later corresponding source code for **Tonality — Haoke Community Edition**, enhanced from upstream [sluedecke/tonality](https://github.com/sluedecke/tonality).

---

## 发行信息 / Release Metadata (`1.3-haoke.3`)

| 项目 / Field | 数值 / Value |
| --- | --- |
| 软件名称 / App Name | 调性钢琴键盘（Tonality）浩科社区优化版 |
| 版本号 / Version | `1.3-haoke.3` (`versionCode = 6`) |
| 独立包名 / Application ID | `net.currit.tonality.haoke`（可与 F-Droid 原版 `net.currit.tonality` 共存安装） |
| 兼容系统 / Min / Target SDK | Android 5.0+ (`minSdk 21`, `targetSdk 35`, `compileSdk 35`) |
| 支持架构 / Supported ABIs | 纯 Java 通用包：`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` |
| 开源许可证 / License | `GPL-3.0-or-later`（保留完整上游归属与许可声明） |
| 上游基准 / Upstream Base | `sluedecke/tonality` (`master@7a044c4`, F-Droid tag `version/1.2`) |
| 正式包文件大小 / APK Size | `3,767,160` bytes |
| 正式包 SHA-256 / APK SHA-256 | `1c5e3acfc8c899fea19d05ad1001b583dc9405165e98ec2def25346f0d5da6cf` |
| 签名证书 SHA-256 / Cert SHA-256 | `7cbf859fe4e7ea8816f51ed464965d326cabe118033666c373b1e66b44f37b18` |
| 签名更新通道 / Signed Update Feed | `haoke-client-updates-v2` (`Android` / `stable` / `keyId = haoke-updates-000ef7a45a5a58d5`) |
| 公开下载入口 / Download Entry | [https://www.haoke.org/software/de21e4296bc352b1](https://www.haoke.org/software/de21e4296bc352b1) |

---

## 核心优化与新增特性 / Key Enhancements

### 中文说明

1. **「施坦威黑金音乐厅」视觉重塑与中英双语体验**
   - 全量中英双语界面，随系统主语言自动切换；
   - 默认采用「黑金音乐厅（Obsidian Gold）」视觉风格与定制黑金钢琴图标，内置 4 套可切换主题：**黑金音乐厅、雅致浅色、经典绿金、高对比极简**；
   - 竖屏与横屏布局参数独立保存，支持单排/双排/三排叠加键盘与白键数量动态调节。
2. **纯 Android 低延迟多音色音频引擎**
   - 移除上游阻塞且易泄漏的 C++ FFmpeg + Oboe 路径，重构为纯 Android `AudioTrack` + `MediaCodec` 缓存 PCM 低延迟混音引擎；
   - 内置 4 种音色：**原声钢琴、柔和电钢、温暖风琴、拨弦木琴**；
   - 支持触键位置模拟力度（上轻下重）、轻触震动反馈（无需额外权限）、自然钢琴延音、长按持续合成音与 A4 标准音高调节。
3. **20 种音阶、顺阶和弦与黄金五度圈**
   - 分组提供 20 种实用音阶与中古教会调式，支持一键试听当前音阶；
   - 顶部顺阶和弦伴奏栏（`I`–`vii°`）与实时多指和弦识别 HUD；
   - 交互式黄金五度圈（外圈大调 / 内圈关系小调），并保留列表选择模式；
   - 交互式和弦字典与亮键试听，支持原位/转位与柱式和弦 / 分解琶音试听。
4. **防弹错、标注体系与伴奏练耳工具**
   - 防弹错锁调模式：**锁定调外键**与**仅显示调内音阶键（纯音阶键宽键排布）**；
   - 自由组合标注：琴键音名、仅标 C 键、黑键升降号（`C♯/D♭`）、音程标注、音阶简谱级数（`1–7`）及**首调/固定调唱名（Do Re Mi）**；
   - 内置采样级精准节拍器（40–220 BPM、2/4·3/4·4/4·6/8 拍号、点击测速）；
   - 听音与认键小练习（看名找键、听音辨音程、听音辨和弦）；
   - 纯本地旋律草稿录制与慢速亮键跟弹（`0.5× / 0.75× / 1.0×`、循环回放，无需麦克风权限）；
   - 支持零权限 USB OTG / 蓝牙 MIDI 外接键盘输入及延音踏板（Android 6.0+ / API 23+）。
5. **离线隐私与可验证签名更新**
   - 核心演奏、音阶、和弦、节拍器、练耳与旋律录制全部 100% 本地离线运行，无广告、无统计埋点；
   - 集成浩科社区版 `v2` Ed25519 签名更新检查（仅访问 `https://haoke.org` 单域只读获取签名元数据，客户端内置纯 Java Ed25519 验签与防回滚检查）。

### English Overview

- **Visual Redesign & Bilingual UI**: Complete Simplified Chinese & English localization, new Steinway-inspired *Obsidian Gold* aesthetic with matching custom adaptive icon, 4 switchable themes (*Obsidian Gold*, *Studio Light*, *Classic Gold*, *Minimal High-Contrast*), and independent portrait/landscape multi-row keyboard layouts.
- **Pure-Android Low-Latency Audio**: Replaced legacy C++ FFmpeg/Oboe path with a pure-Android `AudioTrack` + `MediaCodec` cached PCM mixer featuring 4 timbres (*Grand Piano*, *Electric Piano*, *Warm Organ*, *Acoustic Pluck*), vertical touch-velocity simulation, subtle zero-permission haptic feedback, natural sustain, continuous hold tone, and A4 reference pitch tuning.
- **Scales, Chords & Circle of Fifths**: 20 grouped scales and church modes with audio preview, 7-pad diatonic chord strip with real-time multi-touch chord recognition, interactive Circle of Fifths (major outer / relative minor inner), and an interactive Chord Dictionary with inversions and block/arpeggio key lighting.
- **Practice Studio & MIDI**: Anti-mistake *Lock Out-of-Scale* and *Scale Keys Only* wide-key modes, flexible note/sharp-flat/interval/Jianpu (`1–7`)/Movable & Fixed Solfège (`Do Re Mi`) labels, built-in Metronome (40–220 BPM, time signatures, Tap Tempo), 3-mode Ear & Key Practice quiz, zero-permission local Melody Sketch Recorder with `0.5× / 0.75× / 1.0×` follow-along key lighting, and USB OTG / Bluetooth MIDI input (API 23+).
- **Offline Privacy & Signed Updates**: Core features run 100% offline with zero ads or telemetry; optional Haoke Community Edition update checks strictly verify Ed25519-signed metadata from `https://haoke.org`.

---

## 本地构建 / Building from Source

需要 JDK 17 与 Android SDK（`compileSdk 35` / `build-tools 35.x`）：

```bash
# 构建调试版 / Build debug APK
./gradlew :app:assembleDebug

# 运行 JVM 单元测试（含 Ed25519 签名校验与防回滚测试）/ Run JVM unit tests
./gradlew :app:testReleaseUnitTest

# 构建正式未签名/签名发行版 / Build release APK
./gradlew :app:assembleRelease
```

> 说明：本仓库不包含任何签名私钥或凭证。若需自行签发正式 APK，请使用您自己的本地密钥并通过环境变量或本地忽略的签名配置注入。  
> Note: No signing keystores, passwords, or credentials are stored in this repository. Provide your own local signing configuration when building signed releases.

---

## 实机测试说明 / Real-Device Verification

`1.3-haoke.3` 正式签名包已在真机（`OnePlus PKG110`，Android 17，`1080×2376`，`zh-CN`）完成实测：

- 冷启动与主界面黑金双排琴键渲染正常（0 崩溃、0 裁切/重叠）；
- 顺阶和弦栏、交互式黄金五度圈、和弦字典与亮键试听、纯音阶键防弹错排布、内置节拍器、听音与认键小练习、旋律草稿录制及显示/音色设置均实测可用；
- 关于页点击「检查浩科版更新」实机完成 `https://haoke.org` Ed25519 签名校验（`revision = 1` / `status = published`）并正确提示「当前已是浩科版最新版本。」。

---

## 致谢与许可证 / Credits & License

- **上游项目 / Upstream**: [Tonality](https://github.com/sluedecke/tonality) by Sascha Lüdecke (`sascha@currit.net`), licensed under `GPL-3.0-or-later`.
- **琴键视图基础 / Keyboard View Base**: [Semitone](https://tck.mn/semitone/) by Andy Tockman, licensed under `GPL-3.0-or-later`.
- **钢琴采样 / Piano Samples**: University of Iowa Electronic Music Studios Musical Instrument Samples.
- **图标参考 / Icons**: Material Design Icons (`Apache-2.0`) & custom Haoke Obsidian Gold launcher artwork.
- **许可证全文 / Full License**: 详见仓库根目录 [LICENSE](LICENSE) 与上游说明 [README.adoc](README.adoc)。
