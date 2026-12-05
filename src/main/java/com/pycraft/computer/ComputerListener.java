package com.pycraft.computer;

import com.pycraft.PyCraftPlugin;
import com.pycraft.registry.ItemRegistry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public final class ComputerListener implements Listener {

    private final PyCraftPlugin plugin;
    private final ItemRegistry itemRegistry;
    private final ComputerManager computerManager;

    public ComputerListener(PyCraftPlugin plugin, ItemRegistry itemRegistry, ComputerManager computerManager) {
        this.plugin = plugin;
        this.itemRegistry = itemRegistry;
        this.computerManager = computerManager;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlaceComputer(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getHand() != EquipmentSlot.HAND) return;

        ItemStack item = event.getItem();
        boolean isTurtle = itemRegistry.isTurtleItem(item);
        if (!isTurtle && !itemRegistry.isComputerItem(item)) return;

        Block clicked = event.getClickedBlock();
        if (clicked == null) return;

        Block target = clicked.getRelative(event.getBlockFace());
        if (!target.getType().isAir()) return;

        event.setCancelled(true);
        Player player = event.getPlayer();
        BlockFace facing = player.getFacing().getOppositeFace();

        Integer existingId = itemRegistry.getComputerId(item);
        int storedFuel = isTurtle ? itemRegistry.getStoredFuel(item) : 0;
        ComputerInstance placed = computerManager.placeComputer(target.getLocation(), facing, isTurtle, existingId, storedFuel);
        if (placed == null) return;

        if (player.getGameMode() != GameMode.CREATIVE) {
            item.subtract(1);
        }

        target.getWorld().playSound(target.getLocation(), Sound.BLOCK_METAL_PLACE, 1.0f, isTurtle ? 1.3f : 1.1f);
        player.sendActionBar(Component.text(
                "Placed PyCraft " + (isTurtle ? "Turtle" : "Computer") + " #" + placed.getId(),
                isTurtle ? NamedTextColor.GOLD : NamedTextColor.AQUA
        ));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onOpenComputer(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getRightClicked() instanceof Interaction interaction)) return;

        ComputerInstance computer = computerManager.getByInteraction(interaction.getUniqueId());
        if (computer == null) return;

        event.setCancelled(true);
        ItemStack held = event.getPlayer().getInventory().getItemInMainHand();
        if (itemRegistry.isFloppyDiskItem(held)) {
            FloppyDialog.open(event.getPlayer(), computer, held, plugin.getDataFolder().toPath(), itemRegistry);
        } else if (computer.isTurtle() && event.getPlayer().isSneaking()) {
            TurtleInventoryGUI.open(event.getPlayer(), computer);
        } else {
            TerminalDialog.open(event.getPlayer(), computer, itemRegistry);
        }
    }

    @EventHandler
    public void onTurtleInventoryClick(org.bukkit.event.inventory.InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof TurtleInventoryGUI) {
            if (event.getRawSlot() == 16) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onTurtleInventoryClose(org.bukkit.event.inventory.InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof TurtleInventoryGUI gui) {
            gui.syncBack();
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreakComputer(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Interaction interaction)) return;
        if (!(event.getDamager() instanceof Player player)) return;

        ComputerInstance computer = computerManager.getByInteraction(interaction.getUniqueId());
        if (computer == null) return;

        event.setCancelled(true);
        Location dropLoc = computer.getBlockLocation().add(0.5, 0.5, 0.5);

        // Drop Turtle's stored inventory and equipped tool so items are never lost
        if (computer.isTurtle()) {
            for (ItemStack slotItem : computer.getInventory()) {
                if (slotItem != null && !slotItem.isEmpty()) {
                    dropLoc.getWorld().dropItemNaturally(dropLoc, slotItem.clone());
                }
            }
            ItemStack tool = computer.getEquippedTool();
            if (tool != null && !tool.isEmpty()) {
                dropLoc.getWorld().dropItemNaturally(dropLoc, tool.clone());
            }
        }

        computerManager.removeComputer(computer);

        if (player.getGameMode() != GameMode.CREATIVE) {
            ItemStack drop = computer.isTurtle()
                    ? itemRegistry.createTurtleItem(1, computer.getId(), computer.getFuelLevel())
                    : itemRegistry.createComputerItem(1, computer.getId());
            dropLoc.getWorld().dropItemNaturally(dropLoc, drop);
        }

        dropLoc.getWorld().playSound(dropLoc, Sound.BLOCK_METAL_BREAK, 1.0f, 0.9f);
        player.sendActionBar(Component.text(
                "Dismantled PyCraft " + (computer.isTurtle() ? "Turtle" : "Computer") + " #" + computer.getId(),
                NamedTextColor.YELLOW
        ));
    }
}
