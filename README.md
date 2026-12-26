# Immersive Melodies: Ensemble Sync

[![CI](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/ci.yml/badge.svg)](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/ci.yml)
[![Release](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/release.yml/badge.svg)](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/release.yml)
[![GitHub Release](https://img.shields.io/github/v/release/wty2019wty/Immersive-Melodies-Ensemble-Sync)](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/releases)

Immersive Melodies 的 **NeoForge 1.21.1 纯客户端附属模组**：显示附近玩家选了什么音乐，并在原版乐器选曲界面里一键在本地跟随对方的播放。

- **只需安装在客户端**，不需要服务端安装本模组。
- **不注册任何自定义网络包，不包含服务端逻辑，不占用任何快捷键。**
- 只依赖原版 Immersive Melodies（服务端本身仍然需要原版模组，否则无法使用乐器）。

## 原版合奏机制（Immersive Melodies 0.8.6）

Immersive Melodies 的乐器状态保存在物品组件里：

| 组件 | 含义 |
| --- | --- |
| `MELODY` | 当前选择的曲目 ID |
| `PLAYING` | 是否在播放（`false` 表示暂停） |
| `START_TIME` | 开始演奏的世界游戏刻 |
| `PAUSED_TIME` | 暂停时的世界游戏刻 |
| `TRACKS` | 启用的音轨列表（空列表表示全部） |

客户端用 `world.getGameTime() - START_TIME` 计算进度；所有玩家共享世界刻，所以同曲目 + 同 `START_TIME` 就能齐奏。原版还有 `autoSynchronize`：附近有其他演奏者时，客户端本地会把播放覆盖到某个时间线，但不改物品组件、也没有界面显示其他玩家选了什么。

本模组的纯客户端做法：

1. **显示**：原版会把玩家手持物品的组件通过装备同步包发给附近客户端；直接读取这些组件即可得到其他玩家的曲目/状态。
2. **跟随**：通过原版已有的 C2S 包 `ItemActionMessage` / `TrackToggleMessage` 把自己的服务端物品切到同一曲目并同步音轨；再在本地用 `MelodyProgress.overwrite` 把自己的播放进度对齐到目标的 `START_TIME`，并镜像目标的暂停/恢复状态。

## 功能

- **合奏聊天通知**：在聊天栏提示合奏状态变化：
  - 合奏开始：`[合奏] 合奏开始：曲目（玩家A、你…）`；
  - 有玩家加入/退出：`[合奏] 玩家X 加入了合奏：曲目（3 人）`；
  - 合奏结束：`[合奏] 合奏结束：曲目`；
  - 只比对每个游戏刻的合奏组变化，状态不变时不会重复刷屏。
- **合奏侧栏（集成在原版选曲界面）**：打开 Immersive Melodies 的乐器选曲界面时，左侧自动出现合奏侧栏：
  - 列出最近 6 位玩家，带状态颜色圆点、玩家名和曲目名；
  - 悬停显示乐器、完整曲目名、状态、距离和已播放时间；
  - 点击玩家行即可跟随；底部有“跟随最近演奏者”按钮；
  - 屏幕太窄放不下时自动隐藏侧栏，避免遮挡原版界面。
- **不占用快捷键**：没有任何按键绑定。
- **合奏识别与本地对齐**：
  - 按曲目把附近正在演奏的玩家分成合奏组，组内统一以**最早开始者**的时间线播放；
  - 选曲侧栏中，同曲目合奏的玩家状态会显示为“合奏中 (N)”，已播放时间也按对齐后的有效起始刻计算，避免误判；
  - 运行时关闭原版 `autoSynchronize`（只修改内存字段，不写回原版配置文件），避免原版“最晚开始者优先”的本地覆盖让不同客户端进度错位。
- **音轨同步**：`syncTracks` 开启时通过原版 `TrackToggleMessage` 把目标玩家启用的音轨设置同步到自己的乐器。
- **自动停止跟随**：目标离开范围/切换曲目/取消选择，或自己手动暂停/切歌时自动停止。

## 安装

1. Minecraft **1.21.1** + **NeoForge 21.1.x**（使用 21.1.268 编译）。
2. 安装 **Immersive Melodies 0.8.6+1.21.1 NeoForge**（或兼容版本）。
3. 从 [GitHub Releases](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/releases) 下载对应的 jar（或自行构建），放进**客户端**的 `mods` 目录即可；服务端不需要安装本附属模组。

## 使用

- 进入游戏后，不再显示常驻 HUD；附近形成合奏时会在聊天栏收到合奏开始/加入/退出/结束通知。
- 打开原版 Immersive Melodies 乐器的选曲界面，左侧合奏侧栏会列出 `syncRange` 范围内手持已选曲乐器的附近玩家。
- 点击某一行玩家即可跟随，或点击侧栏底部 **跟随最近演奏者**。
- 典型流程：领奏者选曲演奏，其他玩家走近后打开选曲界面点击领奏者，乐器会切到同一首曲目，本地进度对齐到领奏者当前进度；领奏者暂停/恢复时自己也会发送原版 `PAUSE`/`CONTINUE` 包跟随。
- 本模组没有任何快捷键。

## 配置（全部为客户端配置）

在“模组 → Immersive Melodies: Ensemble Sync → 配置”中修改：

| 键 | 默认值 | 说明 |
| --- | --- | --- |
| `syncRange` | `48`（8–256） | 扫描/跟随的玩家最大距离（方块） |
| `syncTracks` | `true` | 跟随时是否同步对方启用的音轨 |

## 代码结构

全部逻辑在 `com.immersive.ensemble_sync.client` 包，没有任何服务端类或自定义网络包：

- `ClientStateCache`：扫描附近玩家手持物品组件，生成展示状态，并提供名称/状态格式化。
- `ClientScreenEvents` / `MelodyScreenOverlay`：通过 NeoForge `ScreenEvent` 在原版 `ImmersiveMelodiesScreen` 左侧渲染合奏侧栏并拦截点击（无需 Mixin）。
- `ClientFollower`：纯客户端跟随，发送原版 `ItemActionMessage` / `TrackToggleMessage` 并镜像暂停/恢复状态。
- `ClientEnsembleAligner`：客户端本地合奏对齐与合奏组识别，关闭原版 `autoSynchronize` 并用 `MelodyProgress.overwrite` 把同曲目演奏者统一到最早开始者的时间线。
- `ClientEnsembleNotifier`：合奏组变化检测与聊天栏通知。
- `ClientActions` / `ClientGameEvents` / `ClientConfig` / `EnsembleSyncClient`：操作入口、tick 驱动、客户端配置与配置界面。

## 构建

依赖的 Immersive Melodies 0.8.6 NeoForge jar 位于：

```text
libs/immersive_melodies-neoforge-0.8.6+1.21.1.jar
```

它来自 Modrinth 官方 `0.8.6+1.21.1` NeoForge 发布，仅作为编译/开发运行依赖，不会打进本模组产物。

```bash
# Windows
gradlew.bat build

# Linux / macOS
./gradlew build
```

产物：`build/libs/immersive_melodies_ensemble_sync-<版本>.jar`

构建需要 Java 21 toolchain。

## 持续集成与发布

- **CI**（`.github/workflows/ci.yml`）：推送到 `main` 或提交 Pull Request 时，在 GitHub Actions 中自动执行 `./gradlew build` 并上传构建产物。
- **Release**（`.github/workflows/release.yml`）：推送 `v*` 标签（如 `v1.2.0`）时，校验标签与 `gradle.properties` 中的 `mod_version` 一致，构建模组 jar 并自动创建 GitHub Release、附上 jar 与自动生成的更新说明。

发布新版本流程：

```bash
# 1. 修改 gradle.properties 中的 mod_version（例如 1.2.0）
# 2. 提交并推送
git add gradle.properties
git commit -m "chore: 发布 1.2.0"
git push

# 3. 创建并推送标签，触发 Release 工作流
git tag v1.2.0
git push origin v1.2.0   # 若远端名为 wty，则为 git push wty v1.2.0
```

## 纯客户端模式的限制

- 原版 C2S 包只能让服务端从“当前刻”开始播放，无法把服务端的 `START_TIME` 改成对方已经播放到一半的时间；因此对齐的是**本地播放进度**，不会修改服务端已有的 `START_TIME` 为对方的值。
- 本模组会在装了它的客户端上运行时关闭原版 `autoSynchronize`，改为同曲目最早开始者优先的本地对齐；其他没有安装本模组的玩家客户端仍使用原版“最晚开始者优先”逻辑，可能会把你新开始的曲目当作新时间线（听感上从头开始）。建议一起合奏的玩家都安装本模组。
- 合奏组识别基于客户端可见的同维度、`syncRange` 范围内正在演奏且曲目相同的玩家（包含自己）；未在附近加载或手持未选曲乐器的玩家不会被计入。
- 目标处于暂停状态时，暂停位置只能近似镜像，恢复后通过本地覆盖重新对齐。
- 只能操作自己手里的乐器，不能让其他玩家跟随你。
- 目标玩家必须手持 Immersive Melodies 乐器且已选择曲目，并在同维度、`syncRange` 范围内。
- 已通过 `gradlew compileJava` 与 `gradlew build`；尚未在真实双客户端环境中做完整联机实测，建议实际开两个客户端验证选曲侧栏显示、跟随进度、暂停恢复、音轨同步以及合奏聊天通知。
