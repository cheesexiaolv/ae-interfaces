---
navigation:
  parent: ae_interfaces_index.md
  title: ME Black Hole Interface
  icon: ae_interfaces:black_hole_interface
  position: 20
item_ids:
  - ae_interfaces:black_hole_interface
---

# ME Black Hole Interface

<BlockImage id="ae_interfaces:black_hole_interface" scale="6" />

The ME Black Hole Interface is an ultra-high-capacity <ItemLink id="ae2:interface" /> designed for heavy automation and massive per-slot storage.

## Capacity & Paging

* **36 configuration/storage slots**, split across **2 pages × 18 slots** (use the arrow buttons on the left toolbar to switch pages).
* Single-slot capacity is **`2,147,483,647` (`Integer.MAX_VALUE`)** across all AE key types (items, fluids, chemicals, etc.).

## Automation & Manual Overstacking

* External pipes, machines, and automation see the **true large slot capacity**, rather than being capped at 64 per slot.
* Manual **left-click / right-click / Shift-click** on storage slots in the GUI also routes directly through the internal storage handler, allowing overstacking beyond 64 even when disconnected from an ME network.

## Vanilla Interface Compatibility

* Supports Priority settings, Set Stock Amount dialogs, <ItemLink id="ae2:fuzzy_card" />, and <ItemLink id="ae2:crafting_card" />.
* Preserves full compatibility with third-party upgrades and Mixins targeting `ae2:interface`.

## Recipe

<RecipeFor id="ae_interfaces:black_hole_interface" />
