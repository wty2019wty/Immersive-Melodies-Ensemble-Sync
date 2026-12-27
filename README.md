# Immersive Melodies: Ensemble Sync

[![CI](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/ci.yml/badge.svg)](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/ci.yml)
[![Release](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/release.yml/badge.svg)](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/release.yml)
[![GitHub Release](https://img.shields.io/github/v/release/wty2019wty/Immersive-Melodies-Ensemble-Sync)](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/releases)

Immersive Melodies 的 **NeoForge 1.21.1 纯客户端附属模组**：在原版乐器选曲界面显示附近玩家与生物的演奏信息，并支持一键跟随。

## 功能

- **合奏侧栏**：集成在原版选曲界面左侧，按距离列出 `syncRange` 内的玩家与生物，支持滚轮滚动；悬停可查看乐器、曲目、状态、距离和已播放时间；屏幕过窄时自动隐藏。
- **合奏识别与对齐**：按曲目把附近正在演奏的玩家与生物（含自己）分组，侧栏显示“合奏中 (N)”。默认关闭原版 `autoSynchronize`，改用同曲目**最早开始者**优先的本地对齐。
- **聊天通知**：合奏开始/结束以及成员加入/退出时提示，带 0.5 秒稳定窗口避免刷屏。
- **跟随**：同步目标的曲目与播放/暂停状态，可选同步音轨；目标离开或超出两倍 `syncRange` 距离、切换曲目或收起乐器，以及自己手动操作时自动停止。

## 使用

打开乐器选曲界面，点击玩家或生物行，或点击 **跟随最近演奏者**；成功后界面自动关闭。

## 配置（客户端）

| 键 | 默认值 | 说明 |
| --- | --- | --- |
| `syncRange` | `48`（8–256） | 附近玩家与生物的扫描及合奏识别范围（方块） |
| `syncTracks` | `true` | 跟随时是否同步目标启用的音轨（会修改并保存你在此曲目上的音轨设置） |
| `forceDisableAutoSync` | `true` | 强制关闭原版 `autoSynchronize`，改用本模组的最早开始者对齐；关闭后由原版负责对齐 |

## 说明与限制

- 对齐只作用于**本地播放进度**，不会修改服务端已有的 `START_TIME`；且对齐基准（最早开始者）与写入目标都只限相机可听距离（原版 `maxAudibleDistance`，默认 48）内的演奏实体，侧栏与合奏分组仍使用 `syncRange`。
- 关闭 `forceDisableAutoSync` 后，本模组不再套用最早开始对齐，侧栏改为读取原版 `MelodyProgressManager` 中实际同步后的曲目与起始刻，显示结果与原版 `autoSynchronize` 的本地播放一致；此时跟随的播放位置由原版 `autoSynchronize` 负责（最晚开始者优先）。
- 合奏中已有更早开始者时，对同一曲目重新播放不会重启整个合奏（最早开始者时间线优先）；不同客户端可见范围不一致时，各自的本地对齐基准也可能不同。
- 合奏组只统计同维度、`syncRange` 内、正在演奏且曲目相同的可见玩家与生物。
- `syncTracks` 通过原版 `TrackToggleMessage` 修改服务端保存的个人音轨偏好，停止跟随后不会自动恢复。
- 未安装本模组的客户端仍使用原版同步逻辑，建议合奏成员都安装。
- 目标暂停位置只能近似镜像；只能操作自己手中的乐器。

## 构建

需要 Java 21。`libs/immersive_melodies-neoforge-0.8.6+1.21.1.jar` 仅作为编译/开发运行依赖，不会打进模组产物；模组要求 Immersive Melodies 版本在 `[0.8.6, 0.9.0)` 范围内。

```bash
# Windows
gradlew.bat build

# Linux / macOS
./gradlew build
```
