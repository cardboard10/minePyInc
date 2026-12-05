package com.pycraft.computer;

import com.pycraft.registry.ItemRegistry;
import com.pycraft.vm.PyBytecode;
import com.pycraft.vm.PyCompiler;
import com.pycraft.vm.PyException;
import com.pycraft.vm.PyVM;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;

public final class ComputerInstance {

    private static final int MAX_LINES = 8;

    private final int id;
    private Location blockLocation;
    private BlockFace facing;
    private final boolean turtle;
    private boolean powered;

    private final org.bukkit.inventory.ItemStack[] inventory = new org.bukkit.inventory.ItemStack[16];
    private int selectedSlot = 0;
    private int fuelLevel = 0;
    private org.bukkit.inventory.ItemStack equippedTool = null;

    private UUID displayEntityId;
    private UUID screenEntityId;
    private UUID interactionEntityId;

    private final Deque<String> lines = new ArrayDeque<>();
    private final VirtualFS fs;
    private PyVM activeVm;
    private PyVM replVm;
    private boolean screenDirty = false;

    public ComputerInstance(int id, Location blockLocation, BlockFace facing, boolean powered, boolean turtle, Path dataRoot) {
        this.id = id;
        this.blockLocation = blockLocation.toBlockLocation();
        this.facing = normalizeFacing(facing);
        this.powered = powered;
        this.turtle = turtle;
        this.fs = new VirtualFS(dataRoot.resolve("computers").resolve(String.valueOf(id)));
        appendLine("PyCraft OS v0.3 (MicroPython)");
        appendLine((turtle ? "Turtle #" : "Computer #") + id + " ready.");
        appendLine(turtle ? "Try: import turtle; turtle.forward()" : "Type 'help' or Python code.");
    }

    public boolean isTurtle() {
        return turtle;
    }

    public org.bukkit.inventory.ItemStack[] getInventory() {
        return inventory;
    }

    public int getSelectedSlot() {
        return selectedSlot;
    }

    public void setSelectedSlot(int slot) {
        this.selectedSlot = Math.max(0, Math.min(15, slot));
    }

    public int getFuelLevel() {
        return fuelLevel;
    }

    public void setFuelLevel(int fuelLevel) {
        this.fuelLevel = Math.max(0, Math.min(FuelRegistry.MAX_FUEL, fuelLevel));
    }

    public boolean consumeFuel(int amount) {
        if (fuelLevel < amount) return false;
        fuelLevel -= amount;
        return true;
    }

    public org.bukkit.inventory.ItemStack getEquippedTool() {
        return equippedTool;
    }

    public void setEquippedTool(org.bukkit.inventory.ItemStack tool) {
        this.equippedTool = (tool == null || tool.isEmpty()) ? null : tool.clone();
    }

    public boolean addToInventory(org.bukkit.inventory.ItemStack item) {
        if (item == null || item.isEmpty()) return true;
        for (int i = 0; i < 16; i++) {
            if (inventory[i] != null && inventory[i].isSimilar(item)) {
                int space = inventory[i].getMaxStackSize() - inventory[i].getAmount();
                if (space > 0) {
                    int add = Math.min(space, item.getAmount());
                    inventory[i].setAmount(inventory[i].getAmount() + add);
                    item.setAmount(item.getAmount() - add);
                    if (item.getAmount() <= 0) return true;
                }
            }
        }
        for (int i = 0; i < 16; i++) {
            if (inventory[i] == null || inventory[i].isEmpty()) {
                inventory[i] = item.clone();
                return true;
            }
        }
        return false;
    }

    /**
     * Smoothly moves/rotates a Turtle rig to a new block location and facing.
     */
    public boolean moveRig(Location newBlockLoc, BlockFace newFacing, ItemRegistry registry) {
        World world = blockLocation.getWorld();
        if (world == null) return false;

        Location target = newBlockLoc.toBlockLocation();
        boolean posChanged = !target.equals(blockLocation);
        if (posChanged && !target.getBlock().getType().isAir()) {
            return false;
        }

        if (posChanged) {
            if (blockLocation.getBlock().getType() == Material.BARRIER) {
                blockLocation.getBlock().setType(Material.AIR, false);
            }
            target.getBlock().setType(Material.BARRIER, false);
            this.blockLocation = target;
        }
        this.facing = normalizeFacing(newFacing);
        float yaw = facingToYaw(this.facing);

        if (displayEntityId != null && world.getEntity(displayEntityId) instanceof ItemDisplay display) {
            display.setTeleportDuration(4);
            Location dLoc = blockLocation.clone().add(0.5, 0.5, 0.5);
            dLoc.setYaw(yaw);
            dLoc.setPitch(0f);
            display.teleport(dLoc);
        }
        if (screenEntityId != null && world.getEntity(screenEntityId) instanceof TextDisplay text) {
            text.setTeleportDuration(4);
            Location sLoc = blockLocation.clone().add(
                    0.5 + facing.getModX() * 0.506,
                    0.56,
                    0.5 + facing.getModZ() * 0.506
            );
            sLoc.setYaw(yaw);
            sLoc.setPitch(0f);
            text.teleport(sLoc);
        }
        if (interactionEntityId != null && world.getEntity(interactionEntityId) instanceof Interaction inter) {
            inter.teleport(blockLocation.clone().add(0.5, 0.0, 0.5));
        }
        return true;
    }

    public VirtualFS getFs() {
        return fs;
    }

    public boolean isRunningScript() {
        return activeVm != null && (activeVm.getState() == PyVM.State.RUNNING
                || activeVm.getState() == PyVM.State.SLEEPING
                || activeVm.getState() == PyVM.State.WAITING_INPUT);
    }

    public boolean isWaitingForInput() {
        return activeVm != null && activeVm.getState() == PyVM.State.WAITING_INPUT;
    }

    public void submitInput(String text, ItemRegistry registry) {
        if (activeVm == null || activeVm.getState() != PyVM.State.WAITING_INPUT) return;
        appendLine("? " + text);
        activeVm.provideInput(text);
        PyVM.State st = activeVm.step(500);
        if (st == PyVM.State.FINISHED || st == PyVM.State.ERROR) {
            activeVm = null;
        }
        updateVisuals(registry);
        screenDirty = false;
    }

    public void runReplLine(String line, ItemRegistry registry) {
        if (!powered) return;
        try {
            if (replVm == null) {
                replVm = new PyVM(List.of(), out -> {
                    appendLine(out);
                    screenDirty = true;
                }, BuiltinModules.create(this, fs, registry));
                replVm.setGlobal("open", BuiltinModules.createOpenFunc(fs));
                replVm.setModuleLoader(mod -> fs.exists(mod + ".py") ? fs.read(mod + ".py") : null);
            }
            List<PyBytecode.Instr> bytecode = PyCompiler.compileRepl(line);
            replVm.loadTopLevel(bytecode);
            this.activeVm = replVm;

            PyVM.State st = activeVm.step(500);
            if (st == PyVM.State.FINISHED || st == PyVM.State.ERROR) {
                activeVm = null;
            }
            if (screenDirty) {
                updateVisuals(registry);
                screenDirty = false;
            }
        } catch (PyException e) {
            appendLine("Error: " + e.getMessage());
            updateVisuals(registry);
        }
    }

    public void runScript(String source, ItemRegistry registry) {
        if (!powered) return;
        stopScript(registry);
        try {
            List<PyBytecode.Instr> bytecode = PyCompiler.compile(source);
            this.activeVm = new PyVM(bytecode, line -> {
                appendLine(line);
                screenDirty = true;
            }, BuiltinModules.create(this, fs, registry));
            this.activeVm.setGlobal("open", BuiltinModules.createOpenFunc(fs));
            this.activeVm.setModuleLoader(mod -> fs.exists(mod + ".py") ? fs.read(mod + ".py") : null);

            // Execute first slice immediately so fast REPL expressions show output right away
            PyVM.State st = activeVm.step(250);
            if (st == PyVM.State.FINISHED || st == PyVM.State.ERROR) {
                activeVm = null;
            }
            if (screenDirty) {
                updateVisuals(registry);
                screenDirty = false;
            }
        } catch (PyException e) {
            appendLine("Error: " + e.getMessage());
            updateVisuals(registry);
        }
    }

    public void runFile(String filename, ItemRegistry registry) {
        if (!fs.exists(filename)) {
            appendLine("File not found: " + filename);
            updateVisuals(registry);
            return;
        }
        runScript(fs.read(filename), registry);
    }

    public void stopScript(ItemRegistry registry) {
        if (activeVm != null) {
            activeVm.stop();
            activeVm = null;
            appendLine("[Stopped]");
            updateVisuals(registry);
        }
    }

    public void tick(ItemRegistry registry) {
        if (!powered || activeVm == null) return;
        PyVM.State st = activeVm.step(200);
        if (screenDirty) {
            updateVisuals(registry);
            screenDirty = false;
        }
        if (st == PyVM.State.FINISHED || st == PyVM.State.ERROR) {
            activeVm = null;
        }
    }

    public int getId() {
        return id;
    }

    public Location getBlockLocation() {
        return blockLocation.clone();
    }

    public BlockFace getFacing() {
        return facing;
    }

    public boolean isPowered() {
        return powered;
    }

    public void setPowered(boolean powered, ItemRegistry registry) {
        this.powered = powered;
        if (!powered && activeVm != null) {
            activeVm.stop();
            activeVm = null;
        } else if (powered && fs.exists("startup.py")) {
            runFile("startup.py", registry);
        }
        updateVisuals(registry);
    }

    public UUID getDisplayEntityId() {
        return displayEntityId;
    }

    public void setDisplayEntityId(UUID displayEntityId) {
        this.displayEntityId = displayEntityId;
    }

    public UUID getScreenEntityId() {
        return screenEntityId;
    }

    public void setScreenEntityId(UUID screenEntityId) {
        this.screenEntityId = screenEntityId;
    }

    public UUID getInteractionEntityId() {
        return interactionEntityId;
    }

    public void setInteractionEntityId(UUID interactionEntityId) {
        this.interactionEntityId = interactionEntityId;
    }

    public List<String> getLines() {
        return new ArrayList<>(lines);
    }

    public void appendLine(String line) {
        if (line == null) return;
        for (String part : line.split("\n")) {
            if (lines.size() >= MAX_LINES) {
                lines.removeFirst();
            }
            lines.addLast(part);
        }
    }

    public void clearLines() {
        lines.clear();
    }

    public void spawnEntities(ItemRegistry registry) {
        World world = blockLocation.getWorld();
        if (world == null) return;

        // Solid collision block
        blockLocation.getBlock().setType(Material.BARRIER, false);

        float yaw = facingToYaw(facing);

        // 1. 3D Computer Casing (ItemDisplay)
        Location displayLoc = blockLocation.clone().add(0.5, 0.5, 0.5);
        displayLoc.setYaw(yaw);
        displayLoc.setPitch(0f);

        ItemDisplay itemDisplay = world.spawn(displayLoc, ItemDisplay.class, entity -> {
            entity.setItemStack(registry.createComputerDisplayModel(powered, turtle));
            entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            entity.setTeleportDuration(4);
            entity.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new AxisAngle4f(0f, 0f, 1f, 0f),
                    new Vector3f(1.002f, 1.002f, 1.002f),
                    new AxisAngle4f(0f, 0f, 1f, 0f)
            ));
            entity.setPersistent(true);
            entity.setInvulnerable(true);
        });
        this.displayEntityId = itemDisplay.getUniqueId();

        // 2. Live Terminal Screen (TextDisplay on front face)
        Location screenLoc = blockLocation.clone().add(
                0.5 + facing.getModX() * 0.506,
                0.56,
                0.5 + facing.getModZ() * 0.506
        );
        screenLoc.setYaw(yaw);
        screenLoc.setPitch(0f);

        TextDisplay textDisplay = world.spawn(screenLoc, TextDisplay.class, entity -> {
            entity.setBillboard(Display.Billboard.FIXED);
            entity.setAlignment(TextDisplay.TextAlignment.LEFT);
            entity.setLineWidth(140);
            entity.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            entity.setShadowed(false);
            entity.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new AxisAngle4f(0f, 0f, 1f, 0f),
                    new Vector3f(0.16f, 0.16f, 0.16f),
                    new AxisAngle4f(0f, 0f, 1f, 0f)
            ));
            entity.setPersistent(true);
            entity.setInvulnerable(true);
            entity.text(renderScreenComponent());
        });
        this.screenEntityId = textDisplay.getUniqueId();

        // 3. Interaction Hitbox (left-click to break, right-click to open terminal)
        Location interactLoc = blockLocation.clone().add(0.5, 0.0, 0.5);
        Interaction interaction = world.spawn(interactLoc, Interaction.class, entity -> {
            entity.setInteractionWidth(1.02f);
            entity.setInteractionHeight(1.02f);
            entity.setResponsive(true);
            entity.setPersistent(true);
        });
        this.interactionEntityId = interaction.getUniqueId();
    }

    public void updateVisuals(ItemRegistry registry) {
        World world = blockLocation.getWorld();
        if (world == null) return;

        if (displayEntityId != null) {
            Entity e = world.getEntity(displayEntityId);
            if (e instanceof ItemDisplay display) {
                display.setItemStack(registry.createComputerDisplayModel(powered, turtle));
            }
        }
        if (screenEntityId != null) {
            Entity e = world.getEntity(screenEntityId);
            if (e instanceof TextDisplay text) {
                text.text(renderScreenComponent());
            }
        }
    }

    public void removeEntities() {
        World world = blockLocation.getWorld();
        if (world == null) return;

        removeEntity(world, displayEntityId);
        removeEntity(world, screenEntityId);
        removeEntity(world, interactionEntityId);

        if (blockLocation.getBlock().getType() == Material.BARRIER) {
            blockLocation.getBlock().setType(Material.AIR, false);
        }
    }

    private void removeEntity(World world, UUID uuid) {
        if (uuid == null) return;
        Entity entity = world.getEntity(uuid);
        if (entity != null) {
            entity.remove();
        }
    }

    public Component renderScreenComponent() {
        if (!powered) {
            return Component.empty();
        }
        String joined = String.join("\n", lines);
        return Component.text(joined, NamedTextColor.GREEN);
    }

    public static BlockFace normalizeFacing(BlockFace face) {
        return switch (face) {
            case NORTH, SOUTH, EAST, WEST -> face;
            default -> BlockFace.NORTH;
        };
    }

    public static float facingToYaw(BlockFace face) {
        // ItemDisplay FIXED front face is NORTH (-Z) at yaw 0
        return switch (face) {
            case SOUTH -> 0f;
            case WEST -> 90f;
            case NORTH -> 180f;
            case EAST -> -90f;
            default -> 0f;
        };
    }
}
