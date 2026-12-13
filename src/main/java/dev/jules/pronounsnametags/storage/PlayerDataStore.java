package dev.jules.pronounsnametags.storage;

import dev.jules.pronounsnametags.config.YamlFiles;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class PlayerDataStore<T> {

    public interface Codec<T> {

        T create();

        T read(ConfigurationSection section);

        void write(T value, ConfigurationSection section);
    }

    private static final String DATA_VERSION_KEY = "data-version";
    private static final int DATA_VERSION = 1;
    private static final String EXTENSION = ".yml";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

    private final Logger logger;
    private final File directory;
    private final Codec<T> codec;
    private final Object ioLock = new Object();
    private final Map<UUID, T> cache = new ConcurrentHashMap<>();
    private final Set<UUID> dirty = ConcurrentHashMap.newKeySet();

    public PlayerDataStore(Logger logger, File directory, Codec<T> codec) {
        this.logger = logger;
        this.directory = directory;
        this.codec = codec;
    }

    public void loadBlocking(UUID id) {
        if (!cache.containsKey(id)) {
            cache.putIfAbsent(id, read(id));
        }
    }

    public T getIfLoaded(UUID id) {
        return cache.get(id);
    }

    public void put(UUID id, T value) {
        cache.put(id, value);
        dirty.add(id);
    }

    public void flush(UUID id) {
        if (!dirty.remove(id)) {
            return;
        }
        T value = cache.get(id);
        if (value != null) {
            write(id, value);
        }
    }

    public void flushAll() {
        for (UUID id : new ArrayList<>(dirty)) {
            flush(id);
        }
    }

    public void unload(UUID id) {
        if (!dirty.contains(id)) {
            cache.remove(id);
        }
    }


    public void clear() {
        cache.clear();
        dirty.clear();
    }

    private T read(UUID id) {
        File file = fileOf(id);
        synchronized (ioLock) {
            if (!file.isFile()) {
                return codec.create();
            }
            YamlConfiguration configuration = new YamlConfiguration();
            try {
                configuration.load(file);
                return codec.read(configuration);
            } catch (Exception failure) {
                setAside(file, failure);
                return codec.create();
            }
        }
    }

    private void write(UUID id, T value) {
        YamlConfiguration configuration = new YamlConfiguration();
        configuration.set(DATA_VERSION_KEY, DATA_VERSION);
        codec.write(value, configuration);
        synchronized (ioLock) {
            try {
                YamlFiles.writeAtomically(fileOf(id).toPath(), configuration.saveToString());
            } catch (IOException failure) {
                dirty.add(id);
                logger.log(Level.WARNING, "Could not save player data " + id, failure);
            }
        }
    }

    private void setAside(File file, Exception cause) {
        Path source = file.toPath();
        Path kept = source.resolveSibling(file.getName() + ".corrupt-" + LocalDateTime.now().format(STAMP));
        try {
            Files.move(source, kept);
            logger.log(Level.WARNING, "Player data " + source.getFileName() + " is corrupt. It was kept as "
                    + kept.getFileName() + " and the player starts with no selection.", cause);
        } catch (IOException failure) {
            logger.log(Level.WARNING, "Player data " + source.getFileName()
                    + " is corrupt and could not be moved aside; it is left untouched.", cause);
        }
    }

    private File fileOf(UUID id) {
        return new File(directory, id + EXTENSION);
    }
}
