package com.pycraft.computer;

import org.bukkit.Material;
import org.bukkit.Tag;

/**
 * Vanilla furnace-accurate fuel values (burn ticks / 20 = turtle movement fuel points).
 */
public final class FuelRegistry {

    public static final int MAX_FUEL = 20_000;

    private FuelRegistry() {}

    public static int getFuelValue(Material mat) {
        if (mat == null || mat.isAir()) return 0;
        return switch (mat) {
            case LAVA_BUCKET -> 1000;
            case COAL_BLOCK -> 800;
            case DRIED_KELP_BLOCK -> 200;
            case BLAZE_ROD -> 120;
            case COAL, CHARCOAL -> 80;
            case BAMBOO_MOSAIC, BAMBOO_MOSAIC_SLAB, BAMBOO_MOSAIC_STAIRS,
                 CHISELED_BOOKSHELF, BOOKSHELF, LECTERN, JUKEBOX, NOTE_BLOCK,
                 CHEST, TRAPPED_CHEST, CRAFTING_TABLE, BARREL, LOOM, CARTOGRAPHY_TABLE,
                 FLETCHING_TABLE, SMITHING_TABLE, COMPOSTER, DAYLIGHT_DETECTOR -> 15;
            case WOODEN_PICKAXE, WOODEN_AXE, WOODEN_SHOVEL, WOODEN_HOE, WOODEN_SWORD -> 10;
            case STICK, BOWL, DEAD_BUSH, BAMBOO -> 5;
            default -> {
                if (Tag.LOGS_THAT_BURN.isTagged(mat) || Tag.PLANKS.isTagged(mat)
                        || Tag.WOODEN_STAIRS.isTagged(mat) || Tag.WOODEN_FENCES.isTagged(mat)
                        || Tag.FENCE_GATES.isTagged(mat) || Tag.WOODEN_TRAPDOORS.isTagged(mat)
                        || Tag.WOODEN_DOORS.isTagged(mat) || Tag.WOODEN_PRESSURE_PLATES.isTagged(mat)) {
                    yield 15;
                }
                if (Tag.WOODEN_SLABS.isTagged(mat) || Tag.WOODEN_BUTTONS.isTagged(mat)
                        || Tag.SAPLINGS.isTagged(mat) || Tag.WOOL.isTagged(mat) || Tag.WOOL_CARPETS.isTagged(mat)) {
                    yield 8;
                }
                if (mat.isFuel()) {
                    yield 15;
                }
                yield 0;
            }
        };
    }

    public static boolean isTool(Material mat) {
        if (mat == null || mat.isAir()) return false;
        String name = mat.name();
        return name.endsWith("_PICKAXE") || name.endsWith("_AXE")
                || name.endsWith("_SHOVEL") || name.endsWith("_HOE")
                || name.endsWith("_SWORD") || mat == Material.SHEARS;
    }
}
