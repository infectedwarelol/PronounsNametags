package dev.jules.pronounsnametags;

import dev.jules.pronounsnametags.commands.PronounsCommand;
import dev.jules.pronounsnametags.config.ConfigFile;
import dev.jules.pronounsnametags.gui.GuiListener;
import dev.jules.pronounsnametags.integration.PlaceholderHook;
import dev.jules.pronounsnametags.managers.ModuleManager;
import dev.jules.pronounsnametags.modules.Pronouns.Pronouns;
import dev.jules.pronounsnametags.scheduler.PronounsScheduler;
import dev.jules.pronounsnametags.update.DataUpdater;
import dev.jules.pronounsnametags.utils.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.Configuration;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

public final class PronounsNametags extends JavaPlugin {

    private static volatile PronounsNametags instance;

    private PronounsScheduler scheduler;
    private ModuleManager moduleManager;
    private PlaceholderHook placeholders;

    private volatile String prefix = "";
    private volatile String primary = "";
    private volatile String accent = "";

    public static PronounsNametags get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        new DataUpdater(this, getFile()).run();
        saveDefaultConfig();
        reloadCoreConfig();
        scheduler = new PronounsScheduler(this);
        getServer().getPluginManager().registerEvents(new GuiListener(), this);
        moduleManager = new ModuleManager(this);
        moduleManager.register(new Pronouns(this));
        moduleManager.enableAll();
        placeholders = new PlaceholderHook();
        if (getConfig().getBoolean("integrations.placeholderapi.enabled", true)) {
            placeholders.register(this);
        }
        registerCommand();
    }

    @Override
    public void onDisable() {
        if (placeholders != null) {
            placeholders.unregister();
        }
        if (moduleManager != null) {
            moduleManager.disableAll();
        }
        HandlerList.unregisterAll(this);
        instance = null;
    }

    public void reloadCoreConfig() {
        reloadConfig();
        Configuration defaults = getConfig().getDefaults();
        if (defaults != null && ConfigFile.mergeMissing(getConfig(), defaults) > 0 && DataUpdater.configWritable()) {
            saveConfig();
        }
        prefix = getConfig().getString("prefix", "&#C084FC&lPronouns&r&8 »&r");
        primary = getConfig().getString("theme.primary", "&7");
        accent = getConfig().getString("theme.accent", "&#E9D5FF");
    }

    public String theme(String raw) {
        if (raw == null || raw.isEmpty()) {
            return raw;
        }
        return raw.replace("%prefix%", prefix).replace("%primary%", primary).replace("%accent%", accent);
    }

    public void sendCore(CommandSender target, String path, String fallback, String... replacements) {
        String value = getConfig().getString("messages." + path, fallback);
        if (Text.isBlank(value) || target == null) {
            return;
        }
        target.sendMessage(Text.parse(theme(value), replacements));
    }

    private void registerCommand() {
        PluginCommand command = getCommand("pronounsnametags");
        if (command == null) {
            getLogger().severe("Command pronounsnametags is missing from plugin.yml");
            return;
        }
        PronounsCommand executor = new PronounsCommand(this);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    public PronounsScheduler scheduler() {
        return scheduler;
    }

    public ModuleManager moduleManager() {
        return moduleManager;
    }
}
