package dev.jules.pronounsnametags.update;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

public final class Migrations {

    public static final int SCHEMA_VERSION = 1;

    private static final String MODULE_LAYOUT = "create the modules/ folder layout";

    private Migrations() {
    }

    static int migrate(int stored, Path dataFolder, Logger logger) throws IOException {
        int applied = 0;
        if (stored < 1) {
            Files.createDirectories(dataFolder.resolve("modules"));
            logger.info("Applied migration to schema 1: " + MODULE_LAYOUT);
            applied++;
        }
        return applied;
    }
}
