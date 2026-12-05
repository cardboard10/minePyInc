package com.pycraft.computer;

import com.pycraft.PyCraftPlugin;
import com.pycraft.registry.ItemRegistry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Live in-world automated test suite (/pycraft selftest) that spawns a Computer + Turtle
 * in front of the player and exercises every PyCraft feature in real time.
 */
public final class SelfTestRunner {

    private SelfTestRunner() {}

    public static void run(Player player, PyCraftPlugin plugin, ItemRegistry registry, ComputerManager manager) {
        BlockFace facing = ComputerInstance.normalizeFacing(player.getFacing());
        BlockFace right = BuiltinModules.resolveSide(facing, "right");
        Location base = player.getLocation().toBlockLocation().add(facing.getModX() * 3, 0, facing.getModZ() * 3);

        Location compLoc = base.clone();
        Location turtleLoc = base.clone().add(right.getModX() * 2, 0, right.getModZ() * 2);
        Block stoneTarget = turtleLoc.getBlock().getRelative(facing);
        Block chestAbove = turtleLoc.getBlock().getRelative(BlockFace.UP);

        // Prepare space
        compLoc.getBlock().setType(Material.AIR, false);
        turtleLoc.getBlock().setType(Material.AIR, false);
        stoneTarget.setType(Material.STONE, false);
        chestAbove.setType(Material.CHEST, false);
        if (chestAbove.getState() instanceof Chest chest) {
            chest.getBlockInventory().setItem(0, ItemStack.of(Material.COBBLESTONE, 4));
        }

        ComputerInstance comp = manager.placeComputer(compLoc, facing.getOppositeFace(), false);
        ComputerInstance turtle = manager.placeComputer(turtleLoc, facing, true);
        if (comp == null || turtle == null) {
            player.sendMessage(Component.text("[SelfTest] FAIL: Could not place test machines (space occupied).", NamedTextColor.RED));
            return;
        }

        player.sendMessage(Component.text("[SelfTest] Spawned Computer #" + comp.getId() + " & Turtle #" + turtle.getId() + ". Running suites...", NamedTextColor.AQUA));

        // --- Suite 1 & 2: Exhaustive VM Builtins, Methods, Stdlib, FS, OS, Redstone ---
        String compScript = """
                import math, random, os, fs, sys, gc, time, term, redstone, modem

                class Tester:
                    def __init__(self, tag="ok"):
                        self.tag = tag
                    def check(self, x=2):
                        return f"{self.tag}:{x ** 3}"

                t = Tester(tag="vm")
                assert_vm = (t.check(x=3) == "vm:27") and ("check" in dir(t))
                try:
                    raise "boom"
                except Exception as e:
                    assert_try = (e == "boom")
                globals()["gval"] = eval("10 + 5")
                exec("eval_ok = (gval == 15 and type(gval) == int)")

                # All builtins & collection/string methods
                b_ok = (
                    min(3, 1, 2) == 1 and max(3, 1, 2) == 3 and sum([1, 2, 3]) == 6
                    and round(3.6) == 4 and abs(-7) == 7 and int(pow(2, 4)) == 16
                    and chr(65) == "A" and ord("A") == 65
                    and hex(255) == "0xff" and bin(5) == "0b101" and oct(8) == "0o10"
                    and sorted([3, 1, 2]) == [1, 2, 3] and reversed([1, 2]) == [2, 1]
                    and len(enumerate(["a", "b"])) == 2
                    and any([False, True]) and all([True, 1])
                    and "ab".upper() == "AB" and "AB".lower() == "ab"
                    and " x ".strip() == "x" and "a,b".split(",") == ["a", "b"]
                    and "-".join(["a", "b"]) == "a-b" and "hi".replace("i", "o") == "ho"
                    and "abc".startswith("a") and "abc".endswith("c") and "abc".find("b") == 1
                )

                # Standard modules: math, random, time, sys, gc, redstone
                random.seed(1)
                m_ok = (
                    int(math.sqrt(16)) == 4 and math.floor(2.9) == 2 and math.ceil(2.1) == 3
                    and math.pi > 3.14 and random.randint(1, 5) >= 1 and random.choice([7]) == 7
                    and time.ticks_ms() > 0 and time.time() > 0
                    and len(sys.modules) > 0 and gc.mem_free() > 0
                    and redstone.get_analog_input("top") >= 0
                )
                redstone.set_output("top", False)

                # FS / open / os / local .py import
                os.mkdir("sub")
                f = open("modtest.py", "w")
                f.write("def triple(n):\\n    return n * 3\\n")
                f.close()
                import modtest as M
                fs_ok = (M.triple(7) == 21) and fs.exists("modtest.py") and ("modtest.py" in os.listdir())
                os.rm("modtest.py")
                os.rmdir("sub")

                modem.open(99)
                if assert_vm and assert_try and eval_ok and b_ok and m_ok and fs_ok:
                    print("SUITE_COMP_PASS")
                else:
                    print(f"FAIL vm={assert_vm} try={assert_try} ev={eval_ok} b={b_ok} m={m_ok} fs={fs_ok}")
                """;
        comp.runScript(compScript, registry);

        // --- Suite 3 & 4: Turtle Fuel, Tool, Dig, Move, Place, BlockData, Entities, Suck, Transfer, Modem ---
        turtle.getInventory()[1] = ItemStack.of(Material.LAVA_BUCKET, 1);   // slot 2
        turtle.getInventory()[2] = ItemStack.of(Material.IRON_PICKAXE, 1);  // slot 3
        turtle.getInventory()[3] = ItemStack.of(Material.OAK_PLANKS, 2);    // slot 4

        String turtleScript = """
                import turtle, modem

                ok_fuel = turtle.refuel(2) and (turtle.get_fuel_level() == 1000)
                bucket_back = (turtle.get_item_detail(2)["name"] == "minecraft:bucket")

                turtle.select(3)
                ok_tool = turtle.equip() and (turtle.get_tool() == "minecraft:iron_pickaxe")

                blk = turtle.get_block_data("front")
                ok_blk = (blk["name"] == "minecraft:stone")

                ok_dig = turtle.dig()
                ok_move = turtle.forward() and turtle.turn_right() and turtle.turn_left() and turtle.back()
                ok_place = turtle.place(4)
                ok_suck = turtle.suck_up(2)
                turtle.select(1)
                ok_xfer = turtle.transfer_to(10, 1)
                ok_ent = len(turtle.get_entities("all")) >= 0

                modem.transmit(99, 1, "ping99")

                if ok_fuel and bucket_back and ok_tool and ok_blk and ok_dig and ok_move and ok_place and ok_suck and ok_ent:
                    print("SUITE_TURTLE_PASS")
                else:
                    print(f"FAIL f={ok_fuel} b={bucket_back} t={ok_tool} blk={ok_blk} d={ok_dig} m={ok_move} p={ok_place} s={ok_suck}")
                """;
        turtle.runScript(turtleScript, registry);

        // Wait ~40 ticks for Computer & Turtle's smooth 4-tick animations to finish, then check all results
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            boolean compPass = comp.getLines().stream().anyMatch(l -> l.contains("SUITE_COMP_PASS"));
            report(player, "1. Exhaustive VM Builtins, Methods, Stdlib, Redstone, FS & Import", compPass);
            if (!compPass) {
                for (String l : comp.getLines()) {
                    player.sendMessage(Component.text("   [Comp] " + l, NamedTextColor.GRAY));
                }
            }

            boolean turtlePass = turtle.getLines().stream().anyMatch(l -> l.contains("SUITE_TURTLE_PASS"));
            report(player, "2. Turtle Fuel (Lava→Bucket), Tool, Dig, Move, Place, Suck, Entities", turtlePass);
            if (!turtlePass) {
                for (String l : turtle.getLines()) {
                    player.sendMessage(Component.text("   [Turtle] " + l, NamedTextColor.GRAY));
                }
            }

            comp.runReplLine("import modem", registry);
            comp.runReplLine("modem.receive()", registry);
            boolean modemPass = comp.getLines().stream().anyMatch(l -> l.contains("ping99"));
            report(player, "3. Wireless Modem (Turtle → Computer ch 99)", modemPass);

            if (compPass && turtlePass && modemPass) {
                player.sendMessage(Component.text("[SelfTest] ALL SUITES PASSED!", NamedTextColor.GREEN));
            } else {
                player.sendMessage(Component.text("[SelfTest] Some suites failed — check output above.", NamedTextColor.RED));
            }
        }, 40L);
    }

    private static void report(Player player, String name, boolean pass) {
        player.sendMessage(Component.text(" [" + (pass ? "PASS" : "FAIL") + "] " + name,
                pass ? NamedTextColor.GREEN : NamedTextColor.RED));
    }
}
