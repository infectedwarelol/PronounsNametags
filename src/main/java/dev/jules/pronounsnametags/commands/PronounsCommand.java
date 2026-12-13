package dev.jules.pronounsnametags.commands;

import dev.jules.pronounsnametags.PronounsNametags;
import dev.jules.pronounsnametags.module.Module;
import dev.jules.pronounsnametags.modules.Pronouns.PronounOption;
import dev.jules.pronounsnametags.modules.Pronouns.Pronouns;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class PronounsCommand implements TabExecutor {

    private static final List<String> SUBCOMMANDS = List.of("set", "clear", "reload", "modules", "enable", "disable");
    private static final String USAGE =
            "%prefix% %primary%Usage: %accent%/pronounsnametags set|clear|reload|modules|enable|disable";

    private final PronounsNametags plugin;

    public PronounsCommand(PronounsNametags plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             String @NotNull [] args) {
        String subcommand = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (!SUBCOMMANDS.contains(subcommand)) {
            plugin.sendCore(sender, "usage", USAGE);
            return true;
        }
        if (!sender.hasPermission(permission(subcommand))) {
            plugin.sendCore(sender, "no-permission", "%prefix% &cYou do not have permission to do that.");
            return true;
        }
        switch (subcommand) {
            case "set" -> set(sender, args);
            case "clear" -> clear(sender, args);
            case "reload" -> reload(sender, args);
            case "modules" -> list(sender);
            case "enable" -> toggle(sender, args, true);
            case "disable" -> toggle(sender, args, false);
            default -> plugin.sendCore(sender, "usage", USAGE);
        }
        return true;
    }

    private static String permission(String subcommand) {
        return switch (subcommand) {
            case "set", "clear" -> "pronounsnametags.set";
            case "reload" -> "pronounsnametags.reload";
            default -> "pronounsnametags.modules";
        };
    }

    private void set(CommandSender sender, String[] args) {
        if (args.length != 3) {
            plugin.sendCore(sender, "set-usage", "%prefix% %primary%Usage: %accent%/pronounsnametags set (player) (pronouns)");
            return;
        }
        Pronouns pronouns = runningPronouns(sender);
        if (pronouns == null) {
            return;
        }
        OfflinePlayer target = resolve(sender, args[1]);
        if (target == null) {
            return;
        }
        PronounOption option = pronouns.option(args[2]);
        if (option == null) {
            plugin.sendCore(sender, "unknown-pronouns", "%prefix% &cUnknown pronouns %accent%%pronouns%&c.",
                    "%pronouns%", args[2]);
            return;
        }
        pronouns.select(target.getUniqueId(), option);
        plugin.sendCore(sender, "set-done", "%prefix% %primary%Set %accent%%player%%primary%'s pronouns to %accent%%pronouns%%primary%.",
                "%player%", nameOf(target, args[1]), "%pronouns%", option.display());
    }

    private void clear(CommandSender sender, String[] args) {
        if (args.length != 2) {
            plugin.sendCore(sender, "clear-usage", "%prefix% %primary%Usage: %accent%/pronounsnametags clear (player)");
            return;
        }
        Pronouns pronouns = runningPronouns(sender);
        if (pronouns == null) {
            return;
        }
        OfflinePlayer target = resolve(sender, args[1]);
        if (target == null) {
            return;
        }
        pronouns.select(target.getUniqueId(), null);
        plugin.sendCore(sender, "clear-done", "%prefix% %primary%Cleared %accent%%player%%primary%'s pronouns.",
                "%player%", nameOf(target, args[1]));
    }

    private Pronouns runningPronouns(CommandSender sender) {
        Pronouns pronouns = plugin.moduleManager().running(Pronouns.class);
        if (pronouns == null) {
            plugin.sendCore(sender, "module-off", "%prefix% &cThe %accent%%module% &cmodule is disabled.",
                    "%module%", "pronouns");
        }
        return pronouns;
    }

    private OfflinePlayer resolve(CommandSender sender, String name) {
        Player online = Bukkit.getPlayerExact(name);
        OfflinePlayer target = online != null ? online : Bukkit.getOfflinePlayerIfCached(name);
        if (target == null) {
            plugin.sendCore(sender, "unknown-player", "%prefix% &cNo player named %accent%%player% &chas joined this server.",
                    "%player%", name);
        }
        return target;
    }

    private static String nameOf(OfflinePlayer target, String fallback) {
        String name = target.getName();
        return name == null ? fallback : name;
    }

    private void reload(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.reloadCoreConfig();
            plugin.moduleManager().reloadAll();
            plugin.sendCore(sender, "reloaded", "%prefix% &aConfiguration reloaded.");
            return;
        }
        Module module = plugin.moduleManager().byId(args[1]);
        if (module == null) {
            plugin.sendCore(sender, "unknown-module", "%prefix% &cUnknown module %accent%%module%&c.",
                    "%module%", args[1]);
            return;
        }
        boolean running = plugin.moduleManager().reload(module);
        plugin.sendCore(sender, "reloaded-module", "%prefix% &aReloaded %accent%%module% &7(%state%&7)",
                "%module%", module.id(), "%state%", running ? "&aON" : "&cOFF");
    }

    private void list(CommandSender sender) {
        plugin.sendCore(sender, "modules-header", "%prefix% %primary%Modules");
        for (Module module : plugin.moduleManager().modules()) {
            plugin.sendCore(sender, "modules-line", "&8» %state% &f%module% &8(&7%folder%&8)",
                    "%state%", module.isRunning() ? "&aON " : "&cOFF",
                    "%module%", module.id(),
                    "%folder%", module.folder());
        }
    }

    private void toggle(CommandSender sender, String[] args, boolean enable) {
        if (args.length != 2) {
            plugin.sendCore(sender, "toggle-usage", "%prefix% %primary%Usage: %accent%/pronounsnametags %action% (module)",
                    "%action%", enable ? "enable" : "disable");
            return;
        }
        Module module = plugin.moduleManager().byId(args[1]);
        if (module == null) {
            plugin.sendCore(sender, "unknown-module", "%prefix% &cUnknown module %accent%%module%&c.",
                    "%module%", args[1]);
            return;
        }
        plugin.moduleManager().setEnabled(module, enable);
        if (enable && !module.isRunning()) {
            plugin.sendCore(sender, "module-failed", "%prefix% &c%module% could not start, see the console.",
                    "%module%", module.id());
            return;
        }
        plugin.sendCore(sender, enable ? "module-enabled" : "module-disabled",
                enable ? "%prefix% &aEnabled %accent%%module%&a." : "%prefix% &cDisabled %accent%%module%&c.",
                "%module%", module.id());
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                                      String @NotNull [] args) {
        if (args.length == 1) {
            List<String> allowed = new ArrayList<>();
            for (String subcommand : SUBCOMMANDS) {
                if (sender.hasPermission(permission(subcommand))) {
                    allowed.add(subcommand);
                }
            }
            return matching(allowed, args[0]);
        }
        String subcommand = args[0].toLowerCase(Locale.ROOT);
        if (!SUBCOMMANDS.contains(subcommand) || !sender.hasPermission(permission(subcommand))) {
            return List.of();
        }
        return switch (subcommand) {
            case "set", "clear" -> completeTarget(sender, subcommand, args);
            case "reload" -> args.length == 2 ? matching(plugin.moduleManager().ids(), args[1]) : List.of();
            case "enable" -> args.length == 2 ? matching(plugin.moduleManager().ids(false), args[1]) : List.of();
            case "disable" -> args.length == 2 ? matching(plugin.moduleManager().ids(true), args[1]) : List.of();
            default -> List.of();
        };
    }

    private List<String> completeTarget(CommandSender sender, String subcommand, String[] args) {
        if (args.length == 2) {
            List<String> names = new ArrayList<>();
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (!(sender instanceof Player viewer) || viewer.canSee(online)) {
                    names.add(online.getName());
                }
            }
            return matching(names, args[1]);
        }
        Pronouns pronouns = plugin.moduleManager().running(Pronouns.class);
        if (args.length == 3 && subcommand.equals("set") && pronouns != null) {
            return matching(pronouns.optionIds(), args[2]);
        }
        return List.of();
    }

    private static List<String> matching(List<String> options, String prefix) {
        String lowered = prefix.toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(lowered)) {
                matches.add(option);
            }
        }
        return matches;
    }
}
