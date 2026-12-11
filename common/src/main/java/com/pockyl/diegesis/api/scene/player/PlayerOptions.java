package com.pockyl.diegesis.api.scene.player;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.util.StringRepresentable;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * What the player's own model does while they work at the station, written as {@code "player"} in a scene file; every field
 * is optional, and a scene without it gets the defaults below: the model walks up, stands at the station in a calm pose, looks
 * at and reaches for what the player works on, and plays a small gesture for each thing they do. Everyone around sees it; the
 * player does not see their own body, which would stand between them and the scene.
 *
 * <p>All of it is data: poses and gestures are named sets of numbers, and {@link #on} says which gesture an action plays. A
 * scene's own entry under a built-in name replaces the built-in one.
 *
 * @param animation the model is animated at this station; false leaves it as the game holds it
 * @param self      what the working player sees of their own model
 * @param hideHeld  the items in the model's hands are put away while it works here (the hand is free for the station's things)
 * @param walk      walking up to the station and back
 * @param reach     how the hand gets to what the player works on
 * @param idle      the pose held at the station, by name
 * @param breath    how much the model lives while it stands there (breathing, a slow sway): 0 for stock-still, 1 the library's
 * @param look      how far the head follows what the player works on, 0 to 1
 * @param poses     named poses of this scene, beside the built-in ones ({@link #BUILT_IN_POSES})
 * @param gestures  named gestures of this scene, beside the built-in ones ({@link #BUILT_IN_GESTURES})
 * @param on        the gesture each action plays, by the action's name ({@link #ACTIONS}) or {@code "<action>@<node id>"} for one
 *                  node; {@code "none"} plays nothing. What is not named here plays the default ({@link #DEFAULT_ON})
 * @param swing     where nobody else can be shown the animation (a server without the library, a station that lives on the
 *                  client only), a press, a take or a put swings the player's arm the game's own way, which everyone sees.
 *                  Nothing on this version of the game, where a client can no longer ask for the swing
 * @param grips     where the hand holds the things of the scene, by node id: the hand is on that point of the node while the
 *                  player holds or works it, wherever the cursor is
 * @param fit       whether the model is animated only where the station fits it
 * @param book      the model reading while the player looks into the station's book
 * @param fade      how far (alpha, 1 never) a model at this station fades out while it stands between the working player's camera
 *                  and what the cursor is on: their own body ({@code self: body}) or another player's working beside them
 */
public record PlayerOptions(boolean animation, Self self, boolean hideHeld, PlayerWalk walk, PlayerReach reach, String idle, float breath,
        float look, Map<String, PlayerPose> poses, Map<String, PlayerGesture> gestures, Map<String, String> on, boolean swing,
        Map<String, PlayerGrip> grips, Fit fit, PlayerBook book, float fade) {
    /** The value of {@link #on} for an action that plays no gesture. */
    public static final String NONE = "none";
    /** A node without a role was clicked. */
    public static final String CLICK = "click";
    /** A button control was pressed. */
    public static final String PRESS = "press";
    /** A node was picked up. */
    public static final String GRAB = "grab";
    /** A carried node was let go. */
    public static final String RELEASE = "release";
    /** A stack was taken from a slot or an output. */
    public static final String TAKE = "take";
    /** A stack was put into a slot. */
    public static final String PLACE = "place";
    /** A vessel pours; lasts as long as it does. */
    public static final String POUR = "pour";
    /** A control is being moved; lasts as long as it is. */
    public static final String TURN = "turn";
    /** A stroke on a node; lasts as long as the button is held. */
    public static final String STROKE = "stroke";
    /** A carried node was shaken once. */
    public static final String SHAKE = "shake";
    /** A stack was taken out of the player's own inventory. */
    public static final String POCKET_OUT = "pocket_out";
    /** A stack was put away into the player's own inventory. */
    public static final String POCKET_IN = "pocket_in";
    /** Now and then while the model stands with nothing to do (every few seconds); nothing by default. */
    public static final String IDLE = "idle";
    /** After the last piece of work given by code ({@code DiegesisClient.queueWork}), where the model ends up; nothing by default. */
    public static final String DONE = "done";
    /** Every action a gesture can be given to. */
    public static final List<String> ACTIONS = List.of(CLICK, PRESS, GRAB, RELEASE, TAKE, PLACE, POUR, TURN, STROKE, SHAKE,
            POCKET_OUT, POCKET_IN, IDLE, DONE);

    /** The poses every scene has: {@code stand}, {@code work}, {@code lean}, {@code pour}, {@code proud}, {@code read}. */
    public static final Map<String, PlayerPose> BUILT_IN_POSES = builtInPoses();
    /**
     * The gestures every scene has: {@code press}, {@code take}, {@code place}, {@code pour}, {@code turn}, {@code stir},
     * {@code work}, {@code chop}, {@code cut}, {@code knead}, {@code shake}, {@code wave}, {@code from_pocket},
     * {@code to_pocket}.
     */
    public static final Map<String, PlayerGesture> BUILT_IN_GESTURES = builtInGestures();
    /** The gesture each action plays when the scene does not say. */
    public static final Map<String, String> DEFAULT_ON = defaultOn();

    public static final PlayerOptions DEFAULT = new PlayerOptions(true, Self.HIDDEN, true, PlayerWalk.DEFAULT, PlayerReach.DEFAULT, "work",
            1.0F, 1.0F, Map.of(), Map.of(), Map.of(), true, Map.of(), Fit.REQUIRED, PlayerBook.DEFAULT, 1.0F);
    /** The model is left as the game holds it. */
    public static final PlayerOptions OFF = new PlayerOptions(false, Self.BODY, false, PlayerWalk.OFF, PlayerReach.DEFAULT, "stand", 0.0F,
            0.0F, Map.of(), Map.of(), Map.of(), false, Map.of(), Fit.ANY, PlayerBook.OFF, 1.0F);

    public static final Codec<PlayerOptions> CODEC = StrictCodecs.<PlayerOptions>record(instance -> instance.group(
            StrictCodecs.optional(Codec.BOOL, "animation", DEFAULT.animation).forGetter(PlayerOptions::animation),
            StrictCodecs.optional(Self.CODEC, "self", DEFAULT.self).forGetter(PlayerOptions::self),
            StrictCodecs.optional(Codec.BOOL, "hide_held", DEFAULT.hideHeld).forGetter(PlayerOptions::hideHeld),
            StrictCodecs.optional(PlayerWalk.CODEC, "walk", DEFAULT.walk).forGetter(PlayerOptions::walk),
            StrictCodecs.optional(PlayerReach.CODEC, "reach", DEFAULT.reach).forGetter(PlayerOptions::reach),
            StrictCodecs.optional(Codec.STRING, "idle", DEFAULT.idle).forGetter(PlayerOptions::idle),
            StrictCodecs.optional(Codec.floatRange(0.0F, 4.0F), "breath", DEFAULT.breath).forGetter(PlayerOptions::breath),
            StrictCodecs.optional(Codec.floatRange(0.0F, 1.0F), "look", DEFAULT.look).forGetter(PlayerOptions::look),
            StrictCodecs.optional(Codec.unboundedMap(Codec.STRING, PlayerPose.CODEC), "poses", Map.of()).forGetter(PlayerOptions::poses),
            StrictCodecs.optional(Codec.unboundedMap(Codec.STRING, PlayerGesture.CODEC), "gestures", Map.of())
                    .forGetter(PlayerOptions::gestures),
            StrictCodecs.optional(Codec.unboundedMap(Codec.STRING, Codec.STRING), "on", Map.of()).forGetter(PlayerOptions::on),
            StrictCodecs.optional(Codec.BOOL, "swing", DEFAULT.swing).forGetter(PlayerOptions::swing),
            StrictCodecs.optional(Codec.unboundedMap(Codec.STRING, PlayerGrip.CODEC), "grips", Map.of()).forGetter(PlayerOptions::grips),
            StrictCodecs.optional(Fit.CODEC, "fit", DEFAULT.fit).forGetter(PlayerOptions::fit),
            StrictCodecs.optional(PlayerBook.CODEC, "book", DEFAULT.book).forGetter(PlayerOptions::book),
            StrictCodecs.optional(Codec.floatRange(0.05F, 1.0F), "fade", DEFAULT.fade).forGetter(PlayerOptions::fade)
    ).apply(instance, PlayerOptions::new)).comapFlatMap(PlayerOptions::validate, options -> options);

    public PlayerOptions {
        poses = Map.copyOf(poses);
        gestures = Map.copyOf(gestures);
        on = Map.copyOf(on);
        grips = Map.copyOf(grips);
    }

    /** Options without grips, animated only where the station fits the model: as before those two were there. */
    public PlayerOptions(boolean animation, Self self, boolean hideHeld, PlayerWalk walk, PlayerReach reach, String idle, float breath,
            float look, Map<String, PlayerPose> poses, Map<String, PlayerGesture> gestures, Map<String, String> on, boolean swing) {
        this(animation, self, hideHeld, walk, reach, idle, breath, look, poses, gestures, on, swing, Map.of(), Fit.REQUIRED);
    }

    /** Options with the library's book, as before the book was there. */
    public PlayerOptions(boolean animation, Self self, boolean hideHeld, PlayerWalk walk, PlayerReach reach, String idle, float breath,
            float look, Map<String, PlayerPose> poses, Map<String, PlayerGesture> gestures, Map<String, String> on, boolean swing,
            Map<String, PlayerGrip> grips, Fit fit) {
        this(animation, self, hideHeld, walk, reach, idle, breath, look, poses, gestures, on, swing, grips, fit, PlayerBook.DEFAULT);
    }

    /** Options whose models never fade, as before fading was there. */
    public PlayerOptions(boolean animation, Self self, boolean hideHeld, PlayerWalk walk, PlayerReach reach, String idle, float breath,
            float look, Map<String, PlayerPose> poses, Map<String, PlayerGesture> gestures, Map<String, String> on, boolean swing,
            Map<String, PlayerGrip> grips, Fit fit, PlayerBook book) {
        this(animation, self, hideHeld, walk, reach, idle, breath, look, poses, gestures, on, swing, grips, fit, book, 1.0F);
    }

    /** Where the hand holds the node {@code node}; empty when the scene names no grip for it. */
    public Optional<PlayerGrip> grip(String node) {
        return node == null ? Optional.empty() : Optional.ofNullable(grips.get(node));
    }

    /** The pose of that name: this scene's, else the built-in one. */
    public Optional<PlayerPose> pose(String name) {
        PlayerPose own = poses.get(name);
        return own != null ? Optional.of(own) : Optional.ofNullable(BUILT_IN_POSES.get(name));
    }

    /** The gesture of that name: this scene's, else the built-in one. */
    public Optional<PlayerGesture> gesture(String name) {
        PlayerGesture own = gestures.get(name);
        return own != null ? Optional.of(own) : Optional.ofNullable(BUILT_IN_GESTURES.get(name));
    }

    /**
     * The name of the gesture {@code action} plays on {@code node} (null or empty for no node): the scene's entry for that
     * node, else its entry for the action, else the default; empty when it plays nothing.
     */
    public Optional<String> gestureFor(String action, String node) {
        String name = node == null || node.isEmpty() ? null : on.get(action + "@" + node);
        if (name == null) {
            name = on.get(action);
        }
        if (name == null) {
            name = DEFAULT_ON.get(action);
        }
        return name == null || name.equals(NONE) ? Optional.empty() : Optional.of(name);
    }

    private static DataResult<PlayerOptions> validate(PlayerOptions options) {
        if (options.pose(options.idle).isEmpty()) {
            return DataResult.error(() -> "\"idle\": no pose \"" + options.idle + "\"; there are " + names(options.poses, BUILT_IN_POSES));
        }
        if (options.book.enabled() && options.pose(options.book.pose()).isEmpty()) {
            return DataResult.error(() -> "\"book\": no pose \"" + options.book.pose() + "\"; there are "
                    + names(options.poses, BUILT_IN_POSES));
        }
        for (Map.Entry<String, PlayerGesture> gesture : options.gestures.entrySet()) {
            Optional<String> pose = gesture.getValue().pose();
            if (pose.isPresent() && options.pose(pose.get()).isEmpty()) {
                return DataResult.error(() -> "Gesture \"" + gesture.getKey() + "\": no pose \"" + pose.get() + "\"; there are "
                        + names(options.poses, BUILT_IN_POSES));
            }
            for (PlayerKey key : gesture.getValue().keys()) {
                if (key.pose().isPresent() && options.pose(key.pose().get()).isEmpty()) {
                    return DataResult.error(() -> "Gesture \"" + gesture.getKey() + "\": key at " + key.at() + ": no pose \"" + key.pose().get()
                            + "\"; there are " + names(options.poses, BUILT_IN_POSES));
                }
            }
            Optional<String> then = gesture.getValue().then();
            if (then.isPresent() && options.gesture(then.get()).isEmpty()) {
                return DataResult.error(() -> "Gesture \"" + gesture.getKey() + "\": \"then\": no gesture \"" + then.get() + "\"");
            }
        }
        if (options.walk.lively().isPresent()) {
            for (String stance : PlayerLively.names(options.walk.lively().get().stances())) {
                if (options.pose(stance).isEmpty()) {
                    return DataResult.error(() -> "\"lively\": stance: no pose \"" + stance + "\"; there are " + names(options.poses, BUILT_IN_POSES));
                }
            }
            for (Map.Entry<String, PlayerGait> gait : options.walk.lively().get().gaits().entrySet()) {
                Optional<String> pose = gait.getValue().pose();
                if (pose.isPresent() && options.pose(pose.get()).isEmpty()) {
                    return DataResult.error(() -> "Gait \"" + gait.getKey() + "\": no pose \"" + pose.get() + "\"; there are "
                            + names(options.poses, BUILT_IN_POSES));
                }
            }
        }
        for (Map.Entry<String, String> entry : options.on.entrySet()) {
            String key = entry.getKey();
            int at = key.indexOf('@');
            String action = at < 0 ? key : key.substring(0, at);
            if (!ACTIONS.contains(action)) {
                return DataResult.error(() -> "\"on\": no action \"" + action + "\"; there are " + ACTIONS);
            }
            // The idle and done gestures may be several, apart by commas, each with a weight ("name*2"): one of them plays each time.
            boolean several = action.equals(IDLE) || action.equals(DONE);
            for (String name : several ? entry.getValue().split(",") : new String[] {entry.getValue()}) {
                int star = several ? name.indexOf('*') : -1;
                if (star >= 0) {
                    String weight = name.substring(star + 1).trim();
                    try {
                        if (Float.parseFloat(weight) < 0.0F) {
                            throw new NumberFormatException();
                        }
                    } catch (NumberFormatException e) {
                        return DataResult.error(() -> "\"on\": \"" + weight + "\" is no weight for \"" + key + "\"");
                    }
                }
                String gesture = (star < 0 ? name : name.substring(0, star)).trim();
                if (!gesture.equals(NONE) && options.gesture(gesture).isEmpty()) {
                    return DataResult.error(() -> "\"on\": no gesture \"" + gesture + "\" for \"" + key + "\"; there are "
                            + names(options.gestures, BUILT_IN_GESTURES) + " and \"none\"");
                }
            }
        }
        return DataResult.success(options);
    }

    private static List<String> names(Map<String, ?> own, Map<String, ?> builtIn) {
        List<String> names = new java.util.ArrayList<>(builtIn.keySet());
        own.keySet().stream().filter(name -> !builtIn.containsKey(name)).sorted().forEach(names::add);
        return names;
    }

    private static Map<String, PlayerPose> builtInPoses() {
        Map<String, PlayerPose> poses = new LinkedHashMap<>();
        poses.put("stand", PlayerPose.STAND);
        // Calm at the table: a slight lean over it, the free arm a little forward.
        poses.put("work", PlayerPose.builder().body(5.0F, 0.0F, 0.0F).head(3.0F, 0.0F, 0.0F).leftArm(12.0F, 5.0F, 0.0F).build());
        // Bent over the work, the free hand propped ahead.
        poses.put("lean", PlayerPose.builder().body(14.0F, 0.0F, 0.0F).head(6.0F, 0.0F, 0.0F).leftArm(42.0F, 8.0F, 0.0F).build());
        // Watching a stream: the head tilted, the body with it.
        poses.put("pour", PlayerPose.builder().body(3.0F, 0.0F, 3.0F).head(6.0F, 0.0F, 9.0F).build());
        // Straightened up, the free hand on the hip.
        poses.put("proud", PlayerPose.builder().body(-3.0F, 0.0F, 0.0F).head(-6.0F, 0.0F, 0.0F).leftArm(-8.0F, 22.0F, 0.0F).build());
        // Over a book held in both hands: straightened a little from the work, the hands are the book's.
        poses.put("read", PlayerPose.builder().body(2.0F, 0.0F, 0.0F).build());
        // A slow stroll: the hands behind the back, the chest a little up (the gait "amble").
        poses.put("amble", PlayerPose.builder().body(-2.0F, 0.0F, 0.0F).head(-4.0F, 0.0F, 0.0F).rightArm(-24.0F, -6.0F, 0.0F)
                .leftArm(-24.0F, -6.0F, 0.0F).build());
        // Careful, on tiptoe: bent forward a little, the arms a little out and up (the gait "tiptoe").
        poses.put("careful", PlayerPose.builder().body(6.0F, 0.0F, 0.0F).head(-4.0F, 0.0F, 0.0F).rightArm(28.0F, 22.0F, 0.0F)
                .leftArm(28.0F, 22.0F, 0.0F).build());
        return java.util.Collections.unmodifiableMap(poses);
    }

    private static Map<String, PlayerGesture> builtInGestures() {
        Map<String, PlayerGesture> gestures = new LinkedHashMap<>();
        gestures.put("press", PlayerGesture.once(0.5F, 0.0F, -2.5F, 0.0F));
        gestures.put("take", PlayerGesture.once(0.6F, 0.0F, -2.0F, 0.0F));
        // A thing let go over its place: the hand lifts it a little, lets it down and comes away, one swing up and down.
        gestures.put("place", new PlayerGesture(0.8F, false, new org.joml.Vector3f(0.0F, -1.0F, 0.0F), 0.0F, 2.2F, 0.8F, Optional.empty(),
                false));
        gestures.put("pour", PlayerGesture.held(0.0F, 0.3F, 1.6F).withPose("pour"));
        gestures.put("turn", PlayerGesture.held(1.2F, 0.0F, 0.6F));
        gestures.put("stir", PlayerGesture.held(3.0F, 0.4F, 1.2F).withPose("pour"));
        // Laid over a hand that already follows the stroke: only a little life of its own.
        gestures.put("work", PlayerGesture.held(0.5F, 0.5F, 0.9F));
        gestures.put("chop", PlayerGesture.held(0.0F, 3.0F, 0.35F).withMove(0.0F, 1.5F, 0.0F));
        gestures.put("knead", PlayerGesture.held(0.0F, 1.5F, 0.6F).withBothHands(true).withPose("lean"));
        // A blade brought down on a thing and lifted again; a tool in the fist tips down with it (reach.tool.swing).
        gestures.put("cut", PlayerGesture.once(0.42F, 0.0F, -4.0F, 0.0F));
        gestures.put("shake", new PlayerGesture(0.4F, false, new org.joml.Vector3f(), 0.0F, 2.0F, 0.2F, Optional.empty(), false));
        gestures.put("wave", new PlayerGesture(1.2F, false, new org.joml.Vector3f(0.0F, 6.0F, 0.0F), 2.0F, 0.0F, 0.4F, Optional.empty(),
                false));
        // The model's own inventory is its pockets: the hand goes to the hip for a thing and comes back with it, or takes one there.
        gestures.put("from_pocket", PlayerGesture.pocket(0.9F));
        gestures.put("to_pocket", PlayerGesture.pocket(1.0F));
        return java.util.Collections.unmodifiableMap(gestures);
    }

    private static Map<String, String> defaultOn() {
        Map<String, String> on = new LinkedHashMap<>();
        on.put(CLICK, "press");
        on.put(PRESS, "press");
        on.put(GRAB, "take");
        on.put(RELEASE, "place");
        on.put(TAKE, "take");
        on.put(PLACE, "place");
        on.put(POUR, "pour");
        on.put(TURN, "turn");
        on.put(STROKE, "work");
        on.put(SHAKE, "shake");
        on.put(POCKET_OUT, "from_pocket");
        on.put(POCKET_IN, "to_pocket");
        return java.util.Collections.unmodifiableMap(on);
    }

    /** Starts from the defaults, for scenes built in code. */
    public static Builder builder() {
        return new Builder(DEFAULT);
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    /** What the working player sees of their own model while the camera is at the station. */
    public enum Self implements StringRepresentable {
        /** Nothing: the body never stands between the player and the scene. Others see all of it. */
        HIDDEN,
        /** Only the arms, with the player's skin and sleeves, doing in the scene what the others see them do. */
        HANDS,
        /** The whole body, once the camera is out of its head. */
        BODY;

        public static final Codec<Self> CODEC = StringRepresentable.fromEnum(Self::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Where the model is animated at all. */
    public enum Fit implements StringRepresentable {
        /**
         * Only where the station fits the model: it has a place to stand at, or the player already stands within reach of the
         * work, and the work is neither too high nor too low for its arm. Elsewhere it is left as the game holds it, instead
         * of stretching at the station from afar or reaching up a wall.
         */
        REQUIRED,
        /** Everywhere: it works from wherever the player stands, leaning and stretching as far as it can. */
        ANY;

        public static final Codec<Fit> CODEC = StringRepresentable.fromEnum(Fit::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final class Builder {
        private boolean animation;
        private Self self;
        private boolean hideHeld;
        private PlayerWalk walk;
        private PlayerReach reach;
        private String idle;
        private float breath;
        private float look;
        private final Map<String, PlayerPose> poses = new LinkedHashMap<>();
        private final Map<String, PlayerGesture> gestures = new LinkedHashMap<>();
        private final Map<String, String> on = new LinkedHashMap<>();
        private boolean swing;
        private final Map<String, PlayerGrip> grips = new LinkedHashMap<>();
        private Fit fit;
        private PlayerBook book;
        private float fade;

        private Builder(PlayerOptions from) {
            animation = from.animation;
            self = from.self;
            hideHeld = from.hideHeld;
            walk = from.walk;
            reach = from.reach;
            idle = from.idle;
            breath = from.breath;
            look = from.look;
            poses.putAll(from.poses);
            gestures.putAll(from.gestures);
            on.putAll(from.on);
            swing = from.swing;
            grips.putAll(from.grips);
            fit = from.fit;
            book = from.book;
            fade = from.fade;
        }

        /** How the model reads while the player looks into the station's book; {@link PlayerBook#OFF} for not at all. */
        public Builder book(PlayerBook value) {
            book = value;
            return this;
        }

        /** Whether the model is animated only where the station fits it, or everywhere. */
        public Builder fit(Fit value) {
            fit = value;
            return this;
        }

        /** Where the hand holds the node {@code node} while the player holds or works it. */
        public Builder grip(String node, PlayerGrip grip) {
            grips.put(node, grip);
            return this;
        }

        /** Whether a press swings the arm the game's own way where the animation cannot be shown to others. */
        public Builder swing(boolean value) {
            swing = value;
            return this;
        }

        /** Whether the model is animated at this station at all. */
        public Builder animation(boolean value) {
            animation = value;
            return this;
        }

        /** What the working player sees of their own model. */
        public Builder self(Self value) {
            self = value;
            return this;
        }

        /** How far a model fades (alpha, 1 never) while it stands between the working player's camera and the cursor's thing. */
        public Builder fade(float alpha) {
            fade = alpha;
            return this;
        }

        /** Whether the items in the model's hands are put away while it works here. */
        public Builder hideHeld(boolean value) {
            hideHeld = value;
            return this;
        }

        public Builder walk(PlayerWalk value) {
            walk = value;
            return this;
        }

        public Builder reach(PlayerReach value) {
            reach = value;
            return this;
        }

        /** The pose held at the station, and how much the model lives in it (0 stock-still, 1 the library's). */
        public Builder idle(String pose, float breathAmount) {
            idle = pose;
            breath = breathAmount;
            return this;
        }

        /** How far the head follows what the player works on, 0 to 1. */
        public Builder look(float amount) {
            look = amount;
            return this;
        }

        /** A named pose of this scene; a built-in name replaces the built-in pose. */
        public Builder pose(String name, PlayerPose pose) {
            poses.put(name, pose);
            return this;
        }

        /** A named gesture of this scene; a built-in name replaces the built-in gesture. */
        public Builder gesture(String name, PlayerGesture gesture) {
            gestures.put(name, gesture);
            return this;
        }

        /** The gesture {@code action} plays ({@link PlayerOptions#ACTIONS}); {@link PlayerOptions#NONE} for nothing. */
        public Builder on(String action, String gesture) {
            on.put(action, gesture);
            return this;
        }

        /** The gesture {@code action} plays on the node {@code node} only. */
        public Builder on(String action, String node, String gesture) {
            on.put(action + "@" + node, gesture);
            return this;
        }

        /** Fails, as a scene file would, on a pose, gesture or action that does not exist. */
        public PlayerOptions build() {
            return validate(new PlayerOptions(animation, self, hideHeld, walk, reach, idle, breath, look, poses, gestures, on, swing,
                    grips, fit, book, fade))
                    .getOrThrow();
        }
    }
}
