package com.pycraft.computer;

import com.pycraft.registry.ItemRegistry;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.nio.file.Path;
import java.util.List;

/**
 * Native 1.21.11 Dialog for multi-file Floppy Disk transfers.
 */
public final class FloppyDialog {

    private FloppyDialog() {}

    public static void open(Player player, ComputerInstance computer, ItemStack diskItem, Path dataRoot, ItemRegistry registry) {
        String diskId = registry.getOrAssignDiskId(diskItem);
        VirtualFS diskFs = new VirtualFS(dataRoot.resolve("disks").resolve(diskId));

        List<String> diskFiles = diskFs.list();
        List<String> compFiles = computer.getFs().list();

        String summary = "Disk [" + diskId + "] files (" + diskFiles.size() + "): "
                + (diskFiles.isEmpty() ? "(empty)" : String.join(", ", diskFiles))
                + "\nComputer #" + computer.getId() + " files (" + compFiles.size() + "): "
                + (compFiles.isEmpty() ? "(empty)" : String.join(", ", compFiles));

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(
                                Component.text("Floppy Disk [" + diskId + "] ↔ #" + computer.getId(), NamedTextColor.BLUE)
                        )
                        .body(List.of(
                                DialogBody.plainMessage(Component.text(summary, NamedTextColor.GRAY), 320)
                        ))
                        .inputs(List.of(
                                DialogInput.text("label", Component.text("Disk Label (optional)", NamedTextColor.GRAY))
                                        .width(260)
                                        .maxLength(32)
                                        .build()
                        ))
                        .build())
                .type(DialogType.multiAction(
                        List.of(
                                ActionButton.builder(Component.text("Copy Disk → Computer", NamedTextColor.GREEN))
                                        .action(DialogAction.customClick((view, audience) -> {
                                            int copied = copyAll(diskFs, computer.getFs());
                                            computer.appendLine("[Floppy] Loaded " + copied + " file(s) from disk " + diskId);
                                            computer.updateVisuals(registry);
                                            if (audience instanceof Player p) {
                                                p.sendActionBar(Component.text("Copied " + copied + " file(s) to Computer #" + computer.getId(), NamedTextColor.GREEN));
                                                open(p, computer, diskItem, dataRoot, registry);
                                            }
                                        }, ClickCallback.Options.builder().uses(1).build()))
                                        .build(),
                                ActionButton.builder(Component.text("Backup Computer → Disk", NamedTextColor.AQUA))
                                        .action(DialogAction.customClick((view, audience) -> {
                                            int copied = copyAll(computer.getFs(), diskFs);
                                            computer.appendLine("[Floppy] Backed up " + copied + " file(s) to disk " + diskId);
                                            computer.updateVisuals(registry);
                                            if (audience instanceof Player p) {
                                                p.sendActionBar(Component.text("Backed up " + copied + " file(s) to Floppy Disk", NamedTextColor.AQUA));
                                                open(p, computer, diskItem, dataRoot, registry);
                                            }
                                        }, ClickCallback.Options.builder().uses(1).build()))
                                        .build(),
                                ActionButton.builder(Component.text("Set Label", NamedTextColor.YELLOW))
                                        .action(DialogAction.customClick((view, audience) -> {
                                            String label = view.getText("label");
                                            registry.setDiskLabel(diskItem, label);
                                            if (audience instanceof Player p) {
                                                p.sendActionBar(Component.text("Updated Floppy Disk label.", NamedTextColor.YELLOW));
                                                open(p, computer, diskItem, dataRoot, registry);
                                            }
                                        }, ClickCallback.Options.builder().uses(1).build()))
                                        .build()
                        ),
                        ActionButton.builder(Component.text("Close", NamedTextColor.RED)).build(),
                        2
                ))
        );

        player.showDialog(dialog);
    }

    private static int copyAll(VirtualFS from, VirtualFS to) {
        int count = 0;
        for (String name : from.list()) {
            try {
                to.write(name, from.read(name));
                count++;
            } catch (Exception ignored) {
                // Skip subdirectories or unreadable entries
            }
        }
        return count;
    }
}
