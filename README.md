# Immersive Melodies: Ensemble Sync

[![CI](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/ci.yml/badge.svg)](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/ci.yml)
[![Release](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/release.yml/badge.svg)](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/actions/workflows/release.yml)
[![GitHub Release](https://img.shields.io/github/v/release/wty2019wty/Immersive-Melodies-Ensemble-Sync)](https://github.com/wty2019wty/Immersive-Melodies-Ensemble-Sync/releases)

Immersive Melodies 的 **NeoForge 1.21.1 纯客户端附属模组**：在原版乐器选曲界面显示附近玩家与生物的演奏信息，并支持一键跟随。

## 功能

- **对开乐谱**。左页搜索和选择曲目，右页按距离显示附近演奏者。两边独立滚动，点击音轨图标可在右页切换音轨列表。原模组的删除入口只在有权限时出现。
- **合奏识别与对齐**：按曲目把附近正在演奏的玩家与生物（含自己）分组，乐谱右页显示“合奏中 (N)”。默认关闭原版 `autoSynchronize`，改用同曲目**最早开始者**优先的本地对齐。
- **聊天通知**：合奏开始/结束以及成员加入/退出时提示，带 0.5 秒稳定窗口避免刷屏。
- **跟随**：同步目标的曲目与播放/暂停状态，可选同步音轨；目标离开或超出两倍 `syncRange` 距离、切换曲目或收起乐器，以及自己手动操作时自动停止。
- **收藏置顶**。点击曲名右侧的星标收藏或取消收藏，搜索栏的星标切换只看收藏。收藏不影响右页名单和跟随目标。
- **音频过滤**。从右页底部翻到过滤页，在左页搜索曲目、乐器、生物类型或附近演奏者，点击添加或移除规则。右页可以逐条移除、清空或暂停过滤，按 Esc 返回乐谱。任一规则命中就跳过本机后续发声，已发出的音符可能留有尾音。自由演奏没有曲目 ID，只匹配乐器、类型和演奏者。
- 收藏和过滤保存在本机 `config/immersive_melodies_ensemble_sync_music.json`。规则按资源 ID 或演奏者 UUID 匹配，在同一实例的不同世界间共享。调整规则不会向服务器发包。

## 使用

打开乐器选曲界面，点击玩家或生物行，或点击 **跟随最近演奏者**；成功后界面自动关闭。

## 配置（客户端）

| 键 | 默认值 | 说明 |
| --- | --- | --- |
| `syncRange` | `48`（8–256） | 附近玩家与生物的扫描及合奏识别范围（方块） |
| `syncTracks` | `true` | 跟随时是否同步目标启用的音轨（会修改并保存你在此曲目上的音轨设置） |
| `forceDisableAutoSync` | `true` | 强制关闭原版 `autoSynchronize`，改用本模组的最早开始者对齐；关闭后由原版负责对齐 |

## 说明与限制

- 对齐只作用于**本地播放进度**，不会修改服务端已有的 `START_TIME`；且对齐基准（最早开始者）与写入目标都只限相机可听距离（原版 `maxAudibleDistance`，默认 48）内的演奏实体，右页名单与合奏分组仍使用 `syncRange`。
- 关闭 `forceDisableAutoSync` 后，本模组不再套用最早开始对齐，乐谱右页改为读取原版 `MelodyProgressManager` 中实际同步后的曲目与起始刻，显示结果与原版 `autoSynchronize` 的本地播放一致；此时跟随的播放位置由原版 `autoSynchronize` 负责（最晚开始者优先）。
- 合奏中已有更早开始者时，对同一曲目重新播放不会重启整个合奏（最早开始者时间线优先）；不同客户端可见范围不一致时，各自的本地对齐基准也可能不同。
- 合奏组只统计同维度、`syncRange` 内、正在演奏且曲目相同的可见玩家与生物。
- `syncTracks` 通过原版 `TrackToggleMessage` 修改服务端保存的个人音轨偏好，停止跟随后不会自动恢复。
- 未安装本模组的客户端仍使用原版同步逻辑，建议合奏成员都安装。
- 目标暂停位置只能近似镜像；只能操作自己手中的乐器。

## 构建

需要 Java 21。Immersive Melodies 仅作为编译/开发运行依赖，不会打进模组产物；模组要求其版本在 `[0.8.6, 0.9.0)` 范围内。

该依赖的 jar 不入仓库：构建时由 `fetchImmersiveMelodies` 任务从 Modrinth CDN 下载到本地 `libs/`（已被 `.gitignore` 忽略），下载后按 `gradle.properties` 中的 `im_sha256` 校验，校验失败会中断构建。`libs/` 下的 jar 为第三方 GPL-3.0 组件、仅供本地编译使用，不属于本项目 MIT 授权范围，请从上游 Modrinth 页面获取。

```bash
# Windows
gradlew.bat build

# Linux / macOS
./gradlew build
```
