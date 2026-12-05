package com.pycraft;

import com.pycraft.command.PyCraftCommand;
import com.pycraft.computer.ComputerListener;
import com.pycraft.computer.ComputerManager;
import com.pycraft.registry.ItemRegistry;
import com.pycraft.registry.RecipeRegistry;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.plugin.java.JavaPlugin;

public final class PyCraftPlugin extends JavaPlugin {

    private ItemRegistry itemRegistry;
    private ComputerManager computerManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.itemRegistry = new ItemRegistry(this);
        this.computerManager = new ComputerManager(this, itemRegistry);
        RecipeRegistry.register(this, itemRegistry);

        computerManager.loadAll();
        getServer().getScheduler().runTaskTimer(this, computerManager::tickAll, 1L, 1L);

        getServer().getPluginManager().registerEvents(
                new ComputerListener(this, itemRegistry, computerManager), this
        );

        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                PyCraftCommand.register(event.registrar(), this, itemRegistry, computerManager)
        );

        getLogger().info("PyCraft enabled (" + computerManager.getCount() + " computers loaded).");
    }

    @Override
    public void onDisable() {
        if (computerManager != null) {
            computerManager.stopAll();
            computerManager.saveAll();
        }
        getLogger().info("PyCraft disabled.");
    }

    public ItemRegistry getItemRegistry() {
        return itemRegistry;
    }

    public ComputerManager getComputerManager() {
        return computerManager;
    }
}
