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

### D-003 · **已定（2026-11-13）** · 首发线 = 1.21.1

**决策**：1.21.1（NeoForge 21.1 + AE2 19.2.18）首发；1.20.1 / 1.19.2 在代码成型后另开分支。

**理由（用户实测环境为据）**：用户的常玩实例是 `D:\PCL\tech\versions\AQS 0.2.6`（NeoForge 1.21.1，AE2 **19.2.18**、GuideME 21.1.20、247 个 mod 中 15 个是 AE2 附属），且**习惯用 runClient 测试** ⇒ 开发-实机两条验证链都在这条线上。Mojang 名、无 reobf、本地 jar 依赖也最省事。

**代价**：本机只有 JDK 17，1.21.1 靠 foojay 取 21；跨线复用现在要向下移植两次（19.x → 15.x → 12.x）。若用户后续主要玩 1.19.2 包（CTI），再推翻此条。

**复核时机**：AQS 若跳到 1.21.x 之后的 MC 版本，整条线要重定。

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

---

### D-008 · **待定稿** · 名称（2026-11-13 更新：范围扩大，原方案作废）

**现状**：不再用「跨网络 IO 端口」当 mod 名——那只是**第一个方块**的名字。mod 规划里有 3+ 个方块（跨网端口、主动推拉接口、无限容纳量接口、待想），名字必须是**主题级**的。

**候选与可用性实测**：见 `docs/naming.md`（Modrinth 2026-11-13）。

- **首选 `AE Interfaces` / 「AE 接口」**（modid `ae_interfaces`）：三个已规划方块都是接口类设备，加方块也不过期、且不吹牛。
- 次选 `AE NetIO` / 「AE 网络 IO」（modid `ae_netio`，Modrinth 0 命中）：中性，能覆盖以后混入的非接口方块。
- 保底 `Interport` / 「跨网端口」（modid `ae_interport`，Modrinth 0 命中，现名）：只做两个端口类方块时可用。
- ⛔ **隐喻派已否**（Osmosis / Customs / Membrane / Checkpoint）：用户 2026-11-13 "mod 规格比较小占不了多少内容"——隐喻名会 over-promise。

**方块命名不受影响**：跨网 IO 端口仍叫「跨网络 IO 端口」，只是它变成 `ae_interfaces:interport` 这类 id 下的一个方块。

**理由**：mod id 进存档后改名 = 破坏存档（`aaemonitor → aebackports` 前车之鉴）⇒ 必须在第一次 `build` 之前定稿。

**复核时机**：用户拍板时。定稿后要同步：`README` 身份表、`spec.md` §0、`design.md` 全文的 `ae_interport`、`AGENTS.md` 那一行、`docs/agents/ae-interport.md`。

---

**复核时机**：**写第一行代码前必须定稿**——modid 一旦进存档、配方 id、样式命名，改名即破坏存档（工作区已有 `aaemonitor → aebackports` 的前车之鉴）。

---

### D-009 · 已定 · 方向语义：v1 只做两态

**决策**：A→B / B→A 两态，屏幕左右切换；"双向同时"留 v2，且 v2 必须带方向仲裁（同物品同 tick 只许一个方向胜出）。

**理由**：双向是"来回弹"（`design.md` §8.2 陷阱 2）唯一来源，v1 不引入。

---

### D-010 · 已定 · 配置模型：9 列 × rows，三参数

**决策**：9 列固定，行数 `rows` 参数化（v1 = 1 行）；**存档结构按 rows 写**，将来扩 2/3 行不改存档格式。每槽三参数：标记物品（AEKey）、源网保留下限 `K`、端口缓存上限 `C`。

**理由**：与 ME 接口的 9 列视觉一致，行数未定不能把死结构写进 NBT。

**默认值**：`K = 0`（不限）、`C = 64`（1 组）；见 `spec.md` §2.1。

---

### D-011 · 已定 · 缓存区是可挂载的 `MEStorage`，v1 用"推"

**决策**：缓存区实现成独立类型（内部库存 + 一层 `MEStorage` 适配），v1 由我们每 tick **推**到目标网；"把缓存 mount 给目标网（拉）"作为开关预留，不改数据结构。

**理由**：用户描述的是"抽进缓存 → 输出到 B 网"（推）；而拉模式几乎零开销，是把来的降本手段（`design.md` §9）。两者共用同一个缓存类型，切换成本低。

**代价/风险**：拉模式若启用，挂载生命周期必须严格（V10），否则物品不守恒。

---

### D-012 · 已定 · 保留下限 K 的语义 = 源网该 key 总量

**决策**：`K` 与"源网该物品的**总储量**"比较（含存储元件/存储总线里的一切），`≤ K` 即停止抽取。

**理由**：与 AE2 等级发信器（level emitter）的"按网存量"语义一致，玩家不必区分"可提取量"。

**复核时机**：若 v1 实测发现"可提取量"更符合直觉（例如被 crafting CPU 占用时），改这里的定义即可。

---

### D-013 · 已定 · 发布纪律：不擅自推送

**决策**：**未经用户明确指令，不推送 GitHub、不创建远端、不上传 CurseForge / Modrinth**。仓库只保留本地 git。

**理由**：用户 2026-11-13 明确要求（与工作区通用偏好一致）。

**代价**：无。需要发布时用户说一句即可。
