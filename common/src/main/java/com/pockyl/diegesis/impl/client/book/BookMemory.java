package com.pockyl.diegesis.impl.client.book;

import net.minecraft.client.Minecraft;

import com.pockyl.diegesis.DiegesisMod;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * What the player left the books as, kept on the client between games in {@code config/diegesis-book.properties}: open or
 * shut, the tab chosen, the recipes made lately (each under its source's {@code memory} name), the open book's size and
 * place (one for every book), and where a tracked hand left a book (per station type).
 */
public final class BookMemory {
    private static final String FILE = com.pockyl.diegesis.api.Diegesis.MOD_ID + "-book.properties";
    private static Properties values;

    private BookMemory() {
    }

    public static synchronized String get(String key) {
        return values().getProperty(key);
    }

    /** Keeps {@code value} under {@code key}; null removes the key. */
    public static synchronized void put(String key, String value) {
        Properties all = values();
        if (value == null ? all.remove(key) == null : value.equals(all.setProperty(key, value))) {
            return;
        }
        Path path = path();
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                all.store(writer, "How the player left the Diegesis books; written by the game.");
            }
        } catch (IOException exception) {
            DiegesisMod.LOGGER.warn("Could not write {}", path, exception);
        }
    }

    private static Properties values() {
        if (values == null) {
            values = new Properties();
            Path path = path();
            if (Files.exists(path)) {
                try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                    values.load(reader);
                } catch (IOException | IllegalArgumentException exception) {
                    DiegesisMod.LOGGER.warn("Could not read {}", path, exception);
                }
            }
        }
        return values;
    }

    private static Path path() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve(FILE);
    }
}
