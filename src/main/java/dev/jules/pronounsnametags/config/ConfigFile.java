package dev.jules.pronounsnametags.config;

import dev.jules.pronounsnametags.update.DataUpdater;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

public final class ConfigFile {

    private static final String VERSION_KEY = "config-version";
    private static final Map<String, Set<String>> FREE_FORM_SECTIONS = Map.of("config.yml", Set.of("modules"),
            "modules/Pronouns/pronouns.yml", Set.of("pronouns"));

    private final Plugin plugin;
    private final String resourcePath;
    private final File file;
    private volatile YamlConfiguration configuration;

    public ConfigFile(Plugin plugin, String resourcePath) {
        this.plugin = plugin;
        this.resourcePath = resourcePath;
        this.file = new File(plugin.getDataFolder(), resourcePath);
    }

    public int load() {
        if (!file.exists() && plugin.getResource(resourcePath) != null) {
            plugin.saveResource(resourcePath, false);
        }
        String bundled = readBundled();
        YamlConfiguration defaults = bundled == null ? null : parse(bundled);
        if (defaults == null) {
            configuration = YamlFiles.load(file, plugin.getLogger());
            return 0;
        }
        YamlConfiguration current = new YamlConfiguration();
        boolean malformed = false;
        try {
            current.load(file);
        } catch (InvalidConfigurationException failure) {
            malformed = true;
            plugin.getLogger().log(Level.WARNING, resourcePath + " is not valid YAML. It was kept as "
                    + file.getName() + ".old and replaced with the default file.", failure);
        } catch (IOException | RuntimeException failure) {
            plugin.getLogger().log(Level.WARNING, "Could not read " + resourcePath
                    + "; defaults are used for this session and the file was left untouched.", failure);
            configuration = new YamlConfiguration();
            configuration.setDefaults(defaults);
            return 0;
        }
        int bundledVersion = defaults.getInt(VERSION_KEY, 0);
        if ((!malformed && current.getInt(VERSION_KEY, 0) == bundledVersion) || !DataUpdater.configWritable()) {
            configuration = malformed ? new YamlConfiguration() : current;
            configuration.setDefaults(defaults);
            return 0;
        }
        YamlConfiguration rebuilt = parse(bundled);
        if (rebuilt == null) {
            configuration = current;
            configuration.setDefaults(defaults);
            return 0;
        }
        int missing = 0;
        if (!malformed) {
            missing = countMissing(current, defaults);
            List<String> dropped = overlay(rebuilt, current, FREE_FORM_SECTIONS.getOrDefault(resourcePath, Set.of()));
            if (!dropped.isEmpty()) {
                plugin.getLogger().info("Removed " + dropped.size() + " option(s) from " + resourcePath
                        + " that no longer exist: " + String.join(", ", dropped));
            }
        }
        keepPrevious();
        configuration = rebuilt;
        if (malformed) {
            writeBundled(bundled);
        } else {
            save();
            plugin.getLogger().info("Updated " + resourcePath + " to config-version " + bundledVersion + " with "
                    + missing + " new option(s); existing values were kept.");
        }
        configuration.setDefaults(defaults);
        return missing;
    }

    private String readBundled() {
        InputStream stream = plugin.getResource(resourcePath);
        if (stream == null) {
            return null;
        }
        try (stream) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            plugin.getLogger().log(Level.WARNING, "Could not read the bundled " + resourcePath, failure);
            return null;
        }
    }

    private YamlConfiguration parse(String content) {
        YamlConfiguration parsed = new YamlConfiguration();
        try {
            parsed.loadFromString(content);
            return parsed;
        } catch (InvalidConfigurationException failure) {
            plugin.getLogger().log(Level.WARNING, "The bundled " + resourcePath + " is not valid YAML", failure);
            return null;
        }
    }

    private static List<String> overlay(YamlConfiguration template, ConfigurationSection existing,
                                        Set<String> freeFormSections) {
        for (String section : freeFormSections) {
            if (!existing.contains(section, true)) {
                continue;
            }
            List<String> comments = template.getComments(section);
            List<String> inlineComments = template.getInlineComments(section);
            template.set(section, null);
            if (existing.isConfigurationSection(section)) {
                template.createSection(section);
            } else {
                template.set(section, existing.get(section));
            }
            template.setComments(section, comments);
            template.setInlineComments(section, inlineComments);
        }
        List<String> dropped = new ArrayList<>();
        for (String key : existing.getKeys(true)) {
            if (key.equals(VERSION_KEY)) {
                continue;
            }
            boolean section = existing.isConfigurationSection(key);
            if (isUnder(key, freeFormSections)) {
                if (section) {
                    if (!template.isConfigurationSection(key)) {
                        template.createSection(key);
                    }
                } else {
                    template.set(key, existing.get(key));
                }
                continue;
            }
            if (!template.contains(key, true) || section != template.isConfigurationSection(key)) {
                if (!droppedParent(key, dropped)) {
                    dropped.add(key);
                }
                continue;
            }
            if (!section) {
                template.set(key, existing.get(key));
            }
        }
        return dropped;
    }

    private static boolean isUnder(String key, Set<String> sections) {
        for (String section : sections) {
            if (key.equals(section) || key.startsWith(section + ".")) {
                return true;
            }
        }
        return false;
    }

    private static boolean droppedParent(String key, List<String> dropped) {
        for (String parent : dropped) {
            if (key.startsWith(parent + ".")) {
                return true;
            }
        }
        return false;
    }

    private void keepPrevious() {
        if (!file.isFile()) {
            return;
        }
        Path previous = file.toPath().resolveSibling(file.getName() + ".old");
        try {
            Files.copy(file.toPath(), previous, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException failure) {
            plugin.getLogger().log(Level.WARNING, "Could not keep a copy of " + resourcePath + " as "
                    + previous.getFileName(), failure);
        }
    }

    private static int countMissing(ConfigurationSection target, ConfigurationSection defaults) {
        int missing = 0;
        for (String key : defaults.getKeys(true)) {
            if (isMissing(target, key)) {
                missing++;
            }
        }
        return missing;
    }

    private static boolean isMissing(ConfigurationSection target, String key) {
        return !target.contains(key, true) && !underScalar(target, key);
    }

    public static int mergeMissing(ConfigurationSection target, ConfigurationSection defaults) {
        int added = 0;
        for (String key : defaults.getKeys(true)) {
            if (!isMissing(target, key)) {
                continue;
            }
            Object value = defaults.get(key);
            if (value instanceof ConfigurationSection) {
                target.createSection(key);
            } else {
                target.set(key, value);
            }
            target.setComments(key, defaults.getComments(key));
            target.setInlineComments(key, defaults.getInlineComments(key));
            added++;
        }
        return added;
    }

    private static boolean underScalar(ConfigurationSection target, String key) {
        int dot = key.lastIndexOf('.');
        while (dot > 0) {
            String parent = key.substring(0, dot);
            if (target.contains(parent, true)) {
                return !target.isConfigurationSection(parent);
            }
            dot = parent.lastIndexOf('.');
        }
        return false;
    }

    private void writeBundled(String bundled) {
        try {
            YamlFiles.writeAtomically(file.toPath(), bundled);
        } catch (IOException failure) {
            plugin.getLogger().log(Level.WARNING, "Could not write the default " + resourcePath, failure);
        }
    }

    public void save() {
        try {
            YamlFiles.save(configuration, file);
        } catch (IOException failure) {
            plugin.getLogger().log(Level.WARNING, "Could not update " + resourcePath, failure);
        }
    }

    public YamlConfiguration get() {
        if (configuration == null) {
            load();
        }
        return configuration;
    }
}
