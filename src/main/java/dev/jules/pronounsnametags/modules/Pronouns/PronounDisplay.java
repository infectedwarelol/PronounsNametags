package dev.jules.pronounsnametags.modules.Pronouns;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class PronounDisplay {

    private static final String TEAM_PREFIX = "pn_";
    private static final int TEAM_ID_LENGTH = 13;

    private record TabName(Component base, Component applied) {
    }

    private final Pronouns module;
    private final Map<UUID, TabName> tabNames = new ConcurrentHashMap<>();

    private volatile boolean scoreboardSupported = true;

    PronounDisplay(Pronouns module) {
        this.module = module;
    }

    void apply(Player player, PronounOption option) {
        if (module.deferToTab()) {
            return;
        }
        if (module.config().getBoolean("nametag.enabled", true)) {
            applyNametag(player, option == null ? null : module.tag(option, "nametag.format"));
        } else {
            applyNametag(player, null);
        }
        if (module.config().getBoolean("tablist.enabled", true)) {
            applyTabName(player, option == null ? null : module.tag(option, "tablist.format"));
        } else {
            applyTabName(player, null);
        }
    }

    void forget(Player player) {
        tabNames.remove(player.getUniqueId());
        if (module.deferToTab()) {
            return;
        }
        applyNametag(player, null);
    }

    void clearAll() {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (Bukkit.isOwnedByCurrentRegion(online)) {
                applyTabName(online, null);
            }
        }
        tabNames.clear();
        if (!scoreboardSupported) {
            return;
        }
        try {
            Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
            for (Team team : new ArrayList<>(board.getTeams())) {
                if (team.getName().startsWith(TEAM_PREFIX)) {
                    team.unregister();
                }
            }
        } catch (UnsupportedOperationException | IllegalStateException unavailable) {
            scoreboardSupported = false;
        }
    }

    private void applyNametag(Player player, Component tag) {
        if (!scoreboardSupported) {
            return;
        }
        try {
            Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
            String teamName = TEAM_PREFIX + player.getUniqueId().toString().replace("-", "").substring(0, TEAM_ID_LENGTH);
            Team own = board.getTeam(teamName);
            Team current = board.getEntryTeam(player.getName());
            if (tag == null || (current != null && current != own)) {
                if (own != null) {
                    own.unregister();
                }
                return;
            }
            if (own == null) {
                own = board.registerNewTeam(teamName);
            }
            own.suffix(tag);
            if (!own.hasEntry(player.getName())) {
                own.addEntry(player.getName());
            }
        } catch (UnsupportedOperationException | IllegalStateException unavailable) {
            scoreboardSupported = false;
            module.plugin().getLogger().warning("This server does not allow scoreboard teams from plugins (Folia), "
                    + "so pronouns are not added to nametags. Use TAB with %pronounsnametags_tag% instead.");
        }
    }

    private void applyTabName(Player player, Component tag) {
        UUID playerId = player.getUniqueId();
        Component current = player.playerListName();
        TabName previous = tabNames.get(playerId);
        boolean ours = previous != null && previous.applied().equals(current);
        if (tag == null) {
            if (ours) {
                player.playerListName(previous.base());
            }
            tabNames.remove(playerId);
            return;
        }
        Component base = ours ? previous.base() : current;
        Component applied = base.append(tag);
        player.playerListName(applied);
        tabNames.put(playerId, new TabName(base, applied));
    }
}
