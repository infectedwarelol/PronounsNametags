package dev.jules.pronounsnametags.modules.Pronouns;

import dev.jules.pronounsnametags.commands.ModuleCommand;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

final class PronounsMenuCommand extends ModuleCommand {

    private final Pronouns module;

    PronounsMenuCommand(Pronouns module, String name, String description, List<String> aliases) {
        super(name, description, "/" + name, aliases);
        this.module = module;
    }

    @Override
    protected void run(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            module.plugin().sendCore(sender, "player-only", "%prefix% &cThis command is for players only.");
            return;
        }
        module.open(player);
    }
}
