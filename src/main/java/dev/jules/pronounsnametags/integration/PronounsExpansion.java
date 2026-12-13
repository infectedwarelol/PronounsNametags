package dev.jules.pronounsnametags.integration;

import dev.jules.pronounsnametags.PronounsNametags;
import dev.jules.pronounsnametags.modules.Pronouns.PronounOption;
import dev.jules.pronounsnametags.modules.Pronouns.Pronouns;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

public final class PronounsExpansion extends PlaceholderExpansion {

    private final PronounsNametags plugin;

    public PronounsExpansion(PronounsNametags plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "pronounsnametags";
    }

    @Override
    public @NotNull String getAuthor() {
        return "Jules";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        String key = params.toLowerCase(Locale.ROOT);
        Pronouns pronouns = plugin.moduleManager().running(Pronouns.class);
        PronounOption option = player == null || pronouns == null ? null : pronouns.selected(player.getUniqueId());
        if (key.equals("has_pronouns")) {
            return Boolean.toString(option != null);
        }
        if (option == null) {
            return switch (key) {
                case "pronouns", "pronouns_colored", "color", "id", "tag", "subject", "object", "possessive" -> "";
                default -> null;
            };
        }
        return switch (key) {
            case "pronouns" -> option.display();
            case "pronouns_colored" -> option.legacyColor() + option.display();
            case "color" -> option.hex();
            case "id" -> option.id();
            case "tag" -> pronouns.placeholderTag(option);
            case "subject" -> option.subject();
            case "object" -> option.object();
            case "possessive" -> option.possessive();
            default -> null;
        };
    }
}
