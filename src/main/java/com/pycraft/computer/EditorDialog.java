package com.pycraft.computer;

import com.pycraft.registry.ItemRegistry;
import com.pycraft.vm.PyException;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Native 1.21.11 Dialog multiline MicroPython code editor.
 */
public final class EditorDialog {

    private static final String DEFAULT_TEMPLATE = """
            import time
            import term

            for i in range(5):
                print("Count: " + str(i))
                time.sleep(0.5)
            """;

    private EditorDialog() {}

    public static void open(Player player, ComputerInstance computer, String filename, ItemRegistry registry) {
        String targetFile = (filename == null || filename.isBlank()) ? "main.py" : filename.trim();
        String initialCode = computer.getFs().exists(targetFile)
                ? computer.getFs().read(targetFile)
                : DEFAULT_TEMPLATE;

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(
                                Component.text("PyCraft Editor — #" + computer.getId() + " (" + targetFile + ")", NamedTextColor.AQUA)
                        )
                        .inputs(List.of(
                                DialogInput.text("filename", Component.text("Filename", NamedTextColor.GRAY))
                                        .initial(targetFile)
                                        .width(260)
                                        .maxLength(64)
                                        .build(),
                                DialogInput.text("code", Component.text("MicroPython Source", NamedTextColor.GRAY))
                                        .initial(initialCode)
                                        .width(340)
                                        .maxLength(4096)
                                        .multiline(TextDialogInput.MultilineOptions.create(12, 160))
                                        .build()
                        ))
                        .build())
                .type(DialogType.multiAction(
                        List.of(
                                ActionButton.builder(Component.text("Save & Run", NamedTextColor.GREEN))
                                        .action(DialogAction.customClick((view, audience) -> {
                                            String file = view.getText("filename");
                                            String code = view.getText("code");
                                            saveFile(computer, file, code, registry);
                                            computer.runFile(file, registry);
                                            if (audience instanceof Player p) {
                                                TerminalDialog.open(p, computer, registry);
                                            }
                                        }, ClickCallback.Options.builder().uses(1).build()))
                                        .build(),
                                ActionButton.builder(Component.text("Save", NamedTextColor.YELLOW))
                                        .action(DialogAction.customClick((view, audience) -> {
                                            String file = view.getText("filename");
                                            String code = view.getText("code");
                                            saveFile(computer, file, code, registry);
                                            if (audience instanceof Player p) {
                                                TerminalDialog.open(p, computer, registry);
                                            }
                                        }, ClickCallback.Options.builder().uses(1).build()))
                                        .build()
                        ),
                        ActionButton.builder(Component.text("Back", NamedTextColor.RED))
                                .action(DialogAction.customClick((view, audience) -> {
                                    if (audience instanceof Player p) {
                                        TerminalDialog.open(p, computer, registry);
                                    }
                                }, ClickCallback.Options.builder().uses(1).build()))
                                .build(),
                        2
                ))
        );

        player.showDialog(dialog);
    }

    private static void saveFile(ComputerInstance computer, String file, String code, ItemRegistry registry) {
        try {
            computer.getFs().write(file, code != null ? code : "");
            computer.appendLine("[Saved " + file + "]");
            computer.updateVisuals(registry);
        } catch (PyException e) {
            computer.appendLine("Save error: " + e.getMessage());
            computer.updateVisuals(registry);
        }
    }
}
