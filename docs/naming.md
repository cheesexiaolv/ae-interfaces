# 名字候选与可用性实测（2026-11-13）

> 背景：这不会是一个只有单一方块的 mod。已知规划：①跨网络 IO 端口 ②主动弹出/拉取的 ME 接口 ③无限容纳量 ME 接口 ④待想。
> 所以名字不能锁在"端口"上，必须能覆盖"**网络之间的接口层**"这个主题，且留得下第三个、第四个方块。
> 可用性数据 = Modrinth 搜索 API `project_type:mod` 实测（2026-11-13），`total_hits` 是模糊命中数，需人工看是不是"真同名"。

## 1. A 组：隐喻派（有个性，好记）

| 候选 | modid 建议 | 中文 | 隐喻与覆盖度 | Modrinth 实测 |
|---|---|---|---|---|
| **Osmosis** ⭐ | `ae_osmosis` | 渗透 | 物品像渗透一样穿过**半透膜**从 A 网进 B 网；半透膜天然对应"只让标记物品过 + 有配额"。跨网端口、主动推拉接口、无限接口都能叫"渗透" | **0 命中**（干净） |
| **Customs** | `ae_customs` | 海关 | 物品过境要**申报**（标记物品）、有**配额**（缓存上限）、只放行白名单。玩法隐喻最准 | 无同名 mod（只命中 CustomSkinLoader 一类） |
| **Membrane** | `ae_membrane` | 半透膜 | 比 Osmosis 更"工程"：膜 = 过滤 + 单向 + 限流 | 无同名 mod（只有 Phantom Membrane 系列） |
| **Checkpoint** | `ae_checkpoint` | 关卡 | 物品过检；单数 slug 未占用（只有 `checkpoints` 复数） | 单数基本空闲 |

## 2. B 组：描述派（扩展无压力，缺个性）

| 候选 | modid | 中文 | 优点 | 缺点 |
|---|---|---|---|---|
| **Applied Interfaces** | `appliedinterfaces` | 应用接口 | 一眼看出是 AE2 附属（Applied* 家族惯例）；**任何"接口类方块"都能往里加，名字永不过期** | 与 Applied Flux / Applied Mekanistics / Applied Generators 撞脸，缺记忆点 |
| **Interfaces Expanded** | `interfacesexpanded` | 接口扩展 | 同上，更强调"是在原版接口上做扩展" | 名字长 |
| **Boundary** | `ae_boundary` | 边界 | 最中性：所有方块都在处理"网络边界" | 可用性未查完（查询超时），且偏抽象 |

## 3. 已排除（撞名）

| 名字 | 撞了谁 | 结论 |
|---|---|---|
| Interlink | ModFest 的 `interlink`（Discord 链接工具，Fabric 1.19.x） | slug 被占 |
| Transit | `transit`（1.12.2 维度旅行，177 下载） | 已占，虽冷门 |
| Aperture | `aperture`（相机效果）+ Aperture Innovations（传送门枪） | 已占 |
| Conduit | `conduit-connect` 标题就是 Conduit + Better Conduit Placement | 已占 |
| Gateway / Portal / Nexus / Junction | 通用词，MC 生态里遍地 | 不建议 |

## 4. 推荐

**首选：`Osmosis` / 「渗透」**（modid `ae_osmosis`）
- 唯一零命中的候选，冷门但**语义最贴**："半透膜式跨网流动"同时覆盖了方向、过滤、配额三件事；
- 做贴图/图标很好设计（一滴水穿过膜 / 网线之间一滴流光）；
- 中文「渗透」双字好记、不土。

**次选：`Customs` / 「海关」** —— 玩法梗最准（申报 + 配额 + 白名单），适合走轻松路线；但"海关"三个字会让玩家以为是管理类 mod。

**扩展优先：`Applied Interfaces` / 「应用接口」** —— 如果你更在意"以后不断加新接口方块、名字不用改"，这个最稳；代价是平庸。

**不建议**：把名字锁在 `Port` / `Interport` 上——你已经有 3 个方块、还计划加，`Port` 只能盖住第一个。

## 5. 命名规则（定了之后照这个执行）

1. **显示名与 modid 可以不同**：显示名 `Osmosis`，modid `ae_osmosis`（带 `ae_` 前缀的通用词不会被将来别的新 mod 抢走）。
2. **方块/物品 id 全部放 modid 命名空间**：`ae_osmosis:interport`、`ae_osmosis:push_interface` …；不要占用 `ae2:` 下的通用名。
3. **一旦写进存档就不能改**（工作区已有 `aaemonitor → aebackports` 破坏存档的先例）⇒ 定稿必须发生在第一次 `gradlew build` 之前。
4. 显示名定稿后，工程目录名（现在是 `ae-interport`）**不必跟着改**——目录只是本地路径；但为了少歧义，等代码开工前一次性改掉更好。

## 6. 待你决策

- 选哪一组？（A 隐喻 / B 描述）
- 定稿后我做三件事：改 `README` 与 `spec.md` 的身份表、`design.md` 里的 `ae_interport` 字样、`AGENTS.md` 里那一行；**不改目录名**（除非你要）。
