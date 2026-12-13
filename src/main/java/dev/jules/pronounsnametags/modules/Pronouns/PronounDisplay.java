package dev.jules.pronounsnametags.modules.Pronouns;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class PronounDisplay {

    private static final String TEAM_PREFIX = "pn_";
    private static final int TEAM_ID_LENGTH = 13;

    private record TabName(Component base, Component applied) {
    }

    private record Nametag(String entry, Component suffix) {
    }

    private record Borrowed(Component prefix, Component suffix) {
    }

    private static final int TAKEOVER_LIMIT = 40;
    private static final long TAKEOVER_WINDOW_MILLIS = 10_000L;

    private final Pronouns module;
    private final Map<UUID, TabName> tabNames = new ConcurrentHashMap<>();
    private final Map<UUID, Component> tabTags = new ConcurrentHashMap<>();
    private final Map<UUID, Nametag> nametags = new ConcurrentHashMap<>();

    private final Map<String, Borrowed> borrowed = new ConcurrentHashMap<>();

    private volatile boolean scoreboardSupported = true;
    private volatile boolean takeoverAllowed = true;
    private long takeoverWindowStart;
    private int takeoversInWindow;

    PronounDisplay(Pronouns module) {
        this.module = module;
    }

    void apply(Player player, PronounOption option) {
        if (module.deferToTab()) {
            return;
        }
        UUID playerId = player.getUniqueId();
        Component nametag = option != null && module.config().getBoolean("nametag.enabled", true)
                ? module.tag(option, "nametag.format") : null;
        if (nametag == null) {
            nametags.remove(playerId);
        } else {
            nametags.put(playerId, new Nametag(player.getName(), nametag));
        }
        syncNametags();
        Component tabTag = option != null && module.config().getBoolean("tablist.enabled", true)
                ? module.tag(option, "tablist.format") : null;
        if (tabTag == null) {
            tabTags.remove(playerId);
        } else {
            tabTags.put(playerId, tabTag);
        }
        applyTabName(player, tabTag);
    }

    void forget(Player player) {
        UUID playerId = player.getUniqueId();
        tabNames.remove(playerId);
        tabTags.remove(playerId);
        if (nametags.remove(playerId) != null) {
            syncNametags();
        }
    }

    void refreshAll() {
        if (module.deferToTab()) {
            return;
        }
        syncNametags();
        for (Player online : Bukkit.getOnlinePlayers()) {
            Component tabTag = tabTags.get(online.getUniqueId());
            if (tabTag != null) {
                module.scheduler().runFor(online, () -> keepTabName(online, tabTag));
            }
        }
    }

    void clearAll() {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (Bukkit.isOwnedByCurrentRegion(online)) {
                applyTabName(online, null);
            }
        }
        tabNames.clear();
        tabTags.clear();
        nametags.clear();
        syncNametags();
        borrowed.clear();
    }

    private void syncNametags() {
        if (!scoreboardSupported) {
            return;
        }
        try {
            for (Scoreboard board : boards()) {
                syncBoard(board);
            }
        } catch (UnsupportedOperationException | IllegalStateException unavailable) {
            scoreboardSupported = false;
            module.plugin().getLogger().warning("This server does not allow scoreboard teams from plugins (Folia), "
                    + "so pronouns are not added to nametags. Use TAB with %pronounsnametags_tag% instead.");
        }
    }

    private Set<Scoreboard> boards() {
        Set<Scoreboard> boards = Collections.newSetFromMap(new IdentityHashMap<>());
        boards.add(Bukkit.getScoreboardManager().getMainScoreboard());
        for (Player online : Bukkit.getOnlinePlayers()) {
            boards.add(online.getScoreboard());
        }
        return boards;
    }

    private void syncBoard(Scoreboard board) {
        Set<String> wanted = new HashSet<>();
        for (Map.Entry<UUID, Nametag> entry : nametags.entrySet()) {
            Nametag nametag = entry.getValue();
            String teamName = teamName(entry.getKey());
            Team own = board.getTeam(teamName);
            Team found = board.getEntryTeam(nametag.entry());
            Team current = found == null || found.getName().equals(teamName) ? null : found;
            if (current != null && !takeOver(current)) {
                continue;
            }
            wanted.add(teamName);
            if (own == null) {
                own = board.registerNewTeam(teamName);
            }
            if (current != null) {
                copySettings(current, own);
                borrowed.put(teamName, new Borrowed(current.prefix(), current.suffix()));
            }
            Borrowed kept = borrowed.get(teamName);
            Component suffix = kept == null ? nametag.suffix() : kept.suffix().append(nametag.suffix());
            if (!suffix.equals(own.suffix())) {
                own.suffix(suffix);
            }
            if (!own.hasEntry(nametag.entry())) {
                own.addEntry(nametag.entry());
            }
        }
        for (Team team : new ArrayList<>(board.getTeams())) {
            if (team.getName().startsWith(TEAM_PREFIX) && !wanted.contains(team.getName())) {
                team.unregister();
            }
        }
    }

    private boolean takeOver(Team foreign) {
        if (!takeoverAllowed || !module.config().getBoolean("nametag.take-over-teams", true)) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - takeoverWindowStart > TAKEOVER_WINDOW_MILLIS) {
            takeoverWindowStart = now;
            takeoversInWindow = 0;
        }
        if (++takeoversInWindow > TAKEOVER_LIMIT) {
            takeoverAllowed = false;
            module.plugin().getLogger().warning("Another plugin keeps putting players back in its team " + foreign.getName()
                    + ", so pronouns are no longer added to nametags until the next reload. "
                    + "Turn off that plugin's nametag teams or set nametag.take-over-teams to false.");
            return false;
        }
        return true;
    }

    private static void copySettings(Team from, Team to) {
        if (from.hasColor() && from.color() instanceof NamedTextColor named) {
            to.color(named);
        }
        to.prefix(from.prefix());
        to.setAllowFriendlyFire(from.allowFriendlyFire());
        to.setCanSeeFriendlyInvisibles(from.canSeeFriendlyInvisibles());
        for (Team.Option option : Team.Option.values()) {
            to.setOption(option, from.getOption(option));
        }
    }

    private static String teamName(UUID playerId) {
        return TEAM_PREFIX + playerId.toString().replace("-", "").substring(0, TEAM_ID_LENGTH);
    }

    private void keepTabName(Player player, Component tag) {
        if (!player.isOnline() || !tag.equals(tabTags.get(player.getUniqueId()))) {
            return;
        }
        TabName previous = tabNames.get(player.getUniqueId());
        if (previous == null || !previous.applied().equals(player.playerListName())) {
            applyTabName(player, tag);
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
