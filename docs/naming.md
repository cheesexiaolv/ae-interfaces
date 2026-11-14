# 名字候选与可用性实测（2026-11-13）

> 背景：这不会是一个只有单一方块的 mod。已知规划：①跨网络 IO 端口 ②主动弹出/拉取的 ME 接口 ③无限容纳量 ME 接口 ④待想。
> 所以名字不能锁在"端口"上，必须能覆盖"**网络之间的接口层**"这个主题，且留得下第三个、第四个方块。
> 可用性数据 = Modrinth 搜索 API `project_type:mod` 实测（2026-11-13），`total_hits` 是模糊命中数，需人工看是不是"真同名"。

## 1. A 组：隐喻派（**已否 2026-11-13**）

> 否决理由（用户）："隐喻派不太好，我的 mod 规格比较小占不了多少内容"。
> 隐喻名暗示的是一整套世界观/大玩法，而这个 mod 只是"补几个实用方块" ⇒ 名字会 over-promise，玩家点进来发现只有 2–3 个方块会失望。**保留记录，不再作为候选。**

| 候选 | modid | 中文 | 当年为什么考虑 | Modrinth 实测 |
|---|---|---|---|---|
| Osmosis | `ae_osmosis` | 渗透 | 半透膜隐喻同时覆盖方向/过滤/配额 | 0 命中 |
| Customs | `ae_customs` | 海关 | 申报 + 配额 + 白名单 | 无同名 mod |
| Membrane | `ae_membrane` | 半透膜 | 纯过滤意象 | 无同名 mod |
| Checkpoint | `ae_checkpoint` | 关卡 | 物品过检 | 单数空闲 |

## 1.5 C 组：功能描述派（**当前推荐**，匹配"小体量"）

> 原则：名字只说它**加了什么**，不承诺玩法；小 mod 的通行做法（AE2 Things / AE2 Additions / X+ 一类）。

| 候选 | modid | 中文 | 覆盖度 | 实测 | 评价 |
|---|---|---|---|---|---|
| **AE Interfaces** ⭐ | `ae_interfaces` | AE 接口 | 三个方块本质都是"接口" | 待定（通用词，发布时再查 slug） | 最准确、最不吹牛；搜索友好（带 AE 前缀） |
| **AE NetIO** | `ae_netio` | AE 网络 IO | "网络之间的 IO" + "主动 IO" | **0 命中** | 技术味、中性；缺点是听着像库不像方块集 |
| **AE Ports** | `ae_ports` | AE 端口 | 只覆盖端口语义 | — | 窄，接口类方块装不进去 |
| **Interport**（现名） | `ae_interport` | 跨网端口 | 只覆盖第一个方块 | **0 命中** | 可用；但如果你日后接口方块比端口多，就显窄 |
| **AE2 Interface Kit** | `ae2interfacekit` | 接口套件 | 全接口 | — | "Kit" 明确小体量，但名字长、记忆点低 |

## 2. B 组：描述派·家族式（可用但平庸）

| 候选 | modid | 中文 | 优点 | 缺点 |
|---|---|---|---|---|
| Applied Interfaces | `appliedinterfaces` | 应用接口 | 一眼看出是 AE2 附属（Applied* 家族惯例） | 与 Applied Flux / Applied Mekanistics 撞脸，缺记忆点 |
| Interfaces Expanded | `interfacesexpanded` | 接口扩展 | 强调"在原版接口上做扩展" | 名字长 |
| Boundary | `ae_boundary` | 边界 | 中性 | 偏抽象（也属隐喻），可用性未查完（超时） |

## 3. 已排除（撞名）

| 名字 | 撞了谁 | 结论 |
|---|---|---|
| Interlink | ModFest 的 `interlink`（Discord 链接工具，Fabric 1.19.x） | slug 被占 |
| Transit | `transit`（1.12.2 维度旅行，177 下载） | 已占，虽冷门 |
| Aperture | `aperture`（相机效果）+ Aperture Innovations（传送门枪） | 已占 |
| Conduit | `conduit-connect` 标题就是 Conduit + Better Conduit Placement | 已占 |
| Gateway / Portal / Nexus / Junction | 通用词，MC 生态里遍地 | 不建议 |

## 4. 推荐（2026-11-13 修订：隐喻派已否）

**首选：`AE Interfaces` / 「AE 接口」**（modid `ae_interfaces`）
- 三个已规划方块（跨网 IO 端口、主动推拉接口、无限容量接口）本质都是"接口类设备"，这个名字**不会在加第四个方块时过期**；
- 它只承诺"加了几个接口"，与小体量相符，不吹牛；
- 中文「AE 接口」直接、搜索友好（玩家搜 AE2 接口类附属容易命中）。
- 风险：与 AE2 原版 ME 接口同词，需要在简介第一句写清"**新增**网络间/主动式接口，不是改原版接口"。

**次选：`AE NetIO` / 「AE 网络 IO」**（modid `ae_netio`，Modrinth **0 命中**）
- 中性技术名，覆盖"网络之间的 IO + 主动 IO + 无限 IO"；不用管方块以后是接口还是端口。
- 缺点：听起来像库而不像方块集。

**保底：`Interport` / 「跨网端口」**（modid `ae_interport`，Modrinth **0 命中**，即现名）
- 如果你确定"跨网端口"是核心玩法、接口只是配套，就用它；否则日后接口方块变多会显窄。

**不建议**：`Applied Interfaces` 一类家族名（Applied Flux / Mekanistics 已经把位置占满），以及任何隐喻名（Osmosis / Customs / Membrane —— 与小体量不匹配）。

**决策速记**：以后每个方块都是"接口/端口" ⇒ `ae_interfaces`；以后可能混入非接口类方块 ⇒ `ae_netio`；只做 2 个方块且都以端口为主 ⇒ 保留 `ae_interport`。

## 5. 命名规则（定了之后照这个执行）

1. **显示名与 modid 可以不同**：显示名 `AE Interfaces`，modid `ae_interfaces`。
2. **方块/物品 id 全部放 modid 命名空间**：`ae_interfaces:interport`、`ae_interfaces:push_interface` …；不要占用 `ae2:` 下的通用名。
3. **一旦写进存档就不能改**（工作区已有 `aaemonitor → aebackports` 破坏存档的先例）⇒ 定稿必须发生在第一次 `gradlew build` 之前。
4. 显示名定稿后，工程目录名（现在是 `ae-interport`）**不必跟着改**——目录只是本地路径；但为了少歧义，等代码开工前一次性改掉更好。

## 6. 待你决策

- `ae_interfaces` / `ae_netio` / 保留 `ae_interport`，三选一。
- 定稿后我做三件事：改 `README` 与 `spec.md` 的身份表、`design.md` 里的 `ae_interport` 字样、`AGENTS.md` 里那一行；**不改目录名**（除非你要）。
