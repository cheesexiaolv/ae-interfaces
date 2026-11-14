# AE Interport（`ae_interport`）· AE 跨网端口

**状态：未开工（2026-11-13 建立工作区，仅文档）**

一个 AE2 附属：提供"网络 ↔ 网络"的物品 I/O 端口。与 AE2 原版 IO 端口（存储元件 ↔ 网络）是**同形不同义**的两种设备。

## 身份

| 项 | 值 |
|---|---|
| 目录 | `D:\MC_mod\projects\ae-interport` |
| mod id | `ae_interport` |
| 包名 | `com.cheesexiaolv.aeinterport` |
| 许可 | LGPL-3.0 + `NOTICE.txt`（与工作区内其它 AE2 附属一致） |
| 目标线 | **首发 1.21.1（NeoForge 21.1，AE2 19.2.18）**；后置 1.20.1（Forge 47）/ 1.19.2（Forge 43） |
| 交付 | `D:\MC_mod\jar\ae-interport\ae_interport-<mcver>-<ver>.jar` |

> 名称是可改的最后窗口：此刻仓库里没有代码、没有存档，改 modid 的代价接近 0。中文显示名暂定「跨网络 IO 端口」（备选「网络间 IO 端口」）。
> ⛔ **仓库纪律**：**未经用户明确指令，绝不推送到 GitHub / 不上传 CurseForge**。仓库目前只有本地 git（无 remote），不创建远端。

## 文档

| 文件 | 内容 |
|---|---|
| [docs/naming.md](docs/naming.md) | **名字候选与可用性实测**（Modrinth 2026-11-13）：Osmosis / Customs / Membrane / Applied Interfaces …，含撞名排除表与命名规则 |
| [docs/spec.md](docs/spec.md) | **需求规格 v0.2**：方块形态、两个连接面、方向切换、9 列×1 行配置槽三参数（标记物品 / 源网保留下限 / 端口缓存上限）、守恒要求、未决问题 |
| [docs/design.md](docs/design.md) | 机制与架构：原版 IO 端口直读、跨网三方案、**§8 性能与开销约束**、**§9 缓存架构（推 vs 拉）**、待验证清单 V1–V12 |
| [docs/versions.md](docs/versions.md) | 三条线钉死矩阵 + 实测环境（AQS 0.2.6）+ 本机依赖放置法 |
| [docs/decisions.md](docs/decisions.md) | ADR（D-001…D-012） |
| [docs/backlog.md](docs/backlog.md) | 未来功能（主动弹出/拉取的 ME 接口、无限容纳量接口），**不进 v1** |
| `PLAN.md` | 尚未创建：进入实现前由方案阶段（A）产出，B/C/D 共用 |

## 目录约定（沿用本工作区惯例）

```
projects\ae-interport\        ← 仓库根 = 1.19.2 线（分支 main）
projects\_worktrees\ae_interport-1.20.1\   ← 未来 git worktree
projects\_worktrees\ae_interport-1.21.1\
jar\ae-interport\             ← 交付产物（不进仓库）
libs\                         ← 第三方 mod jar（不进仓库，见 docs/versions.md）
tools\                        ← 本工程的 checker（必须能报 PASS/FAIL，且带反例自检）
```

- 不提交：`build/` `run/` `.gradle/` `libs/*.jar` `*.jar`（见 `.gitignore`）。
- 构建只用 `mc_gradle`；新工程不手写 Gradle 骨架，但**首发线优先克隆本机已实测可构建的 ae-monitornet 对应分支构建脚本**（原因见 `docs/decisions.md` D-004）。
- 改动前备份到 `D:\MC_mod\backups\`；跨 mod 引用、样式 JSON、GUI 贴图遵守 `AGENTS.md` §2 的硬规则。
