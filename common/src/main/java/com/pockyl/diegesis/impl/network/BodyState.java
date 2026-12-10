package com.pockyl.diegesis.impl.network;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * What a working player's model is doing, for the players around: whether it is at the station, where its hand goes, and the
 * gestures it plays. The models are animated from this on every client by the scene's own data; nothing here is a frame of
 * animation.
 *
 * @param active   the player works at the station; false sends the model back
 * @param reaching the hand goes to {@link #target}; false: it rests
 * @param target   what the hand reaches for, in the station's own space (pixels, before the station's facing turn)
 * @param held     the gesture that lasts now (a pour, a stroke), by its name in the scene, or empty
 * @param shot     the last gesture played once, by name, or empty
 * @param beat     counts the gestures played once: a new value plays {@link #shot} again
 * @param carried  what the working hand carries to the station (the item of the stack on the player's cursor), or air: only
 *                 which item, for the look of it
 * @param grip     the node the hand holds by its grip (the scene's {@code player.grips}), by id, or empty: each client puts
 *                 the hand on that node where it draws it, and falls back on {@link #target} where it does not show it
 * @param reading  the player reads the station's book: the model has its own out and looks into it
 * @param tool     {@link #carried} is a tool the player works with: the model holds it in its fist by the handle
 * @param hands    where a player in VR has their hands, in the station's own space: the model's arms go there; sent only
 *                 between a client and a server that both have {@link #FEATURE_HANDS}
 */
public record BodyState(boolean active, boolean reaching, Vector3fc target, String held, String shot, int beat, Item carried,
        String grip, boolean reading, boolean tool, Hands hands) {
    /** The feature bit of {@link #hands}: a peer without it never gets them. */
    public static final int FEATURE_HANDS = 4;

    /**
     * Where a player's tracked hands are (pixels, in the station's own space as {@link #target}); a hand not tracked is not
     * told.
     */
    public record Hands(Vector3fc main, Vector3fc off, boolean mainOn, boolean offOn) {
        public static final Hands NONE = new Hands(new Vector3f(), new Vector3f(), false, false);

        public Hands {
            main = new Vector3f(main);
            off = new Vector3f(off);
        }

        public boolean any() {
            return mainOn || offOn;
        }

        boolean isNear(Hands other, float pixels) {
            return mainOn == other.mainOn && offOn == other.offOn && (!mainOn || main.distanceSquared(other.main) < pixels * pixels)
                    && (!offOn || off.distanceSquared(other.off) < pixels * pixels);
        }

        boolean isPlausible() {
            return finite(main) && finite(off);
        }

        private static boolean finite(Vector3fc point) {
            return Float.isFinite(point.x()) && Float.isFinite(point.y()) && Float.isFinite(point.z())
                    && Math.abs(point.x()) < MAX_COORDINATE && Math.abs(point.y()) < MAX_COORDINATE && Math.abs(point.z()) < MAX_COORDINATE;
        }
    }

    public static final BodyState NONE = new BodyState(false, false, new Vector3f(), "", "", 0);
    /** The feature bit a server and a client tell each other they have ({@code Packets.Stations}, {@code Packets.Hello}). */
    public static final int FEATURE = 1;
    private static final int NAME_LENGTH = 48;
    private static final int NODE_LENGTH = 64;
    /** Coordinates travel as 1/32 of a pixel in a short. */
    private static final float STEP = 32.0F;
    private static final float MAX_COORDINATE = 1000.0F;
    /** A client tells the hand's place at most this often (ms), and what the model does at most this often. */
    private static final long SEND_INTERVAL_MS = 100L;
    private static final long SEND_URGENT_MS = 60L;

    public BodyState {
        target = new Vector3f(target);
        hands = hands == null ? Hands.NONE : hands;
    }

    /** A state with no tracked hands. */
    public BodyState(boolean active, boolean reaching, Vector3fc target, String held, String shot, int beat, Item carried, String grip,
            boolean reading, boolean tool) {
        this(active, reaching, target, held, shot, beat, carried, grip, reading, tool, Hands.NONE);
    }

    /** A state of a model with no tool in its hand. */
    public BodyState(boolean active, boolean reaching, Vector3fc target, String held, String shot, int beat, Item carried, String grip,
            boolean reading) {
        this(active, reaching, target, held, shot, beat, carried, grip, reading, false);
    }

    /** A state of a model that reads nothing. */
    public BodyState(boolean active, boolean reaching, Vector3fc target, String held, String shot, int beat, Item carried, String grip) {
        this(active, reaching, target, held, shot, beat, carried, grip, false);
    }

    /** A state with nothing carried. */
    public BodyState(boolean active, boolean reaching, Vector3fc target, String held, String shot, int beat) {
        this(active, reaching, target, held, shot, beat, Items.AIR, "", false);
    }

    /** A state whose hand holds no node by a grip. */
    public BodyState(boolean active, boolean reaching, Vector3fc target, String held, String shot, int beat, Item carried) {
        this(active, reaching, target, held, shot, beat, carried, "", false);
    }

    public BodyState withCarried(Item item) {
        return new BodyState(active, reaching, target, held, shot, beat, item, grip, reading, tool, hands);
    }

    public BodyState withGrip(String node) {
        return new BodyState(active, reaching, target, held, shot, beat, carried, node, reading, tool, hands);
    }

    public BodyState withReading(boolean reads) {
        return new BodyState(active, reaching, target, held, shot, beat, carried, grip, reads, tool, hands);
    }

    public BodyState withTool(boolean isTool) {
        return new BodyState(active, reaching, target, held, shot, beat, carried, grip, reading, isTool, hands);
    }

    /** Whether the hand holds a node by its grip. */
    public BodyState withHands(Hands where) {
        return new BodyState(active, reaching, target, held, shot, beat, carried, grip, reading, tool, where);
    }

    public boolean holds() {
        return reaching && !grip.isEmpty();
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeByte((active ? 1 : 0) | (reaching ? 2 : 0) | (holds() ? 4 : 0) | (active && reading ? 8 : 0)
                | (active && tool && carried != Items.AIR ? 16 : 0) | (active && hands.any() ? 32 : 0));
        if (!active) {
            return;
        }
        if (reaching) {
            buf.writeShort(Math.round(target.x() * STEP));
            buf.writeShort(Math.round(target.y() * STEP));
            buf.writeShort(Math.round(target.z() * STEP));
        }
        buf.writeUtf(held, NAME_LENGTH);
        buf.writeUtf(shot, NAME_LENGTH);
        buf.writeByte(beat);
        buf.writeVarInt(BuiltInRegistries.ITEM.getId(carried));
        if (holds()) {
            buf.writeUtf(grip, NODE_LENGTH);
        }
        if (hands.any()) {
            buf.writeByte((hands.mainOn() ? 1 : 0) | (hands.offOn() ? 2 : 0));
            if (hands.mainOn()) {
                point(buf, hands.main());
            }
            if (hands.offOn()) {
                point(buf, hands.off());
            }
        }
    }

    private static void point(FriendlyByteBuf buf, Vector3fc at) {
        buf.writeShort(Math.round(at.x() * STEP));
        buf.writeShort(Math.round(at.y() * STEP));
        buf.writeShort(Math.round(at.z() * STEP));
    }

    private static Vector3f point(FriendlyByteBuf buf) {
        return new Vector3f(buf.readShort() / STEP, buf.readShort() / STEP, buf.readShort() / STEP);
    }

    public static BodyState read(FriendlyByteBuf buf) {
        int flags = buf.readByte();
        if ((flags & 1) == 0) {
            return NONE;
        }
        boolean reaching = (flags & 2) != 0;
        Vector3f target = new Vector3f();
        if (reaching) {
            target.set(buf.readShort() / STEP, buf.readShort() / STEP, buf.readShort() / STEP);
        }
        String held = buf.readUtf(NAME_LENGTH);
        String shot = buf.readUtf(NAME_LENGTH);
        int beat = buf.readByte() & 0xFF;
        Item carried = BuiltInRegistries.ITEM.byId(buf.readVarInt());
        String grip = (flags & 4) != 0 ? buf.readUtf(NODE_LENGTH) : "";
        Hands hands = Hands.NONE;
        if ((flags & 32) != 0) {
            int which = buf.readByte();
            Vector3f main = (which & 1) != 0 ? point(buf) : new Vector3f();
            Vector3f off = (which & 2) != 0 ? point(buf) : new Vector3f();
            hands = new Hands(main, off, (which & 1) != 0, (which & 2) != 0);
        }
        return new BodyState(true, reaching, target, held, shot, beat, carried, grip, (flags & 8) != 0, (flags & 16) != 0, hands);
    }

    /** Whether the numbers are sane (finite, near the block): what the server relays. */
    public boolean isPlausible() {
        return Float.isFinite(target.x()) && Float.isFinite(target.y()) && Float.isFinite(target.z())
                && Math.abs(target.x()) < MAX_COORDINATE && Math.abs(target.y()) < MAX_COORDINATE && Math.abs(target.z()) < MAX_COORDINATE
                && held.length() <= NAME_LENGTH && shot.length() <= NAME_LENGTH && grip.length() <= NODE_LENGTH && hands.isPlausible();
    }

    /**
     * Whether a client that told {@code sent} {@code sinceMs} ago tells {@code next} now. A model going back is told at once:
     * it is said only once, and one held back would stand at its station for good. What the model does (a gesture, a thing
     * taken) waits less than where its hand is, and both stay under what a server passes on in a second.
     */
    public static boolean isDue(BodyState sent, BodyState next, long sinceMs) {
        if (!next.active) {
            return sent.active;
        }
        boolean urgent = !sent.active || next.reaching != sent.reaching || next.beat != sent.beat || !next.held.equals(sent.held)
                || next.carried != sent.carried || !next.grip.equals(sent.grip) || next.reading != sent.reading
                || next.tool != sent.tool;
        return sinceMs >= (urgent ? SEND_URGENT_MS : SEND_INTERVAL_MS);
    }

    /** Whether {@code other} says the same but for a hand moved less than {@code pixels}. */
    public boolean isNear(BodyState other, float pixels) {
        return active == other.active && reaching == other.reaching && reading == other.reading && beat == other.beat
                && carried == other.carried && tool == other.tool
                && held.equals(other.held) && holds() == other.holds() && (!holds() || grip.equals(other.grip))
                && shot.equals(other.shot) && (!reaching || target.distanceSquared(other.target) < pixels * pixels)
                && hands.isNear(other.hands, pixels);
    }
}
