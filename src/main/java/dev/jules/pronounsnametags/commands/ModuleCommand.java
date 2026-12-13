package dev.jules.pronounsnametags.commands;

import dev.jules.pronounsnametags.PronounsNametags;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public abstract class ModuleCommand extends Command {

    protected ModuleCommand(String name, String description, String usage, List<String> aliases) {
        super(name, description, usage, aliases);
    }

    protected abstract void run(CommandSender sender);

    private boolean denied(CommandSender sender) {
        String permission = getPermission();
        return permission != null && !permission.isEmpty() && !sender.hasPermission(permission);
    }

    @Override
    public final boolean execute(@NotNull CommandSender sender, @NotNull String label,
                                 @NotNull String @NotNull [] args) {
        if (denied(sender)) {
            PronounsNametags plugin = PronounsNametags.get();
            if (plugin != null) {
                plugin.sendCore(sender, "no-permission", "%prefix% &cYou do not have permission to do that.");
            }
            return true;
        }
        run(sender);
        return true;
    }

    @Override
    public final @NotNull List<String> tabComplete(@NotNull CommandSender sender, @NotNull String alias,
                                                   @NotNull String @NotNull [] args) {
        return List.of();
    }
}
