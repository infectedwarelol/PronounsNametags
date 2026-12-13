package dev.jules.pronounsnametags.modules.Pronouns;

import dev.jules.pronounsnametags.utils.Text;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class PronounChatListener implements Listener {

    private static final String DEFAULT_FORMAT = "%prefix%%name%%pronouns% &8» &f%message%";

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .hexColors().useUnusualXRepeatedCharacterHexFormat().build();

    private final Pronouns module;
    private final Set<UUID> taggedByFormat = ConcurrentHashMap.newKeySet();

    PronounChatListener(Pronouns module) {
        this.module = module;
    }

    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLegacyChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        taggedByFormat.remove(player.getUniqueId());
        if (!module.config().getBoolean("chat.enabled", true) || formatMode()) {
            return;
        }
        String format = event.getFormat();
        if (format.contains("%1$s")) {
            return;
        }
        PronounOption option = module.selected(player.getUniqueId());
        if (option == null) {
            return;
        }
        Component tag = module.tag(option, "chat.tag-format");
        String plainTag = PlainTextComponentSerializer.plainText().serialize(tag).trim();
        String plainFormat = ChatColor.stripColor(format);
        if (plainTag.isEmpty() || plainFormat.contains(plainTag)) {
            taggedByFormat.add(player.getUniqueId());
            return;
        }
        int nameIndex = format.indexOf(player.getName());
        if (nameIndex < 0) {
            return;
        }
        int insertAt = nameIndex + player.getName().length();
        String legacyTag = LEGACY.serialize(tag).replace("%", "%%");
        event.setFormat(format.substring(0, insertAt) + legacyTag + ChatColor.RESET + format.substring(insertAt));
        taggedByFormat.add(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (taggedByFormat.remove(event.getPlayer().getUniqueId())) {
            return;
        }
        if (!module.config().getBoolean("chat.enabled", true)) {
            return;
        }
        PronounOption option = module.selected(event.getPlayer().getUniqueId());
        if (option == null) {
            return;
        }
        Component tag = module.tag(option, "chat.tag-format");
        if (formatMode()) {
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

    private boolean formatMode() {
        return "format".equals(module.config().getString("chat.mode", "wrap").toLowerCase(Locale.ROOT));
    }

    @SuppressWarnings("OverrideOnly")
    private static void wrap(AsyncChatEvent event, Component tag) {
        ChatRenderer original = event.renderer();
        String plainTag = PlainTextComponentSerializer.plainText().serialize(tag).trim();
        event.renderer((source, displayName, message, viewer) -> {
            Component rendered = original.render(source, displayName.append(tag), message, viewer);
            if (plainTag.isEmpty() || PlainTextComponentSerializer.plainText().serialize(rendered).contains(plainTag)) {
                return rendered;
            }
            return rendered.replaceText(TextReplacementConfig.builder()
                    .matchLiteral(source.getName())
                    .once()
                    .replacement(name -> name.append(tag))
                    .build());
        });
    }
}
