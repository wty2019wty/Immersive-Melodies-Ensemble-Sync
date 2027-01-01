# Immersive Melodies: Ensemble Sync

[![CI](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/ci.yml/badge.svg)](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/ci.yml)
[![Release](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/release.yml/badge.svg)](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/releases)
[![GitHub Release](https://img.shields.io/github/v/release/wty2019wty/Immersive-Melodies-Ensemble-Sync)](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/releases)

Immersive Melodies 的纯客户端附属模组（NeoForge 1.21.1），让你在演奏时看到附近玩家的演奏，并一键跟随他们合奏。

建议只安装在客户端，不需要装到服务器。

## 功能

- **看到附近的人在弹什么**：打开原版选曲界面，右页会列出附近玩家和生物的演奏曲目、乐器与距离。
- **合奏时对齐节拍**：大家弹同一首曲子时，自动对齐到最先开始的人那里，不会各弹各的。
- **合奏提醒**：有人加入或离开合奏、合奏开始或结束时，聊天栏会提示。
- **一键跟随**：跟任意玩家或生物演奏同一首曲子，自动同步曲目和暂停/恢复状态。可选同步对方的音轨。
- **收藏喜欢的曲子**：点曲名旁的星标收藏，收藏的曲子排在前面。
- **屏蔽不想听的声音**：翻到过滤页，可按曲目、乐器、生物或玩家屏蔽，本机不再播放；可随时取消或一键清空。已发出的音符可能还有一点尾音。

收藏和过滤设置保存在本机，所有世界共用。

## 使用

打开乐器选曲界面，点击玩家或生物那一行即可跟随；也可以点 **跟随最近演奏者**。成功后界面自动关闭。

## 配置

在客户端配置文件中改以下键，改完重启游戏生效：

| 键 | 默认值 | 说明 |
| --- | --- | --- |
| `syncRange` | `48`（8–256） | 能看到和识别合奏的距离（方块） |
| `syncTracks` | `true` | 跟随时同步对方启用的音轨（会改自己在这首歌上的音轨设置，且不会自动恢复） |
| `forceDisableAutoSync` | `true` | 开：用本模组的合奏对齐；关：用原版同步 |
| `ensembleChatNotifications` | `true` | 是否在聊天栏提示合奏开始/结束及成员加入/退出；关时静默记录，重新开启不补发关闭期间的变化 |

## 注意

- 只有装了本模组的玩家才能享受到合奏对齐；没装的朋友仍按原版方式听。合奏成员都装上效果最好。
- 对齐只影响你本地听到的进度，不影响服务器记录。
- 只能跟随自己手中乐器的曲子，暂停位置跟随无法做到逐刻精确。

## 开发者构建

需要 Java 21。Immersive Melodies 仅作编译依赖，不会打进产物，版本范围为 `[0.8.6, 0.9.0)`。依赖 jar 不入仓库，构建时自动从 Modrinth 下载到 `libs/` 并校验（见 `fetchImmersiveMelodies` 任务与 `gradle.properties`）。

```bash
gradlew build
```
