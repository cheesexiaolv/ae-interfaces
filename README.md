# AE Interfaces（`ae_interfaces`）· AE 接口

面向 **MC 1.21.1 / NeoForge 21.1.265 / AE2 19.2.18** 的 AE2 附属 mod，提供高容量、实时库存代理与跨网络搬运接口。

## 方块清单

| ID | 名称 | 核心机制 |
|---|---|---|
| `ae_interfaces:interport` | 跨网络 IO 端口 | 双独立网格节点（正面 A / 背面 B，各占 1 频道，不合并两网）；9 槽配置（标记物品 / 源网保留下限 K / 缓存上限 C）；支持 3 张速度卡（256 × 2^n/tick）、A↔B 方向切换、严格守恒退回/掉落与 Jade/WTHIT 提示 |
| `ae_interfaces:black_hole_interface` | ME 黑洞接口 | 继承原版 `InterfaceBlock` / `InterfaceLogic`；每槽容量与上限均为 `Integer.MAX_VALUE`（2,147,483,647），忽略物品最大堆叠数，可被 `IItemHandler` / `IFluidHandler` / `MEStorage` 自动化完整识别；拆方块优先退回 ME 网络防吞物 |
| `ae_interfaces:stock_interface` | ME 库存接口 | 参考闪电科技 `OverloadedInterfaceLogic`；标记物品时不抽取物品，而是通过虚拟 `ProxiedStorageInv` 直接暴露 ME 网络实时库存供自动化交互（带重入保护、单 tick 缓存、模糊卡与合成卡自动补货）；拆方块绝不掉落/复制网络库存 |

两个新接口均保留原版 `InterfaceLogic` 实例、`upgrades` 字段及 `AEBlocks.INTERFACE` 绑定，原生兼容原版界面、合成卡/模糊卡及针对 `InterfaceLogic` 的第三方 Mixin 升级卡。

## 开发与构建

- **工具链**：Gradle **8.14.4** + ModDevGradle **2.0.107** + NeoForge **21.1.265** + JDK **21**
- **本地依赖**：`libs/` 下的 `appliedenergistics2-19.2.18.jar` / `guideme-21.1.20.jar` 及开发环境 QoL（JEI / AE2 JEI Integration / Sodium / IMBlocker / Jade，均为 `runtimeOnly`）
- **构建命令**：`.\gradlew.bat build --offline`
- **不提交**：`build/`、`run/`、`.gradle/`、`.idea/`、`libs/*.jar`、`*.jar`

## 许可证

LGPL-3.0
