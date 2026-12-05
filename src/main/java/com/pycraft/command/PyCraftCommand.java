package com.pycraft.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.pycraft.PyCraftPlugin;
import com.pycraft.computer.ComputerInstance;
import com.pycraft.computer.ComputerManager;
import com.pycraft.registry.ItemRegistry;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;

public final class PyCraftCommand {

    private PyCraftCommand() {}

    public static void register(Commands commands, PyCraftPlugin plugin, ItemRegistry registry, ComputerManager manager) {
        commands.register(
                Commands.literal("pycraft")
                        .requires(src -> src.getSender().hasPermission("pycraft.admin") || src.getSender().isOp())
                        .then(Commands.literal("give")
                                .executes(ctx -> {
                                    if (!(ctx.getSource().getSender() instanceof Player player)) {
                                        ctx.getSource().getSender().sendMessage("Player only.");
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    player.getInventory().addItem(registry.createComputerItem(1));
                                    player.sendMessage(Component.text("Given 1x PyCraft Computer.", NamedTextColor.AQUA));
                                    return Command.SINGLE_SUCCESS;
                                })
                                .then(Commands.literal("disk")
                                        .executes(ctx -> {
                                            if (!(ctx.getSource().getSender() instanceof Player player)) {
                                                ctx.getSource().getSender().sendMessage("Player only.");
                                                return Command.SINGLE_SUCCESS;
                                            }
                                            player.getInventory().addItem(registry.createFloppyDiskItem(1));
                                            player.sendMessage(Component.text("Given 1x PyCraft Floppy Disk.", NamedTextColor.BLUE));
                                            return Command.SINGLE_SUCCESS;
                                        }))
                                .then(Commands.literal("turtle")
                                        .executes(ctx -> {
                                            if (!(ctx.getSource().getSender() instanceof Player player)) {
                                                ctx.getSource().getSender().sendMessage("Player only.");
                                                return Command.SINGLE_SUCCESS;
                                            }
                                            player.getInventory().addItem(registry.createTurtleItem(1));
                                            player.sendMessage(Component.text("Given 1x PyCraft Turtle.", NamedTextColor.GOLD));
                                            return Command.SINGLE_SUCCESS;
                                        })
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                                                .executes(ctx -> {
                                                    if (!(ctx.getSource().getSender() instanceof Player player)) {
                                                        ctx.getSource().getSender().sendMessage("Player only.");
                                                        return Command.SINGLE_SUCCESS;
                                                    }
                                                    int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                                    player.getInventory().addItem(registry.createTurtleItem(amount));
                                                    player.sendMessage(Component.text("Given " + amount + "x PyCraft Turtle.", NamedTextColor.GOLD));
                                                    return Command.SINGLE_SUCCESS;
                                                })))
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                                        .executes(ctx -> {
                                            if (!(ctx.getSource().getSender() instanceof Player player)) {
                                                ctx.getSource().getSender().sendMessage("Player only.");
                                                return Command.SINGLE_SUCCESS;
                                            }
                                            int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                            player.getInventory().addItem(registry.createComputerItem(amount));
                                            player.sendMessage(Component.text("Given " + amount + "x PyCraft Computer.", NamedTextColor.AQUA));
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(Commands.literal("list")
                                .executes(ctx -> {
                                    ctx.getSource().getSender().sendMessage(
                                            Component.text("Active PyCraft Computers (" + manager.getCount() + "):", NamedTextColor.AQUA)
                                    );
                                    for (ComputerInstance c : manager.getAll()) {
                                        Location loc = c.getBlockLocation();
                                        ctx.getSource().getSender().sendMessage(
                                                Component.text(" - #" + c.getId() + " @ " + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ()
                                                        + " [" + (c.isPowered() ? "ON" : "OFF") + "]", NamedTextColor.GRAY)
                                        );
                                    }
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(Commands.literal("selftest")
                                .executes(ctx -> {
                                    if (!(ctx.getSource().getSender() instanceof Player player)) {
                                        ctx.getSource().getSender().sendMessage("Player only.");
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    com.pycraft.computer.SelfTestRunner.run(player, plugin, registry, manager);
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(Commands.literal("reload")
                                .executes(ctx -> {
                                    plugin.reloadConfig();
                                    manager.refreshAllVisuals();
                                    ctx.getSource().getSender().sendMessage(
                                            Component.text("PyCraft reloaded (" + manager.getCount() + " computers refreshed).", NamedTextColor.GREEN)
                                    );
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .build(),
                "PyCraft administration commands"
        );
    }
}
