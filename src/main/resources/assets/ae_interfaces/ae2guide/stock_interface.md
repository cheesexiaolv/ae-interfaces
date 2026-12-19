---
navigation:
  parent: ae_interfaces_index.md
  title: ME Stock Interface
  icon: ae_interfaces:stock_interface
  position: 30
item_ids:
  - ae_interfaces:stock_interface
---

# ME Stock Interface

<BlockImage id="ae_interfaces:stock_interface" scale="6" />

The ME Stock Interface mirrors live ME network inventory inside its 9 storage slots **without physically extracting items from network storage**.

## Exposure Modes (Per Slot)

Each configured slot has a mode toggle button directly below its storage slot:

* **Cap Mode (`限`, default without Inverter Card)**: exposes `min(network stock, configured amount)`.
* **Inverter Reserve Mode (`留`, with <ItemLink id="ae2:inverter_card" />)**: exposes `max(0, network stock - configured amount)`. For example, with 65 logs in storage and 64 marked, the interface exposes **1** log.
* **Full Stock Mode (`全`, per-slot toggle)**: always exposes **all** available live network stock, **unaffected by the Inverter Card**.

Every extraction checks live network stock in real time so same-tick requests cannot bypass the cap or reserve line.

## Manual GUI Interaction

* **Empty hand left-click / right-click / Shift-click** on a storage slot extracts up to a full stack / half stack / one stack directly from the ME network (strictly obeying Cap / Inverter Reserve / Full Stock rules).
* **Holding an item** and clicking a storage slot (or Shift-clicking a non-upgrade item from your inventory) deposits directly into the ME network.

## Upgrades & Safety

* Supports <ItemLink id="ae2:inverter_card" />, <ItemLink id="ae2:crafting_card" />, <ItemLink id="ae2:fuzzy_card" />, and third-party upgrades/Mixins targeting `ae2:interface`.
* Breaking the block only drops installed upgrade cards — virtual network stock always stays safely inside the ME network.

## Recipe

<RecipeFor id="ae_interfaces:stock_interface" />
