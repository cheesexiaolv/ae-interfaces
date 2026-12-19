---
navigation:
  parent: ae_interfaces_index.md
  title: ME 黑洞接口
  icon: ae_interfaces:black_hole_interface
  position: 20
item_ids:
  - ae_interfaces:black_hole_interface
---

# ME 黑洞接口

<BlockImage id="ae_interfaces:black_hole_interface" scale="6" />

ME 黑洞接口是面向大吞吐自动化与超大单格储量的加强版 <ItemLink id="ae2:interface" />。

## 容量与翻页

* 共 **36 个配置/存储槽**，分为 **2 页 × 18 格**，通过界面左侧工具栏的箭头按钮翻页。
* 支持所有 AE Key 类型（物品、流体、化学品等），单格容量上限为 **`2,147,483,647`（`Integer.MAX_VALUE`）**。

## 自动化识别与手动超叠

* 外部管道与自动化设备读取到的是**真实的大容量**，不会被限制在每格 64 个。
* 界面内对存储槽进行**左键 / 右键 / Shift 点击**会直连内部大容量存储，即使未联网也可手动突破 64 堆叠上限。

## 原版接口兼容性

* 保留优先级设置、目标数量设置、<ItemLink id="ae2:fuzzy_card" /> 与 <ItemLink id="ae2:crafting_card" />。
* 完整兼容针对 `ae2:interface` 注册的第三方升级卡与 Mixin。

## 配方

<RecipeFor id="ae_interfaces:black_hole_interface" />
