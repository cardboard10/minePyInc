# minePyInc

A ComputerCraft-inspired Paper 1.21.11 plugin + vanilla Resourcepack that adds programmable **Computers**, **Turtles**, and **Floppy Disks** running **MicroPython** — no client mods required.

## Features
- **Sandboxed MicroPython VM:** Cooperative instruction-budgeted bytecode VM (`200` ops/tick) with persistent REPL, `class`, `def` (default & keyword args), `try`/`except`, `for`/`while`, lists, dicts, tuples, slicing, f-strings, `eval`/`exec`, `open()`, `input()`, `dir()`, `help()`, `globals()`, and local `.py` module imports.
- **Native 1.21.11 Dialogs UI:** Multiline code editor, REPL terminal, and Floppy Disk transfer menus built with Minecraft 1.21.11's native Dialogs API.
- **3D Computers & Live Screens:** Placeable 3D CRT computers (`ItemDisplay` + live `TextDisplay` screen + `Interaction` hitbox) with persistent per-computer virtual filesystems and `startup.py` auto-boot. Breaking a Computer or Turtle in Survival preserves its ID, filesystem, and fuel on the dropped item.
- **Survival-Friendly Programmable Turtles:**
  - Smoothly animated 3D Turtle rigs with a 16-slot inventory GUI (**Shift + Right-Click** or click **Inventory**).
  - **Furnace-Accurate Fuel:** `turtle.refuel([slot[, count]])` burns any vanilla furnace fuel (coal, charcoal, logs, sticks, blaze rods, lava buckets returning an empty bucket, etc.).
  - **Any-Tool Vanilla Tier Mining:** Equip any vanilla tool (Wooden → Netherite Pickaxe, Axe, Shovel, Hoe, Shears, Sword) via `turtle.equip()` or Slot 18; `turtle.dig()` enforces vanilla harvest tiers, enchantments, and durability.
  - **World & Entity Sensing:** `get_block_data([side])`, `get_pos()`, `detect_entity([side])`, `get_entities([side])`, `place([slot])`, `suck([count])` (chests/barrels/hoppers + dropped items), `transfer_to(slot[, count])`, `get_inventory()`.
- **Multi-File Floppy Disks:** Right-click any Computer or Turtle while holding a Floppy Disk to copy all files between the disk and machine, or set a custom disk label.
- **Wireless Networking & Redstone:** Built-in `modem` (channel-based messaging between Computers & Turtles), `redstone` (6-sided input/output), `math`, `random`, `time`, `term`, `fs`, `os`, `sys`, `gc`.

## Installation
1. Put `minePyInc-0.1.0.jar` in your **Paper 1.21.11** server's `plugins/` folder.
2. Enable `minePyInc-RP-0.1.0.zip` (`pack_format: 75`) on your Minecraft 1.21.11 client (or serve it via `server.properties`).

## Crafting Recipes
- **minePyInc Computer:** 7 Stone + 1 Redstone + 1 Glass Pane
- **minePyInc Turtle:** 7 Iron Ingots + 1 Redstone + 1 Chest
- **minePyInc Floppy Disk:** 1 Paper + 1 Redstone + 1 Iron Nugget (shapeless)

## Commands (`minePyInc.admin` / OP)
- `/minePyInc give [amount]` — Give minePyInc Computer(s)
- `/minePyInc give turtle [amount]` — Give minePyInc Turtle(s)
- `/minePyInc give disk` — Give a minePyInc Floppy Disk
- `/minePyInc list` — List active computers/turtles
- `/minePyInc selftest` — Run the live in-world automated test suite
- `/minePyInc reload` — Reload config & refresh displays
