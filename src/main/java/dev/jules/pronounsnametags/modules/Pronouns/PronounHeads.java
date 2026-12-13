package dev.jules.pronounsnametags.modules.Pronouns;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

final class PronounHeads {

    private static final String PROFILE_NAME = "pronouns";

    private final Pronouns module;
    private static final long LOOKUP_SPACING_MILLIS = 1_000L;

    private final Map<String, PlayerProfile> profiles = new ConcurrentHashMap<>();
    private final Map<String, PlayerProfile> ownerProfiles = new ConcurrentHashMap<>();

    PronounHeads(Pronouns module) {
        this.module = module;
    }

    void prepare(Collection<PronounOption> options) {
        profiles.clear();
        List<PronounOption> pending = new ArrayList<>();
        for (PronounOption option : options) {
            if (!option.texture().isEmpty()) {
                PlayerProfile profile = Bukkit.createProfile(
                        UUID.nameUUIDFromBytes(option.texture().getBytes(StandardCharsets.UTF_8)), PROFILE_NAME);
                profile.setProperty(new ProfileProperty("textures", option.texture()));
                profiles.put(option.id(), profile);
            } else if (!option.owner().isEmpty()) {
                PlayerProfile cached = ownerProfiles.get(option.owner().toLowerCase(Locale.ROOT));
                if (cached != null) {
                    profiles.put(option.id(), cached);
                } else {
                    pending.add(option);
                }
            }
        }
        if (!pending.isEmpty()) {
            module.scheduler().runAsync(() -> resolveOwners(pending));
        }
    }

    ItemStack head(PronounOption option) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        PlayerProfile profile = profiles.get(option.id());
        if (profile != null) {
            item.editMeta(SkullMeta.class, meta -> meta.setPlayerProfile(profile));
        }
        return item;
    }

    private void resolveOwners(List<PronounOption> pending) {
        for (PronounOption option : pending) {
            if (!module.isRunning()) {
                return;
            }
            String key = option.owner().toLowerCase(Locale.ROOT);
            PlayerProfile cached = ownerProfiles.get(key);
            if (cached != null) {
                profiles.put(option.id(), cached);
                continue;
            }
            try {
                PlayerProfile profile = Bukkit.createProfile(option.owner());
                if (profile.complete(true) && profile.hasTextures()) {
                    ownerProfiles.put(key, profile);
                    profiles.put(option.id(), profile);
                } else {
                    module.plugin().getLogger().warning("Could not load the head of " + option.owner()
                            + " for pronouns " + option.id() + "; a plain head is shown until the next reload.");
                }
                Thread.sleep(LOOKUP_SPACING_MILLIS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException failure) {
                module.plugin().getLogger().log(Level.WARNING, "Could not load the head of " + option.owner()
                        + " for pronouns " + option.id() + "; a plain head is shown until the next reload.", failure);
            }
        }
    }
}
