package dev.jules.pronounsnametags.modules.Pronouns;

import dev.jules.pronounsnametags.PronounsNametags;
import dev.jules.pronounsnametags.config.ConfigFile;
import dev.jules.pronounsnametags.integration.LuckPermsHook;
import dev.jules.pronounsnametags.module.Module;
import dev.jules.pronounsnametags.storage.PlayerDataStore;
import dev.jules.pronounsnametags.utils.Text;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginManager;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public final class Pronouns extends Module implements Listener {

    private static final String OPTIONS_FILE = "modules/Pronouns/pronouns.yml";
    private static final String DEFAULT_TAG = " %color%[%pronouns%]";
    private static final Pattern TEXTURE_HASH = Pattern.compile("[0-9a-fA-F]{32,128}");
    private static final Pattern OPTION_ID = Pattern.compile("[a-z0-9_-]{1,32}");
    private static final String TEXTURE_URL = "http://textures.minecraft.net/texture/";
    private static final String CUSTOM_ID = "+custom";
    private static final Pattern CUSTOM_TEXT = Pattern.compile("[\\p{L}\\p{N} /'.-]+");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private final Map<UUID, Long> lastClick = new ConcurrentHashMap<>();
    private final Set<String> optionPermissions = ConcurrentHashMap.newKeySet();
    private final LuckPermsHook luckPerms = new LuckPermsHook();
    private final PronounHeads heads = new PronounHeads(this);
    private final PronounDisplay display = new PronounDisplay(this);
    private final PronounCustomPrompt customPrompt = new PronounCustomPrompt(this);

    private volatile PlayerDataStore<PronounSelection> store;
    private volatile Map<String, PronounOption> options = Map.of();
    private volatile long clickCooldownMillis;
    private volatile boolean deferToTab;
    private volatile TextColor customColor = TextColor.color(0xC084FC);

    public Pronouns(PronounsNametags plugin) {
        super(plugin);
    }

    @Override
    protected void onEnable() {
        clickCooldownMillis = Math.clamp(config().getLong("gui.click-cooldown-millis", 250L), 0L, 5_000L);
        deferToTab = plugin().getConfig().getBoolean("integrations.tab.defer", true)
                && Bukkit.getPluginManager().isPluginEnabled("TAB");
        if (deferToTab) {
            plugin().getLogger().info("TAB is installed, so nametags and the tab list are left to TAB. "
                    + "Add %pronounsnametags_tag% to your TAB config to show pronouns there.");
        }
        options = loadOptions();
        TextColor configuredCustomColor = TextColor.fromHexString(config().getString("custom.color", "#C084FC").trim());
        customColor = configuredCustomColor == null ? TextColor.color(0xC084FC) : configuredCustomColor;
        heads.prepare(options.values());
        store = new PlayerDataStore<>(plugin().getLogger(), new File(dataFolder(), "players"), PronounSelection.CODEC);
        listen(this);
        listen(new PronounChatListener(this));
        listen(customPrompt);
        command(new PronounsMenuCommand(this,
                config().getString("command.name", "pronouns"),
                config().getString("command.description", "Choose your pronouns"),
                List.copyOf(config().getStringList("command.aliases"))),
                config().getString("command.permission", "pronounsnametags.pronouns"));
        long autosaveTicks = Math.clamp(config().getLong("autosave-seconds", 300L), 30L, 86_400L) * 20L;
        PlayerDataStore<PronounSelection> activeStore = store;
        track(scheduler().runAsyncTimer(activeStore::flushAll, autosaveTicks, autosaveTicks));
        if (!deferToTab) {
            long refreshTicks = Math.clamp(config().getLong("refresh-ticks", 1L), 1L, 1200L);
            track(scheduler().runGlobalTimer(display::refreshAll, refreshTicks, refreshTicks));
        }
        if (plugin().getConfig().getBoolean("integrations.luckperms.enabled", true)) {
            luckPerms.watch(plugin(), this::refreshLater);
        }
        for (Player online : Bukkit.getOnlinePlayers()) {
            UUID playerId = online.getUniqueId();
            scheduler().runAsync(() -> {
                activeStore.loadBlocking(playerId);
                refresh(online);
            });
        }
    }

    @Override
    protected void onDisable() {
        luckPerms.unwatch();
        for (Player online : Bukkit.getOnlinePlayers()) {
            applyLuckPermsSuffix(online.getUniqueId(), null);
        }
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (Bukkit.isOwnedByCurrentRegion(online)
                    && online.getOpenInventory().getTopInventory().getHolder(false) instanceof PronounsGui) {
                online.closeInventory();
            }
        }
        display.clearAll();
        PlayerDataStore<PronounSelection> activeStore = store;
        if (activeStore != null) {
            activeStore.flushAll();
            activeStore.clear();
        }
        PluginManager pluginManager = Bukkit.getPluginManager();
        for (String permission : optionPermissions) {
            pluginManager.removePermission(permission);
        }
        optionPermissions.clear();
        lastClick.clear();
        customPrompt.clear();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() == AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            store.loadBlocking(event.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLoginResolved(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            store.unload(event.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (store.getIfLoaded(player.getUniqueId()) == null) {
            PlayerDataStore<PronounSelection> activeStore = store;
            scheduler().runAsync(() -> {
                activeStore.loadBlocking(player.getUniqueId());
                refresh(player);
            });
            return;
        }
        scheduler().runForLater(player, () -> applyDisplay(player), 2L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        display.forget(player);
        lastClick.remove(playerId);
        PlayerDataStore<PronounSelection> activeStore = store;
        scheduler().runAsyncLater(() -> {
            activeStore.flush(playerId);
            if (Bukkit.getPlayer(playerId) == null) {
                activeStore.unload(playerId);
            }
        }, 20L);
    }

    public List<String> optionIds() {
        return List.copyOf(options.keySet());
    }

    public PronounOption option(String id) {
        return id == null ? null : options.get(id.toLowerCase(Locale.ROOT));
    }

    public PronounOption selected(UUID playerId) {
        PlayerDataStore<PronounSelection> activeStore = store;
        PronounSelection selection = activeStore == null ? null : activeStore.getIfLoaded(playerId);
        if (selection == null || selection.isEmpty()) {
            return null;
        }
        if (selection.isCustom()) {
            return customEnabled() ? customOption(selection.custom()) : null;
        }
        return options.get(selection.optionId());
    }

    public void select(UUID playerId, PronounOption option) {
        store(playerId, option == null ? PronounSelection.NONE : PronounSelection.option(option.id()));
    }

    void selectCustom(UUID playerId, String text) {
        store(playerId, PronounSelection.custom(text));
    }

    boolean customEnabled() {
        return config().getBoolean("custom.enabled", true);
    }

    int customMaxLength() {
        return Math.clamp(config().getInt("custom.max-length", 20), 1, 32);
    }

    void promptCustom(Player player) {
        customPrompt.begin(player);
    }

    String cleanCustom(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = SPACES.matcher(raw.trim()).replaceAll(" ");
        if (cleaned.isEmpty() || cleaned.length() > customMaxLength() || !CUSTOM_TEXT.matcher(cleaned).matches()) {
            return null;
        }
        return cleaned;
    }

    private PronounOption customOption(String text) {
        String[] parts = text.split("/", -1);
        return new PronounOption(CUSTOM_ID, text, customColor, "", "", List.of(), -1, "",
                parts[0].trim(),
                parts.length > 1 ? parts[1].trim() : "",
                parts.length > 2 ? parts[2].trim() : "");
    }

    private void store(UUID playerId, PronounSelection selection) {
        PlayerDataStore<PronounSelection> activeStore = store;
        activeStore.put(playerId, selection);
        scheduler().runAsync(() -> {
            activeStore.flush(playerId);
            if (Bukkit.getPlayer(playerId) == null) {
                activeStore.unload(playerId);
            }
        });
        Player online = Bukkit.getPlayer(playerId);
        if (online != null) {
            refresh(online);
        }
    }

    public String placeholderTag(PronounOption option) {
        String format = config().getString("placeholders.tag-format", DEFAULT_TAG);
        return format.replace("%color%", option.legacyColor()).replace("%pronouns%", option.display());
    }

    Component tag(PronounOption option, String path) {
        String format = config().getString(path, DEFAULT_TAG);
        if (Text.isBlank(format)) {
            return Component.empty();
        }
        return Text.parse(format.replace("%color%", option.legacyColor()), "%pronouns%", option.display());
    }

    String luckPermsPrefix(UUID playerId) {
        return plugin().getConfig().getBoolean("integrations.luckperms.enabled", true) ? luckPerms.prefix(playerId) : "";
    }

    boolean deferToTab() {
        return deferToTab;
    }

    PronounHeads heads() {
        return heads;
    }

    List<PronounOption> visibleOptions(Player viewer) {
        List<PronounOption> visible = new ArrayList<>();
        for (PronounOption option : options.values()) {
            if (option.visibleTo(viewer)) {
                visible.add(option);
            }
        }
        return visible;
    }

    void open(Player player) {
        new PronounsGui(this, player).open(player);
    }

    boolean tryClick(UUID playerId) {
        long now = System.currentTimeMillis();
        Long previous = lastClick.get(playerId);
        if (previous != null && now - previous < clickCooldownMillis) {
            return false;
        }
        lastClick.put(playerId, now);
        return true;
    }

    void playSound(Player player, String path) {
        ConfigurationSection section = config().getConfigurationSection(path);
        if (section == null || !section.getBoolean("enabled", true)) {
            return;
        }
        String name = section.getString("name", "");
        if (Text.isBlank(name)) {
            return;
        }
        NamespacedKey key = NamespacedKey.fromString(name.trim().toLowerCase(Locale.ROOT));
        if (key == null) {
            plugin().getLogger().warning("Sound " + name + " at " + path + " is not a valid sound key.");
            return;
        }
        player.playSound(Sound.sound(key, Sound.Source.MASTER,
                (float) Math.clamp(section.getDouble("volume", 1.0), 0.0, 10.0),
                (float) Math.clamp(section.getDouble("pitch", 1.0), 0.5, 2.0)));
    }

    private void refresh(Player player) {
        scheduler().runFor(player, () -> applyDisplay(player));
    }

    private void refreshLater(UUID playerId) {
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) {
            scheduler().runForLater(player, () -> applyDisplay(player), 2L);
        }
    }

    private void applyDisplay(Player player) {
        if (isRunning() && player.isOnline()) {
            PronounOption option = selected(player.getUniqueId());
            display.apply(player, option);
            applyLuckPermsSuffix(player.getUniqueId(), option);
        }
    }

    private void applyLuckPermsSuffix(UUID playerId, PronounOption option) {
        if (!plugin().getConfig().getBoolean("integrations.luckperms.enabled", true)) {
            return;
        }
        boolean enabled = plugin().getConfig().getBoolean("integrations.luckperms.suffix.enabled", true);
        int priority = plugin().getConfig().getInt("integrations.luckperms.suffix.priority", 100);
        luckPerms.suffix(playerId, enabled && option != null ? placeholderTag(option) : "", priority);
    }

    private Map<String, PronounOption> loadOptions() {
        ConfigFile file = new ConfigFile(plugin(), OPTIONS_FILE);
        file.load();
        ConfigurationSection section = file.get().getConfigurationSection("pronouns");
        Map<String, PronounOption> loaded = new LinkedHashMap<>();
        if (section == null) {
            plugin().getLogger().warning(OPTIONS_FILE + " has no pronouns section; the menu is empty.");
            return Map.of();
        }
        PluginManager pluginManager = Bukkit.getPluginManager();
        for (String key : section.getKeys(false)) {
            ConfigurationSection entry = section.getConfigurationSection(key);
            PronounOption option = entry == null ? null : parseOption(key, entry);
            if (option == null) {
                continue;
            }
            if (loaded.putIfAbsent(option.id(), option) != null) {
                plugin().getLogger().warning("Pronouns " + key + " in " + OPTIONS_FILE
                        + " uses an id that is already taken and was skipped.");
                continue;
            }
            if (!option.permission().isEmpty() && pluginManager.getPermission(option.permission()) == null) {
                pluginManager.addPermission(new Permission(option.permission(),
                        "Shows the " + option.display() + " pronouns in the menu.", PermissionDefault.FALSE));
                optionPermissions.add(option.permission());
            }
        }
        plugin().getLogger().info("Loaded " + loaded.size() + " pronoun option(s).");
        return Collections.unmodifiableMap(loaded);
    }

    private PronounOption parseOption(String key, ConfigurationSection entry) {
        String id = key.toLowerCase(Locale.ROOT);
        if (!OPTION_ID.matcher(id).matches()) {
            warnSkipped(key, "its id may only use a-z, 0-9, _ and - (up to 32 characters)");
            return null;
        }
        String display = entry.getString("display", "");
        if (Text.isBlank(display) || display.length() > 32) {
            warnSkipped(key, "display must be 1 to 32 characters");
            return null;
        }
        TextColor color = TextColor.fromHexString(entry.getString("color", "").trim());
        if (color == null) {
            warnSkipped(key, "color must look like #RRGGBB");
            return null;
        }
        String texture = normalizeTexture(entry.getString("head.texture", ""));
        if (texture == null) {
            warnSkipped(key, "head.texture is not a texture hash, textures.minecraft.net URL or base64 value");
            return null;
        }
        String owner = entry.getString("head.owner", "").trim();
        if (owner.length() > 16) {
            warnSkipped(key, "head.owner must be a Minecraft name of up to 16 characters");
            return null;
        }
        return new PronounOption(id, display.trim(), color, texture, owner,
                List.copyOf(entry.getStringList("lore")),
                entry.getInt("slot", -1),
                entry.getString("permission", "").trim(),
                entry.getString("subject", "").trim(),
                entry.getString("object", "").trim(),
                entry.getString("possessive", "").trim());
    }

    private void warnSkipped(String key, String reason) {
        plugin().getLogger().warning("Skipped pronouns " + key + " in " + OPTIONS_FILE + ": " + reason + ".");
    }

    private static String normalizeTexture(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            return "";
        }
        if (value.startsWith("http://") || value.startsWith("https://")) {
            int slash = value.lastIndexOf('/');
            if (!value.contains("textures.minecraft.net/texture/") || slash == value.length() - 1) {
                return null;
            }
            value = value.substring(slash + 1);
        }
        if (TEXTURE_HASH.matcher(value).matches()) {
            String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + TEXTURE_URL + value.toLowerCase(Locale.ROOT) + "\"}}}";
            return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        }
        try {
            String decoded = new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
            return decoded.contains("textures.minecraft.net/texture/") ? value : null;
        } catch (IllegalArgumentException notBase64) {
            return null;
        }
    }
}
