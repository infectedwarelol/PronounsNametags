package dev.jules.pronounsnametags.modules.Pronouns;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class PronounCustomPrompt implements Listener {

    private final Pronouns module;
    private final Map<UUID, Long> deadlines = new ConcurrentHashMap<>();

    PronounCustomPrompt(Pronouns module) {
        this.module = module;
    }

    void begin(Player player) {
        long timeoutSeconds = Math.clamp(module.config().getLong("custom.timeout-seconds", 60L), 5L, 600L);
        deadlines.put(player.getUniqueId(), System.currentTimeMillis() + timeoutSeconds * 1000L);
        module.send(player, "messages.custom-prompt",
                "%prefix% %primary%Type your pronouns in chat, like %accent%she/they%primary%. Type %accent%cancel%primary% to stop.",
                "%seconds%", Long.toString(timeoutSeconds),
                "%max%", Integer.toString(module.customMaxLength()));
    }

    void clear() {
        deadlines.clear();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        Long deadline = deadlines.remove(player.getUniqueId());
        if (deadline == null || System.currentTimeMillis() > deadline) {
            return;
        }
        event.setCancelled(true);
        String typed = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        if (typed.toLowerCase(Locale.ROOT).equals(module.config().getString("custom.cancel-word", "cancel")
                .trim().toLowerCase(Locale.ROOT))) {
            module.send(player, "messages.custom-cancelled", "%prefix% %primary%Custom pronouns cancelled.");
            return;
        }
        String cleaned = module.cleanCustom(typed);
        if (cleaned == null) {
            deadlines.put(player.getUniqueId(), deadline);
            module.send(player, "messages.custom-invalid",
                    "%prefix% &cUse 1 to %max% letters, numbers, spaces and / - ' . only. Try again or type cancel.",
                    "%max%", Integer.toString(module.customMaxLength()));
            module.playSound(player, "sounds.denied");
            return;
        }
        module.selectCustom(player.getUniqueId(), cleaned);
        PronounOption option = module.selected(player.getUniqueId());
        module.send(player, "messages.selected", "%prefix% %primary%Your pronouns are now %color%%pronouns%%primary%.",
                "%color%", option == null ? "" : option.legacyColor(), "%pronouns%", cleaned);
        module.playSound(player, "sounds.select");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        deadlines.remove(event.getPlayer().getUniqueId());
    }
}
