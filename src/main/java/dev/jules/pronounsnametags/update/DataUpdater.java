package dev.jules.pronounsnametags.update;

import dev.jules.pronounsnametags.config.ConfigFile;
import dev.jules.pronounsnametags.config.YamlFiles;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.CopyOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.jar.JarFile;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;

public final class DataUpdater {

    private static final String SCHEMA_FILE = "schema.yml";
    private static final String SCHEMA_KEY = "schema-version";
    private static final String BACKUP_FOLDER = "backups";
    private static final String KEEP_BACKUPS_KEY = "updates.keep-backups";
    private static final int DEFAULT_KEEP_BACKUPS = 5;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS");
    private static final Pattern BACKUP_NAME = Pattern.compile("\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}-\\d{3}_.+");

    private static volatile boolean safeMode;

    private record Merge(int created, int added) {
    }

    private final Plugin plugin;
    private final File jar;
    private final Path dataFolder;
    private final Logger logger;

    public DataUpdater(Plugin plugin, File jar) {
        this.plugin = plugin;
        this.jar = jar;
        this.dataFolder = plugin.getDataFolder().toPath();
        this.logger = plugin.getLogger();
    }

    public static boolean configWritable() {
        return !safeMode;
    }

    public void run() {
        safeMode = false;
        try {
            update();
        } catch (Throwable ex) {
            safeMode = true;
            logger.log(Level.SEVERE, "The data folder update failed. PronounsNametags keeps running, but it will not add or "
                    + "rewrite any config option until the next restart. Fix the cause below and restart.", ex);
        }
    }

    private void update() throws IOException {
        Files.createDirectories(dataFolder);
        Path schemaFile = dataFolder.resolve(SCHEMA_FILE);
        int bundled = Migrations.SCHEMA_VERSION;
        boolean fresh = !Files.exists(schemaFile) && isEmpty(dataFolder);
        int stored = fresh ? bundled : storedVersion(schemaFile);
        if (stored > bundled) {
            safeMode = true;
            logger.warning("The data folder uses schema " + stored + " but this jar only knows schema " + bundled
                    + ". It looks like an older PronounsNametags was installed over a newer one, so nothing in the data folder "
                    + "is created, merged or migrated. Install the newer jar again to leave this safe mode.");
            return;
        }
        Path backup = null;
        int applied = 0;
        if (stored < bundled) {
            backup = backup(stored, bundled);
            applied = migrate(stored, backup);
        }
        Merge merge = mergeBundledFiles();
        if (stored < bundled || !Files.exists(schemaFile)) {
            writeVersion(schemaFile, bundled);
        }
        if (fresh) {
            logger.info("Created the PronounsNametags data folder (schema " + bundled + ", " + merge.created() + " files).");
        } else if (stored < bundled) {
            logger.info("Updated the data folder from schema " + stored + " to " + bundled + ": "
                    + applied + " migration step(s), " + merge.created() + " new file(s), "
                    + merge.added() + " new option(s). Backup: " + dataFolder.relativize(backup) + ".");
        }
    }

    private static boolean isEmpty(Path folder) throws IOException {
        try (Stream<Path> entries = Files.list(folder)) {
            return entries.findAny().isEmpty();
        }
    }

    private int storedVersion(Path schemaFile) {
        return Math.max(0, YamlFiles.load(schemaFile.toFile(), logger).getInt(SCHEMA_KEY, 0));
    }

    private void writeVersion(Path schemaFile, int version) throws IOException {
        YamlConfiguration schema = new YamlConfiguration();
        schema.options().setHeader(List.of("Managed by PronounsNametags. Do not edit: it decides which data migrations run."));
        schema.set(SCHEMA_KEY, version);
        YamlFiles.save(schema, schemaFile.toFile());
    }

    private int migrate(int stored, Path backup) throws IOException {
        try {
            return Migrations.migrate(stored, dataFolder, logger);
        } catch (IOException | RuntimeException ex) {
            restore(backup);
            throw new IOException("Migration from schema " + stored + " failed; the data folder was restored from "
                    + dataFolder.relativize(backup), ex);
        }
    }

    private Merge mergeBundledFiles() throws IOException {
        List<String> resources;
        try (JarFile archive = new JarFile(jar)) {
            resources = archive.stream()
                    .filter(entry -> !entry.isDirectory())
                    .map(ZipEntry::getName)
                    .filter(name -> name.endsWith(".yml") && !name.equals("plugin.yml")
                            && !name.equals("paper-plugin.yml"))
                    .sorted()
                    .toList();
        }
        int created = 0;
        int added = 0;
        for (String resource : resources) {
            boolean existed = Files.exists(dataFolder.resolve(resource));
            try {
                added += new ConfigFile(plugin, resource).load();
                if (!existed) {
                    created++;
                }
            } catch (RuntimeException ex) {
                logger.log(Level.WARNING, "Could not bring " + resource + " up to date.", ex);
            }
        }
        return new Merge(created, added);
    }

    private Path backup(int from, int to) throws IOException {
        Path root = dataFolder.resolve(BACKUP_FOLDER);
        Path target = root.resolve(LocalDateTime.now().format(STAMP) + "_schema-" + from + "-to-" + to);
        try {
            copyTree(dataFolder, target, root, StandardCopyOption.COPY_ATTRIBUTES);
        } catch (IOException | RuntimeException ex) {
            throw new IOException("Could not back up the data folder to " + dataFolder.relativize(target)
                    + "; nothing was migrated", ex);
        }
        prune(root, keepBackups());
        return target;
    }

    private int keepBackups() {
        File config = dataFolder.resolve("config.yml").toFile();
        return Math.max(1, YamlFiles.load(config, logger).getInt(KEEP_BACKUPS_KEY, DEFAULT_KEEP_BACKUPS));
    }

    private void prune(Path root, int keep) {
        try (Stream<Path> entries = Files.list(root)) {
            List<Path> backups = entries
                    .filter(Files::isDirectory)
                    .filter(path -> BACKUP_NAME.matcher(path.getFileName().toString()).matches())
                    .sorted(Comparator.reverseOrder())
                    .toList();
            for (Path old : backups.subList(Math.min(keep, backups.size()), backups.size())) {
                deleteTree(old);
            }
        } catch (IOException | RuntimeException ex) {
            logger.log(Level.WARNING, "Could not delete old backups in " + root, ex);
        }
    }

    private void restore(Path backup) {
        try {
            copyTree(backup, dataFolder, null, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
        } catch (IOException | RuntimeException ex) {
            logger.log(Level.SEVERE, "Could not restore the data folder automatically. Copy the contents of "
                    + backup + " back into " + dataFolder + " by hand before the next start.", ex);
        }
    }

    private static void copyTree(Path from, Path to, Path skip, CopyOption... options) throws IOException {
        try (Stream<Path> walk = Files.walk(from)) {
            for (Path source : (Iterable<Path>) walk::iterator) {
                if (skip != null && source.startsWith(skip)) {
                    continue;
                }
                Path destination = to.resolve(from.relativize(source));
                if (Files.isDirectory(source)) {
                    Files.createDirectories(destination);
                } else {
                    Files.copy(source, destination, options);
                }
            }
        }
    }

    private static void deleteTree(Path root) throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path path : (Iterable<Path>) walk.sorted(Comparator.reverseOrder())::iterator) {
                Files.deleteIfExists(path);
            }
        }
    }
}
