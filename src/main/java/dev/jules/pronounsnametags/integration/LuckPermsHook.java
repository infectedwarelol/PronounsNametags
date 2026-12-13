package dev.jules.pronounsnametags.integration;

import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.event.EventSubscription;
import net.luckperms.api.event.user.UserDataRecalculateEvent;
import net.luckperms.api.model.user.User;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;

public final class LuckPermsHook {

    private Object subscription;

    private static boolean isMissing() {
        return !Bukkit.getPluginManager().isPluginEnabled("LuckPerms");
    }

    public void watch(Plugin plugin, Consumer<UUID> changed) {
        if (subscription != null || isMissing()) {
            return;
        }
        try {
            subscription = Bridge.subscribe(plugin, changed);
        } catch (LinkageError | RuntimeException failure) {
            subscription = null;
            plugin.getLogger().log(Level.WARNING, "Could not listen to LuckPerms changes", failure);
        }
    }

    public void unwatch() {
        Object registered = subscription;
        subscription = null;
        if (registered == null) {
            return;
        }
        try {
            Bridge.close(registered);
        } catch (LinkageError | RuntimeException ignored) {
            subscription = null;
        }
    }

    public String prefix(UUID playerId) {
        if (isMissing()) {
            return "";
        }
        try {
            return Bridge.prefix(playerId);
        } catch (LinkageError | RuntimeException failure) {
            return "";
        }
    }

    private static final class Bridge {

        private static Object subscribe(Plugin plugin, Consumer<UUID> changed) {
            return LuckPermsProvider.get().getEventBus().subscribe(plugin, UserDataRecalculateEvent.class,
                    event -> changed.accept(event.getUser().getUniqueId()));
        }

        private static void close(Object subscription) {
            ((EventSubscription<?>) subscription).close();
        }

        private static String prefix(UUID playerId) {
            User user = LuckPermsProvider.get().getUserManager().getUser(playerId);
            if (user == null) {
                return "";
            }
            String prefix = user.getCachedData().getMetaData().getPrefix();
            return prefix == null ? "" : prefix;
        }
    }
}
