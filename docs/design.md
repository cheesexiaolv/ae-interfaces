# AE Interport 设计草案（v0 · 2026-11-13）

> 证据约定（沿用工作区规则）：**直读** = 在源码/字节码里直接看到，附 `文件:行号`；**推断** = 由调用链反推；**待核** = 尚未验证，进 §6 的 V 清单。
> 本文件只做选型与语义定稿，**不含任何 API 签名**。写代码前每一处 API 都必须从 `reference\AE2-<线>-<ver>` 复核（1.19.2 = 12.9.9 / 1.20.1 = 15.4.10 / 1.21.1 = 19.2.17，本机已有全套源码）。

## 1. 定位

AE2 原版 **IO 端口**搬的是"存储元件 ↔ 网络"：6 输入槽的元件倒进网络，或网络倒进元件。
本项目搬的是"**网络 A 的 ME 存储 ↔ 网络 B 的 ME 存储**"：设备本身不带元件槽，两个网络各接一侧，物品按速率从一个网络的存储流进另一个网络的存储。

一句话差异：原版 IO 端口改变的是**元件里有什么**；本项目改变的是**物品属于哪个网络**。

## 2. 原版 IO 端口的机制（作为模板，直读）

证据文件：`reference\AE2-1.19.2-12.9.9\src\main\java\appeng\blockentity\storage\IOPortBlockEntity.java`

| 机制 | 位置 | 含义 |
|---|---|---|
| 基类 | `:74` `extends AENetworkInvBlockEntity implements ... IGridTickable` | 网络方块 + 自带库存 + 走 AE2 tick 调度 |
| 频道 | `:99-101` `getMainNode().setFlags(GridFlags.REQUIRE_CHANNEL).addService(IGridTickable.class, this)` | 占 1 频道，注册为可 tick 服务 |
| tick 请求 | `:258-260` `new TickingRequest(TickRates.IOPort, !hasWork(), false)` | 有活才醒，空闲睡（省性能的关键） |
| 速率 | `:269-275` 基数 **256**，速度卡 ×2 / ×4 / ×8 | 每轮最多搬 256…2048 个"操作单位" |
| 搬运动作 | `:324-376` `transferContents` | 取源 `MEStorage`、模拟插入目标 → 真正从源抽 → `StorageHelper.poweredInsert(energy, destination, ...)` |
| 能量归属 | `:340` `grid.getEnergyService()` → `:357` 付费方 = **本次操作的网格** | 谁的网络执行这次写入，谁付电 |
| 单次上限单位 | `:353` `itemsToMove * what.getAmountPerOperation()` | 速率以"操作单位"计，非物品个数（→ 1.20.1+ 的 AEKey 体系同理，待核 V3） |
| 红石/满度/操作模式 | `:102-105` `Settings.REDSTONE_CONTROLLED / FULLNESS_MODE / OPERATION_MODE` | 用 AE2 自带 `Setting`，**不要自造**（自造必须登记 `Settings` 表，见 AGENTS.md §2.6） |

**直接可复用**：`IGridTickable` + `TickingRequest` + `StorageHelper.poweredInsert` 这条"源抽 → 目标插 → 目标付电"的链路，跨网场景同样成立，只是两端各自取自己 grid 的 `getStorageService().getInventory()`。

## 3. 关键难点：两个网络不许被合并

AE2 的"网络"是 `IGrid`。任何经由网格连接设备相邻相连的两件设备都会进同一个 grid；一旦两侧进同一 grid，本项目就退化成自我搬移（无意义）。所以真正的技术核心是**在同一个设备上维持两个互不相连的 grid**。

已排除的路线（**重要，避免白干**）：

| 排除 | 证据 | 结论 |
|---|---|---|
| 借用 AE2 的 P2P 隧道做配对 | `appeng\parts\p2p\P2PTunnelPart.java:77,93` → 配对查询走 `P2PService.get(grid)`，而 `P2PService` 是 **grid 级** `IGridService` | P2P 两端**必然在同一 grid**，不能当跨网先例（P2P 传的是 capability，不是"另一张网的存储"） |

候选路线：

### 方案 A（推荐先验证）：单方块 · 双 grid node

- 一个方块实体持有**两个独立的网格节点**，各自只对"自己那一侧"的方向暴露连接（另一侧返回不连接）。
- 两个节点之间**从不建立网格连接** ⇒ 两个 grid 各自独立；方块在同一 tick 内同时持有 A 网与 B 网的 `IGrid`。
- 搬运 = A 网 `getStorageService().getInventory()` 抽出 → B 网同接口插入（B 网付电），逻辑与 §2 完全同构。
- 优点：无需频率、无需任何全局注册表；区块卸载/重启/维度切换天然正确（状态就在 BE + 两个 grid 里）；实现面最小。
- 风险（**全案最大的技术风险，必须先做实验**）：
  - V1：AE2 是否会自动把**同一 host 内的两个 node** 连起来？若是，方案 A 直接不可行。
  - V2：一个 BE 能否创建第二个 `IGridNode`（1.19.2 的创建入口是 `IGridHelper`/`GridHelper` 一族，具体签名待核），以及 `GridFlags`/`REQUIRE_CHANNEL` 是否能按 node 而非按 BE 设置。
  - V3：方块"哪一面属于哪一侧"的表达（前/后？可扳手重定向？两侧都用颜色标记？）——这决定 GUI 与贴图工作量。

### 方案 B（备选，也是未来的"远端/跨维度"形态）：配对式

- 两个设备（源端 / 目标端）像 P2P 一样用频率卡配对，各自接在自己的网络上。
- 因为 AE2 的 `P2PService` 是 grid 本地服务（上表），**跨网配对必须自建注册表**：按 `ServerLevel`（或全局）维护 `频率 → 端点`，并处理 chunk unload / 重启 / 端点消失 / 安全终端权限。
- 优点：可跨距离、跨维度（1.19.2 的 `ServerLevel` 注册表 + `level.dimension()` 键）。
- 缺点：生命周期管理是主要 bug 源；实现量约为方案 A 的 2–3 倍。

### 方案 C（否决）：让 AE2 用一个"桥"服务把两网视作一个
- 会让两网的存储/频道/能量语义全部混在一起，且与其它附属（AE2WTLib / AdvancedAE / ExtendedAE）的 grid 假设冲突。**否决**。

**结论**：先花一次实验把 V1/V2 钉死；通了走 A，不通再评估 B。跨维度是 A 无法覆盖的功能，属于 v2 议题，不进 v1 范围。

## 4. 语义规格草案（v1）

| 维度 | 草案 | 备注 |
|---|---|---|
| 传输对象 | **只有物品**（`AEKey` 体系下只处理物品类型） | 流体/能量留 v2；用户本次只要物品 |
| 方向 | 每侧独立：`输入 / 输出 / 双向 / 关闭` | 双向 = 两侧都可进可出，需防"同物品来回弹"（同一 tick 内只允许一个方向胜出，或按优先级仲裁） |
| 速率 | 默认对齐原版 IO 端口（256 操作单位/轮），速度卡 ×2/×4/×8 | 具体 tick 间隔 = `TickRates.IOPort`，待核 V4 |
| 能量 | 由**执行写入的那一侧网络**付电（沿用 `poweredInsert` 语义） | 若无电 → 不搬，不报错 |
| 频道 | 两侧各占 1 频道（`GridFlags.REQUIRE_CHANNEL`） | 是否允许"单侧无频道仍可单向搬"待定 V5 |
| 过滤 | 每侧可选：白/黑名单 + 物品槽（v1 可先只做"全局物品过滤槽"） | 过滤卡/模糊卡是否支持 V6 |
| 红石 | 支持红石卡 + `Settings.REDSTONE_CONTROLLED` | 复用 AE2 原版 `Setting`，不自造 |
| GUI | 只读状态页（两侧在线/离线、当前速率、已搬数量）+ 方向开关 | 复用 AE2 屏幕体系（`assets/ae2/` 前缀 `ae_interport_`） |
| 升级槽 | 速度卡 ×3 + 红石卡 | 与原版 IO 端口对齐 |

## 5. 与其它附属的相互作用（必须遵守）

- **频道/能量语义**：两侧网络各自独立计费，任何"合并频道"的做法都会与 ExtendedAE/AdvancedAE 的频道假设冲突。
- **样式与贴图**：AE2 的 `StyleManager` 硬编码 `ae2` 命名空间 ⇒ 新增屏幕 JSON / GUI 贴图只能放 `assets/ae2/`，文件名一律 `ae_interport_` 前缀（AGENTS.md §2.2 / §2.3）。
- **不要 Mixin**：v1 目标是不用 Mixin 就能成立；只有 V1 实验失败（AE2 强行合并同 host 的两个 node）且确认必须拦截时，才评估最小 `@Inject`（绝不用 `@Redirect`，见 §3 不变量 1）。

## 6. 待验证清单

| # | 问题 | 验证方式 | 阻塞什么 |
|---|---|---|---|
| V1 | 同一 host 内两个 `IGridNode` 是否会被 AE2 自动互连 | 1.19.2 写最小实验方块 + 日志打印两个 grid 的 `Object` 身份/节点数 | 方案 A 的可行性（**最高优先**） |
| V2 | 第二个 node 的创建入口与 flags 设置签名 | 直读 `reference\AE2-1.19.2-12.9.9` 的 `IGridHelper`/`GridHelper`/`AENetworkBlockEntity` | 方案 A 实现 |
| V3 | 1.19.2 vs 1.20.1 vs 1.21.1 的 `MEStorage` 抽取/插入签名差异（`extract`/`insert` 参数、`Actionable`、`IActionSource`） | 三个版本的 `MEStorage` 源码对照 | 三线代码统一抽象 |
| V4 | `TickRates.IOPort` 实际值 | ~~待查~~ **已核 2026-11-13**：`IOPort(1, 5)`（`TickRates.java:37` 1.19.2 / `:11` 1.21.1） | 速率定标 |
| V5 | 频道缺失时的行为 | 实测 | 语义表"频道"行 |
| V6 | 过滤卡/模糊卡在 1.21.1（AE2 19.x）是否仍存在同名 API | 三版本源码对照 | v1 过滤功能范围 |
| V7 | 是否已有 mod 做同一件事（撞名/撞功能） | ~~CF + Modrinth 搜索~~ **已初筛 2026-11-13**：AQS 0.2.6 的 15 个 AE2 附属逐个读 `mods.toml` 描述，无同类设备 | 命名与差异化说明 |
| V8 | 能量计费系数默认值（`PowerMultiplier.CONFIG`） | 读 AE2 配置类 + 实测搬 1000 个物品看耗电 | 速率/耗电标注 |
| V9 | 缓存区实现：1.21.1 的 `InternalInventory` / `AppEngInternalInventory` 形态，与 1.19.2 的差异 | 三线源码对照 | 缓存落地 |
| V10 | **挂载生命周期**：`IStorageProvider.mountInventories` 在 chunk 卸载 / 设备拆除 / 区块重载 / 网络 boot 时的正确卸载时序 | 实验方块 + 日志，反复卸载/重载 | 若采用"拉"模式，这是最高风险项（幽灵存储 = 物品不守恒） |
| V11 | `IStorageMounts` / `IStorageProvider` 在 1.19.2（AE2 12.9.9）的等价入口 | 直读 `reference\AE2-1.19.2-12.9.9` 的 `api\storage` | 三线能否共用同一套缓存挂载代码 |
| V12 | 方块 GUI 的样式 JSON / 数字输入控件，参考 ae2cs、ae2lt、Mekanism 的做法 | 读 `AQS 0.2.6\mods` 里这三个 jar 的屏幕类与样式 JSON | UI 工作量估算 |

## 7. v1 明确不做

- 流体 / 能量 / 气体（只物品）。
- 跨维度、无线、远距离（那是方案 B 的形态）。
- 无线终端、AE2WTLib（WUT）融合、Jade/JEI 深度集成（先保证"能跑"）。
- 1.19.2 / 1.20.1 两条线在 1.21.1 代码成型后再开分支（见 `docs/decisions.md` D-003）。

---

## 8. 性能与开销约束（2026-11-13 补，口径：AE2 19.2.x 源码 + 1.19.2 对照）

先把**吞吐**和**开销**分开，两者常被混为一谈：

- **吞吐**（每秒搬多少物品）由 `速度卡 × 操作间隔` 决定：每次操作 256 单位（物品 = 1 单位），间隔 1–5 tick 自适应（`TickRates.IOPort(1,5)`）。3 张速度卡的理论上限 ≈ **2048 物品/tick ≈ 40960/s**。
- **开销**（每 tick 吃多少服务器时间）由"**每 tick 对两张网的存储服务做了几次穿越**"决定，与物品数量无关。

### 8.1 逐项开销

| 项 | 量级 | 依据 | 对策 |
|---|---|---|---|
| 空载 | **0** | 无活即 `sleepDevice`（`TickManagerService.java:100-104,122-134`） | 保持 |
| 每次搬运 | **3 次存储穿越**（模拟插 → 抽 → 真插） | 原版循环结构 `IOPortBlockEntity.java:343-373` / 1.21.1 `:296-313` | 见 §8.3 |
| 目标网 insert | **O(存储提供者数)**，按优先级升序试 | `NetworkStorage.java:73`（1.21.1） | 只能限次 |
| 源网 extract | 同样 O(提供者数)（原版源是元件，便宜一倍） | 同上 | 记住"上次成功的 key" |
| 库存枚举 | 全量快照 = **O(提供者 × 种类)** | `StorageService.java:150-157` 懒重建 → `:68-79` 全量走 | **别每 tick 拉快照** |
| 每 tick 双 node tick | 每 node 一个 `TickTracker`，逐节点记账 | `TickManagerService.java:30-33` | **只在一个 node 注册 `IGridTickable`** |
| 客户端同步 | 每 tick `markForUpdate` = 每 tick 发包 | 原版只在状态**翻转**时置脏（`readFromStream` 返回 `ret`，`IOPortBlockEntity.java:136-145`） | 严格照原版 |
| TickManager 预算 | **无时间预算**，`tickQueue` 是 `while` 死循环跑完所有到期 node | `TickManagerService.java:72-109` | 限流必须自己写 |

### 8.2 三个会把开销放大一个数量级的陷阱

1. **每 tick 拉全量库存快照**：`getCachedInventory()` 发现脏就**立刻全量重建**（`StorageService.java:150-157`）。网内没有 watcher 时，我们第一口访问就要付一次 O(提供者 × 种类)；有 watcher 时是白蹭。⇒ 候选 key 列表**低频刷新或按需探测**。
2. **双向来回弹**：同一物品 A→B 又被 B→A 送回，永不收敛 —— 2N 次穿越 + 全额耗电 + 两张网被推着刷新。
3. **每 tick 发包**：客户端 CPU 与带宽比服务端计算更贵。

### 8.3 限额清单（要写进 v1 实现规范）

1. 每 tick 最多 **N 次存储穿越**（默认 8，每张速度卡 ×2，上限 64）——把"速率"绑在真实成本上。
2. 每 key 每 tick 最多一次往返；多 key **轮转起点**，消掉"排前面的先吃配额"造成的饥饿（原版缺陷，`:343-373`）。
3. 候选 key 快照 **5 tick 刷一次**（无 watcher 的网才需要）。
4. **只在一个 node 注册 `IGridTickable`**；两个 node 都 `REQUIRE_CHANNEL`。
5. 状态**只在翻转时** `markForUpdate`。
6. 双向模式（v2）加方向仲裁：同物品同 tick 只允许一个方向胜出。
7. **不挂 `IStorageWatcher`**：挂了会强制目标网每 tick 全量刷新（`StorageService.java:59-66`），等于给别人加负重。

### 8.4 结论

人类尺度（1–3 台设备、每网十几个存储提供者、单向下）每台约占 tick 的 **0.03–0.3%**（推算，未实测）；只有"满速 × 多台 × 双向 × 巨型网"叠加时才需要担心。**开销的变量是"两张网多大"，不是"设备几台"。**

---

## 9. 缓存架构：推 vs 拉（2026-11-13 修订）

用户需求是"物品先抽进端口缓存，再输出到 B 网"（`spec.md` §1），即**推**模式。但工程上还有一条几乎零开销的路，先把两者写清楚：

| | 推（P） | 拉（L） |
|---|---|---|
| 数据流 | 我们每 tick 从缓存往 B 网 insert | 把缓存区 `mount` 成 B 网自己的存储，B 要用时来取 |
| 每 tick 成本 | 每活跃 key 1 次 insert 遍历（缓存里已有货，可跳过 simulate） | **稳态 0**，只有 B 真的取时才走一次 |
| 扩展点 | 无（纯 API 调用） | `IStorageProvider.mountInventories(IStorageMounts)`，`IStorageMounts.mount(MEStorage, priority)`（1.21.1 `appeng/api/storage/`） |
| B 网能看到什么 | 什么都看不到（物品在我们块里） | 缓存里那点货（容量有限、可白名单）——**仍看不到 A 网库存** |
| 优先级旋钮 | 无 | `NetworkStorage` 插入按优先级升序（`:73`）、抽取按降序（`:148`）⇒ 挂高优先级 = B 优先从缓存取（"丝滑/暖机"）；挂低 = 备胎 |
| 主要风险 | 速率与饥饿（§8.3） | **挂载生命周期**：卸载不干净 = 幽灵存储 = 物品不守恒（V10） |

**决定**：v1 走 **P（推）**，与用户描述一致、实现面最小；但缓存区从第一天就设计成"一个可被 mount 的 `MEStorage` 实现"，将来加 L 模式只是多一个开关，不改数据结构。

**必须一次做对的守恒项**（P/L 都适用）：
1. 拆方块 → 缓存物品**全部掉落**（原版做法：`IOPortBlockEntity.java:393-400` `addAdditionalDrops`）。
2. 卸载/重载 → 缓存 + 三参数完整 NBT。
3. L 模式下严格跟随节点状态刷新挂载（`IStorageProvider.requestUpdate(IManagedGridNode)`），**禁止跨 level 挂载、禁止挂给自己所在的网**。
4. 缓存区对目标网**只出不进**（`insert` 返回 0），否则 B 反向白嫖；要反向就开第二个缓存区。
