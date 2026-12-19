---
navigation:
  parent: ae_interfaces_index.md
  title: Cross-Network IO Port
  icon: ae_interfaces:interport
  position: 10
item_ids:
  - ae_interfaces:interport
---

# Cross-Network IO Port

<BlockImage id="ae_interfaces:interport" scale="6" />

The Cross-Network IO Port connects two independent ME networks (**A** and **B**) and transfers configured entries between them without merging the grids.

## Dual-Network Isolation & Side Mapping

* Each side hosts its own grid node and consumes **1 channel** on its own network.
* By default, **Front** (facing the placer) is Network **A** and **Back** is Network **B**.
* Use the 6-face mini-cube on the right side of the GUI to remap faces (**left-click** for A, **right-click** for B). If the two faces collide, they swap automatically. Use the reset button to restore Front/Back.

## Configuration Slots & Parameters

* Provides **9 configuration slots** supporting any AE key type (items, fluids, chemicals, etc.).
* **Left-click** a slot to select it; **right-click** to clear it.
* **Scroll wheel** adjusts **K**; **Shift + Scroll** adjusts **C**; hold **Ctrl** for ×10 steps. You can also type exact values into the **K** and **C** boxes.
  * **K (Keep Floor)**: the minimum amount retained in the source network. The port will never pull the source below `K`.
  * **C (Buffer Cap)**: the maximum internal buffer stored per slot.

## Direction, Transfer & Frequency Modes

Use the left toolbar switches to configure the port:

* **Direction (`A → B` / `B → A`)**: chooses which network is the source and which is the target.
* **PUSH**: drains any leftover buffer first, then transfers **directly `source → target`** without hopping through the buffer or hitting `C`.
* **PULL**: pulls from the source into the internal buffer (respecting `K` and `C`) and mounts the read-only buffer onto the target network so target devices extract on demand.
* **Frequency Mode**:
  * **LOW (Default, Low MSPT)**: runs a large batch roughly every **10 ticks** (`4,096 × 2^n` op/cycle → **`8.2K / 16.4K / 32.8K / 65.5K op/s`** with 0–3 Speed Cards). Best for always-on automation.
  * **HIGH (Low Latency)**: runs every **1 tick** (`512 × 2^n` op/cycle → **`10.2K / 20.5K / 41.0K / 81.9K op/s`** with 0–3 Speed Cards). Best for burst transfers when latency matters.

## Upgrades & Conservation

* **4 upgrade slots**: supports up to **3× <ItemLink id="ae2:speed_card" />** and **1× <ItemLink id="ae2:redstone_card" />** (Ignore / High / Low / Pulse).
* Changing or clearing a slot, or breaking the block, strictly conserves contents: buffered keys are refunded to online networks first, and any remainder drops in the world.

## Recipe

<RecipeFor id="ae_interfaces:interport" />
