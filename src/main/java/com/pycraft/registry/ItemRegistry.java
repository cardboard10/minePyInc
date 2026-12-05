package com.pycraft.registry;

import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class ItemRegistry {

    public static final String COMPUTER_ID = "computer";
    public static final String TURTLE_ID = "turtle";
    public static final String FLOPPY_ID = "floppy_disk";

    private final NamespacedKey itemIdKey;
    private final NamespacedKey computerIdKey;
    private final NamespacedKey fuelKey;
    private final NamespacedKey diskIdKey;

    public ItemRegistry(Plugin plugin) {
        this.itemIdKey = new NamespacedKey(plugin, "item_id");
        this.computerIdKey = new NamespacedKey(plugin, "computer_id");
        this.fuelKey = new NamespacedKey(plugin, "turtle_fuel");
        this.diskIdKey = new NamespacedKey(plugin, "disk_id");
    }

    public ItemStack createComputerItem(int amount) {
        return createComputerItem(amount, null);
    }

    public ItemStack createComputerItem(int amount, Integer existingId) {
        ItemStack stack = ItemStack.of(Material.PAPER, Math.max(1, amount));
        stack.setData(DataComponentTypes.ITEM_MODEL, Key.key("pycraft", "computer"));

        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text("PyCraft Computer", NamedTextColor.AQUA)
                .decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("MicroPython Programmable Terminal", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
        if (existingId != null) {
            lore.add(Component.text("ID: #" + existingId + " (Filesystem Preserved)", NamedTextColor.GREEN)
                    .decoration(TextDecoration.ITALIC, false));
            meta.getPersistentDataContainer().set(computerIdKey, PersistentDataType.INTEGER, existingId);
        }
        lore.add(Component.text("Right-click a block to place.", NamedTextColor.DARK_GRAY)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(itemIdKey, PersistentDataType.STRING, COMPUTER_ID);
        stack.setItemMeta(meta);
        return stack;
    }

    public ItemStack createTurtleItem(int amount) {
        return createTurtleItem(amount, null, null);
    }

    public ItemStack createTurtleItem(int amount, Integer existingId, Integer fuel) {
        ItemStack stack = ItemStack.of(Material.PAPER, Math.max(1, amount));
        stack.setData(DataComponentTypes.ITEM_MODEL, Key.key("pycraft", "turtle"));

        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text("PyCraft Turtle", NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("Programmable MicroPython Robot", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
        if (existingId != null) {
            lore.add(Component.text("ID: #" + existingId + " (Filesystem Preserved)", NamedTextColor.GREEN)
                    .decoration(TextDecoration.ITALIC, false));
            meta.getPersistentDataContainer().set(computerIdKey, PersistentDataType.INTEGER, existingId);
        }
        if (fuel != null && fuel > 0) {
            lore.add(Component.text("Fuel: " + fuel, NamedTextColor.YELLOW)
                    .decoration(TextDecoration.ITALIC, false));
            meta.getPersistentDataContainer().set(fuelKey, PersistentDataType.INTEGER, fuel);
        }
        lore.add(Component.text("Right-click a block to deploy.", NamedTextColor.DARK_GRAY)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(itemIdKey, PersistentDataType.STRING, TURTLE_ID);
        stack.setItemMeta(meta);
        return stack;
    }

    public ItemStack createFloppyDiskItem(int amount) {
        ItemStack stack = ItemStack.of(Material.PAPER, Math.max(1, amount));
        stack.setData(DataComponentTypes.ITEM_MODEL, Key.key("pycraft", "floppy_disk"));

        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text("PyCraft Floppy Disk", NamedTextColor.BLUE)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("Portable Multi-File Storage", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false),
                Component.text("Right-click a Computer/Turtle to transfer files.", NamedTextColor.DARK_GRAY)
                        .decoration(TextDecoration.ITALIC, false)
        ));
        meta.getPersistentDataContainer().set(itemIdKey, PersistentDataType.STRING, FLOPPY_ID);
        stack.setItemMeta(meta);
        return stack;
    }

    public String getOrAssignDiskId(ItemStack stack) {
        ItemMeta meta = stack.getItemMeta();
        String existing = meta.getPersistentDataContainer().get(diskIdKey, PersistentDataType.STRING);
        if (existing != null && !existing.isBlank()) {
            return existing;
        }
        String fresh = UUID.randomUUID().toString().substring(0, 8);
        meta.getPersistentDataContainer().set(diskIdKey, PersistentDataType.STRING, fresh);
        stack.setItemMeta(meta);
        return fresh;
    }

    public void setDiskLabel(ItemStack stack, String label) {
        if (label == null || label.isBlank()) return;
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text("Floppy: " + label.trim(), NamedTextColor.BLUE)
                .decoration(TextDecoration.ITALIC, false));
        stack.setItemMeta(meta);
    }

    public Integer getComputerId(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) return null;
        return stack.getItemMeta().getPersistentDataContainer().get(computerIdKey, PersistentDataType.INTEGER);
    }

    public int getStoredFuel(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) return 0;
        Integer f = stack.getItemMeta().getPersistentDataContainer().get(fuelKey, PersistentDataType.INTEGER);
        return f != null ? f : 0;
    }

    public ItemStack createComputerDisplayModel(boolean powered, boolean isTurtle) {
        ItemStack stack = ItemStack.of(Material.PAPER, 1);
        String modelName = isTurtle ? "turtle" : (powered ? "computer_on" : "computer");
        stack.setData(DataComponentTypes.ITEM_MODEL, Key.key("pycraft", modelName));
        return stack;
    }

    public ItemStack createComputerDisplayModel(boolean powered) {
        return createComputerDisplayModel(powered, false);
    }

    public String getItemId(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasItemMeta()) {
            return null;
        }
        return stack.getItemMeta().getPersistentDataContainer().get(itemIdKey, PersistentDataType.STRING);
    }

    public boolean isComputerItem(ItemStack stack) {
        return COMPUTER_ID.equals(getItemId(stack));
    }

    public boolean isTurtleItem(ItemStack stack) {
        return TURTLE_ID.equals(getItemId(stack));
    }

    public boolean isFloppyDiskItem(ItemStack stack) {
        return FLOPPY_ID.equals(getItemId(stack));
    }
}
