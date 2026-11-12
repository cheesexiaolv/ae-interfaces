# ADR 记录

格式：`D-nnn · 状态 · 标题` → 决策 / 理由 / 代价 / 何时复核。

---

### D-001 · 已定 · 工程名与身份

**决策**：目录 `projects\ae-interport`，mod id `ae_interport`，包名 `com.cheesexiaolv.aeinterport`，显示名 `AE Interport`（中文「AE 跨网端口」）。

**理由**：与工作区既有命名同构（目录连字符 / modid 下划线 / 包名扁平化）；"interport" 一听即"端口"且自带"跨"的语义；与 AE2 原版 IO 端口在名字上有区分度，不会被玩家当成同一个东西。

**代价**：`ae_interport` 相对通用，需在 CF/Modrinth 注册前查重（V7）。

**复核时机**：CODE 开工前最后一次确认（改 modid 会打断存档与配方 id，之后不再改）。

---

### D-002 · 已定 · 三条线用分支 + worktree，不引入 Stonecutter

**决策**：仓库根 `main` = 1.19.2 内容；`1.20.1` / `1.21.1` 各自分支；同时开发时建 `projects\_worktrees\ae_interport-<ver>\`。文档改动用 `cherry-pick` 搬，不 merge 分支。

**理由**：单 loader、无多加载器需求；工作区已有两次多版本实践（ae-monitornet 三线、aebackports）都走这条路；Stonecutter 的例子是 Kotlin DSL + 多 loader，本工程不匹配。

**代价**：跨线共享的纯逻辑（搬运算法、配置 NBT、同步协议）得手工搬两次。

**复核时机**：若将来要同时维护 4 条以上线，再评估 Stonecutter。

---

### D-003 · **待定** · 首发线

**候选 A（推荐）**：1.19.2 首发。
- 理由：本机可立刻在 `D:\PCL\tech\versions\CTI 046` 实机验证；工作区对 1.19.2 的约束文档最厚（`docs\agents\ae2-1192-backport.md` ≈27 KB）；`reference\` 的 1.19.2 AE2 源码最全（含全部 blockentity/part），做 V1/V2 实验时读源码成本最低。
- 代价：之后要向上移植两次（1.20.1 / 1.21.1），AE2 API 从 12.x → 15.x → 19.x 有实打实的改写量。

**候选 B**：1.21.1 首发。
- 理由：直接落在最"值钱"的线上；Mojang 名、无 reobf、本地 jar 依赖最省事；V1/V2 实验可以只做一次。
- 代价：本机只有 JDK 17（靠 foojay 取 21）；必须有一台 1.21.1 实例才能实机验证（**目前未知是否存在**）。

**候选 C**：1.20.1 首发 —— 折中，但没有"中间线"特有的优势，不推荐。

**阻塞**：需要用户确认"能在哪条线的实例里实测"。没有实测环境的那条线不能首发。

---

### D-004 · 已定 · 构建脚本克隆 ae-monitornet 对应分支，而非 mc_scaffold

**决策**：见 `docs\versions.md` §3。

**理由**：1.19.2 线 `mc_scaffold` 不支持（模板目录实测只有 1.7.10/1.12.2/1.16.5/1.20.1）；三条线的 AE2 依赖接线（本地 jar / `fg.deobf` / Modmaven）已在本机跑通，重写只会重踩坑。

**代价**：继承 ae-monitornet 的脚本里与"监控器"相关的注释/无用依赖，需清理一次。

---

### D-005 · 已定 · 不用 Mixin（v1）

**决策**：v1 只用 AE2 公开 API；只有 V1 实验证明"AE2 会强行合并同 host 的两个 grid node"且无 API 级绕法时，才引入最小 `@Inject`（禁 `@Redirect`）。

**理由**：`AGENTS.md` §3 不变量 1/2 与 §2 的共存经验；Mixin 是"最后手段"而非默认手段。

---

### D-006 · 已定 · 许可证 LGPL-3.0 + NOTICE.txt

**决策**：与工作区其它 AE2 附属一致；若复制 AE2 源码片段（LGPL-3.0），必须保留声明并在 `NOTICE.txt` 注明来源文件与改动。

**理由**：`workspace-projects.md` §4.3；平台侧（CF 允许 AI 代码，Modrinth §6.2.2 禁止主要/完全 AI 产出公开发布）——本项目公开渠道按 CF + GitHub 规划。

---

### D-007 · 已定 · 依赖只从本地 `libs\` 取，不依赖网络 maven

**决策**：AE2 / GuideME / JEI / Jade 一律放 `libs\`，`gradle.properties` 里只写版本号；`gradlew` 配置 `max.tentatives` + socket 超时兜底（照抄 ae-monitornet 1.20.1/1.21.1）。

**理由**：本机到 `maven.minecraftforge.net` / mod maven 的连接不稳（既有工程已因此在 `gradle.properties` 里写死重试策略）。

**代价**：升级 AE2 要手工换 jar 并记 sha256（JEI/Jade 集成需求时遵守 AGENTS.md §2.9）。
