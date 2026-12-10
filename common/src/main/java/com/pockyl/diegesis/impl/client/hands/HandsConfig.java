package com.pockyl.diegesis.impl.client.hands;

import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * The player's choices for working by hand, kept on the client in {@code config/diegesis-hands.properties}; the file is
 * written with the defaults the first time it is read. Read again when it changes, so a choice works without a restart.
 */
public final class HandsConfig {
    private static final String FILE = "diegesis-hands.properties";
    /** {@code hanging}: the inventory board hangs before the station (the default); {@code wrist}: it is at the wrist. */
    private static final String BOARD = "board";
    private static final String WRIST = "wrist";
    /** How often the file is looked at for a change, milliseconds. */
    private static final long LOOK_EVERY = 1000L;

    private static Properties values;
    private static long lookedAt;
    private static long modified = -1L;

    private HandsConfig() {
    }

    /** Whether the inventory board is at the wrist (palm turned to the face shows it) instead of hanging before the station. */
    public static boolean wristBoard() {
        return WRIST.equals(values().getProperty(BOARD, "hanging").trim());
    }

    private static synchronized Properties values() {
        long now = System.currentTimeMillis();
        if (values != null && now - lookedAt < LOOK_EVERY) {
            return values;
        }
        lookedAt = now;
        Path path = Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve(FILE);
        try {
            if (!Files.exists(path)) {
                Files.createDirectories(path.getParent());
                try (Writer writer = Files.newBufferedWriter(path)) {
                    writer.write("# Working stations by hand (VR).\n");
                    writer.write("# board: hanging = the inventory board hangs before the station; wrist = turn the palm of the off hand\n");
                    writer.write("# to the face to see it at the wrist, lower it and it goes.\n");
                    writer.write("board=hanging\n");
                }
            }
            long changed = Files.getLastModifiedTime(path).toMillis();
            if (values == null || changed != modified) {
                Properties read = new Properties();
                try (Reader reader = Files.newBufferedReader(path)) {
                    read.load(reader);
                }
                values = read;
                modified = changed;
            }
        } catch (IOException e) {
            if (values == null) {
                values = new Properties();
            }
        }
        return values;
    }
}
