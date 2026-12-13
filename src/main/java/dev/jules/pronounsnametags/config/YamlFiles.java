package dev.jules.pronounsnametags.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class YamlFiles {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

    private YamlFiles() {
    }

    public static YamlConfiguration load(File file, Logger logger) {
        YamlConfiguration configuration = new YamlConfiguration();
        if (file == null || !file.isFile()) {
            return configuration;
        }
        try {
            configuration.load(file);
            return configuration;
        } catch (IOException | InvalidConfigurationException | RuntimeException failure) {
            setAside(file, failure, logger);
            return new YamlConfiguration();
        }
    }

    public static void save(FileConfiguration configuration, File file) throws IOException {
        writeAtomically(file.toPath(), configuration.saveToString());
    }

    public static void writeAtomically(Path target, String content) throws IOException {
        Path parent = target.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temporary = target.resolveSibling(target.getFileName() + "."
                + Thread.currentThread().threadId() + "-" + System.nanoTime() + ".tmp");
        try {
            Files.writeString(temporary, content, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void setAside(File file, Exception cause, Logger logger) {
        Path source = file.toPath();
        Path kept = source.resolveSibling(file.getName() + ".broken-" + LocalDateTime.now().format(STAMP));
        try {
            Files.move(source, kept);
            logger.log(Level.SEVERE, "Could not read " + source + "; it was kept as "
                    + kept.getFileName() + " for recovery and defaults are used instead.", cause);
        } catch (IOException failure) {
            logger.log(Level.SEVERE, "Could not read " + source
                    + " and could not set it aside; defaults are used for this session.", cause);
        }
    }
}
