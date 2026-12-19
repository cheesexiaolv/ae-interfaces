---
navigation:
  parent: ae_interfaces_index.md
  title: ME 库存接口
  icon: ae_interfaces:stock_interface
  position: 30
item_ids:
  - ae_interfaces:stock_interface
---

# ME 库存接口

<BlockImage id="ae_interfaces:stock_interface" scale="6" />

ME 库存接口在标记物品时**不会将其从 ME 网络抽离**，而是直接在 9 个存储槽中暴露网络的实时可用库存。

## 单格暴露模式

每个已标记的槽位下方均提供模式切换按钮：

* **限额模式（`限`，默认且未安装反相卡）**：暴露 `min(网络可用量, 设定数量)`。
* **反相保留模式（`留`，安装 <ItemLink id="ae2:inverter_card" /> 时）**：暴露 `max(0, 网络可用量 - 设定数量)`。例如网络有 65 个原木、标记 64 个时，接口仅暴露 **1 个**。
* **全量模式（`全`，单格独立开启）**：始终暴露网络中的全部可用库存，**不受反相卡影响**。

每次实际抽取都会实时模拟校验网络可用量，防止同一 tick 内超抽突破限额或反相保留线。

## 界面内手动存取

* **空手左键 / 右键 / Shift 点击**存储槽，可直接从网络取出整组 / 半组 / 一组物品（严格遵守限额、反相保留与全量规则）。
* **手持物品点击**存储槽，或 Shift 点击背包中的非升级卡物品，可直接存入 ME 网络。

## 升级与守恒

* 支持 <ItemLink id="ae2:inverter_card" />、<ItemLink id="ae2:crafting_card" />、<ItemLink id="ae2:fuzzy_card" />，以及针对 `ae2:interface` 注册的第三方升级卡与 Mixin。
* 破坏方块只会掉落已安装的升级卡，虚拟暴露的库存始终保留在 ME 网络内。

## 配方

<RecipeFor id="ae_interfaces:stock_interface" />
