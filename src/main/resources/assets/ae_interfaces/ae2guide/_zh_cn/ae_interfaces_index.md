---
navigation:
  title: AE 接口
  icon: ae_interfaces:interport
  position: 65
---

# AE 接口（AE Interfaces）

本附属为 Applied Energistics 2 新增三个专用的接口与跨网络设备：

* <ItemLink id="ae_interfaces:interport" /> —— 在两个互相独立的 ME 网络之间搬运物品、流体及其它 AE Key，且不会合并两张网络。
* <ItemLink id="ae_interfaces:black_hole_interface" /> —— 拥有 36 格容量、单格上限高达 `2,147,483,647` 的 <ItemLink id="ae2:interface" />，可被自动化管道与手动操作直接识别和堆叠。
* <ItemLink id="ae_interfaces:stock_interface" /> —— 不将物品抽出网络，而是直接在存储槽中暴露网络实时库存供交互与自动化读取。
