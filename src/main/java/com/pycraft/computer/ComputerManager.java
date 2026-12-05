package com.pycraft.computer;

import com.pycraft.PyCraftPlugin;
import com.pycraft.registry.ItemRegistry;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ComputerManager {

    private final PyCraftPlugin plugin;
    private final ItemRegistry itemRegistry;
    private final File storageFile;

    private final Map<Integer, ComputerInstance> byId = new HashMap<>();
    private final Map<UUID, ComputerInstance> byInteraction = new HashMap<>();
    private final Map<String, ComputerInstance> byBlockKey = new HashMap<>();
    private int nextId = 1;

    public ComputerManager(PyCraftPlugin plugin, ItemRegistry itemRegistry) {
        this.plugin = plugin;
        this.itemRegistry = itemRegistry;
        this.storageFile = new File(plugin.getDataFolder(), "computers.yml");
    }

    public ComputerInstance placeComputer(Location blockLoc, BlockFace facing, boolean isTurtle, Integer existingId, int initialFuel) {
        Location normalized = blockLoc.toBlockLocation();
        String key = toBlockKey(normalized);
        if (byBlockKey.containsKey(key)) {
            return null;
        }

        int id;
        if (existingId != null && existingId > 0 && !byId.containsKey(existingId)) {
            id = existingId;
            if (id >= nextId) nextId = id + 1;
        } else {
            id = nextId++;
        }

        ComputerInstance instance = new ComputerInstance(id, normalized, facing, true, isTurtle, plugin.getDataFolder().toPath());
        if (isTurtle && initialFuel > 0) {
            instance.setFuelLevel(initialFuel);
        }
        instance.spawnEntities(itemRegistry);
        register(instance);
        saveAll();
        return instance;
    }

    public ComputerInstance placeComputer(Location blockLoc, BlockFace facing, boolean isTurtle) {
        return placeComputer(blockLoc, facing, isTurtle, null, 0);
    }

    public ComputerInstance placeComputer(Location blockLoc, BlockFace facing) {
        return placeComputer(blockLoc, facing, false);
    }

    public boolean removeComputer(ComputerInstance instance) {
        if (instance == null) return false;
        byId.remove(instance.getId());
        if (instance.getInteractionEntityId() != null) {
            byInteraction.remove(instance.getInteractionEntityId());
        }
        byBlockKey.remove(toBlockKey(instance.getBlockLocation()));
        instance.removeEntities();
        saveAll();
        return true;
    }

    public ComputerInstance getByInteraction(UUID entityId) {
        return byInteraction.get(entityId);
    }

    public ComputerInstance getByBlock(Location loc) {
        return byBlockKey.get(toBlockKey(loc));
    }

    public Collection<ComputerInstance> getAll() {
        return Collections.unmodifiableCollection(byId.values());
    }

    public int getCount() {
        return byId.size();
    }

    public void tickAll() {
        for (ComputerInstance computer : byId.values()) {
            computer.tick(itemRegistry);
        }
    }

    public void stopAll() {
        for (ComputerInstance computer : byId.values()) {
            computer.stopScript(itemRegistry);
        }
    }

    public void refreshAllVisuals() {
        for (ComputerInstance computer : byId.values()) {
            computer.updateVisuals(itemRegistry);
        }
    }

    private void register(ComputerInstance instance) {
        byId.put(instance.getId(), instance);
        byBlockKey.put(toBlockKey(instance.getBlockLocation()), instance);
        if (instance.getInteractionEntityId() != null) {
            byInteraction.put(instance.getInteractionEntityId(), instance);
        }
    }

    public void loadAll() {
        byId.clear();
        byInteraction.clear();
        byBlockKey.clear();

        if (!storageFile.exists()) {
            return;
        }

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(storageFile);
        nextId = yaml.getInt("next-id", 1);

        ConfigurationSection section = yaml.getConfigurationSection("computers");
        if (section == null) return;

        for (String key : section.getKeys(false)) {
            ConfigurationSection cs = section.getConfigurationSection(key);
            if (cs == null) continue;

            int id = Integer.parseInt(key);
            String worldName = cs.getString("world");
            World world = worldName != null ? Bukkit.getWorld(worldName) : null;
            if (world == null) continue;

            Location loc = new Location(world, cs.getInt("x"), cs.getInt("y"), cs.getInt("z"));
            BlockFace facing = BlockFace.valueOf(cs.getString("facing", "NORTH"));
            boolean powered = cs.getBoolean("powered", true);
            boolean isTurtle = cs.getBoolean("turtle", false);

            ComputerInstance instance = new ComputerInstance(id, loc, facing, powered, isTurtle, plugin.getDataFolder().toPath());
            instance.setFuelLevel(cs.getInt("fuel", 0));
            if (isTurtle) {
                instance.setEquippedTool(cs.getItemStack("tool"));
                for (int i = 0; i < 16; i++) {
                    instance.getInventory()[i] = cs.getItemStack("inv." + i);
                }
            }
            instance.setDisplayEntityId(parseUuid(cs.getString("display-uuid")));
            instance.setScreenEntityId(parseUuid(cs.getString("screen-uuid")));
            instance.setInteractionEntityId(parseUuid(cs.getString("interaction-uuid")));

            if (powered && instance.getFs().exists("startup.py")) {
                instance.runFile("startup.py", itemRegistry);
            }

            if (id >= nextId) {
                nextId = id + 1;
            }
            register(instance);
        }
    }

    public void saveAll() {
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }

        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("next-id", nextId);

        for (ComputerInstance c : byId.values()) {
            String path = "computers." + c.getId();
            Location loc = c.getBlockLocation();
            yaml.set(path + ".world", loc.getWorld() != null ? loc.getWorld().getName() : "world");
            yaml.set(path + ".x", loc.getBlockX());
            yaml.set(path + ".y", loc.getBlockY());
            yaml.set(path + ".z", loc.getBlockZ());
            yaml.set(path + ".facing", c.getFacing().name());
            yaml.set(path + ".powered", c.isPowered());
            yaml.set(path + ".turtle", c.isTurtle());
            yaml.set(path + ".fuel", c.getFuelLevel());
            if (c.isTurtle()) {
                yaml.set(path + ".tool", c.getEquippedTool());
                for (int i = 0; i < 16; i++) {
                    yaml.set(path + ".inv." + i, c.getInventory()[i]);
                }
            }
            yaml.set(path + ".display-uuid", c.getDisplayEntityId() != null ? c.getDisplayEntityId().toString() : null);
            yaml.set(path + ".screen-uuid", c.getScreenEntityId() != null ? c.getScreenEntityId().toString() : null);
            yaml.set(path + ".interaction-uuid", c.getInteractionEntityId() != null ? c.getInteractionEntityId().toString() : null);
        }

        try {
            yaml.save(storageFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save computers.yml: " + e.getMessage());
        }
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String toBlockKey(Location loc) {
        String world = loc.getWorld() != null ? loc.getWorld().getName() : "unknown";
        return world + ":" + loc.getBlockX() + ":" + loc.getBlockY() + ":" + loc.getBlockZ();
    }
}
