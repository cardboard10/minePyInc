package com.pycraft.registry;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.plugin.Plugin;

/**
 * Survival crafting recipes for PyCraft Computer and PyCraft Turtle.
 */
public final class RecipeRegistry {

    private RecipeRegistry() {}

    public static void register(Plugin plugin, ItemRegistry items) {
        // Computer: 7 Stone + 1 Redstone + 1 Glass Pane
        NamespacedKey compKey = new NamespacedKey(plugin, "computer_recipe");
        Bukkit.removeRecipe(compKey);
        ShapedRecipe comp = new ShapedRecipe(compKey, items.createComputerItem(1));
        comp.shape("SSS", "SRS", "SGS");
        comp.setIngredient('S', Material.STONE);
        comp.setIngredient('R', Material.REDSTONE);
        comp.setIngredient('G', Material.GLASS_PANE);
        Bukkit.addRecipe(comp);

        // Turtle: 7 Iron Ingot + 1 Redstone + 1 Chest
        NamespacedKey turtleKey = new NamespacedKey(plugin, "turtle_recipe");
        Bukkit.removeRecipe(turtleKey);
        ShapedRecipe turtle = new ShapedRecipe(turtleKey, items.createTurtleItem(1));
        turtle.shape("III", "IRI", "ICI");
        turtle.setIngredient('I', Material.IRON_INGOT);
        turtle.setIngredient('R', Material.REDSTONE);
        turtle.setIngredient('C', Material.CHEST);
        Bukkit.addRecipe(turtle);

        // Floppy Disk: Paper + Redstone + Iron Nugget
        NamespacedKey diskKey = new NamespacedKey(plugin, "floppy_disk_recipe");
        Bukkit.removeRecipe(diskKey);
        org.bukkit.inventory.ShapelessRecipe disk = new org.bukkit.inventory.ShapelessRecipe(diskKey, items.createFloppyDiskItem(1));
        disk.addIngredient(Material.PAPER);
        disk.addIngredient(Material.REDSTONE);
        disk.addIngredient(Material.IRON_NUGGET);
        Bukkit.addRecipe(disk);
    }
}
