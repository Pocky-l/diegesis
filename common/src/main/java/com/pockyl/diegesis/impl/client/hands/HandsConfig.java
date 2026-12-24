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
    /**
     * {@code body}: the inventory board hangs before the player's body while a station is open (the default; {@code hanging},
     * the old name, is the same); {@code wrist}: it is at the wrist.
     */
    private static final String BOARD = "board";
    private static final String WRIST = "wrist";
    /**
     * The body board's middle: how high over the floor as a share of the eyes' height over it (the navel or a little under,
     * owner 2026-12-10: so it fits a tall, a short and a seated player and any VR world scale), how far ahead of the eyes in
     * the player's own metres, and its tilt back from upright (degrees). An older file's {@code board_below} and
     * {@code board_height} are no longer read: in VR the player's position is at the headset's height, so a board measured
     * from it hung over the head.
     */
    private static final String LEVEL = "board_level";
    private static final String AHEAD = "board_ahead";
    private static final String TILT = "board_tilt";
    /**
     * How far round the body from straight ahead the body board hangs, degrees, positive to the right: where the player put it
     * by its handle (owner in the headset, 2026-12-13). Moving it by the handle writes this, {@code board_level} and
     * {@code board_ahead}.
     */
    private static final String TURN = "board_turn";
    private static final double LEVEL_DEFAULT = 0.55;
    private static final double AHEAD_DEFAULT = 0.22;
    private static final double TILT_DEFAULT = 60.0;
    /** Whether the body board swings round the body when it hides the worked part of the station; off by default. */
    private static final String ASIDE = "board_aside";
    /** Whether a station opens as soon as a hand or the player comes near ({@link HandOpening}); on by default. */
    private static final String OPEN_NEAR = "open_near";
    /** Whether the body board goes along with the player; off: it stays where it was hung ({@link HandTray}). On by default. */
    private static final String FOLLOW = "board_follow";
    private static final String[][] SWITCHES = {
            {OPEN_NEAR, "# open_near: true = a station opens as soon as your hand comes near it;",
                    "# false = only when you use its block or squeeze a hand right at it."},
            {FOLLOW, "# board_follow: true = the board goes with you as you walk and turn;",
                    "# false = it stays where it appeared until you walk out of its reach. Its handle moves it either way."}};
    /** How often the file is looked at for a change, milliseconds. */
    private static final long LOOK_EVERY = 1000L;

    private static Properties values;
    private static long lookedAt;
    private static long modified = -1L;

    private HandsConfig() {
    }

    /** Whether the inventory board is at the wrist (palm turned to the face shows it) instead of before the body. */
    public static boolean wristBoard() {
        return WRIST.equals(values().getProperty(BOARD, "body").trim());
    }

    /** Whether a station opens as soon as a hand or the player comes near it. Off: by a use of its block or a grip at it. */
    public static boolean openNear() {
        return isOn(values(), OPEN_NEAR);
    }

    /** Whether the body board goes along with the player instead of staying where it was hung. */
    public static boolean boardFollows() {
        return isOn(values(), FOLLOW);
    }

    /** A setting that is on unless the file says {@code false}. */
    public static boolean isOn(Properties of, String key) {
        return !"false".equalsIgnoreCase(of.getProperty(key, "true").trim());
    }

    /** The lines of the switches a file does not have yet, on as they are without them, each with what it does. */
    public static java.util.List<String> missing(Properties of) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        for (String[] one : SWITCHES) {
            if (of.getProperty(one[0]) == null) {
                lines.addAll(java.util.List.of(one).subList(1, one.length));
                lines.add(one[0] + "=true");
            }
        }
        return lines;
    }

    /** How high over the floor the body board's middle is, as a share of the eyes' height over it (0.3 to 0.9). */
    public static double boardLevel() {
        return number(LEVEL, LEVEL_DEFAULT, 0.3, 0.9);
    }

    /** How far ahead of the eyes the body board's middle is, along the body's heading, in the player's metres (0.2 to 0.7). */
    public static double boardAhead() {
        return number(AHEAD, AHEAD_DEFAULT, 0.2, 0.7);
    }

    /** Whether the body board swings aside from the worked part of the station it hides ({@code board_aside}, off by default). */
    public static boolean boardAside() {
        return Boolean.parseBoolean(values().getProperty(ASIDE, "false").trim());
    }

    /** How far round the body from straight ahead the body board hangs, radians, positive to the player's right. */
    public static double boardTurn() {
        return Math.toRadians(number(TURN, 0.0, -150.0, 150.0));
    }

    /**
     * The body board's place as the player left it by its handle: written into the file, each value on its own line (the others
     * and the comments kept), and in use at once.
     */
    public static synchronized void saveBoard(double level, double ahead, double turnDegrees) {
        Properties now = values();
        String[][] changed = {
                {LEVEL, String.format(java.util.Locale.ROOT, "%.3f", level)},
                {AHEAD, String.format(java.util.Locale.ROOT, "%.3f", ahead)},
                {TURN, String.format(java.util.Locale.ROOT, "%.1f", turnDegrees)}};
        for (String[] value : changed) {
            now.setProperty(value[0], value[1]);
        }
        Path path = Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve(FILE);
        try {
            java.util.List<String> lines = Files.exists(path) ? new java.util.ArrayList<>(Files.readAllLines(path))
                    : new java.util.ArrayList<>();
            for (String[] value : changed) {
                boolean found = false;
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i).trim();
                    if (line.startsWith(value[0] + "=") || line.startsWith(value[0] + " ")) {
                        lines.set(i, value[0] + "=" + value[1]);
                        found = true;
                    }
                }
                if (!found) {
                    if (value[0].equals(TURN)) {
                        lines.add("# board_turn: how far round you from straight ahead the board hangs, degrees, to the right; set by its handle.");
                    }
                    lines.add(value[0] + "=" + value[1]);
                }
            }
            Files.createDirectories(path.getParent());
            Files.write(path, lines);
            modified = Files.getLastModifiedTime(path).toMillis();
        } catch (IOException e) {
            com.pockyl.diegesis.DiegesisMod.LOGGER.warn("Could not save the inventory board's place to {}", path, e);
        }
    }

    /** How far the body board tilts back from upright, its face up to the eyes, radians (from 0 to 80 degrees in the file). */
    public static double boardTilt() {
        return Math.toRadians(number(TILT, TILT_DEFAULT, 0.0, 80.0));
    }

    private static double number(String key, double fallback, double least, double most) {
        String text = values().getProperty(key);
        if (text == null) {
            return fallback;
        }
        try {
            return Math.max(least, Math.min(most, Double.parseDouble(text.trim())));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** A file of an older version gets the switches it lacks at its end, so that the player finds them there. */
    private static void complete(Path path, Properties read) {
        java.util.List<String> missing = missing(read);
        if (missing.isEmpty()) {
            return;
        }
        try {
            java.util.List<String> lines = new java.util.ArrayList<>(Files.readAllLines(path));
            lines.addAll(missing);
            Files.write(path, lines);
            modified = Files.getLastModifiedTime(path).toMillis();
        } catch (IOException e) {
            com.pockyl.diegesis.DiegesisMod.LOGGER.warn("Could not add the new settings to {}", path, e);
        }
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
                    writer.write("# board: body = the inventory board hangs before you while a station is open and goes with you;\n");
                    writer.write("# wrist = turn the palm of the off hand to the face to see it at the wrist, lower it and it goes.\n");
                    writer.write("board=body\n");
                    writer.write("# The body board's middle: over the floor as a share of your eyes' height (0.55: a little under the navel),\n");
                    writer.write("# ahead of the eyes in your own metres, and its tilt back from upright in degrees.\n");
                    writer.write("board_level=" + LEVEL_DEFAULT + "\n");
                    writer.write("board_ahead=" + AHEAD_DEFAULT + "\n");
                    writer.write("board_tilt=" + TILT_DEFAULT + "\n");
                    writer.write("# board_aside: true = the board swings round you when it hides the part of the station you look at.\n");
                    writer.write("board_aside=false\n");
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
                complete(path, read);
            }
        } catch (IOException e) {
            if (values == null) {
                values = new Properties();
            }
        }
        return values;
    }
}
