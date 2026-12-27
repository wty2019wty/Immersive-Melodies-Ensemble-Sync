# Immersive Melodies: Ensemble Sync

[![CI](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/ci.yml/badge.svg)](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/ci.yml)
[![Release](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/release.yml/badge.svg)](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/release.yml)
[![GitHub Release](https://img.shields.io/github/v/release/wty2019wty/Immersive-Melodies-Ensemble-Sync)](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/releases)

Immersive Melodies 的 **NeoForge 1.21.1 纯客户端附属模组**：在原版乐器选曲界面展示附近玩家与生物的曲目，并一键在本地跟随对方的播放进度。

## 功能

- **合奏侧栏（集成在原版选曲界面）**：打开 Immersive Melodies 的乐器选曲界面时，左侧自动出现合奏侧栏：
  - 按距离列出 `syncRange` 内的玩家与生物，显示状态颜色圆点、名称和曲目名；超出可见区域时可滚轮滚动，并显示总数量；
  - 悬停显示乐器、完整曲目名、状态、距离和已播放时间；
  - 点击玩家或生物行即可跟随；底部 **跟随最近演奏者** 按钮优先选择最近的正在演奏者，否则选择最近的对象；
  - 屏幕太窄放不下时自动隐藏侧栏。
- **合奏聊天通知**：附近形成合奏时在聊天栏提示状态变化：
  - 合奏开始：`[合奏] 合奏开始：曲目（成员A、你）`；
  - 成员加入：`[合奏] 成员X 加入了合奏：曲目（3 位成员）`；
  - 成员退出：`[合奏] 成员X 退出了合奏：曲目（2 位成员）`；
  - 合奏结束：`[合奏] 合奏结束：曲目`；
  - 只在合奏组成员变化时提示，不会重复刷屏。
- **本地合奏对齐**：按曲目把附近正在演奏的玩家与生物（包含自己）分为合奏组，统一对齐到组内**最早开始者**的时间线；侧栏状态显示为“合奏中 (N)”，已播放时间按对齐后的有效起始刻计算。
- **跟随**：开始跟随时通过原版 `ItemActionMessage` 把服务端乐器切到同一曲目并同步播放/暂停状态；`syncTracks` 开启时通过原版 `TrackToggleMessage` 同步目标启用的音轨；目标暂停/恢复时同步暂停/恢复。
- **自动停止跟随**：目标超出 `syncRange` 两倍距离、离开、切换曲目或收起乐器，或自己手动暂停/恢复/切歌/取消选择时自动停止。


## 使用

- 打开原版 Immersive Melodies 乐器的选曲界面，左侧即为合奏侧栏。
- 点击玩家或生物行，或点击 **跟随最近演奏者** 开始跟随，成功后会自动关闭界面。
- 典型流程：领奏者选曲演奏，其他玩家走近后打开选曲界面点击领奏者，自己的乐器会切到同一首曲目，本地进度对齐到同曲目最早开始者的进度；领奏者暂停/恢复时自己也会跟随暂停/恢复。

## 配置（全部为客户端配置）

在“模组 → Immersive Melodies: Ensemble Sync → 配置”中修改：

| 键 | 默认值 | 说明 |
| --- | --- | --- |
| `syncRange` | `48`（8–256） | 附近玩家与生物扫描与合奏识别范围（方块）；跟随中目标超出 2 倍距离后停止 |
| `syncTracks` | `true` | 开始跟随时是否同步对方启用的音轨 |
| `forceDisableAutoSync` | `true` | 是否强制关闭原版 `autoSynchronize`（最晚开始者优先），改用本模组的同曲目最早开始者优先对齐；关闭后本模组不再干预，沿用原版 `autoSynchronize` 配置及其行为 |

## 说明与限制

- 本模组直接读取客户端可见玩家与生物手持物品的组件，并发送原版已有的 C2S 包；`forceDisableAutoSync` 开启（默认）时会在内存中关闭原版 `autoSynchronize`（不写回原版配置文件），改用同曲目最早开始者优先的本地对齐；关闭该选项则恢复原版取值，对齐完全交给原版逻辑。
- 附近状态每刻逐实体扫描当前客户端已加载的实体，不做节流缓存；侧栏、合奏通知与本地对齐均读取实时扫描结果。
- 合奏通知与跟随判定带 10 刻（0.5 秒）宽限：合奏组成员变化需持续稳定才提示，跟随的切歌/收起乐器等软停止条件和目标暂停/恢复镜像也需持续成立才生效，避免物品组件同步延迟造成误触。
- 原版 C2S 包只能让服务端从当前刻开始播放，无法把服务端已有的 `START_TIME` 改成对方的值；对齐的是**本地播放进度**。
- 未安装本模组的客户端仍使用原版“最晚开始者优先”逻辑，可能把你新开始的曲目当作新时间线从头播放，建议合奏玩家都安装本模组。
- 合奏组只统计同维度、`syncRange` 内、正在演奏且曲目相同的可见玩家与生物（包含自己）；未加载或未选曲的不计入。
- 目标暂停时暂停位置只能近似镜像；只能操作自己手中的乐器，不能让他人跟随你。


## 构建

构建需要 Java 21。依赖的 Immersive Melodies 0.8.6 jar 位于 `libs/immersive_melodies-neoforge-0.8.6+1.21.1.jar`，仅作为编译/开发运行依赖，不会打进本模组产物。

```bash
# Windows
gradlew.bat build

# Linux / macOS
./gradlew build
```


