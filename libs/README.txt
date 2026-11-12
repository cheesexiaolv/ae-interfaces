# libs\ —— 本地第三方 jar（不进仓库）

本工程按"编译依赖 = 玩家实机跑的 jar"执行（AGENTS.md §2.9）。三条线的 jar **不重新下载**，直接从工作区已备好的目录复制（本机到 mod maven 的连接不稳）。

| 线 | 从哪复制 | 需要的文件 |
|---|---|---|
| 1.19.2 | `projects\ae-monitornet\libs\` | `appliedenergistics2-forge-12.9.9.jar`（若用 Modmaven 则不必）、`jei-11.39.0.1068.jar`、`jade-8.9.2.jar`（v1 可选） |
| 1.20.1 | `projects\_worktrees\ae_monitornet-1.20.1\libs\` | `appliedenergistics2-forge-15.4.10.jar`、`guideme-20.1.14.jar`、`jei-1.20.1-forge-15.56.0.205.jar`、`Jade-1.20.1-Forge-11.13.3.jar` |
| 1.21.1 | `projects\_worktrees\ae_monitornet-1.21.1\libs\` | `appliedenergistics2-19.2.17.jar`、`guideme-21.1.17.jar`、`jei-1.21.1-neoforge-19.39.0.369.jar`、`Jade-1.21.1-NeoForge-15.10.6.jar` |

版本号是 `gradle.properties` 的唯一事实来源，矩阵见 `docs\versions.md`。

⚠️ 注意：`flatDir` + Gradle 会把版本串里的 `+` 当成动态版本通配符（`curios-neoforge-9.5.1+1.21.1.jar` 这类文件名必须去掉 `+` 段后再放进来，或改用 `files(...)` 直接引用）。
