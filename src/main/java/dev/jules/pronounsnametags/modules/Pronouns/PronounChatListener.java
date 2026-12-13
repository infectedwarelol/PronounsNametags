package dev.jules.pronounsnametags.modules.Pronouns;

import dev.jules.pronounsnametags.utils.Text;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.Locale;

final class PronounChatListener implements Listener {

    private static final String DEFAULT_FORMAT = "%prefix%%name%%pronouns% &8» &f%message%";

    private final Pronouns module;

    PronounChatListener(Pronouns module) {
        this.module = module;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (!module.config().getBoolean("chat.enabled", true)) {
            return;
        }
        PronounOption option = module.selected(event.getPlayer().getUniqueId());
        if (option == null) {
            return;
        }
        Component tag = module.tag(option, "chat.tag-format");
        String mode = module.config().getString("chat.mode", "wrap");
        if ("format".equals(mode.toLowerCase(Locale.ROOT))) {
            String template = module.config().getString("chat.format", DEFAULT_FORMAT)
                    .replace("%prefix%", "<prefix>").replace("%name%", "<name>")
                    .replace("%pronouns%", "<pronouns>").replace("%message%", "<message>");
            Component prefix = Text.parse(module.luckPermsPrefix(event.getPlayer().getUniqueId()));
            event.renderer((source, displayName, message, viewer) -> Text.format(template,
                    Placeholder.component("prefix", prefix),
                    Placeholder.component("name", displayName),
                    Placeholder.component("pronouns", tag),
                    Placeholder.component("message", message)));
            return;
        }
        wrap(event, tag);
    }

    @SuppressWarnings("OverrideOnly")
    private static void wrap(AsyncChatEvent event, Component tag) {
        ChatRenderer original = event.renderer();
        event.renderer((source, displayName, message, viewer) ->
                original.render(source, displayName.append(tag), message, viewer));
    }
}
