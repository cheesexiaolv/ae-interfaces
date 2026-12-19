# AE Interfaces（`ae_interfaces`）· AE 接口

面向 **MC 1.21.1 / NeoForge 21.1.265 / AE2 19.2.18** 的 AE2 附属 mod，提供高容量、实时库存代理与跨网络搬运接口。

## 方块清单

| ID | 名称 | 核心机制 |
|---|---|---|
| `ae_interfaces:interport` | 跨网络 IO 端口 | 双独立网格节点（各占 1 频道，不合并两网）；支持全部 `AEKey`（物品/流体/化学品等）；GUI 6 面动态对接配置（A 面赛特斯蓝 / B 面福鲁伊克斯紫 `8×8` multipart 接口，撞面互换、一键复位）；9 槽配置（K/C 精确输入框 + 按单位滚轮调参）；升级槽 ×4（速度卡 ×3 + 红石卡 ×1）；A↔B 方向切换 + 推（直传）/拉（缓存挂载）模式 + 低频（`8.2K~65.5K op/s`）/高频（`10.2K~81.9K op/s`）双频率模式；严格守恒 |
| `ae_interfaces:black_hole_interface` | ME 黑洞接口 | 36 格（2 页×18 格，AE2 原生风格翻页 GUI）；每槽手动点击/Shift 或自动化均可存放与识别最多 `Integer.MAX_VALUE`（2,147,483,647）个物品/mB；兼容原版/第三方 ME 接口升级卡；拆方块优先退回 ME 网络防吞物 |
| `ae_interfaces:stock_interface` | ME 库存接口 | 复用 AE2 原生接口底图 + 扁平无底框模式图标开关（限额 / 反相保留 / 全量 `∞`）；标记物品不抽取、直接暴露实时库存，支持 GUI 内安全手动存取；支持反相卡/合成卡/模糊卡/第三方升级卡 |

三个方块均已配备独立 GuideME 页面（中英文，GUI 左侧 `?` 按钮直达）与合成配方；两个新接口均保留原版 `InterfaceLogic` 实例、`upgrades` 字段及 `AEBlocks.INTERFACE` 绑定，原生兼容针对 `InterfaceLogic` 的第三方 Mixin 升级卡。

## 开发与构建

- **工具链**：Gradle **8.14.4** + ModDevGradle **2.0.107** + NeoForge **21.1.265** + JDK **21**
- **本地依赖**：`libs/` 下的 `appliedenergistics2-19.2.18.jar` / `guideme-21.1.20.jar` 及开发环境 QoL（JEI / AE2 JEI Integration / Sodium / IMBlocker / Jade，均为 `runtimeOnly`）
- **构建命令**：`.\gradlew.bat build --offline`
- **不提交**：`build/`、`run/`、`.gradle/`、`.idea/`、`libs/*.jar`、`*.jar`

## 许可证

LGPL-3.0
