package dev.jules.pronounsnametags.modules.Pronouns;

import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;

import java.util.List;

public record PronounOption(String id, String display, TextColor color, String texture, String owner,
                            List<String> lore, int slot, String permission, String subject, String object,
                            String possessive) {

    public String hex() {
        return color.asHexString();
    }

    public String legacyColor() {
        return "&" + color.asHexString();
    }

    boolean visibleTo(Player player) {
        return permission.isEmpty() || player.hasPermission(permission);
    }
}
