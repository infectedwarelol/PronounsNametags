package dev.jules.pronounsnametags.managers;

import dev.jules.pronounsnametags.PronounsNametags;
import dev.jules.pronounsnametags.config.YamlFiles;
import dev.jules.pronounsnametags.module.Module;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

public final class ModuleManager {

    private static final String ENABLED_KEY = "enabled";

    private final PronounsNametags plugin;
    private final Map<String, Module> modules = new LinkedHashMap<>();

    public ModuleManager(PronounsNametags plugin) {
        this.plugin = plugin;
    }

    public void register(Module module) {
        modules.put(module.id().toLowerCase(Locale.ROOT), module);
    }

    public Collection<Module> modules() {
        return Collections.unmodifiableCollection(modules.values());
    }

    public List<String> ids(boolean running) {
        List<String> ids = new ArrayList<>();
        for (Module module : modules.values()) {
            if (module.isRunning() == running) {
                ids.add(module.id());
            }
        }
        return ids;
    }

    public List<String> ids() {
        return List.copyOf(modules.keySet());
    }

    private <T extends Module> T byType(Class<T> type) {
        for (Module module : modules.values()) {
            if (type.isInstance(module)) {
                return type.cast(module);
            }
        }
        return null;
    }

    public <T extends Module> T running(Class<T> type) {
        T module = byType(type);
        return module != null && module.isRunning() ? module : null;
    }

    public Module byId(String id) {
        return id == null ? null : modules.get(id.toLowerCase(Locale.ROOT));
    }

    public boolean shouldEnable(Module module) {
        File file = new File(plugin.getDataFolder(), module.configResource());
        if (file.isFile()) {
            YamlConfiguration configuration = YamlFiles.load(file, plugin.getLogger());
            if (configuration.isSet(ENABLED_KEY)) {
                return configuration.getBoolean(ENABLED_KEY);
            }
        }
        return plugin.getConfig().getBoolean("modules." + module.id() + "." + ENABLED_KEY, true);
    }

    public void setEnabled(Module module, boolean enabled) {
        plugin.getConfig().set("modules." + module.id() + "." + ENABLED_KEY, enabled);
        plugin.saveConfig();
        module.config().set(ENABLED_KEY, enabled);
        module.saveConfig();
        if (enabled) {
            enable(module);
        } else {
            disable(module);
        }
    }

    public boolean enable(Module module) {
        if (module.isRunning()) {
            return true;
        }
        try {
            module.start();
            return true;
        } catch (RuntimeException | LinkageError failure) {
            plugin.getLogger().log(Level.SEVERE, "Module '" + module.id() + "' failed to enable", failure);
            stopQuietly(module);
            return false;
        }
    }

    public void disable(Module module) {
        if (!module.isRunning()) {
            return;
        }
        try {
            module.stop();
        } catch (RuntimeException | LinkageError failure) {
            plugin.getLogger().log(Level.SEVERE, "Module '" + module.id() + "' failed to disable cleanly", failure);
        }
    }

    public void enableAll() {
        int enabled = 0;
        for (Module module : modules.values()) {
            if (shouldEnable(module) && enable(module)) {
                enabled++;
            }
        }
        plugin.getLogger().info("Enabled " + enabled + "/" + modules.size() + " modules.");
    }

    public void disableAll() {
        List<Module> ordered = new ArrayList<>(modules.values());
        for (int index = ordered.size() - 1; index >= 0; index--) {
            disable(ordered.get(index));
        }
    }

    public boolean reload(Module module) {
        boolean wanted = shouldEnable(module);
        if (module.isRunning() && !wanted) {
            disable(module);
            return false;
        }
        if (!module.isRunning()) {
            return wanted && enable(module);
        }
        try {
            module.performReload();
        } catch (RuntimeException | LinkageError failure) {
            plugin.getLogger().log(Level.SEVERE, "Module '" + module.id() + "' failed to reload", failure);
            disable(module);
            return false;
        }
        return module.isRunning();
    }

    public void reloadAll() {
        for (Module module : modules.values()) {
            reload(module);
        }
    }

    private void stopQuietly(Module module) {
        try {
            module.stop();
        } catch (RuntimeException | LinkageError ignored) {
            plugin.getLogger().warning("Module '" + module.id() + "' did not stop cleanly after a failed start");
        }
    }
}
