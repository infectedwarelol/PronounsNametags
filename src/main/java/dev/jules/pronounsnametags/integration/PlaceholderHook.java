package dev.jules.pronounsnametags.integration;

import dev.jules.pronounsnametags.PronounsNametags;
import org.bukkit.Bukkit;

import java.util.logging.Level;

public final class PlaceholderHook {

    private Object expansion;

    public void register(PronounsNametags plugin) {
        if (expansion != null || !Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            return;
        }
        try {
            expansion = Bridge.register(plugin);
        } catch (LinkageError | RuntimeException failure) {
            expansion = null;
            plugin.getLogger().log(Level.WARNING, "PronounsNametags placeholders could not be registered with PlaceholderAPI", failure);
        }
    }

    public void unregister() {
        Object registered = expansion;
        expansion = null;
        if (registered == null) {
            return;
        }
        try {
            Bridge.unregister(registered);
        } catch (LinkageError | RuntimeException ignored) {
            expansion = null;
        }
    }

    private static final class Bridge {

        private static Object register(PronounsNametags plugin) {
            PronounsExpansion created = new PronounsExpansion(plugin);
            return created.register() ? created : null;
        }

        private static void unregister(Object expansion) {
            ((PronounsExpansion) expansion).unregister();
        }
    }
}
