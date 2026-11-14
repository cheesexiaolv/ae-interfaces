# AE Interfaces（`ae_interfaces`）· AE 接口

**状态：里程碑 1（2026-11-13）** —— 方块 + 两个独立网格节点已实现，`build` 与服务端加载均通过。
**待实机验证**：一个方块同时挂两张网且两网不合并（看日志里的 `sameGrid=false`，见 §验证）。

一个 AE2 附属：在 ME 网络边界之间搬运物品的接口集合。第一个方块是**跨网络 IO 端口**（网络 ↔ 网络），
与 AE2 原版 IO 端口（存储元件 ↔ 网络）是**同形不同义**的两种设备。

## 身份

| 项 | 值 |
|---|---|
| 目录 | `D:\MC_mod\projects\ae-interfaces` |
| mod id | `ae_interfaces`（已定稿，2026-11-13） |
| 显示名 | AE Interfaces / 「AE 接口」 |
| 包名 | `com.cheesexiaolv.aeinterfaces` |
| 许可 | LGPL-3.0 + `NOTICE.txt`（待补） |
| 目标线 | **首发 1.21.1（NeoForge 21.1.265，AE2 19.2.18）**；后置 1.20.1（Forge 47）/ 1.19.2（Forge 43） |
| 交付 | `D:\MC_mod\jar\ae-interfaces\ae_interfaces-<mcver>-<ver>.jar` |

> ⛔ **仓库纪律**：**未经用户明确指令，绝不推送到 GitHub / 不上传 CurseForge**。仓库只有本地 git（无 remote）。

## 验证（里程碑 1）

1. `gradlew runClient`（或把 `build\libs\ae_interfaces-0.1.0.jar` 丢进实例）。
2. 创造模式里拿到「跨网络 IO 端口」，放在两条**互不相连**的 ME 线缆之间：**北面接网络 A，南面接网络 B**。
3. 看日志（`logs/latest.log`）里来自 `ae_interfaces` 的行：

```
[ae_interfaces] main GRID_BOOT @<pos>: faceA(N) grid=<id> size=<n> | faceB(S) grid=<id> size=<m> | sameGrid=false
```

`sameGrid=false` 且两个 `size` 分别对应两张网 ⇒ 两张网独立，里程碑 1 成功。
若出现 `sameGrid=true`，说明 AE2 把同方块内的两个节点连起来了，方案 A 要改（见 `docs/design.md` §3）。

## 文档

| 文件 | 内容 |
|---|---|
| [docs/spec.md](docs/spec.md) | **需求规格 v0.2**：方块形态、两个连接面、方向切换、9 列×1 行配置槽三参数、守恒要求、未决问题 |
| [docs/design.md](docs/design.md) | 机制与架构：原版 IO 端口直读、跨网三方案、**§8 性能与开销约束**、**§9 缓存架构（推 vs 拉）**、待验证清单 |
| [docs/versions.md](docs/versions.md) | 三条线钉死矩阵 + 实测环境（AQS 0.2.6）+ 本机依赖放置法 |
| [docs/decisions.md](docs/decisions.md) | ADR（D-001…D-013） |
| [docs/naming.md](docs/naming.md) | 命名过程与可用性实测（**已定稿 `ae_interfaces`**） |
| [docs/backlog.md](docs/backlog.md) | 未来功能（主动弹出/拉取的 ME 接口、无限容纳量接口），**不进 v1** |

## 目录与构建约定

```
projects\ae-interfaces\                         ← 仓库根，main = 1.21.1 首发线
projects\_worktrees\ae_interfaces-1.20.1\       ← 未来 git worktree（后置线）
projects\_worktrees\ae_interfaces-1.19.2\
jar\ae-interfaces\                              ← 交付产物（不进仓库）
libs\                                           ← 第三方 mod jar（不进仓库；AE2 19.2.18 + GuideME 21.1.20）
```

- 不提交：`build/` `run/` `.gradle/` `libs/*.jar` `*.jar`。
- **构建只用 `mc_gradle`**；本机网络代理常关，用 `--offline`（依赖已在 Gradle 缓存里）。
- JDK：本机 `C:\Program Files\Microsoft\jdk-21.0.9.10-hotspot` 已在 `gradle.properties` 里显式指定，不依赖 foojay 联网。
- 工具链组合：Gradle **8.14.4** + ModDevGradle **2.0.107** + NeoForge **21.1.265**（与 `ae_monitornet-1.21.1` 同一套已验证组合）。
- 改动前备份到 `D:\MC_mod\backups\`；样式 JSON / GUI 贴图遵守 `AGENTS.md` §2。
