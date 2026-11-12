# tools\ 约定

本工程自己的校验脚本放这里（工作区根 `D:\MC_mod\tools\` 只放通用工具）。

规则（来自 `AGENTS.md` §2.11）：

1. 每个 checker 都要**能报 PASS / FAIL 并给出退出码**，不许只打印。
2. 每个 checker 必须有**反例自检**：拿一个已知有问题的输入跑，必须 FAIL。没有反例自检的 checker 不算完成。
3. 纯 Node（`node tools\xxx.js`）或 PS 脚本；PS 5.1 脚本必须是纯 ASCII。

规划中（随功能落地，不是现在就要写）：

| 脚本 | 检查什么 |
|---|---|
| `check_screen_includes.js` | 新增屏幕样式 JSON 的 `includes` 不重复、不显式列 `toolbox/palette`、`background` 带 `srcRect`（AGENTS.md §2.3） |
| `check_lang_keys.js` | `en_us` / `zh_cn` 键与代码引用一致（含屏幕 JSON 里引用的键） |
| `check_registry_ids.js` | 新注册 id 全部带 `ae_interport_` 前缀、未占用 `ae2:` 命名空间下的通用名 |
| `check_build_matrix.js` | 三条线的 `gradle.properties` 与 `docs\versions.md` 矩阵一致（单一事实来源） |
