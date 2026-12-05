package com.pycraft.computer;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/**
 * 2-row (18-slot) Turtle Inventory GUI:
 * Slots 0-15: Turtle's 16 internal slots
 * Slot 16: Fuel info indicator (non-takeable)
 * Slot 17: Equipped Tool slot (drop any pickaxe/axe/shovel/hoe/shears/sword here!)
 */
public final class TurtleInventoryGUI implements InventoryHolder {

    private final ComputerInstance turtle;
    private final Inventory inv;

    public TurtleInventoryGUI(ComputerInstance turtle) {
        this.turtle = turtle;
        this.inv = Bukkit.createInventory(this, 18,
                Component.text("Turtle #" + turtle.getId() + " [Fuel: " + turtle.getFuelLevel() + "]", NamedTextColor.GOLD));
        for (int i = 0; i < 16; i++) {
            inv.setItem(i, turtle.getInventory()[i]);
        }
        ItemStack fuelInfo = ItemStack.of(Material.COAL);
        ItemMeta meta = fuelInfo.getItemMeta();
        meta.displayName(Component.text("Fuel: " + turtle.getFuelLevel() + " / " + FuelRegistry.MAX_FUEL, NamedTextColor.YELLOW));
        meta.lore(List.of(
                Component.text("Put fuel in slots 1-16 and run", NamedTextColor.GRAY),
                Component.text("turtle.refuel() to burn it.", NamedTextColor.GRAY),
                Component.text("Slot 18 (right) = Equipped Tool", NamedTextColor.AQUA)
        ));
        fuelInfo.setItemMeta(meta);
        inv.setItem(16, fuelInfo);
        inv.setItem(17, turtle.getEquippedTool());
    }

    public void syncBack() {
        for (int i = 0; i < 16; i++) {
            turtle.getInventory()[i] = inv.getItem(i);
        }
        ItemStack tool = inv.getItem(17);
        if (tool != null && !tool.isEmpty() && FuelRegistry.isTool(tool.getType())) {
            turtle.setEquippedTool(tool);
        } else {
            turtle.setEquippedTool(null);
            if (tool != null && !tool.isEmpty()) {
                turtle.addToInventory(tool);
            }
        }
    }

    public ComputerInstance getTurtle() {
        return turtle;
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }

    public static void open(Player player, ComputerInstance turtle) {
        TurtleInventoryGUI gui = new TurtleInventoryGUI(turtle);
        player.openInventory(gui.getInventory());
    }
}
