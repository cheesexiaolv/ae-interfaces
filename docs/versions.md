# 三条线的版本矩阵（2026-11-13 钉死）

> 取值原则：**只抄本机已实测能构建、且玩家实机在跑的那一套**，不抄技能文档、不抄"最新"。来源列写的是本工作区的实证位置。
> 本文件是 `gradle.properties` 的上游唯一事实来源；改这里才改构建脚本。

## 1. 矩阵

| 项 | 1.19.2（首发候选） | 1.20.1 | 1.21.1 |
|---|---|---|---|
| loader | Forge 43 | Forge 47 | NeoForge 21.1 |
| MC | 1.19.2 | 1.20.1 | 1.21.1 |
| loader 版本 | Forge **43.5.0**（实机整合包 43.4.12，声明 `[43,44)`） | Forge **47.4.10**，声明 `[47,)` | NeoForge **21.1.265**（dev 用），声明 `[21.1.169,)` |
| 构建插件 | ForgeGradle `[6.0,6.2)` | ForgeGradle `[6.0,6.2)` | ModDevGradle `2.0.107` |
| 映射 | `official` 1.19.2 | `official` 1.20.1 | 官方名（无 reobf 步骤） |
| JDK | 17 | 17 | 21（foojay 自取，本机只有 17） |
| AE2 | **12.9.9**（`appeng:appliedenergistics2-forge`，Modmaven） | **15.4.10**（`libs/` 本地 jar + `fg.deobf("blank:...")`） | **19.2.17**（`libs/` 本地 jar，Mojang 名，无 deobf） |
| AE2 前置 | — | GuideME **20.1.14**（AE2 15.x 的 mandatory） | GuideME **21.1.17**（AE2 19.x 的 mandatory） |
| 上游最新 | 12.9.9 为末版 | 15.x 线末段 | 19.2.**19**（Modrinth，2026-11-09）；本机钉 19.2.17 = 工作区已在用 |
| 实证位置 | `projects\ae-monitornet`（分支 main） | `projects\_worktrees\ae_monitornet-1.20.1` | `projects\_worktrees\ae_monitornet-1.21.1` |
| 源码参考 | `reference\AE2-1.19.2-12.9.9` | `reference\AE2-1.20.1-15.4.10` | `reference\AE2-1.21.1-19.2.17` |

## 2. 依赖放置

三条线的 `libs\` 都已在对应 ae-monitornet 目录里备好，**直接复制即可**（不要重新下载，本机到 mod maven 的连接不稳）：

| 线 | 可复制的 libs |
|---|---|
| 1.19.2 | `appliedenergistics2-forge-12.9.9.jar`（走 maven 时用不到）、`jade-8.9.2.jar`、`jei-11.39.0.1068.jar`、`AE2WTLib-12.9.7.jar`（v1 不需要） |
| 1.20.1 | `appliedenergistics2-forge-15.4.10.jar`、`guideme-20.1.14.jar`、`jei-1.20.1-forge-15.56.0.205.jar`、`Jade-1.20.1-Forge-11.13.3.jar` |
| 1.21.1 | `appliedenergistics2-19.2.17.jar`、`guideme-21.1.17.jar`、`jei-1.21.1-neoforge-19.39.0.369.jar`、`Jade-1.21.1-NeoForge-15.10.6.jar` |

规则（AGENTS.md §2.9）：**编译依赖必须等于玩家实机跑的那个 jar**；JEI/Jade 若要集成，`compileOnly` 与 `runtimeOnly` 指向同一文件。

## 3. 构建脚本来源

- **不支持**用 `mc_scaffold` 生成 1.19.2：它当前钉的 Forge 线是 1.7.10 / 1.12.2 / 1.16.5 / 1.20.1，没有 1.19.2（`assets/templates/` 目录实测）。
- 因此三条线统一**克隆 ae-monitornet 对应分支的 `build.gradle` / `gradle.properties` / wrapper**，再改 `mod_id` / `mod_group_id` / `mod_name` / 版本号。理由：这三份脚本在本机已跑通过（含 AE2 本地 jar、mixin 参数、网络超时兜底等踩坑成果），重写等于重新踩一遍。
- wrapper 版本随克隆来的分支走，不要手动换（1.20.1/1.19.2 = ForgeGradle 6 那套，1.21.1 = MDG 那套）。

## 4. 每次构建的验收口径

1. `mc_gradle build` 退出码 0；
2. 产物名符合 `ae_interport-<mcver>-<ver>.jar` 交付规范（构建产物名与交付名不同，改名后拷进 `jar\ae-interport\`）；
3. `runServer` 至少启动到 `Done`（AE2 附属的"启动即崩"类错误只在服务端暴露）；
4. 本工程 `tools\` 下的 checker 全 PASS（checker 随功能增加，见 README）。
