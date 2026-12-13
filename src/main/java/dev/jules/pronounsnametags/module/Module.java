package dev.jules.pronounsnametags.module;

import dev.jules.pronounsnametags.PronounsNametags;
import dev.jules.pronounsnametags.commands.ModuleCommand;
import dev.jules.pronounsnametags.config.ConfigFile;
import dev.jules.pronounsnametags.scheduler.PronounsScheduler;
import dev.jules.pronounsnametags.utils.Text;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

public abstract class Module {

    private final PronounsNametags plugin;
    private final String id;
    private final String folder;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final List<ScheduledTask> tasks = new CopyOnWriteArrayList<>();
    private final List<ModuleCommand> commands = new CopyOnWriteArrayList<>();

    private volatile ConfigFile configFile;
    private volatile boolean running;

    protected Module(PronounsNametags plugin) {
        this.plugin = plugin;
        this.folder = getClass().getSimpleName();
        this.id = folder.toLowerCase(Locale.ROOT);
    }

    public final String id() {
        return id;
    }

    public final String folder() {
        return folder;
    }

    public final boolean isRunning() {
        return running;
    }

    public final PronounsNametags plugin() {
        return plugin;
    }

    public final PronounsScheduler scheduler() {
        return plugin.scheduler();
    }

    public final String configResource() {
        return "modules/" + folder + "/config.yml";
    }

    public final File dataFolder() {
        return new File(plugin.getDataFolder(), "modules/" + folder);
    }

    public final FileConfiguration config() {
        if (configFile == null) {
            configFile = new ConfigFile(plugin, configResource());
            configFile.load();
        }
        return configFile.get();
    }

    public final void saveConfig() {
        config();
        configFile.save();
    }

    protected abstract void onEnable();

    protected void onDisable() {
    }

    protected void onReload() {
        stop();
        start();
    }

    public final void start() {
        if (running) {
            return;
        }
        configFile = new ConfigFile(plugin, configResource());
        configFile.load();
        running = true;
        try {
            onEnable();
        } catch (RuntimeException | Error failure) {
            stop();
            throw failure;
        }
    }

    public final void stop() {
        if (!running) {
            return;
        }
        running = false;
        for (Listener listener : listeners) {
            HandlerList.unregisterAll(listener);
        }
        listeners.clear();
        for (ScheduledTask task : tasks) {
            task.cancel();
        }
        tasks.clear();
        if (!commands.isEmpty()) {
            CommandMap commandMap = Bukkit.getCommandMap();
            for (ModuleCommand command : commands) {
                command.unregister(commandMap);
                commandMap.getKnownCommands().values().removeIf(known -> known == command);
            }
            commands.clear();
            syncCommands();
        }
        onDisable();
    }

    public final void performReload() {
        if (!running) {
            return;
        }
        configFile.load();
        onReload();
    }

    protected final void listen(Listener listener) {
        Bukkit.getPluginManager().registerEvents(listener, plugin);
        listeners.add(listener);
    }

    protected final void command(ModuleCommand command, String permission) {
        if (permission != null && !permission.isBlank()) {
            command.setPermission(permission.trim());
        }
        Bukkit.getCommandMap().register(plugin.getName().toLowerCase(Locale.ROOT), command);
        commands.add(command);
        syncCommands();
    }

    private void syncCommands() {
        for (Player online : Bukkit.getOnlinePlayers()) {
            plugin.scheduler().runFor(online, online::updateCommands);
        }
    }

    protected final void track(ScheduledTask task) {
        if (task != null) {
            tasks.add(task);
        }
    }

    public final Component message(String path, String fallback, String... replacements) {
        String value = config().getString(path, fallback);
        if (Text.isBlank(value)) {
            return null;
        }
        return Text.parse(plugin.theme(value), replacements);
    }

    public final void send(CommandSender target, String path, String fallback, String... replacements) {
        Component component = message(path, fallback, replacements);
        if (component != null && target != null) {
            target.sendMessage(component);
        }
    }

}
