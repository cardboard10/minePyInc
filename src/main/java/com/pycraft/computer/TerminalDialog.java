package com.pycraft.computer;

import com.pycraft.registry.ItemRegistry;
import com.pycraft.vm.PyException;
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

import java.util.ArrayList;
import java.util.List;

public final class TerminalDialog {

    private TerminalDialog() {}

    public static void open(Player player, ComputerInstance computer, ItemRegistry registry) {
        String status = computer.isPowered()
                ? (computer.isWaitingForInput() ? "INPUT" : (computer.isRunningScript() ? "RUNNING" : "ON"))
                : "OFF";
        String outputText = computer.isPowered()
                ? String.join("\n", computer.getLines())
                : "[Computer is powered OFF]";

        List<ActionButton> actions = new ArrayList<>();
        actions.add(ActionButton.builder(Component.text("Run", NamedTextColor.GREEN))
                .action(DialogAction.customClick((view, audience) -> {
                    String cmd = view.getText("cmd");
                    if (audience instanceof Player p) {
                        handleCommand(p, computer, cmd, registry);
                    }
                }, ClickCallback.Options.builder().uses(1).build()))
                .build());

        actions.add(ActionButton.builder(Component.text("Edit Code", NamedTextColor.AQUA))
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        EditorDialog.open(p, computer, "main.py", registry);
                    }
                }, ClickCallback.Options.builder().uses(1).build()))
                .build());

        if (computer.isTurtle()) {
            actions.add(ActionButton.builder(Component.text("Inventory", NamedTextColor.GOLD))
                    .action(DialogAction.customClick((view, audience) -> {
                        if (audience instanceof Player p) {
                            TurtleInventoryGUI.open(p, computer);
                        }
                    }, ClickCallback.Options.builder().uses(1).build()))
                    .build());
        }

        if (computer.isRunningScript()) {
            actions.add(ActionButton.builder(Component.text("Stop Script", NamedTextColor.GOLD))
                    .action(DialogAction.customClick((view, audience) -> {
                        computer.stopScript(registry);
                        if (audience instanceof Player p) {
                            open(p, computer, registry);
                        }
                    }, ClickCallback.Options.builder().uses(1).build()))
                    .build());
        }

        actions.add(ActionButton.builder(Component.text(computer.isPowered() ? "Power Off" : "Power On", NamedTextColor.YELLOW))
                .action(DialogAction.customClick((view, audience) -> {
                    computer.setPowered(!computer.isPowered(), registry);
                    if (audience instanceof Player p) {
                        open(p, computer, registry);
                    }
                }, ClickCallback.Options.builder().uses(1).build()))
                .build());

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(
                                Component.text("PyCraft Terminal #" + computer.getId() + " [" + status + "]", NamedTextColor.AQUA)
                        )
                        .body(List.of(
                                DialogBody.plainMessage(Component.text(outputText, NamedTextColor.GREEN), 320)
                        ))
                        .inputs(List.of(
                                DialogInput.text("cmd", Component.text("Shell cmd or MicroPython", NamedTextColor.GRAY))
                                        .width(300)
                                        .maxLength(256)
                                        .build()
                        ))
                        .build())
                .type(DialogType.multiAction(
                        actions,
                        ActionButton.builder(Component.text("Close", NamedTextColor.RED)).build(),
                        2
                ))
        );

        player.showDialog(dialog);
    }

    private static void handleCommand(Player player, ComputerInstance computer, String raw, ItemRegistry registry) {
        if (!computer.isPowered()) {
            open(player, computer, registry);
            return;
        }
        if (computer.isWaitingForInput()) {
            computer.submitInput(raw != null ? raw : "", registry);
            open(player, computer, registry);
            return;
        }
        if (raw == null || raw.isBlank()) {
            open(player, computer, registry);
            return;
        }

        String trimmed = raw.trim();
        computer.appendLine("> " + trimmed);

        if (trimmed.equalsIgnoreCase("help")) {
            computer.appendLine("Shell: ls, cat <f>, edit [f], run <f>, rm <f>, stop, clear");
            computer.appendLine("Or enter MicroPython directly, e.g. print(2 + 2)");
        } else if (trimmed.equalsIgnoreCase("clear")) {
            computer.clearLines();
        } else if (trimmed.equalsIgnoreCase("id")) {
            computer.appendLine("Computer ID: #" + computer.getId());
        } else if (trimmed.equalsIgnoreCase("stop")) {
            computer.stopScript(registry);
        } else if (trimmed.equalsIgnoreCase("ls")) {
            List<String> files = computer.getFs().list();
            computer.appendLine(files.isEmpty() ? "(empty)" : String.join("  ", files));
        } else if (trimmed.toLowerCase().startsWith("edit")) {
            String target = trimmed.length() > 4 ? trimmed.substring(4).trim() : "main.py";
            EditorDialog.open(player, computer, target, registry);
            return;
        } else if (trimmed.toLowerCase().startsWith("run ")) {
            String target = trimmed.substring(4).trim();
            computer.runFile(target, registry);
        } else if (trimmed.toLowerCase().startsWith("cat ")) {
            String target = trimmed.substring(4).trim();
            try {
                computer.appendLine(computer.getFs().read(target));
            } catch (PyException e) {
                computer.appendLine(e.getMessage());
            }
        } else if (trimmed.toLowerCase().startsWith("rm ")) {
            String target = trimmed.substring(3).trim();
            try {
                boolean deleted = computer.getFs().delete(target);
                computer.appendLine(deleted ? "Deleted " + target : "Not found: " + target);
            } catch (PyException e) {
                computer.appendLine(e.getMessage());
            }
        } else {
            // Execute directly in persistent MicroPython REPL (auto-prints expressions!)
            computer.runReplLine(trimmed, registry);
        }

        computer.updateVisuals(registry);
        open(player, computer, registry);
    }
}
