package com.pycraft.computer;

import com.pycraft.registry.ItemRegistry;
import com.pycraft.vm.PyException;
import com.pycraft.vm.PyVM;
import com.pycraft.vm.PyVM.PyNativeFunc;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.AnaloguePowerable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Lightable;
import org.bukkit.block.data.Powerable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Built-in MicroPython modules: time, term, fs, redstone.
 */
public final class BuiltinModules {

    private BuiltinModules() {}

    public static Map<String, Map<String, Object>> create(ComputerInstance computer, VirtualFS fs, ItemRegistry registry) {
        Map<String, Map<String, Object>> modules = new HashMap<>();

        // --- time ---
        Map<String, Object> timeMod = new HashMap<>();
        timeMod.put("sleep", (PyNativeFunc) (vm, args) -> {
            double sec = args.isEmpty() ? 0.05 : PyVM.toDouble(args.get(0));
            int ticks = Math.max(1, (int) Math.round(sec * 20.0));
            vm.requestSleepTicks(ticks);
            return null;
        });
        timeMod.put("ticks_ms", (PyNativeFunc) (vm, args) -> System.currentTimeMillis());
        timeMod.put("time", (PyNativeFunc) (vm, args) -> System.currentTimeMillis() / 1000.0);
        modules.put("time", timeMod);

        // --- term ---
        Map<String, Object> termMod = new HashMap<>();
        termMod.put("clear", (PyNativeFunc) (vm, args) -> {
            computer.clearLines();
            computer.updateVisuals(registry);
            return null;
        });
        termMod.put("write", (PyNativeFunc) (vm, args) -> {
            String msg = args.isEmpty() ? "" : PyVM.stringify(args.get(0));
            computer.appendLine(msg);
            computer.updateVisuals(registry);
            return null;
        });
        termMod.put("writeln", termMod.get("write"));
        modules.put("term", termMod);

        // --- fs ---
        Map<String, Object> fsMod = new HashMap<>();
        fsMod.put("list", (PyNativeFunc) (vm, args) -> new ArrayList<Object>(fs.list()));
        fsMod.put("exists", (PyNativeFunc) (vm, args) -> fs.exists(PyVM.stringify(args.get(0))));
        fsMod.put("read", (PyNativeFunc) (vm, args) -> fs.read(PyVM.stringify(args.get(0))));
        fsMod.put("write", (PyNativeFunc) (vm, args) -> {
            fs.write(PyVM.stringify(args.get(0)), PyVM.stringify(args.get(1)));
            return null;
        });
        fsMod.put("delete", (PyNativeFunc) (vm, args) -> fs.delete(PyVM.stringify(args.get(0))));
        modules.put("fs", fsMod);

        // --- redstone ---
        Map<String, Object> rsMod = new HashMap<>();
        rsMod.put("get_input", (PyNativeFunc) (vm, args) -> {
            BlockFace face = resolveSide(computer.getFacing(), PyVM.stringify(args.get(0)));
            Block adj = computer.getBlockLocation().getBlock().getRelative(face);
            return adj.getBlockPower() > 0 || adj.isBlockPowered() || adj.isBlockIndirectlyPowered();
        });
        rsMod.put("get_analog_input", (PyNativeFunc) (vm, args) -> {
            BlockFace face = resolveSide(computer.getFacing(), PyVM.stringify(args.get(0)));
            Block adj = computer.getBlockLocation().getBlock().getRelative(face);
            return (long) adj.getBlockPower();
        });
        rsMod.put("set_output", (PyNativeFunc) (vm, args) -> {
            BlockFace face = resolveSide(computer.getFacing(), PyVM.stringify(args.get(0)));
            boolean on = PyVM.isTruthy(args.get(1));
            Block adj = computer.getBlockLocation().getBlock().getRelative(face);
            BlockData data = adj.getBlockData();
            if (data instanceof AnaloguePowerable ap) {
                ap.setPower(on ? ap.getMaximumPower() : 0);
                adj.setBlockData(ap, true);
            } else if (data instanceof Powerable p) {
                p.setPowered(on);
                adj.setBlockData(p, true);
            } else if (data instanceof Lightable l) {
                l.setLit(on);
                adj.setBlockData(l, true);
            }
            return null;
        });
        modules.put("redstone", rsMod);

        // --- math ---
        Map<String, Object> mathMod = new HashMap<>();
        mathMod.put("pi", Math.PI);
        mathMod.put("e", Math.E);
        mathMod.put("tau", Math.PI * 2.0);
        mathMod.put("inf", Double.POSITIVE_INFINITY);
        mathMod.put("sqrt", (PyNativeFunc) (vm, args) -> Double.valueOf(Math.sqrt(PyVM.toDouble(args.get(0)))));
        mathMod.put("sin", (PyNativeFunc) (vm, args) -> Double.valueOf(Math.sin(PyVM.toDouble(args.get(0)))));
        mathMod.put("cos", (PyNativeFunc) (vm, args) -> Double.valueOf(Math.cos(PyVM.toDouble(args.get(0)))));
        mathMod.put("tan", (PyNativeFunc) (vm, args) -> Double.valueOf(Math.tan(PyVM.toDouble(args.get(0)))));
        mathMod.put("asin", (PyNativeFunc) (vm, args) -> Double.valueOf(Math.asin(PyVM.toDouble(args.get(0)))));
        mathMod.put("acos", (PyNativeFunc) (vm, args) -> Double.valueOf(Math.acos(PyVM.toDouble(args.get(0)))));
        mathMod.put("atan", (PyNativeFunc) (vm, args) -> Double.valueOf(Math.atan(PyVM.toDouble(args.get(0)))));
        mathMod.put("atan2", (PyNativeFunc) (vm, args) -> Double.valueOf(Math.atan2(PyVM.toDouble(args.get(0)), PyVM.toDouble(args.get(1)))));
        mathMod.put("floor", (PyNativeFunc) (vm, args) -> Long.valueOf((long) Math.floor(PyVM.toDouble(args.get(0)))));
        mathMod.put("ceil", (PyNativeFunc) (vm, args) -> Long.valueOf((long) Math.ceil(PyVM.toDouble(args.get(0)))));
        mathMod.put("fabs", (PyNativeFunc) (vm, args) -> Double.valueOf(Math.abs(PyVM.toDouble(args.get(0)))));
        mathMod.put("pow", (PyNativeFunc) (vm, args) -> Double.valueOf(Math.pow(PyVM.toDouble(args.get(0)), PyVM.toDouble(args.get(1)))));
        mathMod.put("exp", (PyNativeFunc) (vm, args) -> Double.valueOf(Math.exp(PyVM.toDouble(args.get(0)))));
        mathMod.put("log", (PyNativeFunc) (vm, args) -> {
            double x = PyVM.toDouble(args.get(0));
            return args.size() > 1 ? Double.valueOf(Math.log(x) / Math.log(PyVM.toDouble(args.get(1)))) : Double.valueOf(Math.log(x));
        });
        mathMod.put("log10", (PyNativeFunc) (vm, args) -> Double.valueOf(Math.log10(PyVM.toDouble(args.get(0)))));
        mathMod.put("degrees", (PyNativeFunc) (vm, args) -> Double.valueOf(Math.toDegrees(PyVM.toDouble(args.get(0)))));
        mathMod.put("radians", (PyNativeFunc) (vm, args) -> Double.valueOf(Math.toRadians(PyVM.toDouble(args.get(0)))));
        modules.put("math", mathMod);

        // --- random ---
        java.util.Random rng = new java.util.Random();
        Map<String, Object> randMod = new HashMap<>();
        randMod.put("random", (PyNativeFunc) (vm, args) -> Double.valueOf(rng.nextDouble()));
        randMod.put("randint", (PyNativeFunc) (vm, args) -> {
            long a = PyVM.toLong(args.get(0));
            long b = PyVM.toLong(args.get(1));
            return Long.valueOf(a + (long) (rng.nextDouble() * (b - a + 1)));
        });
        randMod.put("uniform", (PyNativeFunc) (vm, args) -> {
            double a = PyVM.toDouble(args.get(0));
            double b = PyVM.toDouble(args.get(1));
            return Double.valueOf(a + rng.nextDouble() * (b - a));
        });
        randMod.put("choice", (PyNativeFunc) (vm, args) -> {
            if (args.get(0) instanceof List<?> list && !list.isEmpty()) {
                return list.get(rng.nextInt(list.size()));
            }
            throw new PyException("IndexError: cannot choose from an empty sequence");
        });
        randMod.put("seed", (PyNativeFunc) (vm, args) -> {
            rng.setSeed(PyVM.toLong(args.get(0)));
            return null;
        });
        modules.put("random", randMod);

        // --- os / uos ---
        Map<String, Object> osMod = new HashMap<>();
        osMod.put("listdir", (PyNativeFunc) (vm, args) -> new ArrayList<Object>(args.isEmpty() ? fs.list() : fs.list(PyVM.stringify(args.get(0)))));
        osMod.put("remove", (PyNativeFunc) (vm, args) -> { fs.delete(PyVM.stringify(args.get(0))); return null; });
        osMod.put("rm", osMod.get("remove"));
        osMod.put("mkdir", (PyNativeFunc) (vm, args) -> { fs.mkdir(PyVM.stringify(args.get(0))); return null; });
        osMod.put("rmdir", (PyNativeFunc) (vm, args) -> { fs.rmdir(PyVM.stringify(args.get(0))); return null; });
        osMod.put("getcwd", (PyNativeFunc) (vm, args) -> "/");
        modules.put("os", osMod);
        modules.put("uos", osMod);

        // --- sys ---
        Map<String, Object> sysMod = new HashMap<>();
        sysMod.put("version", "3.4.0; PyCraft MicroPython 0.2");
        sysMod.put("platform", "pycraft-paper-1.21.11");
        sysMod.put("modules", new ArrayList<Object>(modules.keySet().stream().sorted().toList()));
        modules.put("sys", sysMod);

        // --- gc ---
        Map<String, Object> gcMod = new HashMap<>();
        gcMod.put("collect", (PyNativeFunc) (vm, args) -> null);
        gcMod.put("mem_free", (PyNativeFunc) (vm, args) -> Long.valueOf(Runtime.getRuntime().freeMemory()));
        modules.put("gc", gcMod);

        // --- modem (wireless networking) ---
        Map<String, Object> modemMod = new HashMap<>();
        modemMod.put("open", (PyNativeFunc) (vm, args) -> {
            WirelessNetwork.INSTANCE.open(computer.getId(), (int) PyVM.toLong(args.get(0)));
            return null;
        });
        modemMod.put("close", (PyNativeFunc) (vm, args) -> {
            WirelessNetwork.INSTANCE.close(computer.getId(), (int) PyVM.toLong(args.get(0)));
            return null;
        });
        modemMod.put("is_open", (PyNativeFunc) (vm, args) ->
                WirelessNetwork.INSTANCE.isOpen(computer.getId(), (int) PyVM.toLong(args.get(0))));
        modemMod.put("transmit", (PyNativeFunc) (vm, args) -> {
            int ch = (int) PyVM.toLong(args.get(0));
            int reply = (int) PyVM.toLong(args.get(1));
            Object msg = args.get(2);
            WirelessNetwork.INSTANCE.transmit(computer.getId(), ch, reply, msg);
            return null;
        });
        modemMod.put("has_message", (PyNativeFunc) (vm, args) ->
                WirelessNetwork.INSTANCE.hasMessage(computer.getId()));
        modemMod.put("receive", (PyNativeFunc) (vm, args) ->
                WirelessNetwork.INSTANCE.receive(computer.getId()));
        modules.put("modem", modemMod);

        // --- turtle (only on Turtle rigs) ---
        if (computer.isTurtle()) {
            modules.put("turtle", createTurtleModule(computer, registry));
        }

        return modules;
    }

    private static Map<String, Object> createTurtleModule(ComputerInstance turtle, ItemRegistry registry) {
        Map<String, Object> t = new HashMap<>();

        t.put("forward", (PyNativeFunc) (vm, args) -> {
            if (!turtle.consumeFuel(1)) return Boolean.FALSE;
            BlockFace f = turtle.getFacing();
            boolean ok = turtle.moveRig(turtle.getBlockLocation().add(f.getModX(), 0, f.getModZ()), f, registry);
            if (!ok) { turtle.setFuelLevel(turtle.getFuelLevel() + 1); return Boolean.FALSE; }
            vm.requestSleepTicks(4);
            return Boolean.TRUE;
        });
        t.put("back", (PyNativeFunc) (vm, args) -> {
            if (!turtle.consumeFuel(1)) return Boolean.FALSE;
            BlockFace f = turtle.getFacing();
            BlockFace opp = f.getOppositeFace();
            boolean ok = turtle.moveRig(turtle.getBlockLocation().add(opp.getModX(), 0, opp.getModZ()), f, registry);
            if (!ok) { turtle.setFuelLevel(turtle.getFuelLevel() + 1); return Boolean.FALSE; }
            vm.requestSleepTicks(4);
            return Boolean.TRUE;
        });
        t.put("up", (PyNativeFunc) (vm, args) -> {
            if (!turtle.consumeFuel(1)) return Boolean.FALSE;
            boolean ok = turtle.moveRig(turtle.getBlockLocation().add(0, 1, 0), turtle.getFacing(), registry);
            if (!ok) { turtle.setFuelLevel(turtle.getFuelLevel() + 1); return Boolean.FALSE; }
            vm.requestSleepTicks(4);
            return Boolean.TRUE;
        });
        t.put("down", (PyNativeFunc) (vm, args) -> {
            if (!turtle.consumeFuel(1)) return Boolean.FALSE;
            boolean ok = turtle.moveRig(turtle.getBlockLocation().add(0, -1, 0), turtle.getFacing(), registry);
            if (!ok) { turtle.setFuelLevel(turtle.getFuelLevel() + 1); return Boolean.FALSE; }
            vm.requestSleepTicks(4);
            return Boolean.TRUE;
        });
        t.put("refuel", (PyNativeFunc) (vm, args) -> {
            if (!args.isEmpty()) {
                int slot = (int) PyVM.toLong(args.get(0)) - 1;
                if (slot < 0 || slot >= 16) return Boolean.FALSE;
                int maxCount = args.size() > 1 ? (int) PyVM.toLong(args.get(1)) : Integer.MAX_VALUE;
                return refuelSlot(turtle, slot, maxCount);
            }
            // No args: refuel from any slot containing fuel (1-16)
            boolean any = false;
            for (int i = 0; i < 16 && turtle.getFuelLevel() < FuelRegistry.MAX_FUEL; i++) {
                if (refuelSlot(turtle, i, Integer.MAX_VALUE)) {
                    any = true;
                }
            }
            return any;
        });
        t.put("get_fuel_level", (PyNativeFunc) (vm, args) -> Long.valueOf(turtle.getFuelLevel()));
        t.put("get_fuel_limit", (PyNativeFunc) (vm, args) -> Long.valueOf(FuelRegistry.MAX_FUEL));
        t.put("equip", (PyNativeFunc) (vm, args) -> {
            int slot = turtle.getSelectedSlot();
            var item = turtle.getInventory()[slot];
            if (item != null && !item.isEmpty() && !FuelRegistry.isTool(item.getType())) {
                return Boolean.FALSE;
            }
            var prev = turtle.getEquippedTool();
            turtle.setEquippedTool(item);
            turtle.getInventory()[slot] = prev;
            return Boolean.TRUE;
        });
        t.put("get_tool", (PyNativeFunc) (vm, args) -> {
            var tool = turtle.getEquippedTool();
            if (tool == null || tool.isEmpty()) return null;
            return tool.getType().getKey().toString();
        });
        t.put("turn_left", (PyNativeFunc) (vm, args) -> {
            turtle.moveRig(turtle.getBlockLocation(), rotateLeft(turtle.getFacing()), registry);
            vm.requestSleepTicks(4);
            return Boolean.TRUE;
        });
        t.put("turn_right", (PyNativeFunc) (vm, args) -> {
            turtle.moveRig(turtle.getBlockLocation(), rotateRight(turtle.getFacing()), registry);
            vm.requestSleepTicks(4);
            return Boolean.TRUE;
        });

        t.put("dig", (PyNativeFunc) (vm, args) -> digBlock(turtle, turtle.getFacing(), vm));
        t.put("dig_up", (PyNativeFunc) (vm, args) -> digBlock(turtle, BlockFace.UP, vm));
        t.put("dig_down", (PyNativeFunc) (vm, args) -> digBlock(turtle, BlockFace.DOWN, vm));

        t.put("place", (PyNativeFunc) (vm, args) -> placeBlock(turtle, turtle.getFacing(), args.isEmpty() ? turtle.getSelectedSlot() : (int) PyVM.toLong(args.get(0)) - 1, vm));
        t.put("place_up", (PyNativeFunc) (vm, args) -> placeBlock(turtle, BlockFace.UP, args.isEmpty() ? turtle.getSelectedSlot() : (int) PyVM.toLong(args.get(0)) - 1, vm));
        t.put("place_down", (PyNativeFunc) (vm, args) -> placeBlock(turtle, BlockFace.DOWN, args.isEmpty() ? turtle.getSelectedSlot() : (int) PyVM.toLong(args.get(0)) - 1, vm));

        t.put("detect", (PyNativeFunc) (vm, args) -> !turtle.getBlockLocation().getBlock().getRelative(turtle.getFacing()).getType().isAir());
        t.put("detect_up", (PyNativeFunc) (vm, args) -> !turtle.getBlockLocation().getBlock().getRelative(BlockFace.UP).getType().isAir());
        t.put("detect_down", (PyNativeFunc) (vm, args) -> !turtle.getBlockLocation().getBlock().getRelative(BlockFace.DOWN).getType().isAir());

        t.put("inspect", (PyNativeFunc) (vm, args) -> inspectBlock(turtle, turtle.getFacing()));
        t.put("inspect_up", (PyNativeFunc) (vm, args) -> inspectBlock(turtle, BlockFace.UP));
        t.put("inspect_down", (PyNativeFunc) (vm, args) -> inspectBlock(turtle, BlockFace.DOWN));
        t.put("get_block_data", (PyNativeFunc) (vm, args) -> {
            String side = args.isEmpty() ? "front" : PyVM.stringify(args.get(0));
            BlockFace face = resolveSide(turtle.getFacing(), side);
            Block b = turtle.getBlockLocation().getBlock().getRelative(face);
            Map<Object, Object> info = new java.util.LinkedHashMap<>();
            info.put("name", b.getType().getKey().toString());
            info.put("state", b.getBlockData().getAsString());
            info.put("solid", b.getType().isSolid());
            info.put("power", (long) b.getBlockPower());
            info.put("hardness", (double) b.getType().getHardness());
            info.put("x", (long) b.getX());
            info.put("y", (long) b.getY());
            info.put("z", (long) b.getZ());
            return info;
        });
        t.put("get_pos", (PyNativeFunc) (vm, args) -> {
            var loc = turtle.getBlockLocation();
            Map<Object, Object> pos = new java.util.LinkedHashMap<>();
            pos.put("x", (long) loc.getBlockX());
            pos.put("y", (long) loc.getBlockY());
            pos.put("z", (long) loc.getBlockZ());
            pos.put("facing", turtle.getFacing().name());
            return pos;
        });
        t.put("detect_entity", (PyNativeFunc) (vm, args) -> {
            String side = args.isEmpty() ? "front" : PyVM.stringify(args.get(0));
            return !findAdjacentEntities(turtle, side).isEmpty();
        });
        t.put("get_entities", (PyNativeFunc) (vm, args) -> {
            String side = args.isEmpty() ? "front" : PyVM.stringify(args.get(0));
            return findAdjacentEntities(turtle, side);
        });

        t.put("select", (PyNativeFunc) (vm, args) -> {
            int slot = (int) PyVM.toLong(args.get(0)) - 1;
            turtle.setSelectedSlot(slot);
            return Boolean.TRUE;
        });
        t.put("get_selected_slot", (PyNativeFunc) (vm, args) -> (long) (turtle.getSelectedSlot() + 1));
        t.put("get_inventory", (PyNativeFunc) (vm, args) -> {
            List<Object> items = new ArrayList<>();
            for (int i = 0; i < 16; i++) {
                var item = turtle.getInventory()[i];
                if (item != null && !item.isEmpty()) {
                    Map<Object, Object> entry = new java.util.LinkedHashMap<>();
                    entry.put("slot", (long) (i + 1));
                    entry.put("name", item.getType().getKey().toString());
                    entry.put("count", (long) item.getAmount());
                    items.add(entry);
                }
            }
            return items;
        });
        t.put("transfer_to", (PyNativeFunc) (vm, args) -> {
            int src = turtle.getSelectedSlot();
            int dst = (int) PyVM.toLong(args.get(0)) - 1;
            if (dst < 0 || dst >= 16 || src == dst) return Boolean.FALSE;
            var srcItem = turtle.getInventory()[src];
            if (srcItem == null || srcItem.isEmpty()) return Boolean.FALSE;
            int count = args.size() > 1 ? Math.min(srcItem.getAmount(), (int) PyVM.toLong(args.get(1))) : srcItem.getAmount();
            if (count <= 0) return Boolean.FALSE;
            var dstItem = turtle.getInventory()[dst];
            if (dstItem == null || dstItem.isEmpty()) {
                var moved = srcItem.clone();
                moved.setAmount(count);
                turtle.getInventory()[dst] = moved;
                srcItem.setAmount(srcItem.getAmount() - count);
                if (srcItem.getAmount() <= 0) turtle.getInventory()[src] = null;
                return Boolean.TRUE;
            }
            if (dstItem.isSimilar(srcItem)) {
                int space = dstItem.getMaxStackSize() - dstItem.getAmount();
                int move = Math.min(space, count);
                if (move <= 0) return Boolean.FALSE;
                dstItem.setAmount(dstItem.getAmount() + move);
                srcItem.setAmount(srcItem.getAmount() - move);
                if (srcItem.getAmount() <= 0) turtle.getInventory()[src] = null;
                return Boolean.TRUE;
            }
            return Boolean.FALSE;
        });
        t.put("suck", (PyNativeFunc) (vm, args) -> suckItems(turtle, turtle.getFacing(), args.isEmpty() ? 64 : (int) PyVM.toLong(args.get(0))));
        t.put("suck_up", (PyNativeFunc) (vm, args) -> suckItems(turtle, BlockFace.UP, args.isEmpty() ? 64 : (int) PyVM.toLong(args.get(0))));
        t.put("suck_down", (PyNativeFunc) (vm, args) -> suckItems(turtle, BlockFace.DOWN, args.isEmpty() ? 64 : (int) PyVM.toLong(args.get(0))));
        t.put("drop_up", (PyNativeFunc) (vm, args) -> dropItems(turtle, BlockFace.UP, args));
        t.put("drop_down", (PyNativeFunc) (vm, args) -> dropItems(turtle, BlockFace.DOWN, args));
        t.put("get_item_count", (PyNativeFunc) (vm, args) -> {
            int slot = args.isEmpty() ? turtle.getSelectedSlot() : (int) PyVM.toLong(args.get(0)) - 1;
            if (slot < 0 || slot >= 16) return 0L;
            var item = turtle.getInventory()[slot];
            return item == null ? 0L : (long) item.getAmount();
        });
        t.put("get_item_detail", (PyNativeFunc) (vm, args) -> {
            int slot = args.isEmpty() ? turtle.getSelectedSlot() : (int) PyVM.toLong(args.get(0)) - 1;
            if (slot < 0 || slot >= 16) return null;
            var item = turtle.getInventory()[slot];
            if (item == null || item.isEmpty()) return null;
            Map<Object, Object> detail = new java.util.LinkedHashMap<>();
            detail.put("name", item.getType().getKey().toString());
            detail.put("count", (long) item.getAmount());
            return detail;
        });
        t.put("drop", (PyNativeFunc) (vm, args) -> {
            int slot = turtle.getSelectedSlot();
            var item = turtle.getInventory()[slot];
            if (item == null || item.isEmpty()) return Boolean.FALSE;
            int count = args.isEmpty() ? item.getAmount() : Math.min(item.getAmount(), (int) PyVM.toLong(args.get(0)));
            var dropStack = item.clone();
            dropStack.setAmount(count);
            item.setAmount(item.getAmount() - count);
            if (item.getAmount() <= 0) turtle.getInventory()[slot] = null;
            var dropLoc = turtle.getBlockLocation().getBlock().getRelative(turtle.getFacing()).getLocation().add(0.5, 0.5, 0.5);
            dropLoc.getWorld().dropItemNaturally(dropLoc, dropStack);
            return Boolean.TRUE;
        });

        return t;
    }

    private static boolean refuelSlot(ComputerInstance turtle, int slot, int maxCount) {
        var item = turtle.getInventory()[slot];
        if (item == null || item.isEmpty()) return false;
        int fuelPer = FuelRegistry.getFuelValue(item.getType());
        if (fuelPer <= 0) return false;
        int limit = Math.min(item.getAmount(), maxCount);
        if (limit <= 0) return false;
        boolean isLava = item.getType() == org.bukkit.Material.LAVA_BUCKET;
        int consumed = 0;
        for (int i = 0; i < limit && turtle.getFuelLevel() < FuelRegistry.MAX_FUEL; i++) {
            turtle.setFuelLevel(turtle.getFuelLevel() + fuelPer);
            consumed++;
        }
        if (consumed == 0) return false;
        item.setAmount(item.getAmount() - consumed);
        if (item.getAmount() <= 0) {
            turtle.getInventory()[slot] = isLava ? org.bukkit.inventory.ItemStack.of(org.bukkit.Material.BUCKET, consumed) : null;
        } else if (isLava) {
            turtle.addToInventory(org.bukkit.inventory.ItemStack.of(org.bukkit.Material.BUCKET, consumed));
        }
        return true;
    }

    private static boolean digBlock(ComputerInstance turtle, BlockFace dir, PyVM vm) {
        Block target = turtle.getBlockLocation().getBlock().getRelative(dir);
        if (target.getType().isAir() || target.getType() == org.bukkit.Material.BEDROCK || target.getType() == org.bukkit.Material.BARRIER) {
            return false;
        }
        var tool = turtle.getEquippedTool();
        // Enforce vanilla tool-tier mining: if block requires a tool, the equipped tool must be able to harvest it
        var drops = (tool != null) ? target.getDrops(tool) : target.getDrops(org.bukkit.inventory.ItemStack.of(org.bukkit.Material.AIR));
        if (drops.isEmpty() && target.getType().getHardness() > 0.6f) {
            // Tool tier too low (or no tool equipped) for this block
            return false;
        }
        for (var drop : drops) {
            turtle.addToInventory(drop);
        }
        // Apply 1 point of durability wear to the equipped tool
        if (tool != null && tool.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable dmg) {
            int maxDur = tool.getType().getMaxDurability();
            if (maxDur > 0) {
                int next = dmg.getDamage() + 1;
                if (next >= maxDur) {
                    turtle.setEquippedTool(null);
                    target.getWorld().playSound(target.getLocation(), org.bukkit.Sound.ENTITY_ITEM_BREAK, 1.0f, 1.0f);
                } else {
                    dmg.setDamage(next);
                    tool.setItemMeta(dmg);
                    turtle.setEquippedTool(tool);
                }
            }
        }
        target.getWorld().playSound(target.getLocation(), target.getBlockData().getSoundGroup().getBreakSound(), 1.0f, 1.0f);
        target.setType(org.bukkit.Material.AIR, true);
        vm.requestSleepTicks(4);
        return true;
    }

    private static boolean placeBlock(ComputerInstance turtle, BlockFace dir, int slot, PyVM vm) {
        if (slot < 0 || slot >= 16) return false;
        Block target = turtle.getBlockLocation().getBlock().getRelative(dir);
        if (!target.getType().isAir()) return false;
        var item = turtle.getInventory()[slot];
        if (item == null || item.isEmpty() || !item.getType().isBlock()) return false;
        target.setType(item.getType(), true);
        item.setAmount(item.getAmount() - 1);
        if (item.getAmount() <= 0) turtle.getInventory()[slot] = null;
        target.getWorld().playSound(target.getLocation(), target.getBlockData().getSoundGroup().getPlaceSound(), 1.0f, 1.0f);
        vm.requestSleepTicks(4);
        return true;
    }

    private static boolean dropItems(ComputerInstance turtle, BlockFace dir, List<Object> args) {
        int slot = turtle.getSelectedSlot();
        var item = turtle.getInventory()[slot];
        if (item == null || item.isEmpty()) return false;
        int count = args.isEmpty() ? item.getAmount() : Math.min(item.getAmount(), (int) PyVM.toLong(args.get(0)));
        if (count <= 0) return false;
        var dropStack = item.clone();
        dropStack.setAmount(count);
        item.setAmount(item.getAmount() - count);
        if (item.getAmount() <= 0) turtle.getInventory()[slot] = null;
        var dropLoc = turtle.getBlockLocation().getBlock().getRelative(dir).getLocation().add(0.5, 0.5, 0.5);
        dropLoc.getWorld().dropItemNaturally(dropLoc, dropStack);
        return true;
    }

    private static boolean suckItems(ComputerInstance turtle, BlockFace dir, int maxCount) {
        Block target = turtle.getBlockLocation().getBlock().getRelative(dir);
        // 1. Try pulling from an adjacent container (chest, barrel, hopper, etc.)
        if (target.getState() instanceof org.bukkit.block.Container container) {
            var inv = container.getInventory();
            for (int i = 0; i < inv.getSize(); i++) {
                var stack = inv.getItem(i);
                if (stack != null && !stack.isEmpty()) {
                    int take = Math.min(stack.getAmount(), maxCount);
                    var copy = stack.clone();
                    copy.setAmount(take);
                    if (turtle.addToInventory(copy)) {
                        stack.setAmount(stack.getAmount() - take);
                        inv.setItem(i, stack.getAmount() > 0 ? stack : null);
                        return true;
                    }
                }
            }
        }
        // 2. Otherwise pick up dropped Item entities in the adjacent block
        var center = target.getLocation().add(0.5, 0.5, 0.5);
        for (var entity : center.getWorld().getNearbyEntities(center, 0.8, 0.8, 0.8)) {
            if (entity instanceof org.bukkit.entity.Item itemEntity) {
                var stack = itemEntity.getItemStack();
                if (turtle.addToInventory(stack.clone())) {
                    itemEntity.remove();
                    return true;
                }
            }
        }
        return false;
    }

    private static List<Object> findAdjacentEntities(ComputerInstance turtle, String side) {
        List<Object> out = new ArrayList<>();
        org.bukkit.Location center;
        double radius;
        if ("all".equalsIgnoreCase(side)) {
            center = turtle.getBlockLocation().add(0.5, 0.5, 0.5);
            radius = 1.6;
        } else {
            BlockFace face = resolveSide(turtle.getFacing(), side);
            center = turtle.getBlockLocation().getBlock().getRelative(face).getLocation().add(0.5, 0.5, 0.5);
            radius = 0.75;
        }
        for (var e : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
            if (e instanceof org.bukkit.entity.Display || e instanceof org.bukkit.entity.Interaction) continue;
            Map<Object, Object> info = new java.util.LinkedHashMap<>();
            info.put("type", e.getType().getKey().toString());
            info.put("name", e.getName());
            info.put("x", e.getLocation().getX());
            info.put("y", e.getLocation().getY());
            info.put("z", e.getLocation().getZ());
            out.add(info);
        }
        return out;
    }

    private static Object inspectBlock(ComputerInstance turtle, BlockFace dir) {
        Block target = turtle.getBlockLocation().getBlock().getRelative(dir);
        if (target.getType().isAir()) return null;
        return target.getType().getKey().toString();
    }

    /**
     * Creates a Python file handle dict for open(path, mode) backed by VirtualFS.
     */
    public static PyNativeFunc createOpenFunc(VirtualFS fs) {
        return (vm, args) -> {
            String path = PyVM.stringify(args.get(0));
            String mode = args.size() > 1 ? PyVM.stringify(args.get(1)) : "r";
            final StringBuilder buffer = new StringBuilder();
            final boolean[] closed = {false};

            if (mode.contains("r") || mode.contains("a")) {
                if (fs.exists(path)) {
                    buffer.append(fs.read(path));
                } else if (mode.startsWith("r")) {
                    throw new PyException("FileNotFoundError: " + path);
                }
            } else if (mode.contains("w")) {
                fs.write(path, "");
            }

            Map<String, Object> handle = new HashMap<>();
            handle.put("name", path);
            handle.put("mode", mode);
            handle.put("read", (PyNativeFunc) (v, a) -> {
                if (closed[0]) throw new PyException("ValueError: I/O operation on closed file");
                return fs.exists(path) ? fs.read(path) : "";
            });
            handle.put("readlines", (PyNativeFunc) (v, a) -> {
                if (closed[0]) throw new PyException("ValueError: I/O operation on closed file");
                String content = fs.exists(path) ? fs.read(path) : "";
                List<Object> lines = new ArrayList<>();
                if (!content.isEmpty()) {
                    for (String l : content.split("\n", -1)) lines.add(l + "\n");
                }
                return lines;
            });
            handle.put("write", (PyNativeFunc) (v, a) -> {
                if (closed[0]) throw new PyException("ValueError: I/O operation on closed file");
                if (!mode.contains("w") && !mode.contains("a") && !mode.contains("+")) {
                    throw new PyException("OSError: file not open for writing");
                }
                String text = PyVM.stringify(a.get(0));
                buffer.append(text);
                fs.write(path, buffer.toString());
                return Long.valueOf(text.length());
            });
            handle.put("close", (PyNativeFunc) (v, a) -> {
                closed[0] = true;
                return null;
            });
            return handle;
        };
    }

    public static BlockFace resolveSide(BlockFace facing, String side) {
        return switch (side.toLowerCase()) {
            case "top", "up" -> BlockFace.UP;
            case "bottom", "down" -> BlockFace.DOWN;
            case "front" -> facing;
            case "back" -> facing.getOppositeFace();
            case "left" -> rotateLeft(facing);
            case "right" -> rotateRight(facing);
            case "north" -> BlockFace.NORTH;
            case "south" -> BlockFace.SOUTH;
            case "east" -> BlockFace.EAST;
            case "west" -> BlockFace.WEST;
            default -> throw new PyException("ValueError: unknown side '" + side + "'");
        };
    }

    private static BlockFace rotateLeft(BlockFace f) {
        return switch (f) {
            case NORTH -> BlockFace.WEST;
            case WEST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.EAST;
            case EAST -> BlockFace.NORTH;
            default -> BlockFace.WEST;
        };
    }

    private static BlockFace rotateRight(BlockFace f) {
        return switch (f) {
            case NORTH -> BlockFace.EAST;
            case EAST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.WEST;
            case WEST -> BlockFace.NORTH;
            default -> BlockFace.EAST;
        };
    }
}
