# Immersive Melodies: Ensemble Sync

Immersive Melodies 的 NeoForge 1.21.1 附属模组：**显示附近玩家选了什么音乐**，并支持**一键把自己的乐器同步到对方的曲目与播放进度**。

## 原版是怎么合奏的（Immersive Melodies 0.8.6 源码分析）

Immersive Melodies 的乐器状态全部保存在物品组件（Data Component）里：

| 组件 | 含义 |
| --- | --- |
| `MELODY` | 当前选择的曲目资源 ID |
| `PLAYING` | 是否处于播放状态（`false` 表示暂停） |
| `START_TIME` | 开始演奏时的世界游戏刻 |
| `PAUSED_TIME` | 暂停时的世界游戏刻 |
| `TRACKS` | 启用的音轨编号列表（空列表表示全部音轨） |

客户端的 `MelodyProgress.updateTime` 使用 `world.getGameTime() - START_TIME` 计算当前播放位置。**所有玩家共享同一个世界游戏刻**，所以两个人只要曲目相同、`START_TIME` 相同，就会自然对齐合奏；如果 `START_TIME` 不同，播放进度就会错开。

原版提供的公开 Playback API 也说明了这一点：

- `InstrumentItem.getPlayback(stack)`：读取正在播放的曲目 ID 和起始刻。
- `InstrumentItem.play(stack, melodyId, startTime, performer)`：按指定起始刻加入演奏，实现同步合奏（README 中明确写的 "To join another performer in sync"）。

但原版还有几个不足：

1. 原版菜单里看不到其他玩家选了什么曲目，需要口头沟通。
2. 原版没有“一键跟随/同步”按钮；`ItemActionMessage.PLAY` 总是用当前游戏刻开始，无法直接复用对方的 `START_TIME`。
3. 原版有一个 `MelodyProgressManager.sync`（配置项 `autoSynchronize`）：当附近有其他演奏者时，客户端会**在本地**把自己的播放覆盖成对方的曲目和进度。它只影响本地声音/动画，不修改物品组件，也不通知服务端，所以物品栏里显示的还是自己的曲子，也不可能跨玩家同步。

本附属模组补充的正是这几个缺口：服务端汇总附近玩家手持乐器的真实状态并广播，客户端显示出来；点击/按键跟随由服务端调用原版 `play(stack, melody, startTime, player)`，精确复制对方的曲目、起始刻、播放/暂停状态以及可选的音轨设置。

## 功能

- **合奏 HUD**：左上角常驻显示范围内其他玩家、他们选择的曲目、状态（演奏中 / 已暂停 / 已选择）以及已播放时间；可在客户端配置中关闭或调整位置/行数。
- **合奏侧栏（集成在原版选曲界面）**：打开 Immersive Melodies 的乐器选曲界面时，左侧会自动出现合奏侧栏，列出附近玩家、状态标记和曲目；点击玩家行即可跟随，底部还有“跟随最近演奏者”按钮。**不再占用打开独立 UI 的快捷键**；屏幕过窄时会自动隐藏侧栏避免遮挡原版界面。
- **一键跟随最近演奏者**（默认按 `G`）：优先选择最近一位正在演奏的玩家；没有正在演奏的玩家时退而选择最近一位已选曲的玩家。该快捷键可在按键绑定中修改或清空。
- **精准对齐进度**：服务端读取目标玩家物品上的 `MELODY`、`START_TIME`、`PLAYING`、`PAUSED_TIME`、`TRACKS`，执行同步：
  - 目标正在演奏：自己的 `START_TIME` 直接设为对方的 `START_TIME`，加入同一进度；
  - 目标处于暂停：同时复制暂停标记和 `PAUSED_TIME`，双方状态完全一致；
  - 可选同步音轨：把目标物品上启用的音轨写入自己对应乐器的服务端音轨设置（`ClientConfig.syncTracks`，默认开启）。
- **只影响自己**：同步请求只修改请求者自己的手持乐器，不会强制改动其他玩家的物品，无需对方同意。
- **双端优先 + 纯客户端自动回退**：
  - 客户端和服务端都安装时使用上面的**精确同步**模式；
  - 如果进入世界后约 2 秒（40 刻）内没有收到服务端数据，客户端自动切换到**纯客户端近似模式**：直接读取附近玩家手持物品的组件来显示曲目，跟随则发送原版 Immersive Melodies 的 `ItemActionMessage` / `TrackToggleMessage` 包切换曲目与音轨，并在本地用原版 `MelodyProgress.overwrite` 把播放进度对齐到目标的 `START_TIME`。
  - 网络频道使用 `optional`，服务端未安装本模组时客户端不会被踢出。手持乐器本身仍来自原版 Immersive Melodies。

## 安装

1. Minecraft **1.21.1** + **NeoForge 21.1.x**（使用 21.1.268 编译）。
2. 安装 **Immersive Melodies 0.8.6+1.21.1 NeoForge**（或兼容 1.21.1 的更新版本）。
3. 把构建产物 `build/libs/immersive_melodies_ensemble_sync-1.0.1.jar` 放入**客户端**和**服务端**的 `mods` 目录。
   - 只追求“能看到别人选曲 + 本机近似跟随”时可以只在客户端安装，自动走纯客户端回退模式。
   - 需要跨客户端精确同步物品组件/暂停状态/音轨时，客户端与服务端都要安装。

## 使用

- 进入游戏后，左上角 HUD 会显示 `syncRange` 范围内、手持已选曲乐器的其他玩家。
- 打开原版 Immersive Melodies 乐器的选曲界面，左侧合奏侧栏会列出附近玩家；点击某一行玩家即可跟随，或点击侧栏底部 **跟随最近演奏者**。悬停玩家行会显示乐器、完整曲目名、状态、距离和已播放时间。
- 按 `G` 可在游戏界面直接一键跟随最近演奏者（在选曲界面内请点击侧栏按钮）。
- 快捷键可在“选项 → 控制 → 按键绑定”的 `Immersive Melodies: Ensemble Sync` 分类中修改。
- 典型合奏流程：领奏者先选曲并开始演奏，其他玩家走近后按 `G`（或打开面板点“跟随”），乐器会自动切换到同一首曲目、同一进度；如果领奏者中途暂停，跟随者也会复制暂停状态。
- 音轨同步：不同乐器可以各弹不同音轨。`syncTracks = true` 时会复制目标玩家物品上的启用音轨；如果不希望改变自己乐器的音轨设置，可在客户端配置里关闭。

## 配置

在“模组 → Immersive Melodies: Ensemble Sync → 配置”中修改（使用 NeoForge 自带的配置界面）。

### 通用配置（common，服务端生效）

| 键 | 默认值 | 说明 |
| --- | --- | --- |
| `syncRange` | `48`（8–256） | 可以查看/跟随的玩家最大距离（方块） |
| `broadcastIntervalTicks` | `10`（1–200） | 服务端扫描并广播状态变化的间隔（20 刻 = 1 秒） |

### 客户端配置（client）

| 键 | 默认值 | 说明 |
| --- | --- | --- |
| `hudEnabled` | `true` | 是否显示合奏 HUD |
| `hudMaxRows` | `5`（1–20） | HUD 最多显示行数 |
| `hudX` / `hudY` | `6` / `6` | HUD 左上角偏移 |
| `syncTracks` | `true` | 跟随时是否同步对方启用的音轨 |

## 网络包与代码结构

- `FollowRequestPayload`（C2S）：`targetEntityId` + `syncTracks`，请求服务端把自己的手持乐器同步到目标玩家。
- `PlayerStatesPayload`（S2C）：附近玩家状态列表（实体 ID、名字、乐器、曲目 ID、曲目显示名、播放/暂停/起始刻）。
- `ServerEvents`：每 `broadcastIntervalTicks` 刻扫描一次，只对安装了本模组的观察者发送；内容不变时不重复发包。
- `FollowHandler`：校验同维度/距离/目标曲目后，调用 `InstrumentItem.play(stack, melody, startTime, player)` 并处理暂停状态与音轨设置。
- `ClientStateCache` / `EnsembleHudLayer`：客户端缓存与 HUD；等待服务端超时后自动改用本地扫描玩家手持物品。
- `ClientScreenEvents` / `MelodyScreenOverlay`：通过 NeoForge `ScreenEvent` 在原版 `ImmersiveMelodiesScreen` 左侧渲染合奏侧栏并拦截点击（无需 Mixin）。
- `ClientFallbackFollower`：纯客户端回退跟随；发送原版 `ItemActionMessage` / `TrackToggleMessage` 并在本地 `MelodyProgress.overwrite` 对齐进度。
- `ClientConfig` / `Config`：客户端与通用配置。

## 构建

依赖的 Immersive Melodies 0.8.6 NeoForge 发布 jar 已放在：

```text
libs/immersive_melodies-neoforge-0.8.6+1.21.1.jar
```

它来自 Modrinth 上官方 `0.8.6+1.21.1` NeoForge 发布，仅作为编译/开发运行依赖，不会被打进本模组产物。如需更换版本，替换该文件并同步修改 `build.gradle` 中的路径即可。

```bash
# Windows
gradlew.bat build

# Linux / macOS
./gradlew build
```

产物：`build/libs/immersive_melodies_ensemble_sync-1.0.1.jar`

构建需要 Java 21 toolchain（当前 Gradle 配置会通过 foojay 自动解析）。

## 验证状态与已知限制

- 已通过 `gradlew compileJava` 与 `gradlew build`，并检查了生成的 jar 与 `neoforge.mods.toml` 元数据。
- 尚未在真实双客户端/专用服务器环境中完成完整联机实测（本次环境中未启动客户端运行），建议装到整合包后开两个客户端重点验证：
  1. 玩家 A 选曲演奏，玩家 B 打开原版选曲界面，在左侧合奏侧栏看到 A 的曲目并点击跟随（也可按 `G`），确认双方声音进度一致；
  2. 玩家 A 暂停后玩家 B 跟随，确认状态与恢复播放一致；
  3. 不同乐器 + 音轨同步开关的效果；
  4. 只装客户端时约 2 秒后是否自动切换到纯客户端近似模式。
- 目标玩家必须手持 Immersive Melodies 乐器且已选择曲目，并且与自己在同一维度、`syncRange` 范围内。
- **纯客户端回退模式的限制**（服务端未安装本模组时）：
  - 原版客户端包只能让服务端从“当前刻”开始播放，无法把服务端的 `START_TIME` 改成对方已经播放到一半的时间；因此本地通过 `MelodyProgress.overwrite` 把**自己听到的**进度对齐，其他玩家的客户端不会自动获得你本地的覆盖。
  - 原版 `autoSynchronize` 可能把附近演奏者本地对齐到你的新起始刻（听感上可能从头开始），具体表现取决于各客户端是否开启原版 `autoSynchronize` 及是否也安装了本模组；纯客户端回退只能做到近似合奏。
  - 目标暂停时的暂停位置在纯客户端模式下只能按“从当前循环起点暂停”近似镜像，恢复后通过本地覆盖重新对齐。
  - 纯客户端模式只能操作自己的乐器，不能让其他玩家跟随你；需要改别人或精确同步仍需服务端安装。
- 原版的 `autoSynchronize` 依然存在并会在本地覆盖附近实体的播放表现；本模组双端模式的“跟随”是真正修改物品组件与服务端状态，两者兼容。若希望完全由自己控制本地覆盖，可在 Immersive Melodies 自己的配置中关闭 `autoSynchronize`。
